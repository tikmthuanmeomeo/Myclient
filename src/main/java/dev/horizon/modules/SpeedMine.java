package dev.horizon.modules;

import dev.zenoware.module.BooleanSetting;
import dev.zenoware.module.Category;
import dev.zenoware.module.ModeSetting;
import dev.zenoware.module.Module;
import net.minecraft.client.render.DrawStyle;
import net.minecraft.util.math.Box;
import dev.zenoware.module.NumberSetting;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.debug.gizmo.GizmoDrawing;

/**
 * Packet mining after Elysia's SpeedMine: hit a block once and it is mined while you do other things. When a block
 * appears again at the same spot it is broken again within one tick. One more block can be queued.
 */
public final class SpeedMine extends Module {
    private static SpeedMine instance;

    private final NumberSetting range = addSetting(new NumberSetting("Range", "How far the block may be", 5.0, 1.0, 6.0, 0.1));
    private final BooleanSetting autoSwitch = addSetting(new BooleanSetting("Auto Switch", "Use the best hotbar tool to break", true));
    private final BooleanSetting rebreak = addSetting(new BooleanSetting("Rebreak", "Instantly break a new block at the same spot", true));
    private final BooleanSetting rotate = addSetting(new BooleanSetting("Rotate", "Look at the block when starting and breaking", true));
    private final BooleanSetting render = addSetting(new BooleanSetting("Render", "Outline the block and its progress", true));

    private final ModeSetting renderMode = addSetting(new ModeSetting("Render Mode", "InOut: a box growing from the middle. Outline: thin lines", "InOut", "InOut", "Outline"));
    private BlockPos target, queued;
    private Direction side, queuedSide;
    private float progress;
    private boolean broken;
    private int waiting;

    public SpeedMine() {
        super("SpeedMine", "Hit once to mine; rebreaks instantly", Category.COMBAT, -1);
        instance = this;
    }

    /** From the attack-block hook. @return true when the vanilla mining must not run. */
    public static boolean onAttack(BlockPos pos, Direction side) {
        SpeedMine m = instance;
        return m != null && m.isRuntimeActive() && m.start(pos.toImmutable(), side);
    }

    public static boolean active() {
        MinecraftClient mc = MinecraftClient.getInstance();
        return instance != null && instance.isRuntimeActive() && mc.player != null && !mc.player.isCreative();
    }

    /** The block being mined, or null. For AutoMine and FeetPlace. */
    public static BlockPos miningPos() {
        return instance != null && instance.isRuntimeActive() ? instance.target : null;
    }

