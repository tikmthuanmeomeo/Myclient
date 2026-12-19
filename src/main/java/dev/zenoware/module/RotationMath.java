package dev.zenoware.module;

import dev.zenoware.module.RotationAngles;
import net.minecraft.util.math.Vec3d;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.MathHelper;
import net.minecraft.client.network.ClientPlayerEntity;

public final class RotationMath {
    private RotationMath() {
    }

    public static float gcd() {
        MinecraftClient client2 = MinecraftClient.getInstance();
        if (client2 != null && client2.options != null && client2.options.getMouseSensitivity() != null) {
            double d = (Double)client2.options.getMouseSensitivity().getValue();
            double d2 = d * (double)0.6f + (double)0.2f;
            return (float)(d2 * d2 * d2 * (double)1.2f);
        }
        return 0.00405f;
    }

    public static float quantize(float f, float f2) {
        float f3;
        for (f3 = f2 - f; f3 > 180.0f; f3 -= 360.0f) {
        }
        while (f3 < -180.0f) {
            f3 += 360.0f;
        }
        return f3;
    }

    public static float snap(float f4, float f5) {
        return f4 + RotationMath.quantize(f4, f5);
    }

    public static RotationAngles anglesTo(Vec3d vec) {
        ClientPlayerEntity player2 = MinecraftClient.getInstance().player;
        double d3 = vec.x - player2.getX();
        double d4 = vec.y - (player2.getY() + (double)player2.getEyeHeight(player2.getPose()));
        double d5 = vec.z - player2.getZ();
        double d6 = Math.sqrt(d3 * d3 + d5 * d5);
        float f6 = (float)Math.toDegrees(Math.atan2(d5, d3)) - 90.0f;
        float f7 = (float)(-Math.toDegrees(Math.atan2(d4, d6)));
        return new RotationAngles(f6, f7);
    }

    public static RotationAngles snapToGrid(RotationAngles rotationAngles, RotationAngles rotationAngles2) {
        float f8 = RotationMath.gcd();
        if (!(f8 <= 1.0E-6f) && Float.isFinite(f8)) {
            float f9 = RotationMath.quantize(rotationAngles.yaw, rotationAngles2.yaw);
            float f10 = rotationAngles2.pitch - rotationAngles.pitch;
            int i = Math.round(f9 / f8);
            int i2 = Math.round(f10 / f8);
            if (i == 0 && Math.abs(f9) >= f8 * 0.25f && Math.abs(f9) > 0.001f) {
                i = (int)Math.signum(f9);
            }
            if (i2 == 0 && Math.abs(f10) >= f8 * 0.25f && Math.abs(f10) > 0.001f) {
                i2 = (int)Math.signum(f10);
            }
            return new RotationAngles(rotationAngles.yaw + (float)i * f8, MathHelper.clamp((float)(rotationAngles.pitch + (float)i2 * f8), (float)-90.0f, (float)90.0f));
        }
        return rotationAngles2;
    }

    public static float wrapDelta(float f11, float f12) {
        float f13 = RotationMath.gcd();
        return !(f13 <= 1.0E-6f) && Float.isFinite(f13) ? f11 + (float)Math.round((f12 - f11) / f13) * f13 : f12;
    }

    public static Vec3d directionOf(float f14, float f15) {
        float f16 = f15 * ((float)Math.PI / 180);
        float f17 = -f14 * ((float)Math.PI / 180);
        float f18 = MathHelper.cos((double)f17);
        float f19 = MathHelper.sin((double)f17);
        float f20 = MathHelper.cos((double)f16);
        float f21 = MathHelper.sin((double)f16);
        return new Vec3d((double)(f19 * f20), (double)(-f21), (double)(f18 * f20));
    }
}

