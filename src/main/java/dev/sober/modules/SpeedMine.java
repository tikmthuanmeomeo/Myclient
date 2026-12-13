package dev.sober.modules;

import dev.sober.mixin.SpeedMineSequenceAccessor;
import dev.sober.module.Category;
import dev.sober.module.Module;
import dev.sober.render.Color;
import dev.sober.render.Render3D;
import dev.sober.render.ShapeMode;
import dev.sober.setting.BoolSetting;
import dev.sober.setting.ColorSetting;
import dev.sober.setting.EnumSetting;
import dev.sober.setting.IntSetting;
import dev.sober.setting.Setting;
import java.util.ArrayDeque;
import net.minecraft.block.BlockState;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/**
 * Speed Mine++ ported from the Elysia addon (Meteor) to the Sober module API.
 * Packet mining with double-mine, silent tool swap, instant rebreak and
 * a lightweight progress render. Replaces the old Damage/Finish/Haste SpeedMine.
 */
public class SpeedMine extends Module {
    private static final int ACK_TIMEOUT_TICKS = 60;
    private static final int FADE_TICKS = 10;
    private static final long TICK_NANOS = 50_000_000L;
    private static final long START_INTERVAL_NANOS = 300_000_000L;
    private static final int MAX_RENDER_PULSES = 8;
    private static final double FACE_TOLERANCE = 0.03;
    /** Ticks to wait for the server before re-sending a rebreak when no block update arrived. */
    private static final int REARM_TICKS = 6;
    /** Rejected instant rebreaks in a row before falling back to a normal start+stop cycle. */
    private static final int MAX_REBREAK_FAILS = 2;

    private enum Phase { Idle, NeedsStart, Mining, AwaitingAir, Armed, InstantRebreak }

    private record RenderPulse(BlockPos pos, int startedTick) {}

    private final Setting<Integer> range;
    private final Setting<Boolean> autoSwitch;
    private final Setting<Boolean> breakSync;
    private final Setting<Boolean> fastBreak;
    private final Setting<Boolean> predictRebreakAir;
    private final Setting<Boolean> doRender;
    private final Setting<Boolean> renderBlock;
    private final Setting<ShapeMode> shapeMode;
    private final Setting<Color> sideColor;
    private final Setting<Color> lineColor;
    private final Setting<Color> queuedSideColor;
    private final Setting<Color> queuedLineColor;
    private final Setting<Color> progressColor;
    private final Setting<Color> rebreakColor;
    private final Setting<Boolean> pulse;

    private BlockPos targetPos;
    private Direction targetFace;
    private Phase phase = Phase.Idle;
    private int clientTick;
    private int actionTick;
    private boolean serverAirConfirmed;
    private boolean rebreakPending;
    private int rebreakFails;
    private long mineReadyAtNanos;
    private long nextStartAtNanos;
    private long currentStartNanos;
    private long lastTickNanos;
    private BlockPos abortPos;

    private BlockPos secondaryPos;
    private Direction secondaryFace;
    private long secondaryStartNanos;
    private long secondaryReadyAtNanos;
    private int secondaryActionTick;
    private boolean secondaryParked;

    private final ArrayDeque<RenderPulse> renderPulses = new ArrayDeque<>();

    /** Slot the server currently thinks we hold when it differs from the client slot, else -1. */
    private int silentSlot = -1;

    private String info;
    private int infoPercent = -1;

