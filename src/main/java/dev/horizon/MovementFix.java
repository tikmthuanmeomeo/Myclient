package dev.horizon;

import dev.horizon.modules.AutoTotem;
import dev.zenoware.ViewController;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.PlayerInput;
import net.minecraft.util.math.Vec2f;

/** Runs right after the movement keys are read: AutoTotem lock, and WASD relative to the camera while the head is turned by a module. */
public final class MovementFix {
    public static void apply(ClientPlayerEntity p) {
        if (p == null || p.input == null) return;
        if (AutoTotem.consumeLock()) {
            PlayerInput in = p.input.playerInput;
            p.input.playerInput = new PlayerInput(false, false, false, false, false, in.sneak(), false);
            p.input.movementVector = Vec2f.ZERO;
            p.setSprinting(false);
            return;
        }
        ViewController.Owner o = ViewController.getOwner();
        if (o != ViewController.Owner.AUTOANCHOR && o != ViewController.Owner.AUTOCRYSTAL) return;
        Vec2f v = p.input.movementVector;
        if (v == null || (v.x == 0f && v.y == 0f)) return;
        double d = Math.toRadians(ViewController.yawOffset() - p.getYaw());
        double cos = Math.cos(d), sin = Math.sin(d);
        p.input.movementVector = new Vec2f((float) (v.x * cos - v.y * sin), (float) (v.x * sin + v.y * cos));
    }

    private MovementFix() { }
}
