package dev.zenoware.module;

import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.MathHelper;

public final class AimPoints {
    private AimPoints() {
    }

    public static Vec3d predict(LivingEntity living, double d) {
        double d2 = MathHelper.clamp((double)d, (double)0.0, (double)4.0);
        Vec3d vec = living.getEntityPos();
        if (d2 <= (double)1.0E-4f) {
            return vec;
        }
        Vec3d vec2 = new Vec3d(living.getX() - living.lastX, living.getY() - living.lastY, living.getZ() - living.lastZ);
        Vec3d vec3 = vec2.multiply((double)0.7f).add(living.getVelocity().multiply((double)0.3f));
        if (Double.isFinite(vec3.x) && Double.isFinite(vec3.y) && Double.isFinite(vec3.z) && !(vec3.lengthSquared() < (double)1.0E-6f)) {
            if (living.isOnGround()) {
                vec3 = new Vec3d(vec3.x, 0.0, vec3.z);
            }
            Vec3d vec4 = vec3.multiply(d2);
            double d3 = 6.0;
            if (vec4.lengthSquared() > d3 * d3) {
                vec4 = vec4.normalize().multiply(d3);
            }
            return vec.add(vec4);
        }
        return vec;
    }
}