    public SpeedMine() {
        super("Speed Mine", "Packet mining with double mine, silent tool swap and instant rebreak. Servers with an anticheat can flag it.", Category.MOVEMENT);
        this.range = this.add(new IntSetting("Range", "Max distance to the block in tenths of a block (50 = 5.0, max 60 = 6.0).", 50, 10, 60));
        this.autoSwitch = this.add(new BoolSetting("Auto Switch", "Silently swaps to the fastest tool in your hotbar, otherwise uses the held item.", true));
        this.breakSync = this.add(new BoolSetting("Break Sync", "Sends break packets with the vanilla sequence id.", true));
        this.fastBreak = this.add(new BoolSetting("Fast Break", "Sends STOP right away when the block regenerates (instant rebreak).", true));
        this.predictRebreakAir = this.add(new BoolSetting("Predict Rebreak Air", "Treats the block as air right after a rebreak to cut delay.", true));
        this.group("Render");
        this.doRender = this.add(new BoolSetting("Render", "Turns all rendering of this module on or off.", true));
        this.renderBlock = this.add(new BoolSetting("Render Block", "Draws a box on the block being mined.", true)).visible(() -> this.doRender.get());
        this.shapeMode = this.add(new EnumSetting<ShapeMode>("Shape Mode", "Sides, lines or both.", ShapeMode.Both)).visible(() -> this.doRender.get() && this.renderBlock.get());
        this.sideColor = this.add(new ColorSetting("Side Color", "Fill color of the active block.", new Color(120, 100, 220, 25))).visible(() -> this.doRender.get());
        this.lineColor = this.add(new ColorSetting("Line Color", "Outline color of the active block.", new Color(165, 140, 240, 220))).visible(() -> this.doRender.get());
        this.queuedSideColor = this.add(new ColorSetting("Queued Side Color", "Fill color of the second (queued) block.", new Color(120, 60, 80, 25))).visible(() -> this.doRender.get());
        this.queuedLineColor = this.add(new ColorSetting("Queued Line Color", "Outline color of the second (queued) block.", new Color(180, 75, 95, 200))).visible(() -> this.doRender.get());
        this.progressColor = this.add(new ColorSetting("Progress Color", "Color of the progress fill.", new Color(245, 155, 30, 130))).visible(() -> this.doRender.get());
        this.rebreakColor = this.add(new ColorSetting("Rebreak Color", "Color when the block is ready to instant rebreak.", new Color(70, 255, 150, 220))).visible(() -> this.doRender.get());
        this.pulse = this.add(new BoolSetting("Pulse", "Smooth pulsing of the box.", true)).visible(() -> this.doRender.get());
    }

    // ------------------------------------------------------------------ lifecycle

    @Override
    public void onEnable() {
        this.resetState();
    }

    @Override
    public void onDisable() {
        this.abortOpenBreak();
        this.restoreSilent();
        this.resetState();
    }

    @Override
    public void onGameLeft() {
        this.resetState();
    }

    @Override
    public String getInfoString() {
        return this.info;
    }

    // ------------------------------------------------------------------ entry from the mixin

    /** Called from the attackBlock mixin. Returns true when SpeedMine took over the break. */
    public boolean handleAttack(BlockPos pos, Direction dir) {
        if (!this.isActive() || pos == null || !this.canTarget(pos)) {
            return false;
        }
        this.startMining(pos, dir);
        return true;
    }

    private void startMining(BlockPos pos, Direction dir) {
        BlockPos requested = pos.toImmutable();
        if (requested.equals(this.secondaryPos)) {
            return;
        }
        Direction requestedFace = dir == null ? this.choosePlausibleFace(requested) : dir;
        if (requestedFace == null) {
            requestedFace = Direction.DOWN;
        }
        if (requested.equals(this.targetPos)) {
            if (this.phase == Phase.Armed && this.serverAirConfirmed && mc.world != null && !mc.world.getBlockState(requested).isAir()) {
                this.armReplacement(requested);
            }
            return;
        }
        boolean parked = false;
        if (this.targetPos != null && this.phase == Phase.Mining && this.secondaryPos == null) {
            this.secondaryPos = this.targetPos;
            this.secondaryFace = this.targetFace;
            this.secondaryStartNanos = this.currentStartNanos;
            this.secondaryReadyAtNanos = this.mineReadyAtNanos;
            this.secondaryActionTick = this.clientTick;
            this.secondaryParked = false;
            parked = true;
        } else {
            this.queueAbortIfOpen();
        }
        if (!parked) {
            this.addFade(this.targetPos);
        }
        this.targetPos = requested;
        this.targetFace = requestedFace;
        this.phase = Phase.NeedsStart;
        this.actionTick = this.clientTick;
        this.serverAirConfirmed = false;
        this.rebreakPending = false;
        this.rebreakFails = 0;
        this.mineReadyAtNanos = 0L;
        this.currentStartNanos = 0L;
    }

    // ------------------------------------------------------------------ tick

