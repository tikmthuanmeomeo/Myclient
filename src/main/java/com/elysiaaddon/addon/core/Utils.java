package com.elysiaaddon.addon.core;

import net.minecraft.client.MinecraftClient;

/** Tiện ích dùng chung (thay cho meteorclient.utils.Utils). */
public final class Utils {
    public static final MinecraftClient mc = MinecraftClient.getInstance();

    /** true khi đang render world 3D (MeshBuilder/MeshRenderer dùng cờ này để trừ vị trí camera). */
    public static boolean rendering3D = true;

    /** Thời gian giữa 2 frame (giây). */
    public static double frameTime = 0.016;

    private static long lastFrameNano = 0L;

    private Utils() {}

    public static boolean canUpdate() {
        return mc != null && mc.world != null && mc.player != null;
    }

    /** Gọi 1 lần mỗi frame world để cập nhật frameTime. */
    public static void updateFrameTime() {
        long now = System.nanoTime();
        if (lastFrameNano != 0L) {
            frameTime = Math.min(0.25, (now - lastFrameNano) / 1.0e9);
        }
        lastFrameNano = now;
    }
}
