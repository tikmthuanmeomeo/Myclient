package dev.zenoware.module;

import dev.zenoware.module.Aura;
import dev.zenoware.module.RotationAngles;
import dev.zenoware.module.RotationEngine;
import dev.zenoware.module.RotationMath;
import java.util.Arrays;
import java.util.Random;
import net.minecraft.entity.LivingEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.MathHelper;

public final class PolarRotation
implements RotationEngine {
    private final Random random = new Random();
    private final float[] floats = new float[30];
    private int intValue;
    private int intValue2;
    private int intValue3;

    public PolarRotation() {
        this.reset();
    }

    @Override
    public RotationAngles rotate(RotationAngles rotationAngles, RotationAngles rotationAngles2, LivingEntity living, boolean flag, boolean flag2) {
        if (rotationAngles != null && rotationAngles2 != null) {
            MinecraftClient client2 = MinecraftClient.getInstance();
            System.arraycopy(this.floats, 0, this.floats, 1, 29);
            this.floats[0] = rotationAngles2.pitch;
            ++this.intValue;
            if (flag) {
                this.intValue3 = 2;
            } else if (this.intValue3 > 0) {
                --this.intValue3;
            }
            float f = (float)(client2.player != null ? client2.player.age : 0) + client2.getRenderTickCounter().getTickProgress(false);
            float f2 = (float)(Math.sin((double)f * 0.4000000008323731) * 3.0 + Math.sin((double)f * 0.9500002390239708 + 1.4000004888461306) * 2.0);
            float f3 = (float)(Math.cos((double)(f * 0.5f) + 0.7000001555309916) * 0.5 + Math.cos((double)f * 0.7800000620494261 + 3.10000031689524) * 1.5);
            int i = MathHelper.clamp((int)(10 - this.intValue), (int)0, (int)29);
            float f4 = this.floats[i] + f3 * 1.5f;
            float f5 = this.approach(rotationAngles.pitch, f4, this.randomRange(0.1f, 0.5f));
            float f6 = this.approach(rotationAngles.yaw, rotationAngles2.yaw + f2, this.randomRange(0.1f, 0.4f));
            if (flag || this.intValue3 > 0) {
                if (!flag2) {
                    f6 = rotationAngles2.yaw;
                    f5 = rotationAngles2.pitch;
                }
                f2 = MathHelper.clamp((float)f2, (float)-0.05f, (float)0.05f);
                f3 = MathHelper.clamp((float)f3, (float)-0.05f, (float)0.05f);
            }
            if (this.intValue <= 4 && this.intValue2 % 2 == 0 && client2.player != null && !flag) {
                f6 = Aura.cameraYaw();
            }
            if (flag) {
                ++this.intValue2;
                this.intValue = 0;
            }
            return new RotationAngles(f6 + f2, MathHelper.clamp((float)(f5 + f3), (float)-90.0f, (float)90.0f));
        }
        return rotationAngles != null ? rotationAngles : rotationAngles2;
    }

    private float approach(float f7, float f8, float f9) {
        float f10 = MathHelper.clamp((float)f9, (float)0.0f, (float)1.0f);
        float f11 = RotationMath.quantize(f7, f8);
        if (Math.abs(f11) < 0.5f) {
            return f8;
        }
        float f12 = RotationMath.wrapDelta(f7, f7 + f11 * f10);
        return Math.abs(RotationMath.quantize(f12, f8)) < 0.5f ? f8 : f12;
    }

    private float randomRange(float f13, float f14) {
        return f13 + this.random.nextFloat() * (f14 - f13);
    }

    @Override
    public int ticksToReach(RotationAngles rotationAngles3, RotationAngles rotationAngles4) {
        if (rotationAngles3 != null && rotationAngles4 != null) {
            float f15 = Math.abs(RotationMath.quantize(rotationAngles3.yaw, rotationAngles4.yaw));
            float f16 = Math.abs(rotationAngles4.pitch - rotationAngles3.pitch);
            return MathHelper.clamp((int)((int)Math.ceil(Math.max(f15 / 45.0f, f16 / 25.0f))), (int)0, (int)8);
        }
        return 0;
    }

    @Override
    public float yawSpeed() {
        return 45.0f;
    }

    @Override
    public float pitchSpeed() {
        return 25.0f;
    }

    @Override
    public void reset() {
        Arrays.fill(this.floats, PolarRotation.isReady() ? Aura.cameraPitch() : 0.0f);
        this.intValue = 0;
        this.intValue2 = 0;
        this.intValue3 = 0;
    }

    private static boolean isReady() {
        MinecraftClient client3 = MinecraftClient.getInstance();
        return client3 != null && client3.player != null;
    }

    @Override
    public void targetChanged(LivingEntity living2) {
        Arrays.fill(this.floats, PolarRotation.isReady() ? Aura.cameraPitch() : 0.0f);
        this.intValue = 0;
    }
}