    @Override
    public void onTick() {
        ++this.clientTick;
        this.lastTickNanos = System.nanoTime();
        if (mc.player == null || mc.world == null || mc.getNetworkHandler() == null || mc.interactionManager == null) {
            this.resetState();
            return;
        }
        this.pruneRenderPulses();
        if (this.secondaryPos != null) {
            if (!this.canKeepTarget(this.secondaryPos) || mc.world.getBlockState(this.secondaryPos).isAir()) {
                this.clearSecondary(true);
            } else if (this.clientTick - this.secondaryActionTick > ACK_TIMEOUT_TICKS) {
                this.clearSecondary(false);
            }
        }
        if (this.silentSlot != -1 && (!this.autoSwitch.get() || this.phase != Phase.Mining && this.secondaryPos == null)) {
            this.restoreSilent();
        }
        if (this.targetPos != null) {
            if (!this.fastBreak.get() && this.phase == Phase.InstantRebreak) {
                this.phase = Phase.NeedsStart;
            }
            if (!this.canKeepTarget(this.targetPos)) {
                this.clearTarget(true);
            } else if (this.phase == Phase.AwaitingAir && this.clientTick - this.actionTick > ACK_TIMEOUT_TICKS) {
                this.handleAckTimeout();
            }
        }
        this.act();
        this.updateInfo();
    }

    private void act() {
        if (this.abortPos != null) {
            this.runAbort(this.abortPos);
            return;
        }
        if (this.isPaused()) {
            this.restoreSilent();
            return;
        }
        if (this.secondaryPos != null && !this.secondaryParked) {
            BlockPos parkPos = this.secondaryPos;
            Direction parkFace = this.choosePlausibleFace(parkPos);
            if (parkFace == null) {
                parkFace = this.secondaryFace;
            }
            if (parkFace == null) {
                parkFace = Direction.DOWN;
            }
            this.runPark(parkPos, parkFace);
            return;
        }
        if (this.targetPos == null) {
            return;
        }
        BlockPos planned = this.targetPos;
        BlockState state = mc.world.getBlockState(planned);
        if (state.isAir()) {
            return;
        }
        if (state.getHardness(mc.world, planned) < 0.0f) {
            this.clearTarget(false);
            return;
        }
        Direction face = this.choosePlausibleFace(planned);
        if (face == null) {
            face = this.targetFace;
        }
        if (face == null) {
            face = Direction.DOWN;
        }
        switch (this.phase) {
            case NeedsStart -> {
                if (System.nanoTime() >= this.nextStartAtNanos) {
                    this.runStart(planned, face);
                }
            }
            case InstantRebreak -> this.runInstantRebreak(planned, face);
            case Armed -> {
                // block is back (not air) but no block update told us: re-arm so it keeps mining without a new click
                if (this.serverAirConfirmed && this.clientTick - this.actionTick >= REARM_TICKS) {
                    this.armReplacement(planned);
                }
            }
            case Mining -> {
                if (System.nanoTime() >= this.mineReadyAtNanos) {
                    this.runFinish(planned, face);
                }
            }
            default -> { }
        }
    }

    private void updateInfo() {
        if (this.targetPos == null) {
            this.info = null;
            this.infoPercent = -1;
            return;
        }
        int pct = (int) Math.round(this.currentProgress() * 100.0);
        if (pct != this.infoPercent) {
            this.infoPercent = pct;
            this.info = pct + "%";
        }
    }

    // ------------------------------------------------------------------ actions

    private void runStart(BlockPos planned, Direction face) {
        if (this.phase != Phase.NeedsStart || !planned.equals(this.targetPos) || !this.canKeepTarget(planned) || System.nanoTime() < this.nextStartAtNanos) {
            return;
        }
        BlockState state = mc.world.getBlockState(planned);
        if (state.isAir() || state.getHardness(mc.world, planned) < 0.0f) {
            return;
        }
        int slot = this.toolSlot(state, planned);
        double delta = this.breakDelta(slot, state, planned);
        if (delta <= 0.0 || !Double.isFinite(delta)) {
            return;
        }
        boolean keepSlot = this.autoSwitch.get() && delta < 1.0 && slot != this.selectedSlot();
        if (!this.sendMiningAction(PlayerActionC2SPacket.Action.START_DESTROY_BLOCK, planned, face, slot, keepSlot)) {
            return;
        }
        this.targetFace = face;
        this.actionTick = this.clientTick;
        this.serverAirConfirmed = false;
        this.currentStartNanos = System.nanoTime();
        if (delta >= 1.0) {
            this.mineReadyAtNanos = 0L;
            this.phase = Phase.AwaitingAir;
        } else {
            this.mineReadyAtNanos = this.currentStartNanos + miningDurationNanos(delta);
            this.phase = Phase.Mining;
        }
    }

