package dev.zenoware.module;

import dev.zenoware.module.RotationAngles;
import dev.zenoware.module.RotationEngine;
import dev.zenoware.module.RotationMath;
import java.security.SecureRandom;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.MathHelper;

public final class MatrixRotation
implements RotationEngine {
    private final SecureRandom secureRandom = new SecureRandom();
    private float floatValue = 0.0f;
    private float floatValue2 = 0.0f;

    @Override
    public RotationAngles rotate(RotationAngles rotationAngles, RotationAngles rotationAngles2, LivingEntity living, boolean flag, boolean flag2) {
        if (rotationAngles != null && rotationAngles2 != null) {
            float f = RotationMath.quantize(rotationAngles.yaw, rotationAngles2.yaw);
            float f2 = rotationAngles2.pitch - rotationAngles.pitch;
            float f3 = (float)Math.hypot(f, f2);
            float f4 = !flag2 ? this.randomRange(45.0f, 65.0f) : (flag ? this.randomRange(35.0f, 50.0f) : this.randomRange(28.0f, 42.0f));
            this.floatValue = MathHelper.lerp((float)0.35f, (float)this.floatValue, (float)f4);
            this.floatValue2 = MathHelper.lerp((float)0.3f, (float)this.floatValue2, (float)(f4 * 0.75f));
            float f5 = MathHelper.clamp((float)f, (float)(-this.floatValue), (float)this.floatValue);
            float f6 = MathHelper.clamp((float)f2, (float)(-this.floatValue2), (float)this.floatValue2);
            if (f3 < 8.0f) {
                float f7 = Math.max(0.45f, f3 / 8.0f);
                f5 *= f7;
                f6 *= f7;
            }
            return new RotationAngles(rotationAngles.yaw + f5, MathHelper.clamp((float)(rotationAngles.pitch + f6), (float)-90.0f, (float)90.0f));
        }
        return rotationAngles != null ? rotationAngles : rotationAngles2;
    }

    private float randomRange(float f8, float f9) {
        return f8 + this.secureRandom.nextFloat() * (f9 - f8);
    }

    @Override
    public void reset() {
        this.floatValue = 0.0f;
        this.floatValue2 = 0.0f;
    }
}

