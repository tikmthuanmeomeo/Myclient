package dev.sober.modules;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/**
 * Shared rotation controller for Auto Crystal / Auto Anchor / Auto Web.
 * The head turns toward the target at a capped speed (degrees per tick, same for yaw and pitch, so it travels in a straight
 * line), the server gets a look packet in the same tick, and your camera never moves. Without a target it turns back to your
 * camera and lets go.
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
    private static long appliedTick = Long.MIN_VALUE;
    private static float sentYaw = Float.NaN;
    private static float sentPitch = Float.NaN;

    private RotationManager() {
    }

    // ------------------------------------------------------------------ requests

    /** Ask for the head to turn here; the turn happens right before the movement packets of this tick. */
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

    /**
     * Turns one capped step toward {@code point} right now and tells the server immediately, so a click in the same tick
     * already uses the new rotation (Zenoware does the same: rotate, then act).
     */
    public static void turnNow(Vec3d point, double degreesPerTick) {
        MinecraftClient mc = MinecraftClient.getInstance();
        ClientPlayerEntity player = mc.player;
        if (player == null || mc.world == null) {
            return;
        }
        float[] target = anglesTo(player.getEyePos(), point);
        if (!engaged) {
            curYaw = player.getYaw();
            curPitch = player.getPitch();
            engaged = true;
        }
        want = true;
        wantYaw = target[0];
        wantPitch = target[1];
        wantSpeed = degreesPerTick;
        wantUntil = System.currentTimeMillis() + LINGER_MS;
        float[] next = cappedStep(curYaw, curPitch, target[0], target[1], degreesPerTick);
        apply(player, next[0], next[1], true);
        appliedTick = mc.world.getTime();
    }

    public static void release() {
        want = false;
    }

    public static boolean isEngaged() {
        return engaged;
    }

    /** The rotation the server currently has (silent rotation while engaged, otherwise the camera). */
    public static float[] current() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (engaged) {
            return new float[] {curYaw, curPitch};
        }
        return new float[] {mc.player.getYaw(), mc.player.getPitch()};
    }

    // ------------------------------------------------------------------ checks

    /** True when the (silent) rotation the server has is within {@code tolerance} degrees of the given angles. */
    public static boolean aligned(float yaw, float pitch, double tolerance) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) {
            return false;
        }
        float[] now = current();
        return Math.abs(MathHelper.wrapDegrees(yaw - now[0])) <= tolerance && Math.abs(pitch - now[1]) <= tolerance;
    }

    public static boolean aligned(Vec3d point, double tolerance) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) {
            return false;
        }
        float[] angles = anglesTo(mc.player.getEyePos(), point);
        return aligned(angles[0], angles[1], tolerance);
    }

    /** Whether the camera itself already looks at the point (used by the "Crosshair" rotation mode). */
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

    // ------------------------------------------------------------------ per-tick step (movement packets)

    /** Called once per tick right before the movement packets are built. */
    public static void step(ClientPlayerEntity player) {
        MinecraftClient mc = MinecraftClient.getInstance();
        long now = System.currentTimeMillis();
        boolean hasWant = want && now <= wantUntil;
        if (!hasWant && !engaged) {
            return;
        }
        if (mc.world != null && appliedTick == mc.world.getTime() && hasWant) {
            SilentRotation.set(curYaw, curPitch);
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
        float[] next = cappedStep(curYaw, curPitch, targetYaw, targetPitch, hasWant ? wantSpeed : 60.0);
        apply(player, next[0], next[1], false);
    }

    /** Resets everything (world change, module toggles). */
    public static void reset() {
        want = false;
        engaged = false;
        appliedTick = Long.MIN_VALUE;
        sentYaw = Float.NaN;
        sentPitch = Float.NaN;
        SilentRotation.clear();
    }

    // ------------------------------------------------------------------ internals

    /** Moves straight toward the target by at most {@code speed} degrees in total (yaw and pitch together). */
    private static float[] cappedStep(float yaw, float pitch, float targetYaw, float targetPitch, double speed) {
        float dy = MathHelper.wrapDegrees(targetYaw - yaw);
        float dp = MathHelper.clamp(targetPitch, -90.0f, 90.0f) - pitch;
        double dist = Math.hypot(dy, dp);
        double f = dist == 0.0 ? 1.0 : Math.min(1.0, Math.max(1.0, speed) / dist);
        float ny = (float) (yaw + dy * f);
        float np = MathHelper.clamp((float) (pitch + dp * f), -90.0f, 90.0f);
        if (f >= 1.0) {
            return new float[] {ny, np};
        }
        return new float[] {gcdFix(yaw, ny), MathHelper.clamp(gcdFix(pitch, np), -90.0f, 90.0f)};
    }

    private static void apply(ClientPlayerEntity player, float yaw, float pitch, boolean sendNow) {
        curYaw = yaw;
        curPitch = pitch;
        SilentRotation.set(yaw, pitch);
        if (sendNow && player.networkHandler != null && (yaw != sentYaw || pitch != sentPitch)) {
            player.networkHandler.sendPacket(new PlayerMoveC2SPacket.LookAndOnGround(yaw, pitch, player.isOnGround(), player.horizontalCollision));
            sentYaw = yaw;
            sentPitch = pitch;
        }
    }

    /** Smallest turn the game's mouse can make (sensitivity step). */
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
