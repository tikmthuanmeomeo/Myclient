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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

/**
 * Auto Web, rebuilt from Zenoware's AutoWeb: places cobwebs on and around the closest opponent.
 * The head turns toward each spot, your camera stays free.
 */
public class ZenoWeb extends Module {
    private enum Rotation { Visible, Crosshair }

    private final Setting<Integer> range;
    private final Setting<Integer> targetRange;
    private final Setting<Boolean> players;
    private final Setting<Boolean> mobs;
    private final Setting<Boolean> legs;
    private final Setting<Boolean> head;
    private final Setting<Boolean> surround;
    private final Setting<Boolean> upperSurround;
    private final Setting<Boolean> predict;
    private final Setting<Integer> predictTicks;
    private final Setting<Integer> delay;
    private final Setting<Boolean> autoSwitch;
    private final Setting<Boolean> pauseUsingItem;
    private final Setting<Boolean> pauseMining;
    private final Setting<Rotation> rotation;
    private final Setting<Integer> turnSpeed;
    private final Setting<Boolean> render;
    private final Setting<Color> fill;
    private final Setting<Color> outline;

    private long nextAt;
    private int restoreSlot = -1;
    private long restoreAt;
    private BlockPos spot;
    private String info;

    public ZenoWeb() {
        super("Auto Web", "Places cobwebs around opponents (Zenoware logic). The head turns, your camera stays free.", Category.COMBAT);
        this.group("Place");
        this.range = this.add(new DoubleSetting("Range", "Placement reach.", 4.5, 2.0, 6.0));
        this.legs = this.add(new BoolSetting("Legs", "Web the block the target stands in.", true));
        this.head = this.add(new BoolSetting("Head", "Web the block at the target's head.", false));
        this.surround = this.add(new BoolSetting("Surround", "Web the blocks beside the legs.", false));
        this.upperSurround = this.add(new BoolSetting("Upper Surround", "Web the blocks beside the head.", false));
        this.delay = this.add(new IntSetting("Delay", "Ticks between placements.", 1, 0, 10));
        this.autoSwitch = this.add(new BoolSetting("Auto Switch", "Use hotbar cobwebs and restore your slot.", true));
        this.group("Target");
        this.players = this.add(new BoolSetting("Players", "Target other survival players.", true));
        this.mobs = this.add(new BoolSetting("Mobs", "Also target hostile mobs.", false));
        this.targetRange = this.add(new DoubleSetting("Target Range", "Search distance for opponents.", 6.0, 2.0, 12.0));
        this.predict = this.add(new BoolSetting("Predict", "Web where a moving target will be.", true));
        this.predictTicks = this.add(new IntSetting("Predict Ticks", "Ticks ahead.", 2, 1, 10)).visible(() -> this.predict.get());
        this.group("Pause");
        this.pauseUsingItem = this.add(new BoolSetting("Pause Using Item", "Pause while eating or using an item.", true));
        this.pauseMining = this.add(new BoolSetting("Pause Mining", "Pause while holding the attack key.", true));
        this.group("Rotation");
        this.rotation = this.add(new EnumSetting<Rotation>("Rotation", "Visible: the head turns (others see it), your camera stays free. Crosshair: only acts when your own aim is already there.", Rotation.Visible));
        this.turnSpeed = this.add(new IntSetting("Turn Speed", "Maximum turn in degrees per tick.", 45, 5, 180)).visible(() -> this.rotation.get() == Rotation.Visible);
        this.group("Render");
        this.render = this.add(new BoolSetting("Render", "Draw the next web spot.", true));
        this.fill = this.add(new ColorSetting("Fill", "Fill color.", new Color(220, 220, 220, 30))).visible(() -> this.render.get());
        this.outline = this.add(new ColorSetting("Outline", "Outline color.", new Color(220, 220, 220, 180))).visible(() -> this.render.get());
    }

    private static double d(Setting<Integer> setting) {
        return setting.get() / 10.0;
    }

    @Override
    public void onEnable() {
        this.nextAt = 0L;
        this.spot = null;
        this.info = null;
    }

    @Override
    public void onDisable() {
        this.restoreSwapNow();
        RotationManager.release();
        this.spot = null;
    }

    @Override
    public void onGameLeft() {
        this.spot = null;
        this.restoreSlot = -1;
        RotationManager.reset();
    }

    @Override
    public String getInfoString() {
        return this.info;
    }

