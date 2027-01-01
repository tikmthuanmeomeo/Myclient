package dev.horizon.modules;

import dev.zenoware.ViewController;
import dev.zenoware.module.BooleanSetting;
import dev.zenoware.module.Category;
import dev.zenoware.module.Module;
import dev.zenoware.module.NumberSetting;
import dev.zenoware.module.Setting;
import java.util.List;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/**
 * Picks blocks for SpeedMine to mine out of an enemy's defences, following Zio's AutoMine: burrow, feet (surround),
 * head, ender chests, and the block that traps yourself. Needs SpeedMine on.
 */
public final class AutoMine extends Module {
    private static AutoMine instance;

    private final NumberSetting range = addSetting(new NumberSetting("Range", "Enemies within this distance", 6.0, 1.0, 10.0, 0.5));
    private final BooleanSetting strict = addSetting(new BooleanSetting("StrictDirection", "Only hit a side you can see", false));
    private final BooleanSetting ignoreNaked = addSetting(new BooleanSetting("IgnoreNaked", "Skip players without armor", false));
    private final BooleanSetting burrow = addSetting(new BooleanSetting("Burrow", "Mine the block an enemy stands inside", true));
    private final BooleanSetting feet = addSetting(new BooleanSetting("Feet", "Mine an enemy's surround", true));
    private final BooleanSetting safe = addSetting(new BooleanSetting("Safe", "Not a block that protects you too", true));
    private final BooleanSetting head = addSetting(new BooleanSetting("Head", "Mine the block above an enemy", false));
    private final BooleanSetting enderChests = addSetting(new BooleanSetting("EnderChests", "Farm ender chests nearby", true));
    private final NumberSetting chestRange = addSetting(new NumberSetting("Chest Range", "Reach for ender chests", 2.5, 0.5, 6.0, 0.1));
    private final BooleanSetting self = addSetting(new BooleanSetting("Self", "Mine the block on your head while crawling", true));
    private final BooleanSetting render = addSetting(new BooleanSetting("Render", "3D box on the chosen block", true));
    private final Box3D boxes = new Box3D(new Box3D.Adder() {
        @Override public <T extends Setting<?>> T add(T setting) {
            T added = addSetting(setting);
            added.visibleWhen(render::getValue);
            return added;
        }
    }, 0x40FF4040, 0xFFFF7070);

    private int wait;

    public AutoMine() {
        super("AutoMine", "Chooses blocks for SpeedMine to mine", Category.COMBAT, -1);
        instance = this;
    }

    @Override
    public void onDisable() {
        boxes.clear();
    }

    @Override
    public void onTick() {
        MinecraftClient mc = MinecraftClient.getInstance();
        ClientPlayerEntity p = mc.player;
        if (p == null || mc.world == null || mc.interactionManager == null || mc.currentScreen != null || !SpeedMine.active()) return;
        // the player is mining or eating: do not interfere
        if (mc.options.attackKey.isPressed() || p.isUsingItem()) return;
        BlockPos current = SpeedMine.miningPos();
        if (current != null && !mc.world.getBlockState(current).isAir()) {
            boxes.show(List.of(current));
            return;
        }
        if (wait > 0) {
            wait--;
            return;
        }
        BlockPos next = pick(mc, p);
        if (next == null || next.equals(current)) return;
        Direction side = side(p, next);
        if (side == null) return;
        boxes.show(List.of(next));
        mc.interactionManager.attackBlock(next, side);
        wait = 2;
    }

    private Direction side(ClientPlayerEntity p, BlockPos pos) {
        if (!strict.getValue()) return Direction.UP;
        Vec3d d = p.getEyePos().subtract(Vec3d.ofCenter(pos));
        return Direction.getFacing(d.x, d.y, d.z);
    }

