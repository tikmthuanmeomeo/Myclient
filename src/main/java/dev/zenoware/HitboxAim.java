package dev.zenoware;

import dev.zenoware.RotationArbiter;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.MathHelper;
public final class HitboxAim {
    public static double smoothstep(double d) {
        double d2 = Math.clamp(d - 0.5, 0.0, 1.0);
        return d2 * d2 * (3.0 - 2.0 * d2);
    }

    public static float[] anglesTo(Box box, Vec3d vec, Vec3d vec2, float f, float f2) {
        if (box.contains(vec)) {
            return new float[]{f, f2};
        }
        float[] fs = RotationArbiter.anglesBetween(vec, vec2);
        if (Math.hypot(vec2.x - vec.x, vec2.z - vec.z) < 1.0E-6) {
            fs[0] = f;
        }
        return fs;
    }

    public static float[] bestAngles(Box box2, Vec3d vec3, Vec3d vec4, Box box3, Vec3d vec5, float f3, float f4, double d3) {
        float[] fs2 = HitboxAim.anglesTo(box2, vec3, vec4, f3, f4);
        if (box2.contains(vec3)) {
            return fs2;
        }
        float f5 = f3;
        float f6 = f4;
        if (box3 != null && vec5 != null && !box3.contains(vec5) && vec3.squaredDistanceTo(vec5) <= 1.0 && box2.getCenter().squaredDistanceTo(box3.getCenter()) <= 1.0) {
            Vec3d vec6 = HitboxAim.closestPoint(box3, HitboxAim.centerPoint(box2, vec4));
            float[] fs3 = RotationArbiter.anglesBetween(vec5, vec6);
            float f7 = MathHelper.wrapDegrees((float)(fs2[0] - fs3[0]));
            float f8 = fs2[1] - fs3[1];
            if (Math.abs(f7) <= 60.0f && Math.abs(f8) <= 60.0f) {
                f5 = f3 + f7;
                f6 = f4 + f8;
            }
        }
        return RotationArbiter.step(f5, f6, fs2[0], fs2[1], d3);
    }

    public static Vec3d clampPoint(Box box4, Vec3d vec7) {
        double d4 = Math.min(0.001, Math.min(box4.getLengthX(), Math.min(box4.getLengthY(), box4.getLengthZ())) / 4.0);
        return new Vec3d(Math.clamp(vec7.x, box4.minX + d4, box4.maxX - d4), Math.clamp(vec7.y, box4.minY + d4, box4.maxY - d4), Math.clamp(vec7.z, box4.minZ + d4, box4.maxZ - d4));
    }

    public static Vec3d centerPoint(Box box5, Vec3d vec8) {
        return new Vec3d((vec8.x - box5.minX) / Math.max(0.001, box5.getLengthX()), (vec8.y - box5.minY) / Math.max(0.001, box5.getLengthY()), (vec8.z - box5.minZ) / Math.max(0.001, box5.getLengthZ()));
    }

    public static Vec3d closestPoint(Box box6, Vec3d vec9) {
        return HitboxAim.clampPoint(box6, new Vec3d(box6.minX + vec9.x * box6.getLengthX(), box6.minY + vec9.y * box6.getLengthY(), box6.minZ + vec9.z * box6.getLengthZ()));
    }

    public static Optional<Vec3d> visiblePoint(Box box7, Vec3d vec10, Vec3d vec11, Vec3d vec12, Predicate<Vec3d> filter) {
        Vec3d vec13 = HitboxAim.clampPoint(box7, vec11);
        if (filter.test(vec13)) {
            return Optional.of(vec13);
        }
        if (vec12 != null && filter.test(vec13 = HitboxAim.closestPoint(box7, vec12))) {
            return Optional.of(vec13);
        }
        vec13 = HitboxAim.clampPoint(box7, vec10);
        if (filter.test(vec13)) {
            return Optional.of(vec13);
        }
        for (double d5 : new double[]{0.5, 0.9, 0.1}) {
            for (double[] ds : new double[][]{{0.5, 0.5}, {0.1, 0.1}, {0.1, 0.9}, {0.9, 0.1}, {0.9, 0.9}}) {
                vec13 = HitboxAim.closestPoint(box7, new Vec3d(ds[0], d5, ds[1]));
                if (!filter.test(vec13)) continue;
                return Optional.of(vec13);
            }
        }
        return Optional.empty();
    }

    public static Vec3d aimPointAlong(Box box8, Vec3d vec14, Vec3d vec15, double d6, Predicate<Vec3d> filter2) {
        Vec3d vec17;
        Vec3d vec16 = new Vec3d(vec15.x, 0.0, vec15.z).multiply(d6);
        if (vec16.lengthSquared() > 0.25) {
            vec16 = vec16.normalize().multiply(0.5);
        }
        return filter2.test(vec17 = HitboxAim.clampPoint(box8, vec14.add(vec16))) ? vec17 : vec14;
    }

    private HitboxAim() {
    }
}

