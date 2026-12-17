package dev.zenoware;

import dev.zenoware.InteractionCoordinator;
import dev.zenoware.ViewController;
import dev.zenoware.module.Module;
import net.minecraft.util.math.Vec3d;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.MathHelper;
import net.minecraft.client.network.ClientPlayerEntity;
public final class RotationArbiter {
    private static Owner owner;
    private static Module ownerModule;
    private static float targetYaw;
    private static float targetPitch;

    public static void tick() {
        owner = null;
        ownerModule = null;
    }

    public static boolean isOwnedBy(Owner owner2) {
        return owner == owner2;
    }

    public static boolean isActive() {
        return owner != null;
    }

    public static boolean canTakeOver(Owner owner3, Owner owner4) {
        return owner4 == null || owner3.ordinal() > owner4.ordinal();
    }

    public static void apply(Owner owner5, float f, float f2, double d) {
        ClientPlayerEntity player2 = MinecraftClient.getInstance().player;
        if (player2 != null) {
            RotationArbiter.applyClamped(owner5, f, f2, d, player2.getYaw(), player2.getPitch());
        }
    }

    public static void applyClamped(Owner owner6, float f3, float f4, double d2, float f5, float f6) {
        if (owner6 == owner || RotationArbiter.canTakeOver(owner6, owner)) {
            owner = owner6;
            ownerModule = null;
            float[] fs = RotationArbiter.step(f5, f6, f3, f4, d2);
            targetYaw = fs[0];
            targetPitch = fs[1];
        }
    }

    public static void request(Module module2, Owner owner7, float f7, float f8, double d3) {
        RotationArbiter.apply(owner7, f7, f8, d3);
        if (owner == owner7) {
            ownerModule = module2;
        }
    }

    public static float[] step(float f9, float f10, float f11, float f12, double d4) {
        double d5 = d4 <= 0.0 ? 1.0 : Math.clamp(d4, 0.0, 1.0);
        return new float[]{f9 + MathHelper.wrapDegrees((float)(f11 - f9)) * (float)d5, MathHelper.clamp((float)(f10 + (f12 - f10) * (float)d5), (float)-90.0f, (float)90.0f)};
    }

    public static void release() {
        MinecraftClient client2 = MinecraftClient.getInstance();
        if (owner == Owner.ELYTRA && !ViewController.isIndependentView()) {
            return;
        }
        if (owner != null && InteractionCoordinator.mayAct(ownerModule) && (ownerModule == null || ownerModule.isRuntimeActive())) {
            client2.player.setYaw(targetYaw);
            client2.player.setPitch(targetPitch);
        }
    }

    public static float[] anglesBetween(Vec3d vec, Vec3d vec2) {
        Vec3d vec3 = vec2.subtract(vec);
        return new float[]{(float)Math.toDegrees(Math.atan2(vec3.z, vec3.x)) - 90.0f, (float)(-Math.toDegrees(Math.atan2(vec3.y, Math.hypot(vec3.x, vec3.z))))};
    }

    private RotationArbiter() {
    }

    public static enum Owner {
        AUTODRAIN,
        TUNNEL,
        PLACEMENT,
        ELYTRA,
        AURA,
        MACE,
        AUTOCART,
        AUTOCRYSTAL,
        AUTOMLG,
        WINDHOP,
        PEARLCATCH;

    }
}

