package dev.sober.modules;

import dev.sober.module.Category;
import dev.sober.module.Module;
import dev.sober.render.Color;
import dev.sober.render.Render3D;
import dev.sober.render.ShapeMode;
import dev.sober.setting.BoolSetting;
import dev.sober.setting.ColorSetting;
import dev.sober.setting.DoubleSetting;
import dev.sober.setting.EnumSetting;
import dev.sober.setting.IntSetting;
import dev.sober.setting.Setting;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.RespawnAnchorBlock;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/**
 * Auto Anchor, rebuilt from Zenoware's AutoAnchor: plans a respawn anchor spot next to the best target, places it,
 * charges it with glowstone, optionally puts a shield block between you and the blast and detonates it.
 * Each step waits for the server to confirm before the next one. The head turns, your camera stays free.
 */
public class ZenoAnchor extends Module {
    private enum Rotation { Visible, Crosshair }

    private enum Shield { Glowstone, Obsidian }

    private record Plan(BlockPos anchor, BlockPos shield, LivingEntity target, double damage, double self) {
        double value() {
            return this.damage - this.self * 0.25;
        }
    }

    private final Setting<Integer> range;
    private final Setting<Integer> delay;
    private final Setting<Boolean> autoSwitch;
    private final Setting<Boolean> safeAnchor;
    private final Setting<Shield> shieldBlock;
    private final Setting<Boolean> players;
    private final Setting<Boolean> mobs;
    private final Setting<Integer> targetRange;
    private final Setting<Integer> minDamage;
    private final Setting<Boolean> antiSelf;
    private final Setting<Integer> maxSelfDamage;
    private final Setting<Boolean> pauseUsingItem;
    private final Setting<Rotation> rotation;
    private final Setting<Integer> turnSpeed;
    private final Setting<Boolean> render;
    private final Setting<Color> fill;
    private final Setting<Color> outline;

    private Plan plan;
    private String pendingName;
    private BooleanSupplier pendingDone;
    private long pendingSince;
    private long nextAt;
    private int restoreSlot = -1;
    private int alignedTicks;
    private String info;

    public ZenoAnchor() {
        super("Auto Anchor", "Places, charges and detonates respawn anchors (Zenoware logic). The head turns, your camera stays free.", Category.COMBAT);
        this.group("Place");
        this.range = this.add(new DoubleSetting("Range", "Anchor reach.", 4.5, 2.0, 6.0));
        this.delay = this.add(new IntSetting("Delay", "Ticks between confirmed steps.", 0, 0, 20));
        this.autoSwitch = this.add(new BoolSetting("Auto Switch", "Use hotbar items and restore your slot afterwards.", true));
        this.safeAnchor = this.add(new BoolSetting("Safe Anchor", "Put a block between you and the anchor before detonating.", true));
        this.shieldBlock = this.add(new EnumSetting<Shield>("Shield Block", "Block used as the shield.", Shield.Glowstone)).visible(() -> this.safeAnchor.get());
        this.group("Target");
        this.players = this.add(new BoolSetting("Players", "Target other survival players.", true));
        this.mobs = this.add(new BoolSetting("Mobs", "Also target hostile mobs.", false));
        this.targetRange = this.add(new DoubleSetting("Target Range", "Search distance for opponents.", 8.0, 2.0, 14.0));
        this.group("Damage");
        this.minDamage = this.add(new DoubleSetting("Min Damage", "Minimum damage to the target.", 6.0, 0.0, 36.0));
        this.antiSelf = this.add(new BoolSetting("Anti Self", "Reject excessive or lethal damage to you.", true));
        this.maxSelfDamage = this.add(new DoubleSetting("Max Self Damage", "Maximum damage to you.", 8.0, 0.0, 36.0)).visible(() -> this.antiSelf.get());
        this.pauseUsingItem = this.add(new BoolSetting("Pause Using Item", "Pause while eating or using an item.", true));
        this.group("Rotation");
        this.rotation = this.add(new EnumSetting<Rotation>("Rotation", "Visible: the head turns (others see it), your camera stays free. Crosshair: only acts when your own aim is already there.", Rotation.Visible));
        this.turnSpeed = this.add(new IntSetting("Turn Speed", "Maximum turn in degrees per tick.", 45, 5, 180)).visible(() -> this.rotation.get() == Rotation.Visible);
        this.group("Render");
        this.render = this.add(new BoolSetting("Render", "Draw the anchor spot.", true));
        this.fill = this.add(new ColorSetting("Fill", "Fill color.", new Color(245, 130, 66, 40))).visible(() -> this.render.get());
        this.outline = this.add(new ColorSetting("Outline", "Outline color.", new Color(245, 130, 66, 200))).visible(() -> this.render.get());
    }

