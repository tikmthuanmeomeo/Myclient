package dev.zenoware.module;

import dev.zenoware.module.RotationAngles;
import dev.zenoware.module.RotationEngine;
import dev.zenoware.module.RotationMath;
import java.security.SecureRandom;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.MathHelper;

public final class FunTimeRotation
implements RotationEngine {
    private final SecureRandom secureRandom = new SecureRandom();
    private float floatValue;
    private float floatValue2;
    private float floatValue3 = 0.0f;
    private float floatValue4 = 0.0f;

    @Override
    public RotationAngles rotate(RotationAngles rotationAngles, RotationAngles rotationAngles2, LivingEntity living, boolean flag, boolean flag2) {
        if (rotationAngles != null && rotationAngles2 != null) {
            this.floatValue += 0.065f;
            this.floatValue2 += 0.045f;
            float f = (float)(Math.sin(this.floatValue) * (double)0.8f + Math.cos((double)this.floatValue * 0.5) * (double)0.4f);
            float f2 = (float)(Math.cos(this.floatValue2) * 0.5);
            float f3 = RotationMath.snap(rotationAngles.yaw, rotationAngles2.yaw + f);
            float f4 = MathHelper.clamp((float)(rotationAngles2.pitch + f2), (float)-90.0f, (float)90.0f);
            float f5 = f3 - rotationAngles.yaw;
            float f6 = f4 - rotationAngles.pitch;
            float f7 = (float)Math.hypot(f5, f6);
            float f8 = flag2 ? this.randomRange(40.0f, 60.0f) : this.randomRange(55.0f, 85.0f);
            float f9 = flag2 ? this.randomRange(25.0f, 40.0f) : this.randomRange(35.0f, 55.0f);
            this.floatValue3 = MathHelper.lerp((float)0.3f, (float)this.floatValue3, (float)f8);
            this.floatValue4 = MathHelper.lerp((float)0.3f, (float)this.floatValue4, (float)f9);
            float f10 = MathHelper.clamp((float)f5, (float)(-this.floatValue3), (float)this.floatValue3);
            float f11 = MathHelper.clamp((float)f6, (float)(-this.floatValue4), (float)this.floatValue4);
            if (f7 < 6.0f) {
                float f12 = Math.max(0.4f, f7 / 6.0f);
                f10 *= f12;
                f11 *= f12;
            }
            return new RotationAngles(rotationAngles.yaw + f10, MathHelper.clamp((float)(rotationAngles.pitch + f11), (float)-90.0f, (float)90.0f));
        }
        return rotationAngles != null ? rotationAngles : rotationAngles2;
    }

    private float randomRange(float f13, float f14) {
        return f13 + this.secureRandom.nextFloat() * (f14 - f13);
    }

    @Override
    public void reset() {
        this.floatValue4 = 0.0f;
        this.floatValue3 = 0.0f;
        this.floatValue2 = 0.0f;
        this.floatValue = 0.0f;
    }
}

