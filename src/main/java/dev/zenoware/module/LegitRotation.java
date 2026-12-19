package dev.zenoware.module;

import dev.zenoware.module.MotorNoiseModel;
import dev.zenoware.module.RotationAngles;
import dev.zenoware.module.RotationEngine;
import dev.zenoware.module.RotationFilter;
import dev.zenoware.module.RotationMath;
import java.util.SplittableRandom;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.MathHelper;
import net.minecraft.client.network.ClientPlayerEntity;

public final class LegitRotation
implements RotationEngine {
    private final SplittableRandom splittableRandom = new SplittableRandom();
    private final MotorNoiseModel motorNoiseModel = new MotorNoiseModel(MotorNoiseModel.PROFILE);
    private final RotationFilter rotationFilter = new RotationFilter();
    private boolean flag;
    private float floatValue;
    private float floatValue2;
    private float floatValue3;
    private float floatValue4;
    private float floatValue5;
    private float floatValue6;
    private float floatValue7;
    private float floatValue8;
    private int intValue;

    @Override
    public RotationAngles rotate(RotationAngles rotationAngles, RotationAngles rotationAngles2, LivingEntity living, boolean flag2, boolean flag3) {
        ClientPlayerEntity player2 = MinecraftClient.getInstance().player;
        if (rotationAngles != null && rotationAngles2 != null && living != null && player2 != null) {
            boolean i = flag2 || !flag3;
            this.motorNoiseModel.updateWrist();
            double d = living.getX() - player2.getX();
            double d2 = living.getZ() - player2.getZ();
            double d3 = d * d + d2 * d2;
            float f = RotationMath.snap(rotationAngles.yaw, this.angleError(rotationAngles, rotationAngles2, d3, i));
            float f2 = MathHelper.clamp((float)rotationAngles2.pitch, (float)-90.0f, (float)90.0f);
            float f3 = f - rotationAngles.yaw;
            float f4 = f2 - rotationAngles.pitch;
            float f5 = (float)Math.hypot(f3, f4);
            if (i) {
                this.floatValue8 = 0.0f;
                this.intValue = 0;
            } else if (f5 > 25.0f && this.intValue <= 0 && this.splittableRandom.nextDouble() < 0.18) {
                this.floatValue8 = (float)(this.splittableRandom.nextDouble() * 2.5 - 1.25);
                this.intValue = this.splittableRandom.nextInt(4, 10);
            } else if (this.intValue > 0) {
                --this.intValue;
                this.floatValue8 *= 0.65f;
            } else {
                this.floatValue8 = 0.0f;
            }
            float f6 = i ? 0.0f : this.gain(f5, d3, flag2, flag3);
            this.updateJitter(f6);
            this.trackTarget(living, f + this.floatValue8, f2, f6);
            float f7 = this.motorNoiseModel.subMovement(f5, i);
            float f8 = this.motorNoiseModel.noise(MotorNoiseModel.Axis.YAW) * 0.07f;
            float f9 = this.motorNoiseModel.noise(MotorNoiseModel.Axis.PITCH) * 0.055f;
            float f10 = this.motorNoiseModel.gain(MotorNoiseModel.Axis.YAW, i);
            float f11 = this.motorNoiseModel.gain(MotorNoiseModel.Axis.PITCH, i);
            float f12 = this.humanize(this.floatValue6 - rotationAngles.yaw, 20.0f, 54.0f, 42.0f, f7, f8, f10, i, flag3);
            float f13 = this.humanize(this.floatValue7 - rotationAngles.pitch, 14.0f, 42.0f, 28.0f, f7, f9, f11, i, flag3);
            if (!i) {
                f13 += this.motorNoiseModel.wristPitch(f12);
            }
            return new RotationAngles(rotationAngles.yaw + f12, MathHelper.clamp((float)(rotationAngles.pitch + f13), (float)-90.0f, (float)90.0f));
        }
        return rotationAngles != null ? rotationAngles : rotationAngles2;
    }

    public RotationAngles filter(RotationAngles rotationAngles3, RotationAngles rotationAngles4) {
        return this.rotationFilter.filter(rotationAngles3, rotationAngles4);
    }

    private float angleError(RotationAngles rotationAngles5, RotationAngles rotationAngles6, double d4, boolean flag4) {
        if (!flag4 && !(d4 >= (double)0.16f)) {
            return this.flag ? this.floatValue : rotationAngles5.yaw;
        }
        this.floatValue = rotationAngles6.yaw;
        this.flag = true;
        return this.floatValue;
    }

    private float gain(float f14, double d5, boolean flag5, boolean flag6) {
        if (!(d5 < (double)0.16f) && (flag5 || flag6)) {
            float f15 = 1.0f - MathHelper.clamp((float)(f14 / 14.0f), (float)0.0f, (float)1.0f);
            return f15 * f15 * (flag5 ? 0.35f : 0.65f);
        }
        return 0.0f;
    }

    private void updateJitter(float f16) {
        if (f16 <= 1.0E-5f) {
            this.floatValue2 *= 0.5f;
            this.floatValue3 *= 0.5f;
            this.floatValue4 = 0.0f;
            this.floatValue5 = 0.0f;
        } else {
            float f17 = this.randomSigned() * (0.22f + f16 * 0.22f);
            float f18 = this.randomSigned() * (0.15f + f16 * 0.15f);
            this.floatValue4 = MathHelper.clamp((float)(this.floatValue4 * 0.68f + f17), (float)-0.65f, (float)0.65f);
            this.floatValue5 = MathHelper.clamp((float)(this.floatValue5 * 0.68f + f18), (float)-0.45f, (float)0.45f);
            this.floatValue2 = MathHelper.clamp((float)(this.floatValue2 + this.floatValue4), (float)-4.1f, (float)4.1f);
            this.floatValue3 = MathHelper.clamp((float)(this.floatValue3 + this.floatValue5), (float)-2.85f, (float)2.85f);
        }
    }

    private void trackTarget(LivingEntity living2, float f19, float f20, float f21) {
        if (f21 <= 1.0E-5f) {
            this.floatValue6 = f19;
            this.floatValue7 = f20;
        } else {
            float f22 = f19 + this.floatValue2 * f21;
            float f23 = MathHelper.clamp((float)(f20 + this.floatValue3 * f21), (float)-90.0f, (float)90.0f);
            if (LegitRotation.isAimInside(living2, f22, f23)) {
                this.floatValue6 = f22;
                this.floatValue7 = f23;
            } else {
                this.floatValue2 *= 0.5f;
                this.floatValue3 *= 0.5f;
                f22 = f19 + this.floatValue2 * f21;
                f23 = MathHelper.clamp((float)(f20 + this.floatValue3 * f21), (float)-90.0f, (float)90.0f);
                if (LegitRotation.isAimInside(living2, f22, f23)) {
                    this.floatValue6 = f22;
                    this.floatValue7 = f23;
                } else {
                    this.floatValue5 = 0.0f;
                    this.floatValue4 = 0.0f;
                    this.floatValue3 = 0.0f;
                    this.floatValue2 = 0.0f;
                    this.floatValue6 = f19;
                    this.floatValue7 = f20;
                }
            }
        }
    }

    private float humanize(float f24, float f25, float f26, float f27, float f28, float f29, float f30, boolean flag7, boolean flag8) {
        float f35;
        float f31 = Math.abs(f24);
        if (f31 <= 1.0E-5f) {
            return 0.0f;
        }
        float f32 = MathHelper.clamp((float)(f31 / f27), (float)0.0f, (float)1.0f);
        float f33 = f32 * f32 * (3.0f - 2.0f * f32);
        float f34 = Math.min(f31, f25 + (f26 - f25) * f33);
        if (!flag7 && flag8) {
            float f36 = 0.78f + (float)this.splittableRandom.nextDouble() * 0.22000003f;
            f35 = MathHelper.clamp((float)(f36 * f28 * f30 + f29), (float)0.65f, (float)1.08f);
        } else {
            f35 = MathHelper.clamp((float)(f30 + f29 * 0.18f), (float)0.92f, (float)1.15f);
        }
        float f37 = !flag7 && flag8 ? Math.min(f31, Math.min(f26, f34 * f35)) : Math.min(f31, Math.min(f26, Math.max(f34 * f35, f31 * 0.93f)));
        return Math.copySign(f37, f24);
    }

    private float randomSigned() {
        return (float)(this.splittableRandom.nextDouble() * 2.0 - 1.0);
    }

    private static boolean isAimInside(LivingEntity living3, float f38, float f39) {
        Vec3d vec;
        double d8;
        double d7;
        ClientPlayerEntity player3 = MinecraftClient.getInstance().player;
        Box box = living3.getBoundingBox();
        double d6 = Math.min(0.0125, Math.max(0.0, box.getLengthX() * 0.25));
        Box box2 = new Box(box.minX + d6, box.minY + (d7 = Math.min(0.0125, Math.max(0.0, box.getLengthY() * 0.25))), box.minZ + (d8 = Math.min(0.0125, Math.max(0.0, box.getLengthZ() * 0.25))), box.maxX - d6, box.maxY - d7, box.maxZ - d8);
        if (box2.contains(vec = player3.getEyePos())) {
            return true;
        }
        Vec3d vec2 = RotationMath.directionOf(f38, f39);
        double d9 = vec.distanceTo(box2.getCenter()) + Math.max(box2.getLengthX(), Math.max(box2.getLengthY(), box2.getLengthZ())) + 1.0;
        return box2.raycast(vec, vec.add(vec2.multiply(d9))).isPresent();
    }

    @Override
    public float yawSpeed() {
        return 22.0f;
    }

    @Override
    public float pitchSpeed() {
        return 14.0f;
    }

    @Override
    public void reset() {
        this.flag = false;
        this.floatValue = 0.0f;
        this.floatValue5 = 0.0f;
        this.floatValue4 = 0.0f;
        this.floatValue3 = 0.0f;
        this.floatValue2 = 0.0f;
        this.floatValue7 = 0.0f;
        this.floatValue6 = 0.0f;
        this.floatValue8 = 0.0f;
        this.intValue = 0;
        this.motorNoiseModel.tickWrist();
        this.rotationFilter.reset();
    }

    @Override
    public void targetChanged(LivingEntity living4) {
        this.reset();
    }
}

