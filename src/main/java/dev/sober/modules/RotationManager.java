package dev.sober.modules;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/**
 * Shared rotation controller for Auto Crystal / Auto Anchor / Auto Web.
 * Modules call aim() every tick they want to look somewhere; the manager turns the head there step by step
 * (human-like, GCD-rounded like a real mouse) right before the movement packets go out, so the server and other players
 * see the head turn while your camera never moves. With nothing to aim at it turns back to your camera and lets go.
 */
public final class RotationManager {
    private static final long LINGER_MS = 300L;

    private static boolean want;
    private static float wantYaw;
    private static float wantPitch;
    private static double wantSpeed = 45.0;
    private static long wantUntil;

    private static boolean engaged;
    private static float curYaw;
    private static float curPitch;

    private RotationManager() {
    }

    public static void aim(float yaw, float pitch, double degreesPerTick) {
        want = true;
        wantYaw = yaw;
        wantPitch = pitch;
        wantSpeed = degreesPerTick;
        wantUntil = System.currentTimeMillis() + LINGER_MS;
    }

    public static void aim(Vec3d point, double degreesPerTick) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) {
            return;
        }
        float[] angles = anglesTo(mc.player.getEyePos(), point);
        aim(angles[0], angles[1], degreesPerTick);
    }

    public static void release() {
        want = false;
    }

    public static boolean isEngaged() {
        return engaged;
    }

    /** True when the (silent) rotation the server has is within {@code tolerance} degrees of the given angles. */
    public static boolean aligned(float yaw, float pitch, double tolerance) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) {
            return false;
        }
        float cy = engaged ? curYaw : mc.player.getYaw();
        float cp = engaged ? curPitch : mc.player.getPitch();
        return Math.abs(MathHelper.wrapDegrees(yaw - cy)) <= tolerance && Math.abs(pitch - cp) <= tolerance;
    }

    public static boolean aligned(Vec3d point, double tolerance) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) {
            return false;
        }
        float[] angles = anglesTo(mc.player.getEyePos(), point);
        return aligned(angles[0], angles[1], tolerance);
    }

    /** Whether the camera itself already looks at the angles (used by the "Crosshair" rotation mode). */
    public static boolean cameraAligned(Vec3d point, double tolerance) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) {
            return false;
        }
        float[] angles = anglesTo(mc.player.getEyePos(), point);
        return Math.abs(MathHelper.wrapDegrees(angles[0] - mc.player.getYaw())) <= tolerance
            && Math.abs(angles[1] - mc.player.getPitch()) <= tolerance;
    }

    public static float[] anglesTo(Vec3d from, Vec3d to) {
        double dx = to.x - from.x;
        double dy = to.y - from.y;
        double dz = to.z - from.z;
        float yaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
        float pitch = (float) MathHelper.clamp(-Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz))), -90.0, 90.0);
        return new float[] {yaw, pitch};
    }

    /** Called once per tick right before the movement packets are built. */
    public static void step(ClientPlayerEntity player) {
        long now = System.currentTimeMillis();
        boolean hasWant = want && now <= wantUntil;
        if (!hasWant && !engaged) {
            return;
        }
        float camYaw = player.getYaw();
        float camPitch = player.getPitch();
        if (!engaged) {
            curYaw = camYaw;
            curPitch = camPitch;
            engaged = true;
        }
        float targetYaw = hasWant ? wantYaw : camYaw;
        float targetPitch = hasWant ? wantPitch : camPitch;
        double dy = MathHelper.wrapDegrees(targetYaw - curYaw);
        double dp = targetPitch - curPitch;
        double eps = Math.max(0.2, gcdStep() * 0.6);
        if (Math.abs(dy) < eps && Math.abs(dp) < eps) {
            if (!hasWant) {
                engaged = false;
                SilentRotation.clear();
                return;
            }
            SilentRotation.set(curYaw, curPitch);
            return;
        }
        double speed = hasWant ? wantSpeed : 60.0;
        double moveYaw = HumanTurn.stepYaw(dy, 0.55, speed);
        double movePitch = HumanTurn.stepPitch(dp, 0.55, speed * 0.6);
        curYaw = gcdFix(curYaw, (float) (curYaw + moveYaw));
        curPitch = MathHelper.clamp(gcdFix(curPitch, (float) (curPitch + movePitch)), -90.0f, 90.0f);
        SilentRotation.set(curYaw, curPitch);
    }

    /** Resets everything (world change, module toggles). */
    public static void reset() {
        want = false;
        engaged = false;
        SilentRotation.clear();
    }

    /** Smallest turn the game's mouse can make (sensitivity step); rotations are rounded to it so they look like real mouse input. */
    private static double gcdStep() {
        double sensitivity = MinecraftClient.getInstance().options.getMouseSensitivity().getValue();
        double f = sensitivity * 0.6 + 0.2;
        return f * f * f * 8.0 * 0.15;
    }

    private static float gcdFix(float previous, float next) {
        double gcd = gcdStep();
        if (gcd <= 0.0) {
            return next;
        }
        return (float) (previous + Math.round((next - previous) / gcd) * gcd);
    }
}
