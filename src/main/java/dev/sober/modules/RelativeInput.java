package dev.sober.modules;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.network.packet.c2s.play.PlayerInputC2SPacket;
import net.minecraft.util.PlayerInput;

/**
 * While a silent rotation is running, movement is judged by where the head points, not by where the camera points:
 * the movement keys are reported to the server relative to the head (W with the head turned the other way is "backwards")
 * and sprinting is only allowed when you are really moving forward relative to the head.
 */
public final class RelativeInput {
    /** True while we send a corrected input packet ourselves, so the packet hook does not touch it again. */
    public static boolean guard;
    private static float cameraYaw;
    private static PlayerInput lastSent;
    private static Object lastPlayer;

    private RelativeInput() {
    }

    public static boolean active() {
        return SilentRotation.active();
    }

    /** The input as the server should see it: keys turned from camera directions into head directions. */
    public static PlayerInput relative(PlayerInput raw, float camYaw, float headYaw) {
        int forward = (raw.forward() ? 1 : 0) - (raw.backward() ? 1 : 0);
        int side = (raw.left() ? 1 : 0) - (raw.right() ? 1 : 0);
        if (forward == 0 && side == 0) {
            return raw;
        }
        double yc = camYaw * 0.017453292519943295;
        double yh = headYaw * 0.017453292519943295;
        double wx = side * Math.cos(yc) - forward * Math.sin(yc);
        double wz = forward * Math.cos(yc) + side * Math.sin(yc);
        double rs = wx * Math.cos(yh) + wz * Math.sin(yh);
        double rf = wz * Math.cos(yh) - wx * Math.sin(yh);
        double len = Math.hypot(rs, rf);
        rs /= len;
        rf /= len;
        boolean fw = rf > 0.38;
        boolean bw = rf < -0.38;
        boolean lf = rs > 0.38;
        boolean rt = rs < -0.38;
        boolean sprint = raw.sprint() && fw && !bw;
        return new PlayerInput(fw, bw, lf, rt, raw.jump(), raw.sneak(), sprint);
    }

    /** Whether the player is moving forward relative to the head (used to allow or stop sprinting). */
    public static boolean forwardNow(PlayerInput raw) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) {
            return true;
        }
        cameraYaw = mc.player.getYaw();
        return relative(raw, cameraYaw, SilentRotation.yaw()).forward();
    }

    /** Packet hook: what the server should get for an input packet the game built. */
    public static PlayerInput outgoing(PlayerInput raw) {
        PlayerInput out = active() ? relative(raw, cameraYaw, SilentRotation.yaw()) : raw;
        lastSent = out;
        return out;
    }

    /** Every tick before the movement packets: keep the server's idea of the keys in step with the head. */
    public static void sync(ClientPlayerEntity player) {
        if (player != lastPlayer) {
            lastPlayer = player;
            lastSent = null;
        }
        if (player.input == null || player.networkHandler == null) {
            return;
        }
        PlayerInput raw = player.input.playerInput;
        if (raw == null) {
            return;
        }
        cameraYaw = player.getYaw();
        boolean active = active();
        PlayerInput desired = active ? relative(raw, cameraYaw, SilentRotation.yaw()) : raw;
        if (lastSent == null) {
            lastSent = player.getLastPlayerInput();
        }
        if (lastSent != null && !desired.equals(lastSent)) {
            guard = true;
            try {
                player.networkHandler.sendPacket(new PlayerInputC2SPacket(desired));
            } finally {
                guard = false;
            }
            lastSent = desired;
        }
        if (active && player.isSprinting() && !desired.forward()) {
            player.setSprinting(false);
        }
    }
}