    private void runFinish(BlockPos planned, Direction face) {
        if (this.phase != Phase.Mining || !planned.equals(this.targetPos) || !this.canKeepTarget(planned) || System.nanoTime() < this.mineReadyAtNanos) {
            return;
        }
        BlockState state = mc.world.getBlockState(planned);
        if (state.isAir() || state.getHardness(mc.world, planned) < 0.0f) {
            return;
        }
        int slot = this.toolSlot(state, planned);
        double delta = this.breakDelta(slot, state, planned);
        if (delta <= 0.0 || !Double.isFinite(delta)) {
            return;
        }
        boolean keepSlot = this.autoSwitch.get() && this.secondaryPos != null && slot != this.selectedSlot();
        if (!this.sendMiningAction(PlayerActionC2SPacket.Action.STOP_DESTROY_BLOCK, planned, face, slot, keepSlot)) {
            return;
        }
        long now = System.nanoTime();
        this.nextStartAtNanos = Math.max(this.nextStartAtNanos, now + START_INTERVAL_NANOS);
        this.targetFace = face;
        this.serverAirConfirmed = false;
        this.mineReadyAtNanos = 0L;
        this.actionTick = this.clientTick;
        this.phase = Phase.AwaitingAir;
    }

    private void runInstantRebreak(BlockPos planned, Direction face) {
        if (this.phase != Phase.InstantRebreak || !planned.equals(this.targetPos) || !this.canKeepTarget(planned)) {
            return;
        }
        BlockState state = mc.world.getBlockState(planned);
        if (state.isAir() || state.getHardness(mc.world, planned) < 0.0f) {
            return;
        }
        int slot = this.toolSlot(state, planned);
        if (!this.sendMiningAction(PlayerActionC2SPacket.Action.STOP_DESTROY_BLOCK, planned, face, slot, false)) {
            return;
        }
        this.targetFace = face;
        this.rebreakPending = true;
        this.serverAirConfirmed = this.predictRebreakAir.get();
        this.mineReadyAtNanos = 0L;
        this.actionTick = this.clientTick;
        this.phase = this.predictRebreakAir.get() ? Phase.Armed : Phase.AwaitingAir;
    }

    private void runPark(BlockPos planned, Direction face) {
        if (this.secondaryPos == null || !this.secondaryPos.equals(planned) || this.secondaryParked || !this.canKeepTarget(planned)) {
            return;
        }
        BlockState state = mc.world.getBlockState(planned);
        if (state.isAir()) {
            this.clearSecondary(true);
            return;
        }
        int slot = this.toolSlot(state, planned);
        boolean keepSlot = this.autoSwitch.get() && slot != this.selectedSlot();
        if (!this.sendMiningAction(PlayerActionC2SPacket.Action.STOP_DESTROY_BLOCK, planned, face, slot, keepSlot)) {
            return;
        }
        this.secondaryFace = face;
        this.secondaryParked = true;
        this.secondaryActionTick = this.clientTick;
    }

    private void runAbort(BlockPos planned) {
        ClientPlayNetworkHandler handler = mc.getNetworkHandler();
        if (this.abortPos == null || !this.abortPos.equals(planned) || handler == null) {
            this.abortPos = null;
            return;
        }
        handler.sendPacket(new PlayerActionC2SPacket(PlayerActionC2SPacket.Action.ABORT_DESTROY_BLOCK, planned, Direction.DOWN, 0));
        this.restoreSilent();
        this.abortPos = null;
    }

    private boolean sendMiningAction(PlayerActionC2SPacket.Action action, BlockPos pos, Direction face, int slot, boolean keepSilentSlot) {
        if (!this.selectSilent(slot)) {
            return false;
        }
        boolean sent = false;
        try {
            mc.player.swingHand(Hand.MAIN_HAND);
            sent = this.sendSequencedAction(action, pos, face);
            ClientPlayNetworkHandler handler = mc.getNetworkHandler();
            if (sent && action == PlayerActionC2SPacket.Action.STOP_DESTROY_BLOCK && handler != null) {
                handler.sendPacket(new PlayerActionC2SPacket(PlayerActionC2SPacket.Action.ABORT_DESTROY_BLOCK, pos.up(500), face != null ? face : Direction.DOWN, 0));
            }
            return sent;
        } finally {
            if (!sent || !keepSilentSlot) {
                this.restoreSilent();
            }
        }
    }

