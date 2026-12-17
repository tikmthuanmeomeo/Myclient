package dev.zenoware;

import java.util.Optional;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
public final class RayBoxMath {
    public static Optional<Vec3d> hitPoint(Vec3d vec, Vec3d vec2, Box box, double d) {
        if (Double.isFinite(d) && !(d < 0.0)) {
            return box.contains(vec) ? Optional.of(vec) : box.raycast(vec, vec.add(vec2.normalize().multiply(d)));
        }
        return Optional.empty();
    }

    public static double distanceTo(Vec3d vec3, Box box2) {
        return vec3.distanceTo(new Vec3d(Math.clamp(vec3.x, box2.minX, box2.maxX), Math.clamp(vec3.y, box2.minY, box2.maxY), Math.clamp(vec3.z, box2.minZ, box2.maxZ)));
    }

    public static boolean intersects(Vec3d vec4, Vec3d vec5, Box box3) {
        double d2 = vec4.squaredDistanceTo(vec5);
        if (box3.contains(vec4)) {
            return d2 > 1.0E-7;
        }
        Optional optional = box3.raycast(vec4, vec5);
        return optional.isPresent() && vec4.squaredDistanceTo((Vec3d)optional.get()) + 1.0E-7 < d2;
    }

    private RayBoxMath() {
    }
}