    private static double d(Setting<Integer> setting) {
        return setting.get() / 10.0;
    }

    @Override
    public void onEnable() {
        this.cancel("Waiting for a target");
    }

    @Override
    public void onDisable() {
        this.restoreSwapNow();
        RotationManager.release();
        this.cancel(null);
    }

    @Override
    public void onGameLeft() {
        this.cancel(null);
        RotationManager.reset();
    }

    @Override
    public String getInfoString() {
        return this.info;
    }

    private void cancel(String reason) {
        this.plan = null;
        this.pendingName = null;
        this.pendingDone = null;
        this.pendingSince = 0L;
        this.nextAt = 0L;
        this.alignedTicks = 0;
        this.info = reason;
    }

    // ------------------------------------------------------------------ tick

    @Override
    public void onTick() {
        if (!ZenoUtil.inGame()) {
            RotationManager.release();
            return;
        }
        String pause = this.pauseReason();
        if (pause != null) {
            this.info = pause;
            RotationManager.release();
            return;
        }
        long time = mc.world.getTime();
        if (this.pendingName != null) {
            if (this.pendingDone.getAsBoolean()) {
                if (this.pendingName.equals("detonation")) {
                    this.plan = null;
                    this.restoreSwapNow();
                }
                this.pendingName = null;
                this.pendingDone = null;
                this.nextAt = time + this.delay.get();
            } else if (time - this.pendingSince > 12L) {
                this.cancel("Server did not confirm: " + this.pendingName);
                return;
            } else {
                this.info = "Waiting for " + this.pendingName;
                return;
            }
        }
        if (time < this.nextAt) {
            return;
        }
        List<LivingEntity> targets = ZenoUtil.targets(d(this.targetRange), this.players.get(), this.mobs.get(), 4);
        if (targets.isEmpty()) {
            this.plan = null;
            this.info = "No target";
            RotationManager.release();
            this.restoreSwapNow();
            return;
        }
        if (this.plan != null && !this.planStillValid()) {
            this.plan = null;
        }
        if (this.plan == null) {
            this.plan = this.makePlan(targets);
        }
        if (this.plan == null) {
            RotationManager.release();
            return;
        }
        this.executeStep(this.plan, time);
    }

    private String pauseReason() {
        if (mc.currentScreen != null) {
            return "Screen open";
        }
        if (mc.world.getRegistryKey() == World.NETHER) {
            return "Anchors set spawn here, they cannot explode";
        }
        if (this.pauseUsingItem.get() && mc.player.isUsingItem()) {
            return "Using item";
        }
        if (mc.player.isSneaking()) {
            return "Sneaking";
        }
        return null;
    }

    private boolean planStillValid() {
        Plan p = this.plan;
        if (p.target().isRemoved() || !p.target().isAlive() || mc.player.distanceTo(p.target()) > d(this.targetRange) + 2.0) {
            return false;
        }
        BlockState state = mc.world.getBlockState(p.anchor());
        return state.isOf(Blocks.RESPAWN_ANCHOR) || state.isAir() || state.isReplaceable();
    }

    // ------------------------------------------------------------------ planning

