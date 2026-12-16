package dev.sober.modules;

import dev.sober.config.FriendStore;
import dev.sober.mixin.SpeedMineSequenceAccessor;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.network.packet.c2s.play.PlayerInteractBlockC2SPacket;
import net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

/** Small helpers shared by Auto Crystal, Auto Anchor and Auto Web. */
public final class ZenoUtil {
    private static final MinecraftClient mc = MinecraftClient.getInstance();

    private ZenoUtil() {
    }

    public static boolean inGame() {
        return mc.player != null && mc.world != null && mc.interactionManager != null && mc.getNetworkHandler() != null;
    }

    public static boolean validTarget(LivingEntity e, double range, boolean players, boolean mobs) {
        if (e == null || e == mc.player || !e.isAlive() || e.isDead() || e.isRemoved()) {
            return false;
        }
        if (mc.player.distanceTo(e) > range) {
            return false;
        }
        if (e instanceof PlayerEntity p) {
            if (!players || p.isSpectator() || p.isCreative()) {
                return false;
            }
            return !FriendStore.getInstance().isFriend(p.getName().getString());
        }
        return mobs && e instanceof Monster;
    }

    /** Up to {@code max} closest valid targets. */
    public static List<LivingEntity> targets(double range, boolean players, boolean mobs, int max) {
        List<LivingEntity> out = new ArrayList<>();
        for (Entity entity : mc.world.getEntities()) {
            if (entity instanceof LivingEntity living && validTarget(living, range, players, mobs)) {
                out.add(living);
            }
        }
        out.sort(Comparator.comparingDouble(e -> mc.player.squaredDistanceTo(e)));
        return out.size() > max ? new ArrayList<>(out.subList(0, max)) : out;
    }

    public static int hotbarSlot(Item item) {
        for (int i = 0; i < 9; ++i) {
            if (mc.player.getInventory().getStack(i).isOf(item)) {
                return i;
            }
        }
        return -1;
    }

    /** Selects a hotbar slot (client and server). */
    public static void selectSlot(int slot) {
        if (slot < 0 || slot > 8) {
            return;
        }
        if (mc.player.getInventory().getSelectedSlot() != slot) {
            mc.player.getInventory().setSelectedSlot(slot);
        }
        mc.getNetworkHandler().sendPacket(new UpdateSelectedSlotC2SPacket(slot));
    }

    public static boolean canSee(Vec3d from, Vec3d to, BlockPos allowed) {
        BlockHitResult hit = mc.world.raycast(new RaycastContext(from, to, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, mc.player));
        return hit.getType() == HitResult.Type.MISS || allowed != null && hit.getBlockPos().equals(allowed);
    }

    /**
     * A face of a solid neighbour of {@code pos} to place a block into {@code pos} against, within {@code reach} and visible.
     * Returns null when there is none.
     */
    public static BlockHitResult findPlaceHit(BlockPos pos, double reach) {
        Vec3d eye = mc.player.getEyePos();
        BlockHitResult best = null;
        double bestDist = Double.MAX_VALUE;
        for (Direction d : Direction.values()) {
            BlockPos neighbor = pos.offset(d);
            if (mc.world.getBlockState(neighbor).isAir() || !mc.world.getBlockState(neighbor).getFluidState().isEmpty()
                || mc.world.getBlockState(neighbor).isReplaceable()) {
                continue;
            }
            Direction face = d.getOpposite();
            Vec3d hit = Vec3d.ofCenter(neighbor).offset(face, 0.5);
            double dist = eye.distanceTo(hit);
            if (dist > reach || !canSee(eye, hit, neighbor)) {
                continue;
            }
            if (dist < bestDist) {
                bestDist = dist;
                best = new BlockHitResult(hit, face, neighbor, false);
            }
        }
        return best;
    }

    /** Use an item on a block face (placing, charging, detonating). */
    public static void use(Hand hand, BlockHitResult result) {
        try {
            ((SpeedMineSequenceAccessor) mc.interactionManager).sober$sendSequenced(mc.world, sequence -> new PlayerInteractBlockC2SPacket(hand, result, sequence));
        } catch (Throwable ignored) {
            mc.getNetworkHandler().sendPacket(new PlayerInteractBlockC2SPacket(hand, result, 0));
        }
        mc.player.swingHand(hand);
    }

    /** Random delay in ms between the two endpoints (order does not matter). */
    public static long randomDelay(int a, int b) {
        int lo = Math.min(a, b);
        int hi = Math.max(a, b);
        return lo + (long) (Math.random() * (hi - lo + 1));
    }
}
