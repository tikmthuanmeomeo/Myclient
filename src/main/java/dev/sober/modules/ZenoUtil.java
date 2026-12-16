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

    // ------------------------------------------------------------------ rays (what the crosshair would really hit)

    private static final double[][] FACE_SAMPLES = {{0.5, 0.5}, {0.15, 0.15}, {0.15, 0.85}, {0.85, 0.15}, {0.85, 0.85}};
    private static final Direction[] FACE_ORDER = {Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST, Direction.DOWN};

    public static Vec3d lookVector(float yaw, float pitch) {
        float f = pitch * 0.017453292f;
        float g = -yaw * 0.017453292f;
        float h = (float) Math.cos(g);
        float i = (float) Math.sin(g);
        float j = (float) Math.cos(f);
        float k = (float) Math.sin(f);
        return new Vec3d(i * j, -k, h * j);
    }

    /** The block hit by a ray from the eye along {@code dir} (up to reach) if it is {@code pos}, else null. */
    public static BlockHitResult rayBlockFrom(BlockPos pos, double reach, Vec3d dir) {
        Vec3d eye = mc.player.getEyePos();
        Vec3d end = eye.add(dir.normalize().multiply(reach));
        BlockHitResult hit = mc.world.raycast(new RaycastContext(eye, end, RaycastContext.ShapeType.OUTLINE, RaycastContext.FluidHandling.NONE, mc.player));
        return hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(pos) ? hit : null;
    }

    /** What a ray along the given rotation hits, if that is block {@code pos}. */
    public static BlockHitResult rayBlock(BlockPos pos, double reach, float yaw, float pitch) {
        return rayBlockFrom(pos, reach, lookVector(yaw, pitch));
    }

    /** True when a ray along the rotation hits the entity's box before any block. */
    public static boolean rayEntity(Entity entity, double reach, float yaw, float pitch) {
        Vec3d eye = mc.player.getEyePos();
        Vec3d end = eye.add(lookVector(yaw, pitch).multiply(reach));
        java.util.Optional<Vec3d> hit = entity.getBoundingBox().expand(entity.getTargetingMargin()).raycast(eye, end);
        return hit.isPresent() && eye.distanceTo(hit.get()) <= reach && canSee(eye, hit.get(), null);
    }

    /** Sample points on the faces of {@code pos} that face the eye. */
    public static List<Vec3d> adjacentFaces(BlockPos pos, Vec3d eye) {
        List<Vec3d> out = new ArrayList<>(15);
        Vec3d center = Vec3d.ofCenter(pos);
        for (Direction d : FACE_ORDER) {
            int nx = d.getOffsetX();
            int ny = d.getOffsetY();
            int nz = d.getOffsetZ();
            double facing = (eye.x - center.x - nx * 0.5) * nx + (eye.y - center.y - ny * 0.5) * ny + (eye.z - center.z - nz * 0.5) * nz;
            if (facing <= 0.0) {
                continue;
            }
            for (double[] s : FACE_SAMPLES) {
                double a = s[0];
                double b = s[1];
                switch (d.getAxis()) {
                    case Y -> out.add(new Vec3d(pos.getX() + a, pos.getY() + (ny > 0 ? 1 : 0), pos.getZ() + b));
                    case X -> out.add(new Vec3d(pos.getX() + (nx > 0 ? 1 : 0), pos.getY() + a, pos.getZ() + b));
                    default -> out.add(new Vec3d(pos.getX() + a, pos.getY() + b, pos.getZ() + (nz > 0 ? 1 : 0)));
                }
            }
        }
        return out;
    }

    /** A real ray hit on a visible face of {@code pos} within reach (prefers {@code prefer} when given), or null. */
    public static BlockHitResult visibleHit(BlockPos pos, double reach, Vec3d prefer) {
        Vec3d eye = mc.player.getEyePos();
        if (prefer != null) {
            BlockHitResult hit = rayBlockFrom(pos, reach, prefer.subtract(eye));
            if (hit != null) {
                return hit;
            }
        }
        for (Vec3d p : adjacentFaces(pos, eye)) {
            if (eye.squaredDistanceTo(p) > reach * reach) {
                continue;
            }
            BlockHitResult hit = rayBlockFrom(pos, reach, p.subtract(eye));
            if (hit != null) {
                return hit;
            }
        }
        return null;
    }

    /** A point inside the entity's box that is in reach and not behind a block; keeps {@code prefer} while it still works. */
    public static Vec3d entityAimPoint(Entity entity, double reach, Vec3d prefer) {
        Vec3d eye = mc.player.getEyePos();
        net.minecraft.util.math.Box box = entity.getBoundingBox();
        if (prefer != null && box.contains(prefer) && eye.distanceTo(prefer) <= reach && canSee(eye, prefer, null)) {
            return prefer;
        }
        Vec3d c = box.getCenter();
        double hx = (box.maxX - box.minX) * 0.35;
        double hy = (box.maxY - box.minY) * 0.35;
        double hz = (box.maxZ - box.minZ) * 0.35;
        Vec3d[] candidates = {
            c, c.add(0, hy, 0), c.add(0, -hy, 0), c.add(hx, 0, 0), c.add(-hx, 0, 0), c.add(0, 0, hz), c.add(0, 0, -hz),
            c.add(hx, hy, hz), c.add(-hx, hy, -hz), c.add(hx, -hy, -hz), c.add(-hx, -hy, hz)
        };
        for (Vec3d p : candidates) {
            if (eye.distanceTo(p) <= reach && canSee(eye, p, null)) {
                return p;
            }
        }
        return null;
    }
}