    private Plan makePlan(List<LivingEntity> targets) {
        Vec3d eye = mc.player.getEyePos();
        double reach = d(this.range);
        boolean haveAnchorItem = ZenoUtil.hotbarSlot(Items.RESPAWN_ANCHOR) != -1 || mc.player.getMainHandStack().isOf(Items.RESPAWN_ANCHOR);
        boolean haveGlowstone = ZenoUtil.hotbarSlot(Items.GLOWSTONE) != -1 || mc.player.getMainHandStack().isOf(Items.GLOWSTONE);
        List<BlockPos> spots = new ArrayList<>();
        for (LivingEntity target : targets) {
            BlockPos foot = target.getBlockPos();
            for (int dy = -1; dy <= 2; ++dy) {
                for (int dx = -2; dx <= 2; ++dx) {
                    for (int dz = -2; dz <= 2; ++dz) {
                        BlockPos pos = foot.add(dx, dy, dz);
                        if (!spots.contains(pos) && eye.squaredDistanceTo(Vec3d.ofCenter(pos)) <= (reach + 1.0) * (reach + 1.0)) {
                            spots.add(pos);
                        }
                    }
                }
            }
        }
        Plan best = null;
        for (BlockPos pos : spots) {
            Vec3d center = Vec3d.ofCenter(pos);
            boolean hopeless = true;
            for (LivingEntity target : targets) {
                if (ExplosionMath.rawBound(center, target.getBoundingBox(), ExplosionMath.ANCHOR) >= d(this.minDamage)) {
                    hopeless = false;
                    break;
                }
            }
            if (hopeless) {
                continue;
            }
            BlockState state = mc.world.getBlockState(pos);
            boolean existing = state.isOf(Blocks.RESPAWN_ANCHOR);
            if (!existing) {
                if (!haveAnchorItem || !haveGlowstone || !(state.isAir() || state.isReplaceable()) || !state.getFluidState().isEmpty()) {
                    continue;
                }
                if (ZenoUtil.findPlaceHit(pos, reach) == null) {
                    continue;
                }
            } else if (state.get(RespawnAnchorBlock.CHARGES) == 0 && !haveGlowstone) {
                continue;
            }
            LivingEntity bestTarget = null;
            double bestDamage = 0.0;
            for (LivingEntity target : targets) {
                Box bounds = target.getBoundingBox();
                if (ExplosionMath.rawBound(center, bounds, ExplosionMath.ANCHOR) < d(this.minDamage)) {
                    continue;
                }
                double damage = ExplosionMath.damage(center, target, bounds, ExplosionMath.ANCHOR);
                if (damage > bestDamage) {
                    bestDamage = damage;
                    bestTarget = target;
                }
            }
            if (bestTarget == null || bestDamage < d(this.minDamage)) {
                continue;
            }
            double self = ExplosionMath.damage(center, mc.player, mc.player.getBoundingBox(), ExplosionMath.ANCHOR);
            BlockPos shield = null;
            if (this.safeAnchor.get() && self > 1.0) {
                shield = this.shieldSpot(pos);
                if (shield != null) {
                    self *= 0.35;
                }
            }
            if (this.antiSelf.get() && (self >= ExplosionMath.health(mc.player) || self > d(this.maxSelfDamage))) {
                continue;
            }
            Plan candidate = new Plan(pos, shield, bestTarget, bestDamage, self);
            if (best == null || candidate.value() > best.value()) {
                best = candidate;
            }
        }
        if (best == null) {
            this.nextAt = mc.world.getTime() + 10L;
            this.info = !haveAnchorItem ? "No respawn anchors in hotbar" : !haveGlowstone ? "No glowstone in hotbar" : "No anchor spot reaches Min Damage";
        }
        return best;
    }

    /** The cell next to the anchor on the side facing you, if a shield block can go there. */
    private BlockPos shieldSpot(BlockPos anchor) {
        Vec3d toPlayer = mc.player.getEntityPos().subtract(Vec3d.ofCenter(anchor));
        Direction side = Math.abs(toPlayer.x) > Math.abs(toPlayer.z)
            ? (toPlayer.x > 0 ? Direction.EAST : Direction.WEST)
            : (toPlayer.z > 0 ? Direction.SOUTH : Direction.NORTH);
        BlockPos spot = anchor.offset(side);
        BlockState state = mc.world.getBlockState(spot);
        if (!(state.isAir() || state.isReplaceable()) || !state.getFluidState().isEmpty()) {
            return null;
        }
        if (new Box(spot).intersects(mc.player.getBoundingBox())) {
            return null;
        }
        return ZenoUtil.findPlaceHit(spot, d(this.range)) != null ? spot : null;
    }

    // ------------------------------------------------------------------ steps

    private void executeStep(Plan p, long time) {
        BlockState state = mc.world.getBlockState(p.anchor());
        this.info = p.target().getName().getString();
        if (!state.isOf(Blocks.RESPAWN_ANCHOR)) {
            BlockHitResult hit = ZenoUtil.findPlaceHit(p.anchor(), d(this.range));
            if (hit == null) {
                this.plan = null;
                return;
            }
            this.step("anchor placement", Items.RESPAWN_ANCHOR, hit, time, () -> mc.world.getBlockState(p.anchor()).isOf(Blocks.RESPAWN_ANCHOR));
            return;
        }
        int charges = state.get(RespawnAnchorBlock.CHARGES);
        if (charges == 0) {
            BlockHitResult hit = this.anchorFace(p.anchor());
            if (hit == null) {
                this.plan = null;
                return;
            }
            this.step("anchor charge", Items.GLOWSTONE, hit, time, () -> {
                BlockState s = mc.world.getBlockState(p.anchor());
                return s.isOf(Blocks.RESPAWN_ANCHOR) && s.get(RespawnAnchorBlock.CHARGES) > 0;
            });
            return;
        }
        BlockPos shield = p.shield();
        if (shield != null) {
            BlockState shieldState = mc.world.getBlockState(shield);
            if (shieldState.isAir() || shieldState.isReplaceable()) {
                BlockHitResult hit = ZenoUtil.findPlaceHit(shield, d(this.range));
                if (hit != null) {
                    Item item = this.shieldBlock.get() == Shield.Obsidian ? Items.OBSIDIAN : Items.GLOWSTONE;
                    this.step("shield placement", item, hit, time, () -> {
                        BlockState s = mc.world.getBlockState(shield);
                        return !(s.isAir() || s.isReplaceable());
                    });
                    return;
                }
            }
        }
        if (mc.player.getOffHandStack().isOf(Items.GLOWSTONE) && charges < 4) {
            this.info = "Move offhand glowstone before detonation";
            return;
        }
        BlockHitResult hit = this.anchorFace(p.anchor());
        if (hit == null) {
            this.plan = null;
            return;
        }
        int slot = this.detonatorSlot();
        if (slot == -2) {
            this.info = "A hotbar item other than glowstone is required to detonate";
            return;
        }
        this.stepWithSlot("detonation", slot, hit, time, () -> !mc.world.getBlockState(p.anchor()).isOf(Blocks.RESPAWN_ANCHOR));
    }