    @Override
    public void onTick() {
        if (!ZenoUtil.inGame()) {
            RotationManager.release();
            return;
        }
        long now = System.currentTimeMillis();
        if (this.restoreSlot != -1 && now >= this.restoreAt) {
            this.restoreSwapNow();
        }
        this.spot = null;
        if (mc.currentScreen != null || this.pauseUsingItem.get() && mc.player.isUsingItem()
            || this.pauseMining.get() && mc.options.attackKey.isPressed()) {
            RotationManager.release();
            return;
        }
        List<LivingEntity> targets = ZenoUtil.targets(d(this.targetRange), this.players.get(), this.mobs.get(), 1);
        if (targets.isEmpty()) {
            this.info = "No target";
            RotationManager.release();
            return;
        }
        if (now < this.nextAt) {
            return;
        }
        boolean haveWeb = mc.player.getMainHandStack().isOf(Items.COBWEB) || this.autoSwitch.get() && ZenoUtil.hotbarSlot(Items.COBWEB) != -1;
        if (!haveWeb) {
            this.info = "Cobwebs missing from hotbar";
            RotationManager.release();
            return;
        }
        LivingEntity target = targets.get(0);
        for (BlockPos pos : this.spots(target)) {
            BlockState state = mc.world.getBlockState(pos);
            if (state.isOf(Blocks.COBWEB) || !(state.isAir() || state.isReplaceable()) || !state.getFluidState().isEmpty()) {
                continue;
            }
            BlockHitResult hit = ZenoUtil.findPlaceHit(pos, d(this.range));
            if (hit == null) {
                continue;
            }
            this.spot = pos;
            this.info = target.getName().getString();
            if (!this.alignTo(hit.getPos())) {
                return;
            }
            if (!mc.player.getMainHandStack().isOf(Items.COBWEB)) {
                if (this.restoreSlot == -1) {
                    this.restoreSlot = mc.player.getInventory().getSelectedSlot();
                }
                ZenoUtil.selectSlot(ZenoUtil.hotbarSlot(Items.COBWEB));
            }
            ZenoUtil.use(Hand.MAIN_HAND, hit);
            this.nextAt = now + this.delay.get() * 50L;
            this.restoreAt = now + 100L;
            return;
        }
        this.info = "No reachable empty web position";
        RotationManager.release();
    }

    /** Positions to web, in priority order. */
    private Set<BlockPos> spots(LivingEntity target) {
        Vec3d at = target.getEntityPos();
        if (this.predict.get()) {
            Vec3d delta = new Vec3d(target.getX() - target.lastX, 0.0, target.getZ() - target.lastZ);
            if (delta.lengthSquared() > 1.0E-6 && delta.lengthSquared() < 1.0) {
                Vec3d moved = delta.multiply(this.predictTicks.get());
                if (mc.world.isSpaceEmpty(target, target.getBoundingBox().offset(moved))) {
                    at = at.add(moved);
                }
            }
        }
        BlockPos foot = BlockPos.ofFloored(at);
        Set<BlockPos> out = new LinkedHashSet<>();
        List<BlockPos> centers = new ArrayList<>();
        centers.add(foot);
        for (BlockPos center : centers) {
            if (this.legs.get()) {
                out.add(center);
            }
            if (this.head.get()) {
                out.add(center.up());
            }
            for (Direction dir : Direction.Type.HORIZONTAL) {
                BlockPos side = center.offset(dir);
                if (this.surround.get()) {
                    out.add(side);
                }
                if (this.upperSurround.get()) {
                    out.add(side.up());
                }
            }
        }
        return out;
    }

    private boolean alignTo(Vec3d point) {
        if (this.rotation.get() == Rotation.Visible) {
            RotationManager.aim(point, this.turnSpeed.get());
            return RotationManager.aligned(point, 4.0);
        }
        return RotationManager.cameraAligned(point, 6.0);
    }

    private void restoreSwapNow() {
        if (this.restoreSlot != -1 && mc.player != null && mc.getNetworkHandler() != null) {
            ZenoUtil.selectSlot(this.restoreSlot);
        }
        this.restoreSlot = -1;
    }

    @Override
    public void onRender(Render3D renderer) {
        if (!this.render.get() || this.spot == null) {
            return;
        }
        renderer.box(this.spot.getX(), this.spot.getY(), this.spot.getZ(), this.spot.getX() + 1.0, this.spot.getY() + 1.0, this.spot.getZ() + 1.0, this.fill.get(), this.outline.get(), ShapeMode.Both);
    }
}