    private boolean sendSequencedAction(PlayerActionC2SPacket.Action action, BlockPos pos, Direction face) {
        Direction safeFace = face == null ? Direction.DOWN : face;
        if (this.breakSync.get() && mc.interactionManager != null && mc.world != null) {
            try {
                ((SpeedMineSequenceAccessor) mc.interactionManager).sober$sendSequenced(mc.world, sequence -> new PlayerActionC2SPacket(action, pos, safeFace, sequence));
                return true;
            } catch (Throwable ignored) {
                // fall through to the plain packet
            }
        }
        ClientPlayNetworkHandler handler = mc.getNetworkHandler();
        if (handler != null) {
            handler.sendPacket(new PlayerActionC2SPacket(action, pos, safeFace, 0));
            return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ silent slot

    private int selectedSlot() {
        return mc.player.getInventory().getSelectedSlot();
    }

    private boolean selectSilent(int slot) {
        ClientPlayNetworkHandler handler = mc.getNetworkHandler();
        if (mc.player == null || handler == null || slot < 0 || slot > 8) {
            return false;
        }
        int selected = this.selectedSlot();
        if (slot == selected) {
            if (this.silentSlot != -1) {
                handler.sendPacket(new UpdateSelectedSlotC2SPacket(selected));
                this.silentSlot = -1;
            }
            return true;
        }
        if (slot != this.silentSlot) {
            handler.sendPacket(new UpdateSelectedSlotC2SPacket(slot));
            this.silentSlot = slot;
        }
        return true;
    }

    private void restoreSilent() {
        if (this.silentSlot == -1) {
            return;
        }
        ClientPlayNetworkHandler handler = mc.getNetworkHandler();
        if (mc.player != null && handler != null) {
            handler.sendPacket(new UpdateSelectedSlotC2SPacket(this.selectedSlot()));
        }
        this.silentSlot = -1;
    }

    // ------------------------------------------------------------------ tool / delta

    /** Break delta of {@code state} if hotbar slot {@code slot} was held (cheap, no allocation). */
    private double breakDelta(int slot, BlockState state, BlockPos pos) {
        PlayerInventory inventory = mc.player.getInventory();
        int previous = inventory.getSelectedSlot();
        if (slot == previous) {
            return state.calcBlockBreakingDelta(mc.player, mc.world, pos);
        }
        inventory.setSelectedSlot(slot);
        try {
            return state.calcBlockBreakingDelta(mc.player, mc.world, pos);
        } finally {
            inventory.setSelectedSlot(previous);
        }
    }

    private int toolSlot(BlockState state, BlockPos pos) {
        int selected = this.selectedSlot();
        if (!this.autoSwitch.get()) {
            return selected;
        }
        int best = selected;
        double bestDelta = this.breakDelta(selected, state, pos);
        for (int i = 0; i < 9; ++i) {
            if (i == selected) {
                continue;
            }
            double d = this.breakDelta(i, state, pos);
            if (d > bestDelta + 1.0E-9) {
                bestDelta = d;
                best = i;
            }
        }
        return best;
    }

    static long miningDurationNanos(double breakDelta) {
        if (!(breakDelta > 0.0) || !Double.isFinite(breakDelta)) {
            return Long.MAX_VALUE;
        }
        double ticks = Math.ceil(1.0 / breakDelta) + 1.0;
        if (ticks >= 9.223372036854776E18 / (double) TICK_NANOS) {
            return Long.MAX_VALUE;
        }
        return Math.max(TICK_NANOS, (long) ticks * TICK_NANOS);
    }

    // ------------------------------------------------------------------ world updates

    /** Called from the block update packet mixins (every server block update, even if the state did not change). */
    public void observeServerBlock(BlockPos pos, BlockState state) {
        if (pos == null || state == null || mc.world == null || !this.isActive()) {
            return;
        }
        if (this.secondaryPos != null && this.secondaryPos.equals(pos) && state.isAir()) {
            this.clearSecondary(true);
            return;
        }
        if (this.targetPos == null || !this.targetPos.equals(pos)) {
            return;
        }
        if (state.isAir()) {
            this.serverAirConfirmed = true;
            this.rebreakPending = false;
            this.rebreakFails = 0;
            this.mineReadyAtNanos = 0L;
            this.addFade(pos);
            this.phase = Phase.Armed;
            return;
        }
        if (this.phase == Phase.AwaitingAir && this.rebreakPending) {
            // we sent a rebreak without predicting air and the server put the block back: rejected
            if (state.getHardness(mc.world, pos) < 0.0f) {
                this.clearTarget(false);
                return;
            }
            this.armReplacement(pos);
            return;
        }
        if (!this.serverAirConfirmed || this.phase != Phase.Armed) {
            return;
        }
        if (state.getHardness(mc.world, pos) < 0.0f) {
            this.clearTarget(false);
            return;
        }
        this.armReplacement(pos);
    }

    private void armReplacement(BlockPos pos) {
        if (this.rebreakPending) {
            ++this.rebreakFails;
        }
        boolean instant = this.fastBreak.get() && this.rebreakFails < MAX_REBREAK_FAILS;
        if (!instant) {
            // instant rebreak keeps getting rejected: do a normal start + stop on this block
            this.rebreakPending = false;
            this.rebreakFails = 0;
        }
        this.serverAirConfirmed = false;
        this.mineReadyAtNanos = 0L;
        this.actionTick = this.clientTick;
        Direction plausible = this.choosePlausibleFace(pos);
        if (plausible != null) {
            this.targetFace = plausible;
        }
        this.phase = instant ? Phase.InstantRebreak : Phase.NeedsStart;
    }

    /** The server never answered our stop: keep going on the same block instead of dropping the target. */
    private void handleAckTimeout() {
        if (this.targetPos == null || mc.world == null) {
            return;
        }
        this.actionTick = this.clientTick;
        this.rebreakPending = false;
        this.rebreakFails = 0;
        if (mc.world.getBlockState(this.targetPos).isAir()) {
            this.serverAirConfirmed = true;
            this.phase = Phase.Armed;
        } else {
            this.serverAirConfirmed = false;
            this.phase = Phase.NeedsStart;
        }
    }

    // ------------------------------------------------------------------ checks

    private boolean canTarget(BlockPos pos) {
        ClientPlayerEntity player = mc.player;
        if (player == null || mc.world == null || mc.interactionManager == null || mc.getNetworkHandler() == null) {
            return false;
        }
        if (player.isCreative() || player.isSpectator()) {
            return false;
        }
        BlockState state = mc.world.getBlockState(pos);
        if (state.getHardness(mc.world, pos) < 0.0f || state.getOutlineShape(mc.world, pos).isEmpty()) {
            return false;
        }
        return this.canKeepTarget(pos);
    }

    private boolean canKeepTarget(BlockPos pos) {
        if (mc.player == null || mc.world == null || pos == null) {
            return false;
        }
        double r = this.effectiveRange();
        return mc.player.getEyePos().squaredDistanceTo(Vec3d.ofCenter(pos)) <= r * r;
    }

    private double effectiveRange() {
        double configured = this.range.get() / 10.0;
        return mc.player == null ? configured : Math.min(configured, mc.player.getBlockInteractionRange());
    }

    private boolean isPaused() {
        return mc.currentScreen != null || mc.player != null && mc.player.isUsingItem() || mc.options.useKey.isPressed();
    }

    private Direction choosePlausibleFace(BlockPos pos) {
        return mc.player == null ? this.targetFace : choosePlausibleFace(pos, mc.player.getEyePos());
    }

    public static Direction choosePlausibleFace(BlockPos pos, Vec3d eye) {
        Direction best = null;
        double bestSeparation = Double.NEGATIVE_INFINITY;
        for (Direction side : Direction.values()) {
            if (!isPlausibleFace(pos, side, eye)) {
                continue;
            }
            double separation = switch (side) {
                case DOWN -> pos.getY() - eye.y;
                case UP -> eye.y - (pos.getY() + 1.0);
                case NORTH -> pos.getZ() - eye.z;
                case SOUTH -> eye.z - (pos.getZ() + 1.0);
                case WEST -> pos.getX() - eye.x;
                case EAST -> eye.x - (pos.getX() + 1.0);
            };
            if (separation > bestSeparation) {
                bestSeparation = separation;
                best = side;
            }
        }
        return best;
    }

    public static boolean isPlausibleFace(BlockPos pos, Direction side, Vec3d eye) {
        return switch (side) {
            case DOWN -> eye.y <= pos.getY() + FACE_TOLERANCE;
            case UP -> eye.y >= pos.getY() + 1.0 - FACE_TOLERANCE;
            case NORTH -> eye.z <= pos.getZ() + FACE_TOLERANCE;
            case SOUTH -> eye.z >= pos.getZ() + 1.0 - FACE_TOLERANCE;
            case WEST -> eye.x <= pos.getX() + FACE_TOLERANCE;
            case EAST -> eye.x >= pos.getX() + 1.0 - FACE_TOLERANCE;
        };
    }

    // ------------------------------------------------------------------ state

    private void queueAbortIfOpen() {
        if (this.targetPos == null || this.phase != Phase.Mining) {
            return;
        }
        this.abortPos = this.targetPos;
    }

    private void clearTarget(boolean abortOpen) {
        if (abortOpen) {
            this.queueAbortIfOpen();
        }
        this.addFade(this.targetPos);
        if (this.secondaryPos == null) {
            this.restoreSilent();
        }
        this.targetPos = null;
        this.targetFace = null;
        this.phase = Phase.Idle;
        this.actionTick = 0;
        this.serverAirConfirmed = false;
        this.rebreakPending = false;
        this.rebreakFails = 0;
        this.mineReadyAtNanos = 0L;
        this.currentStartNanos = 0L;
    }

    private void clearSecondary(boolean fadeOut) {
        if (fadeOut) {
            this.addFade(this.secondaryPos);
        }
        this.secondaryPos = null;
        this.secondaryFace = null;
        this.secondaryStartNanos = 0L;
        this.secondaryReadyAtNanos = 0L;
        this.secondaryActionTick = 0;
        this.secondaryParked = false;
    }

    private void abortOpenBreak() {
        ClientPlayNetworkHandler handler = mc.getNetworkHandler();
        if (this.targetPos == null || this.phase != Phase.Mining || handler == null) {
            return;
        }
        handler.sendPacket(new PlayerActionC2SPacket(PlayerActionC2SPacket.Action.ABORT_DESTROY_BLOCK, this.targetPos, Direction.DOWN, 0));
    }

    private void resetState() {
        this.targetPos = null;
        this.targetFace = null;
        this.abortPos = null;
        this.phase = Phase.Idle;
        this.clientTick = 0;
        this.actionTick = 0;
        this.serverAirConfirmed = false;
        this.rebreakPending = false;
        this.rebreakFails = 0;
        this.mineReadyAtNanos = 0L;
        this.currentStartNanos = 0L;
        this.nextStartAtNanos = 0L;
        this.silentSlot = -1;
        this.clearSecondary(false);
        this.renderPulses.clear();
        this.info = null;
        this.infoPercent = -1;
    }

    // ------------------------------------------------------------------ progress / render

    private double secondaryProgress() {
        if (this.secondaryPos == null || this.secondaryReadyAtNanos <= this.secondaryStartNanos) {
            return 0.0;
        }
        long now = System.nanoTime();
        if (now >= this.secondaryReadyAtNanos) {
            return 1.0;
        }
        return MathHelper.clamp((double) (now - this.secondaryStartNanos) / (double) (this.secondaryReadyAtNanos - this.secondaryStartNanos), 0.0, 1.0);
    }

    private double currentProgress() {
        if (this.phase == Phase.AwaitingAir || this.phase == Phase.Armed || this.phase == Phase.InstantRebreak) {
            return 1.0;
        }
        if (this.phase != Phase.Mining || this.mineReadyAtNanos <= this.currentStartNanos) {
            return 0.0;
        }
        long now = System.nanoTime();
        if (now >= this.mineReadyAtNanos) {
            return 1.0;
        }
        return MathHelper.clamp((double) (now - this.currentStartNanos) / (double) (this.mineReadyAtNanos - this.currentStartNanos), 0.0, 1.0);
    }

    private void addFade(BlockPos pos) {
        if (pos == null) {
            return;
        }
        RenderPulse latest = this.renderPulses.peekLast();
        if (latest != null && latest.startedTick() == this.clientTick && latest.pos().equals(pos)) {
            return;
        }
        while (this.renderPulses.size() >= MAX_RENDER_PULSES) {
            this.renderPulses.removeFirst();
        }
        this.renderPulses.addLast(new RenderPulse(pos.toImmutable(), this.clientTick));
    }

    private void pruneRenderPulses() {
        while (!this.renderPulses.isEmpty() && this.clientTick - this.renderPulses.peekFirst().startedTick() > FADE_TICKS) {
            this.renderPulses.removeFirst();
        }
    }

    @Override
    public void onRender(Render3D renderer) {
        if (!this.doRender.get() || mc.world == null) {
            return;
        }
        BlockPos active = this.targetPos;
        BlockPos secondary = this.secondaryPos;
        if (active == null && secondary == null && this.renderPulses.isEmpty()) {
            return;
        }
        double pulseFactor = 1.0;
        if (this.pulse.get()) {
            pulseFactor = 0.85 + 0.15 * Math.sin((double) System.currentTimeMillis() * 0.006);
        }
        ShapeMode mode = this.shapeMode.get();
        if (this.renderBlock.get() && active != null) {
            double progress = this.currentProgress();
            boolean ready = this.phase == Phase.AwaitingAir || this.phase == Phase.Armed || this.phase == Phase.InstantRebreak || progress >= 1.0;
            this.renderTargetBlock(renderer, active, progress, ready, this.sideColor.get(), this.lineColor.get(), pulseFactor, mode);
        }
        if (this.renderBlock.get() && secondary != null && !secondary.equals(active)) {
            double progress = this.secondaryProgress();
            this.renderTargetBlock(renderer, secondary, progress, progress >= 1.0, this.queuedSideColor.get(), this.queuedLineColor.get(), pulseFactor, mode);
        }
        if (!this.renderPulses.isEmpty()) {
            double partial = MathHelper.clamp((double) (System.nanoTime() - this.lastTickNanos) / (double) TICK_NANOS, 0.0, 1.0);
            Color side = this.sideColor.get();
            Color line = this.lineColor.get();
            for (RenderPulse p : this.renderPulses) {
                double age = Math.max(0.0, (double) (this.clientTick - p.startedTick()) + partial);
                double alpha = MathHelper.clamp(1.0 - age / (double) FADE_TICKS, 0.0, 1.0);
                if (alpha <= 0.0) {
                    continue;
                }
                double x = p.pos().getX();
                double y = p.pos().getY();
                double z = p.pos().getZ();
                renderer.box(x, y, z, x + 1.0, y + alpha, z + 1.0, side.scaleAlpha(alpha), line.scaleAlpha(alpha), mode);
            }
        }
    }

    private void renderTargetBlock(Render3D renderer, BlockPos pos, double progress, boolean ready, Color outerSide, Color outerLine, double pulseFactor, ShapeMode mode) {
        BlockState state = mc.world.getBlockState(pos);
        boolean airWaiting = state.isAir() && (this.phase == Phase.Armed || this.phase == Phase.InstantRebreak || ready);
        if (state.isAir() && !airWaiting) {
            return;
        }
        double p = MathHelper.clamp(progress, 0.0, 1.0);
        double x = pos.getX();
        double y = pos.getY();
        double z = pos.getZ();
        boolean rebreak = ready || airWaiting;
        Color line = rebreak ? this.rebreakColor.get().scaleAlpha(pulseFactor) : outerLine.scaleAlpha(pulseFactor);
        Color side = rebreak ? this.rebreakColor.get().scaleAlpha(pulseFactor * 0.35) : outerSide.scaleAlpha(pulseFactor);
        renderer.box(x, y, z, x + 1.0, y + 1.0, z + 1.0, side, line, mode);
        if (!rebreak && p > 0.001) {
            Color fill = this.progressColor.get();
            renderer.box(x, y, z, x + 1.0, y + p, z + 1.0, fill.scaleAlpha(pulseFactor), fill.scaleAlpha(Math.min(pulseFactor * 1.5, 1.0)), ShapeMode.Both);
        }
    }
}
