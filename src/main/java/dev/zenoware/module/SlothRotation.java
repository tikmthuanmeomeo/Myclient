package dev.zenoware.module;

import dev.zenoware.module.RotationAngles;
import dev.zenoware.module.RotationEngine;
import dev.zenoware.module.RotationMath;
import java.security.SecureRandom;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.MathHelper;

public final class SlothRotation
implements RotationEngine {
    private final SecureRandom secureRandom = new SecureRandom();
    private int intValue;
    private int intValue2;
    private float floatValue;
    private float floatValue2;

    @Override
    public RotationAngles rotate(RotationAngles rotationAngles, RotationAngles rotationAngles2, LivingEntity living, boolean flag, boolean flag2) {
        ++this.intValue;
        ++this.intValue2;
        float f = RotationMath.quantize(rotationAngles.yaw, rotationAngles2.yaw);
        float f2 = rotationAngles2.pitch - rotationAngles.pitch;
        if (this.intValue % 5 == 0) {
            float f4;
            float f3 = flag2 ? this.randomRange(-1.0f, 1.0f) : this.randomRange(-3.0f, 3.0f);
            float f5 = f4 = flag2 ? this.randomRange(-0.5f, 0.5f) : this.randomRange(-1.5f, 1.5f);
            if (Math.abs(f) < 8.0f && Math.abs(f2) < 6.0f) {
                f3 *= 0.2f;
                f4 *= 0.2f;
            }
            float f52 = this.intValue2 > 20 ? 0.45f : 0.25f;
            this.floatValue = MathHelper.lerp((float)f52, (float)this.floatValue, (float)f3);
            this.floatValue2 = MathHelper.lerp((float)f52, (float)this.floatValue2, (float)f4);
        }
        float f7 = flag ? this.randomRange(80.0f, 130.0f) : this.randomRange(50.0f, 80.0f);
        float f8 = flag ? this.randomRange(50.0f, 80.0f) : this.randomRange(30.0f, 50.0f);
        float f9 = MathHelper.clamp((float)(f + this.floatValue), (float)(-f7), (float)f7);
        float f6 = MathHelper.clamp((float)(f2 + this.floatValue2), (float)(-f8), (float)f8);
        return new RotationAngles(rotationAngles.yaw + f9, MathHelper.clamp((float)(rotationAngles.pitch + f6), (float)-90.0f, (float)90.0f));
    }

    private float randomRange(float f10, float f11) {
        return f10 + this.secureRandom.nextFloat() * (f11 - f10);
    }

    @Override
    public void reset() {
        this.intValue = 0;
        this.intValue2 = 0;
        this.floatValue = 0.0f;
        this.floatValue2 = 0.0f;
    }

    @Override
    public void targetChanged(LivingEntity living2) {
        this.intValue2 = 0;
    }
}

