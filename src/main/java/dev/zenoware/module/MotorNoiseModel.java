package dev.zenoware.module;

import java.util.SplittableRandom;
import net.minecraft.util.math.MathHelper;

public final class MotorNoiseModel {
    public static final Profile PROFILE = new Profile(5, 0.68f, 1.1f, 2, 5, 0.09f, 0.56f, 0.04f, 18.0f, 0.34, 0.78f, 0.12f, 0.48f, 0.19f, 0.23f, 0.1, 0.07f, 0.042f, 0.32f, 0.062f);
    public static final Profile PROFILE2 = new Profile(9, 0.74f, 1.14f, 1, 4, 0.125f, 0.66f, 0.048f, 24.0f, 0.28, 0.72f, 0.15f, 0.54f, 0.24f, 0.27f, 0.28, 0.055f, 0.055f, 0.35f, 0.078f);
    private final SplittableRandom splittableRandom = new SplittableRandom();
    private final Profile profile;
    private final NoiseChannel noiseChannel;
    private final NoiseChannel noiseChannel2;
    private float floatValue;
    private boolean flag;
    private float floatValue2;
    private float floatValue3;

    public MotorNoiseModel(Profile profile2) {
        this.profile = profile2;
        this.noiseChannel = new NoiseChannel(profile2.noiseSources());
        this.noiseChannel2 = new NoiseChannel(profile2.noiseSources());
        this.tickWrist();
    }

    public void tickWrist() {
        this.refreshGain(this.noiseChannel, 1.0f);
        this.refreshGain(this.noiseChannel2, 0.86f);
        this.floatValue = this.randomRange(-this.profile.wristLimit(), this.profile.wristLimit());
        this.flag = false;
        this.floatValue2 = 0.0f;
        this.floatValue3 = 1.0f;
    }

    public float noise(Axis axis) {
        NoiseChannel noiseChannel3 = this.channelFor(axis);
        this.refreshChannel(noiseChannel3);
        if (this.splittableRandom.nextDouble() < this.profile.additionalNoiseRefreshChance()) {
            this.refreshChannel(noiseChannel3);
        }
        float f = 0.0f;
        for (float f2 : noiseChannel3.floats) {
            f += f2;
        }
        return MathHelper.clamp((float)(f / (float)noiseChannel3.floats.length), (float)-1.0f, (float)1.0f);
    }

    public float gain(Axis axis2, boolean flag2) {
        NoiseChannel noiseChannel4 = this.channelFor(axis2);
        if (noiseChannel4.intValue <= 0) {
            float f3 = axis2 == Axis.PITCH ? 0.86f : 1.0f;
            noiseChannel4.floatValue2 = 1.0f + (this.randomRange(this.profile.minimumGain(), this.profile.maximumGain()) - 1.0f) * f3;
            noiseChannel4.intValue = this.splittableRandom.nextInt(this.profile.minimumGainDuration(), this.profile.maximumGainDuration() + 1);
        }
        --noiseChannel4.intValue;
        float f5 = this.profile.gainAdjustmentPerTick();
        noiseChannel4.floatValue += MathHelper.clamp((float)(noiseChannel4.floatValue2 - noiseChannel4.floatValue), (float)(-f5), (float)f5);
        if (!flag2) {
            return noiseChannel4.floatValue;
        }
        float f4 = (noiseChannel4.floatValue - 1.0f) * this.profile.precisionGainCompression();
        return 1.0f + MathHelper.clamp((float)f4, (float)(-this.profile.maximumPrecisionGainDeviation()), (float)this.profile.maximumPrecisionGainDeviation());
    }

    public float subMovement(float f6, boolean flag3) {
        if (!flag3 && Float.isFinite(f6)) {
            if (f6 > this.profile.subMovementThreshold() && !this.flag && this.splittableRandom.nextDouble() < this.profile.subMovementProbability()) {
                this.flag = true;
                this.floatValue2 = 0.0f;
                this.floatValue3 = this.profile.ballisticMinimum() + (float)this.splittableRandom.nextDouble() * this.profile.ballisticRange();
            }
            if (!this.flag) {
                return 1.0f;
            }
            this.floatValue2 += this.profile.subMovementProgressPerTick();
            if (this.floatValue2 < 1.0f) {
                return this.floatValue3;
            }
            if (this.floatValue2 < 1.75f) {
                return this.profile.correctionMinimum() + (float)this.splittableRandom.nextDouble() * this.profile.correctionRange();
            }
            this.reset();
            return 1.0f;
        }
        this.reset();
        return 1.0f;
    }

    public float wristPitch(float f7) {
        return f7 * this.profile.wristPitchCoupling() * MathHelper.sin((double)this.floatValue);
    }

    public void updateWrist() {
        if (this.splittableRandom.nextDouble() < (double)this.profile.wristUpdateChance()) {
            this.floatValue = MathHelper.clamp((float)(this.floatValue + this.randomRange(-this.profile.wristAngleChange(), this.profile.wristAngleChange())), (float)(-this.profile.wristLimit()), (float)this.profile.wristLimit());
        }
    }

    private void refreshGain(NoiseChannel noiseChannel5, float f8) {
        for (int i = 0; i < noiseChannel5.floats.length; ++i) {
            noiseChannel5.floats[i] = this.randomSigned();
        }
        noiseChannel5.floatValue = 1.0f;
        noiseChannel5.floatValue2 = 1.0f + (this.randomRange(this.profile.minimumGain(), this.profile.maximumGain()) - 1.0f) * f8;
        noiseChannel5.intValue = this.splittableRandom.nextInt(this.profile.minimumGainDuration(), this.profile.maximumGainDuration() + 1);
    }

    private void refreshChannel(NoiseChannel noiseChannel6) {
        noiseChannel6.floats[this.splittableRandom.nextInt((int)noiseChannel6.floats.length)] = this.randomSigned();
    }

    private NoiseChannel channelFor(Axis axis3) {
        return axis3 == Axis.YAW ? this.noiseChannel : this.noiseChannel2;
    }

    private void reset() {
        this.flag = false;
        this.floatValue2 = 0.0f;
        this.floatValue3 = 1.0f;
    }

    private float randomSigned() {
        return (float)(this.splittableRandom.nextDouble() * 2.0 - 1.0);
    }

    private float randomRange(float f9, float f10) {
        return f9 + (float)this.splittableRandom.nextDouble() * (f10 - f9);
    }

    public record Profile(int noiseSources, float minimumGain, float maximumGain, int minimumGainDuration, int maximumGainDuration, float gainAdjustmentPerTick, float precisionGainCompression, float maximumPrecisionGainDeviation, float subMovementThreshold, double subMovementProbability, float ballisticMinimum, float ballisticRange, float correctionMinimum, float correctionRange, float subMovementProgressPerTick, double additionalNoiseRefreshChance, float wristUpdateChance, float wristAngleChange, float wristLimit, float wristPitchCoupling) {
    }

    private static final class NoiseChannel {
        final float[] floats;
        float floatValue;
        float floatValue2;
        int intValue;

        NoiseChannel(int i2) {
            this.floats = new float[i2];
        }
    }

    public static enum Axis {
        YAW,
        PITCH;

    }
}

