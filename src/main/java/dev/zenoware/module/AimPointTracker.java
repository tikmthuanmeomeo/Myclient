package dev.zenoware.module;

import dev.zenoware.module.PlayerRaycast;
import dev.zenoware.module.RotationMath;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Box;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.RaycastContext;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.client.network.ClientPlayerEntity;

public final class AimPointTracker {
    private static int intValue = Integer.MIN_VALUE;
    private static Vec3d vec3d = Vec3d.ZERO;
    private static Vec3d vec3d2 = Vec3d.ZERO;

    private AimPointTracker() {
    }

    public static void reset() {
        intValue = Integer.MIN_VALUE;
        vec3d = Vec3d.ZERO;
        vec3d2 = Vec3d.ZERO;
    }

    public static Vec3d nearestPoint(Box box) {
        ClientPlayerEntity player2 = MinecraftClient.getInstance().player;
        if (player2 == null) {
            return box.getCenter();
        }
        Vec3d vec = player2.getEyePos();
        Vec3d vec2 = null;
        double d = Double.MAX_VALUE;
        for (double d2 = box.minX; d2 <= box.maxX; d2 += (double)0.1f) {
            for (double d3 = box.minY; d3 <= box.maxY; d3 += (double)0.1f) {
                for (double d4 = box.minZ; d4 <= box.maxZ; d4 += (double)0.1f) {
                    Vec3d vec3 = new Vec3d(d2, d3, d4);
                    double d5 = vec.distanceTo(vec3);
                    if (!(d5 < d)) continue;
                    d = d5;
                    vec2 = vec3;
                }
            }
        }
        return vec2 != null ? vec2 : box.getCenter();
    }

    public static Vec3d aimPoint(Entity entity2, Box box2, double d6) {
        if (MinecraftClient.getInstance().player == null) {
            return box2.getCenter();
        }
        float f = 0.005f;
        float f2 = 0.015f;
        float f3 = 0.0015f;
        float f4 = 0.015f;
        double d7 = box2.getLengthX();
        double d8 = box2.getLengthY();
        double d9 = box2.getLengthZ();
        if (intValue != entity2.getId()) {
            intValue = entity2.getId();
            vec3d = new Vec3d(0.0, d8 * (double)0.55f, 0.0);
            vec3d2 = new Vec3d((double)AimPointTracker.randomRange(-0.02f, 0.02f), (double)AimPointTracker.randomRange(-0.02f, 0.02f), (double)AimPointTracker.randomRange(-0.02f, 0.02f));
        }
        vec3d = vec3d.add(vec3d2);
        double d10 = (d7 - (double)0.1f) / 2.0;
        double d11 = (d9 - (double)0.1f) / 2.0;
        if (AimPointTracker.vec3d.x >= d10) {
            vec3d2 = new Vec3d((double)(-AimPointTracker.randomRange(f, f2)), AimPointTracker.vec3d2.y, AimPointTracker.vec3d2.z);
        } else if (AimPointTracker.vec3d.x <= -d10) {
            vec3d2 = new Vec3d((double)AimPointTracker.randomRange(f, f2), AimPointTracker.vec3d2.y, AimPointTracker.vec3d2.z);
        }
        if (AimPointTracker.vec3d.y >= d8 * 0.75) {
            vec3d2 = new Vec3d(AimPointTracker.vec3d2.x, (double)(-AimPointTracker.randomRange(f3, f4)), AimPointTracker.vec3d2.z);
        } else if (AimPointTracker.vec3d.y <= d8 * (double)0.3f) {
            vec3d2 = new Vec3d(AimPointTracker.vec3d2.x, (double)AimPointTracker.randomRange(f3, f4), AimPointTracker.vec3d2.z);
        }
        if (AimPointTracker.vec3d.z >= d11) {
            vec3d2 = new Vec3d(AimPointTracker.vec3d2.x, AimPointTracker.vec3d2.y, (double)(-AimPointTracker.randomRange(f, f2)));
        } else if (AimPointTracker.vec3d.z <= -d11) {
            vec3d2 = new Vec3d(AimPointTracker.vec3d2.x, AimPointTracker.vec3d2.y, (double)AimPointTracker.randomRange(f, f2));
        }
        vec3d = vec3d.add((double)AimPointTracker.randomRange(-0.05f, 0.05f), 0.0, (double)AimPointTracker.randomRange(-0.05f, 0.05f));
        vec3d = new Vec3d(MathHelper.clamp((double)AimPointTracker.vec3d.x, (double)(-d10), (double)d10), MathHelper.clamp((double)AimPointTracker.vec3d.y, (double)(d8 * (double)0.3f), (double)(d8 * 0.75)), MathHelper.clamp((double)AimPointTracker.vec3d.z, (double)(-d11), (double)d11));
        Vec3d vec4 = new Vec3d(box2.getCenter().x, box2.minY, box2.getCenter().z);
        Vec3d vec5 = vec4.add(vec3d);
        if (!PlayerRaycast.hasLineOfSight(RotationMath.anglesTo(vec5).toVector(), d6, box2)) {
            float f5 = (float)(d7 / 2.0) * 0.8f;
            for (float f6 = -f5; f6 <= f5; f6 += 0.1f) {
                for (float f7 = -f5; f7 <= f5; f7 += 0.1f) {
                    float f8 = (float)(d8 * (double)0.9f);
                    while ((double)f8 >= d8 * (double)0.3f) {
                        Vec3d vec6 = vec4.add((double)f6, (double)f8, (double)f7);
                        if (PlayerRaycast.hasLineOfSight(RotationMath.anglesTo(vec6).toVector(), d6, box2)) {
                            vec3d = new Vec3d((double)f6, (double)f8, (double)f7);
                            return vec4.add(vec3d);
                        }
                        f8 -= 0.1f;
                    }
                }
            }
        }
        return vec5;
    }