    private static boolean mineable(MinecraftClient mc, ClientPlayerEntity p, BlockPos pos) {
        BlockState s = mc.world.getBlockState(pos);
        return !s.isAir() && !s.isReplaceable() && s.getHardness(mc.world, pos) >= 0
            && p.getEyePos().squaredDistanceTo(Vec3d.ofCenter(pos)) <= 25.0;
    }

    private static boolean naked(PlayerEntity e) {
        return e.getEquippedStack(EquipmentSlot.HEAD).isEmpty() && e.getEquippedStack(EquipmentSlot.CHEST).isEmpty()
            && e.getEquippedStack(EquipmentSlot.LEGS).isEmpty() && e.getEquippedStack(EquipmentSlot.FEET).isEmpty();
    }

    private BlockPos pick(MinecraftClient mc, ClientPlayerEntity p) {
        PlayerEntity target = null;
        for (PlayerEntity other : mc.world.getPlayers()) {
            if (other == p || !other.isAlive() || other.isSpectator() || other.isCreative() || other.distanceTo(p) > range.getValue()) continue;
            if (ignoreNaked.getValue() && naked(other)) continue;
            if (target == null || other.distanceTo(p) < target.distanceTo(p)) target = other;
        }
        if (self.getValue() && p.isCrawling()) {
            BlockPos above = p.getBlockPos().up();
            if (mineable(mc, p, above)) return above;
        }
        if (target != null) {
            BlockPos at = BlockPos.ofFloored(target.getX(), target.getY() + 0.2, target.getZ());
            if (burrow.getValue() && mineable(mc, p, at) && mc.world.getBlockState(at).getBlock().getBlastResistance() > 1f) return at;
            if (feet.getValue()) {
                BlockPos best = feetBlock(mc, p, target, at);
                if (best != null) return best;
            }
            BlockPos over = at.up((int) Math.ceil(target.getHeight()));
            if (head.getValue() && mineable(mc, p, over)) return over;
        }
        if (enderChests.getValue()) {
            int r = MathHelper.ceil(chestRange.getValue());
            for (BlockPos pos : BlockPos.iterate(p.getBlockPos().add(-r, -r, -r), p.getBlockPos().add(r, r, r))) {
                if (mc.world.getBlockState(pos).isOf(Blocks.ENDER_CHEST)
                    && p.getEyePos().distanceTo(Vec3d.ofCenter(pos)) <= chestRange.getValue()) return pos.toImmutable();
            }
        }
        return null;
    }

    /** The surround block whose removal gives a crystal the best place to stand. */
    private BlockPos feetBlock(MinecraftClient mc, ClientPlayerEntity p, PlayerEntity target, BlockPos at) {
        BlockPos best = null;
        double bestScore = Double.MAX_VALUE;
        Box own = p.getBoundingBox();
        for (Direction d : Direction.Type.HORIZONTAL) {
            BlockPos pos = at.offset(d);
            if (!mineable(mc, p, pos)) continue;
            if (safe.getValue()) {
                boolean mine = false;
                for (Direction o : Direction.Type.HORIZONTAL) if (own.intersects(new Box(pos.offset(o)))) mine = true;
                if (mine) continue;
            }
            // a crystal fits beyond it when there is obsidian or bedrock under open air
            BlockPos beyond = pos.offset(d);
            BlockState base = mc.world.getBlockState(beyond.down());
            boolean crystalSpot = (base.isOf(Blocks.OBSIDIAN) || base.isOf(Blocks.BEDROCK)) && mc.world.getBlockState(beyond).isAir();
            double score = p.getEyePos().squaredDistanceTo(Vec3d.ofCenter(pos)) - (crystalSpot ? 100.0 : 0.0);
            if (score < bestScore) {
                bestScore = score;
                best = pos;
            }
        }
        return best;
    }

    /** Called inside the frame's gizmo scope. */
    public static void renderWorld() {
        if (instance != null && instance.isRuntimeActive() && instance.render.getValue()) instance.boxes.render();
    }
}
