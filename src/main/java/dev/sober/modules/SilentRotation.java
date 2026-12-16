package dev.sober.modules;

/**
 * The rotation the server (and other players) see while the camera stays where you look.
 * RotationManager and Kill Aura write it, SilentMovementMixin swaps it in while the movement packets are built,
 * SilentModelMixin turns your own model with it.
 */
public final class SilentRotation {
    /** How long the head keeps the last angles after the last set() (ms). */
    private static final long HOLD_MS = 600L;

    private static boolean active;
    private static float yaw;
    private static float pitch;
    private static float prevYaw;
    private static float prevPitch;
    private static long until;

    private SilentRotation() {
    }

    /** Aim the head here for the next movement packets. Returns true when these angles are new (a look packet should be sent). */
    public static boolean set(float newYaw, float newPitch) {
        boolean wasActive = active();
        boolean changed = !wasActive || newYaw != yaw || newPitch != pitch;
        prevYaw = wasActive ? yaw : newYaw;
        prevPitch = wasActive ? pitch : newPitch;
        yaw = newYaw;
        pitch = newPitch;
        active = true;
        until = System.currentTimeMillis() + HOLD_MS;
        return changed;
    }

    public static boolean active() {
        if (active && System.currentTimeMillis() > until) {
            active = false;
        }
        return active;
    }

    public static float yaw() {
        return yaw;
    }

    public static float pitch() {
        return pitch;
    }

    /** Yaw for rendering between two ticks. */
    public static float renderYaw(float tickProgress) {
        float diff = yaw - prevYaw;
        diff = diff % 360.0f;
        if (diff >= 180.0f) {
            diff -= 360.0f;
        }
        if (diff < -180.0f) {
            diff += 360.0f;
        }
        return prevYaw + diff * tickProgress;
    }

    public static float renderPitch(float tickProgress) {
        return prevPitch + (pitch - prevPitch) * tickProgress;
    }

    public static void clear() {
        active = false;
    }
}