    public static Vec3d pointFor(Box box3, Vec3d vec7, double d12) {
        MinecraftClient client2 = MinecraftClient.getInstance();
        if (vec7 != null && client2.player != null && client2.world != null) {
            if (AimPointTracker.isVisible(box3, vec7, d12)) {
                return vec7;
            }
            Vec3d vec8 = null;
            double d13 = Double.MAX_VALUE;
            for (double d14 = box3.minX; d14 <= box3.maxX; d14 += 0.12) {
                for (double d15 = box3.minY; d15 <= box3.maxY; d15 += 0.12) {
                    for (double d16 = box3.minZ; d16 <= box3.maxZ; d16 += 0.12) {
                        double d17;
                        Vec3d vec9 = new Vec3d(d14, d15, d16);
                        if (!AimPointTracker.isVisible(box3, vec9, d12) || !((d17 = vec9.squaredDistanceTo(vec7)) < d13)) continue;
                        d13 = d17;
                        vec8 = vec9;
                    }
                }
            }
            return vec8 != null ? vec8 : vec7;
        }
        return vec7;
    }

    private static boolean isVisible(Box box4, Vec3d vec10, double d18) {
        MinecraftClient client3 = MinecraftClient.getInstance();
        if (client3.player == null) {
            return false;
        }
        Vec3d vec11 = client3.player.getEyePos();
        double d19 = vec11.distanceTo(vec10);
        if (d19 > d18) {
            return false;
        }
        Vec3d vec12 = vec10.subtract(vec11).normalize();
        if (!PlayerRaycast.hasLineOfSight(vec12, d19 + 0.2, box4)) {
            return false;
        }
        BlockHitResult blockHitResult = client3.world.raycast(new RaycastContext(vec11, vec10, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, (Entity)client3.player));
        return blockHitResult == null || blockHitResult.getType() == HitResult.Type.MISS || vec11.squaredDistanceTo(blockHitResult.getPos()) >= vec11.squaredDistanceTo(vec10) - 1.0E-4;
    }

    private static float randomRange(float f9, float f10) {
        return (float)(ThreadLocalRandom.current().nextDouble() * (double)(f10 - f9) + (double)f9);
    }
}

