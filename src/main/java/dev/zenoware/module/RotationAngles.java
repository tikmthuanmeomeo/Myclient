package dev.zenoware.module;

import dev.zenoware.module.RotationMath;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.MathHelper;

public final class RotationAngles {
    public float yaw;
    public float pitch;

    public RotationAngles(float f, float f2) {
        this.yaw = f;
        this.pitch = f2;
    }

    public RotationAngles copy() {
        return new RotationAngles(this.yaw, this.pitch);
    }

    public float distanceTo(RotationAngles rotationAngles) {
        return Math.abs(MathHelper.wrapDegrees((float)(this.yaw - rotationAngles.yaw))) + Math.abs(MathHelper.wrapDegrees((float)(this.pitch - rotationAngles.pitch)));
    }

    public Vec3d toVector() {
        return RotationMath.directionOf(this.yaw, this.pitch);
    }

    public String toString() {
        return "Rotation(yaw=" + this.yaw + ", pitch=" + this.pitch + ")";
    }
}

