package dev.horizon;

import dev.horizon.modules.AutoTotem;
import dev.zenoware.ViewController;
import java.lang.reflect.Field;
import net.minecraft.client.input.Input;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.PlayerInput;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec2f;

/** Runs right after the movement keys are read: AutoTotem lock, and WASD relative to the camera while the head is turned by a module. */
public final class MovementFix {
    // Input.movementVector is protected; intermediary name first (runtime), yarn name for dev
    private static final Field MOVEMENT = find();

    private static Field find() {
        for (String n : new String[]{"field_55868", "movementVector"}) {
            try {
                Field f = Input.class.getDeclaredField(n);
                f.setAccessible(true);
                return f;
            } catch (Throwable ignored) { }
        }
        return null;
    }

    public static void setMove(Input in, Vec2f v) {
        try {
            if (MOVEMENT != null) MOVEMENT.set(in, v);
        } catch (Throwable ignored) { }
    }

    private static boolean sneakHeld() {
        net.minecraft.client.MinecraftClient mc = net.minecraft.client.MinecraftClient.getInstance();
        int code = net.minecraft.client.util.InputUtil.fromTranslationKey(mc.options.sneakKey.getBoundKeyTranslationKey()).getCode();
        return code > 0 && net.minecraft.client.util.InputUtil.isKeyPressed(mc.getWindow(), code);
    }

    public static void apply(ClientPlayerEntity p) {
        if (p == null || p.input == null) return;
        if (AutoTotem.isLocked() || dev.horizon.modules.CameraModules.FREE_CAM.isRuntimeActive()) {
            PlayerInput in = p.input.playerInput;
            // Shift may stay held, even while the inventory is open and vanilla has released the keys
            boolean sneak = AutoTotem.isLocked() && (in.sneak() || sneakHeld());
            p.input.playerInput = new PlayerInput(false, false, false, false, false, sneak, false);
            setMove(p.input, Vec2f.ZERO);
            p.setSprinting(false);
            return;
        }
        if (dev.horizon.modules.KillAura.wantsNoSprint()) {
            PlayerInput in = p.input.playerInput;
            p.input.playerInput = new PlayerInput(in.forward(), in.backward(), in.left(), in.right(), in.jump(), in.sneak(), false);
            p.setSprinting(false);
        }
        ViewController.Owner o = ViewController.getOwner();
        if (o != ViewController.Owner.AUTOANCHOR && o != ViewController.Owner.AUTOCRYSTAL
            && !(o == ViewController.Owner.AURA && dev.horizon.modules.KillAura.movesWithCamera())) return;
        strafe(p);
    }

    /**
     * Same as Zenoware's MovementInput.strafeInput: work out where the player wants to go relative to the camera,
     * snap it to one of the 8 key combinations relative to the head yaw the server knows, and rewrite BOTH the
     * movement vector and the input flags so the input packet always matches the movement (anticheat safe).
     */
    private static void strafe(ClientPlayerEntity p) {
        PlayerInput in = p.input.playerInput;
        float forward = in.forward() == in.backward() ? 0.0f : (in.forward() ? 1.0f : -1.0f);
        float side = in.left() == in.right() ? 0.0f : (in.left() ? 1.0f : -1.0f);
        if (forward == 0.0f && side == 0.0f) return;
        double dir = MathHelper.wrapDegrees(Math.toDegrees(yawDifference(ViewController.yawOffset(), forward, side)));
        float[] fs = sinCos(dir, p.getYaw());
        setMove(p.input, new Vec2f(fs[1], fs[0]).normalize());
        p.input.playerInput = new PlayerInput(fs[0] > 0.0f, fs[0] < 0.0f, fs[1] > 0.0f, fs[1] < 0.0f, in.jump(), in.sneak(), in.sprint());
    }

    private static double yawDifference(float yaw, float forward, float side) {
        if (forward < 0.0f) yaw += 180.0f;
        float k = 1.0f;
        if (forward < 0.0f) k = -0.5f;
        if (forward > 0.0f) k = 0.5f;
        if (side > 0.0f) yaw -= 90.0f * k;
        if (side < 0.0f) yaw += 90.0f * k;
        return Math.toRadians(yaw);
    }

    /** {forward, left} in -1..1, the key combination closest to direction dir as seen from playerYaw. */
    private static float[] sinCos(double dir, float playerYaw) {
        double d = MathHelper.wrapDegrees(dir - (double) playerYaw);
        if (d >= -22.5 && d <= 22.5) return new float[]{1.0f, 0.0f};
        if (d > 22.5 && d <= 67.5) return new float[]{1.0f, -1.0f};
        if (d > 67.5 && d <= 112.5) return new float[]{0.0f, -1.0f};
        if (d > 112.5 && d <= 157.5) return new float[]{-1.0f, -1.0f};
        if (d > 157.5 || d <= -157.5) return new float[]{-1.0f, 0.0f};
        if (d < -22.5 && d >= -67.5) return new float[]{1.0f, 1.0f};
        if (d < -67.5 && d >= -112.5) return new float[]{0.0f, 1.0f};
        return new float[]{-1.0f, 1.0f};
    }

    private MovementFix() { }
}
