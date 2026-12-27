package dev.horizon.modules;

import dev.horizon.ScreenPass;
import dev.zenoware.module.Category;
import dev.zenoware.module.ModeSetting;
import dev.zenoware.module.Module;
import dev.zenoware.module.NumberSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;

/**
 * Replaces the sky with a moving painted one. It is painted while the game draws its own sky, before the terrain, so the
 * world covers it naturally and nothing that later clears the depth buffer can make it cover the world.
 */
public final class Sky extends Module {
    private static Sky instance;
    private static final String[] MODES = {"Aurora", "Galaxy", "Nebula", "Sunset", "Starry Night"};

    private final ModeSetting mode = addSetting(new ModeSetting("Mode", "Which sky", "Aurora", MODES));
    private final NumberSetting speed = addSetting(new NumberSetting("Speed", "How fast it moves", 1.0, 0.0, 4.0, 0.1));
    private final NumberSetting brightness = addSetting(new NumberSetting("Brightness", "Sky brightness, %", 100.0, 30.0, 160.0, 5.0));

    private final ScreenPass pass = new ScreenPass("sky", 4);

    public Sky() {
        super("Sky", "Galaxy, aurora and other skies", Category.VISUAL, -1);
        instance = this;
    }

    public static boolean isOn() {
        return instance != null && instance.isRuntimeActive();
    }

    /** Called on the render thread in place of the vanilla sky. */
    public static void paint() {
        if (!isOn()) return;
        Sky m = instance;
        MinecraftClient mc = MinecraftClient.getInstance();
        Camera camera = mc.gameRenderer.getCamera();
        float tickDelta = mc.getRenderTickCounter().getTickProgress(true);
        float fov = ((dev.horizon.mixin.FovInvoker) mc.gameRenderer).horizon$getFov(camera, tickDelta, true);
        double yaw = Math.toRadians(camera.getYaw()), pitch = Math.toRadians(camera.getPitch());
        float fx = (float) (-Math.sin(yaw) * Math.cos(pitch)), fy = (float) -Math.sin(pitch), fz = (float) (Math.cos(yaw) * Math.cos(pitch));
        float rx = (float) -Math.cos(yaw), rz = (float) -Math.sin(yaw);
        // up = right x forward
        float ux = -rz * fy, uy = rz * fx - rx * fz, uz = rx * fy;
        float tan = (float) Math.tan(Math.toRadians(fov) / 2.0);
        float aspect = mc.getWindow().getFramebufferWidth() / (float) Math.max(1, mc.getWindow().getFramebufferHeight());
        float time = (System.nanoTime() % 3_600_000_000_000L) / 1.0e9f * m.speed.getValue().floatValue();
        int index = 0;
        for (int i = 0; i < MODES.length; i++) if (m.mode.is(MODES[i])) index = i;
        m.pass.draw(fx, fy, fz, tan, rx, 0f, rz, aspect, ux, uy, uz, time, index, m.brightness.getValue().floatValue() / 100f, 0f, 0f);
    }
}
