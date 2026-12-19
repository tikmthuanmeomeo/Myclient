package dev.zenoware.module;

import dev.zenoware.module.RotationAngles;
import dev.zenoware.module.RotationMath;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.MathHelper;

public interface RotationEngine {
    public RotationAngles rotate(RotationAngles var1, RotationAngles var2, LivingEntity var3, boolean var4, boolean var5);

    default public int ticksToReach(RotationAngles rotationAngles, RotationAngles rotationAngles2) {
        if (rotationAngles != null && rotationAngles2 != null) {
            float f = Math.abs(RotationMath.quantize(rotationAngles.yaw, rotationAngles2.yaw));
            float f2 = Math.abs(rotationAngles2.pitch - rotationAngles.pitch);
            float f3 = Math.max(1.0f, this.yawSpeed());
            float f4 = Math.max(1.0f, this.pitchSpeed());
            return MathHelper.clamp((int)((int)Math.ceil(Math.max(f / f3, f2 / f4))), (int)0, (int)8);
        }
        return 0;
    }

    default public float yawSpeed() {
        return 30.0f;
    }

    default public float pitchSpeed() {
        return 18.0f;
    }

    default public void reset() {
    }

    default public void targetChanged(LivingEntity living) {
    }
}

