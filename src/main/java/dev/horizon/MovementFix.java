package dev.horizon;

import dev.horizon.modules.AutoTotem;
import dev.zenoware.ViewController;
import java.lang.reflect.Field;
import net.minecraft.client.input.Input;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.PlayerInput;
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

    private static Vec2f getMove(Input in) {
        try {
            return MOVEMENT == null ? null : (Vec2f) MOVEMENT.get(in);
        } catch (Throwable t) {
            return null;
        }
    }

    private static void setMove(Input in, Vec2f v) {
        try {
            if (MOVEMENT != null) MOVEMENT.set(in, v);
        } catch (Throwable ignored) { }
    }

    public static void apply(ClientPlayerEntity p) {
        if (p == null || p.input == null) return;
        if (AutoTotem.consumeLock()) {
            PlayerInput in = p.input.playerInput;
            p.input.playerInput = new PlayerInput(false, false, false, false, false, in.sneak(), false);
            setMove(p.input, Vec2f.ZERO);
            p.setSprinting(false);
            return;
        }
        ViewController.Owner o = ViewController.getOwner();
        if (o != ViewController.Owner.AUTOANCHOR && o != ViewController.Owner.AUTOCRYSTAL) return;
        Vec2f v = getMove(p.input);
        if (v == null || (v.x == 0f && v.y == 0f)) return;
        double d = Math.toRadians(ViewController.yawOffset() - p.getYaw());
        double cos = Math.cos(d), sin = Math.sin(d);
        setMove(p.input, new Vec2f((float) (v.x * cos - v.y * sin), (float) (v.x * sin + v.y * cos)));
    }

    private MovementFix() { }
}