    private void step(String name, Item item, BlockHitResult hit, long time, BooleanSupplier done) {
        int slot = mc.player.getMainHandStack().isOf(item) ? -1 : ZenoUtil.hotbarSlot(item);
        if (slot == -1 && !mc.player.getMainHandStack().isOf(item)) {
            this.info = "Missing " + name.split(" ")[0] + " item";
            return;
        }
        this.stepWithSlot(name, slot, hit, time, done);
    }

    /** slot -1 = use what is in the main hand, -2 = nothing usable. */
    private void stepWithSlot(String name, int slot, BlockHitResult hit, long time, BooleanSupplier done) {
        if (!this.alignTo(hit.getPos())) {
            this.info = "Turning for " + name;
            return;
        }
        if (slot >= 0) {
            if (!this.autoSwitch.get()) {
                this.info = "Auto Switch is off";
                return;
            }
            if (this.restoreSlot == -1) {
                this.restoreSlot = mc.player.getInventory().getSelectedSlot();
            }
            ZenoUtil.selectSlot(slot);
        }
        ZenoUtil.use(Hand.MAIN_HAND, hit);
        this.pendingName = name;
        this.pendingDone = done;
        this.pendingSince = time;
        this.info = name;
    }

    private int detonatorSlot() {
        if (!mc.player.getMainHandStack().isOf(Items.GLOWSTONE)) {
            return -1;
        }
        if (!this.autoSwitch.get()) {
            return -2;
        }
        for (int i = 0; i < 9; ++i) {
            if (!mc.player.getInventory().getStack(i).isOf(Items.GLOWSTONE)) {
                return i;
            }
        }
        return -2;
    }

    /** The anchor face we can see from here (closest first). */
    private BlockHitResult anchorFace(BlockPos anchor) {
        Vec3d eye = mc.player.getEyePos();
        BlockHitResult best = null;
        double bestDist = Double.MAX_VALUE;
        for (Direction face : Direction.values()) {
            Vec3d hit = Vec3d.ofCenter(anchor).offset(face, 0.5);
            double dist = eye.distanceTo(hit);
            if (dist > d(this.range) || !ZenoUtil.canSee(eye, hit, anchor)) {
                continue;
            }
            if (dist < bestDist) {
                bestDist = dist;
                best = new BlockHitResult(hit, face, anchor, false);
            }
        }
        return best;
    }

    private boolean alignTo(Vec3d point) {
        boolean ok;
        if (this.rotation.get() == Rotation.Visible) {
            RotationManager.aim(point, this.turnSpeed.get());
            ok = RotationManager.aligned(point, 4.0);
        } else {
            ok = RotationManager.cameraAligned(point, 6.0);
        }
        this.alignedTicks = ok ? this.alignedTicks + 1 : 0;
        return ok;
    }

    private void restoreSwapNow() {
        if (this.restoreSlot != -1 && mc.player != null && mc.getNetworkHandler() != null) {
            ZenoUtil.selectSlot(this.restoreSlot);
        }
        this.restoreSlot = -1;
    }

    @Override
    public void onRender(Render3D renderer) {
        if (!this.render.get() || this.plan == null) {
            return;
        }
        BlockPos pos = this.plan.anchor();
        renderer.box(pos.getX(), pos.getY(), pos.getZ(), pos.getX() + 1.0, pos.getY() + 1.0, pos.getZ() + 1.0, this.fill.get(), this.outline.get(), ShapeMode.Both);
    }
}