    private boolean start(BlockPos pos, Direction face) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.world == null || mc.player.isCreative() || !inRange(mc.player, pos)
            || mc.world.getBlockState(pos).getHardness(mc.world, pos) < 0) return false;
        if (pos.equals(target) || pos.equals(queued)) return true;
        if (target != null && !broken) {
            queued = pos;
            queuedSide = face;
        } else {
            begin(mc, pos, face);
        }
        return true;
    }

    private void begin(MinecraftClient mc, BlockPos pos, Direction face) {
        target = pos;
        side = face;
        progress = 0;
        broken = false;
        waiting = 0;
        look(mc.player);
        send(mc, PlayerActionC2SPacket.Action.START_DESTROY_BLOCK);
        mc.player.swingHand(Hand.MAIN_HAND);
    }

    @Override
    public void onTick() {
        MinecraftClient mc = MinecraftClient.getInstance();
        ClientPlayerEntity p = mc.player;
        if (p == null || mc.world == null || target == null) return;
        if (!inRange(p, target)) {
            clear();
            return;
        }
        BlockState state = mc.world.getBlockState(target);
        if (state.isAir()) {
            if (queued != null) {
                BlockPos next = queued;
                queued = null;
                begin(mc, next, queuedSide);
            } else if (!rebreak.getValue()) {
                target = null;
            } else {
                broken = true;
                waiting = 0;
            }
            return;
        }
        if (waiting > 0) {
            // sent the finishing packet: give the server a moment, then start over if the block is still there
            if (--waiting == 0) begin(mc, target, side);
            return;
        }
        PlayerInventory inv = p.getInventory();
        int old = inv.getSelectedSlot();
        int tool = autoSwitch.getValue() ? bestTool(inv, state) : old;
        inv.setSelectedSlot(tool);
        if (!broken) progress += state.calcBlockBreakingDelta(p, mc.world, target);
        if (broken || progress >= 1.0f) {
            look(p);
            // the server must see the tool before the finishing packet
            ((dev.horizon.mixin.SequencedPacketInvoker) mc.interactionManager).horizon$syncSlot();
            send(mc, PlayerActionC2SPacket.Action.STOP_DESTROY_BLOCK);
            p.swingHand(Hand.MAIN_HAND);
            waiting = 8;
            progress = 1.0f;
        }
        inv.setSelectedSlot(old);
    }

    private static int bestTool(PlayerInventory inv, BlockState state) {
        int best = inv.getSelectedSlot();
        float speed = inv.getStack(best).getMiningSpeedMultiplier(state);
        for (int i = 0; i < 9; i++) {
            float s = inv.getStack(i).getMiningSpeedMultiplier(state);
            if (s > speed) {
                speed = s;
                best = i;
            }
        }
        return best;
    }

    private boolean inRange(ClientPlayerEntity p, BlockPos pos) {
        return p.getEyePos().squaredDistanceTo(Vec3d.ofCenter(pos)) <= range.getValue() * range.getValue();
    }

    private void look(ClientPlayerEntity p) {
        if (!rotate.getValue()) return;
        Vec3d d = Vec3d.ofCenter(target).subtract(p.getEyePos());
        float yaw = (float) Math.toDegrees(Math.atan2(d.z, d.x)) - 90.0f;
        float pitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z)));
        p.networkHandler.sendPacket(new PlayerMoveC2SPacket.LookAndOnGround(yaw, pitch, p.isOnGround(), p.horizontalCollision));
    }

    private void send(MinecraftClient mc, PlayerActionC2SPacket.Action action) {
        BlockPos pos = target;
        Direction face = side;
        ((dev.horizon.mixin.SequencedPacketInvoker) mc.interactionManager).horizon$sequenced(mc.world,
            sequence -> new PlayerActionC2SPacket(action, pos, face, sequence));
    }

    private void clear() {
        target = null;
        queued = null;
        broken = false;
        waiting = 0;
    }

    @Override
    public void onDisable() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (target != null && !broken && mc.getNetworkHandler() != null && mc.world != null) send(mc, PlayerActionC2SPacket.Action.ABORT_DESTROY_BLOCK);
        clear();
    }

    /** Called inside the frame's gizmo scope. */
    public static void renderWorld() {
        SpeedMine m = instance;
        if (m == null || !m.isRuntimeActive() || !m.render.getValue()) return;
        if (m.renderMode.is("InOut")) {
            if (m.target != null) {
                double size = m.broken ? 1.0 : Math.max(0.05, Math.min(1.0, m.progress));
                // red while mining, turning green as it finishes
                int rgb = m.broken ? 0x66E08A : java.awt.Color.HSBtoRGB((float) size * 0.33f, 0.8f, 1f) & 0xFFFFFF;
                Box grown = new Box(m.target).contract((1.0 - size) / 2.0);
                GizmoDrawing.box(grown, DrawStyle.filled((m.broken ? 0x30000000 : 0x60000000) | rgb)).ignoreOcclusion();
                GizmoDrawing.box(grown, DrawStyle.stroked(0xFF000000 | rgb, 2.0f)).ignoreOcclusion();
                GizmoDrawing.box(new Box(m.target), DrawStyle.stroked(0x80FFFFFF, 1.0f)).ignoreOcclusion();
            }
            if (m.queued != null) GizmoDrawing.box(new Box(m.queued), DrawStyle.stroked(0xFFE8C15A, 2.0f)).ignoreOcclusion();
            return;
        }
        if (m.target != null) outline(m.target, 1.0, m.broken ? 0xFF66E08A : 0x80FFFFFF);
        if (m.target != null && !m.broken) outline(m.target, Math.max(0.05, Math.min(1.0, m.progress)), 0xFFFF6B6B);
        if (m.queued != null) outline(m.queued, 1.0, 0xFFE8C15A);
    }

    private static void outline(BlockPos b, double size, int color) {
        double o = (1.0 - size) / 2.0;
        double[] x = {b.getX() + o, b.getX() + 1 - o}, y = {b.getY() + o, b.getY() + 1 - o}, z = {b.getZ() + o, b.getZ() + 1 - o};
        for (int i = 0; i < 2; i++) {
            for (int j = 0; j < 2; j++) {
                GizmoDrawing.line(new Vec3d(x[0], y[i], z[j]), new Vec3d(x[1], y[i], z[j]), color, 2.0f);
                GizmoDrawing.line(new Vec3d(x[i], y[0], z[j]), new Vec3d(x[i], y[1], z[j]), color, 2.0f);
                GizmoDrawing.line(new Vec3d(x[i], y[j], z[0]), new Vec3d(x[i], y[j], z[1]), color, 2.0f);
            }
        }
    }
}
