package dev.horizon.modules;

import dev.horizon.Theme;
import dev.zenoware.SharedRenderEffects;
import dev.zenoware.module.Category;
import dev.zenoware.module.ModeSetting;
import dev.zenoware.module.Module;
import dev.zenoware.module.NumberSetting;
import java.util.Random;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.Camera;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.Vec3d;

/** Glowing effects around whoever your combat modules are attacking. */
public final class TargetEsp extends Module {
    private static TargetEsp instance;

    private final ModeSetting mode = addSetting(new ModeSetting("Mode", "Electric arcs, orbiting spirits or four spinning crescents", "Crescent", "Electric", "Spirits", "Crescent"));
    private final ModeSetting color = addSetting(new ModeSetting("Color", "White or the client colour", "White", "White", "Theme"));
    private final NumberSetting speed = addSetting(new NumberSetting("Speed", "Animation speed", 1.0, 0.2, 3.0, 0.1));

    public TargetEsp() {
        super("Target ESP", "Effects around your current target", Category.COMBAT, -1);
        instance = this;
    }

    /** Drawn on the HUD from this frame's camera, so it sticks to the target and shows through walls. */
    public static void renderHud(DrawContext ctx) {
        TargetEsp m = instance;
        if (m == null || !m.isRuntimeActive()) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        LivingEntity t = SharedRenderEffects.getLivingEntity();
        if (t == null || mc.player == null || t == mc.player || t.getEntityWorld() != mc.world) return;
        Vec3d feet = t.getLerpedPos(mc.getRenderTickCounter().getTickProgress(true));
        double h = t.getHeight(), r = Math.max(0.5, t.getWidth());
        double time = (System.nanoTime() % 3_600_000_000_000L) / 1.0e9 * m.speed.getValue();
        int rgb = m.color.is("Theme") ? Theme.accent() & 0xFFFFFF : 0xFFFFFF;

        float scale = (float) mc.getWindow().getScaleFactor();
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().scale(1f / scale, 1f / scale);
        if (m.mode.is("Electric")) electric(ctx, feet, h, r, time, rgb);
        else if (m.mode.is("Spirits")) spirits(ctx, feet, h, r, time, rgb);
        else crescents(ctx, mc.gameRenderer.getCamera(), feet.add(0, h * 0.5, 0), h, time, rgb);
        ctx.getMatrices().popMatrix();
    }

    private static void crescents(DrawContext ctx, Camera camera, Vec3d center, double height, double time, int rgb) {
        // a circle facing the camera, four arcs on it turning together
        Vec3d forward = Vec3d.fromPolar(camera.getPitch(), camera.getYaw());
        Vec3d right = forward.crossProduct(new Vec3d(0, 1, 0)).normalize();
        Vec3d up = right.crossProduct(forward).normalize();
        double radius = height * 0.52 * (1.0 + 0.05 * Math.sin(time * 4.0));
        float unit = unitPixels(center, up);
        for (int arc = 0; arc < 4; arc++) {
            double start = time * 1.6 + arc * Math.PI / 2;
            float[] last = null;
            int steps = 12;
            for (int i = 0; i <= steps; i++) {
                double a = start + (i / (double) steps) * Math.PI * 0.32;
                float[] p = StorageEsp.project(center.add(right.multiply(Math.cos(a) * radius)).add(up.multiply(Math.sin(a) * radius)));
                if (last != null && p != null) {
                    float thick = (float) Math.sin(Math.PI * (i - 0.5) / steps);
                    glow(ctx, last, p, Math.max(2f, unit * 0.11f * thick), rgb);
                }
                last = p;
            }
        }
    }

    private static void electric(DrawContext ctx, Vec3d feet, double h, double r, double time, int rgb) {
        // a new set of bolts about fifteen times a second
        Random random = new Random((long) (time * 15));
        float unit = unitPixels(feet.add(0, h / 2, 0), new Vec3d(0, 1, 0));
        for (int bolt = 0; bolt < 7; bolt++) {
            double a = random.nextDouble() * Math.PI * 2, y = random.nextDouble() * h;
            float[] last = null;
            for (int i = 0; i <= 6; i++) {
                double jitter = i == 0 ? 0 : 0.16;
                double aa = a + i * 0.28 + (random.nextDouble() - 0.5) * jitter * 3;
                double yy = y + (random.nextDouble() - 0.5) * jitter * 2 + i * 0.05 * (bolt % 2 == 0 ? 1 : -1);
                double rr = r * 0.8 + (random.nextDouble() - 0.5) * jitter;
                float[] p = StorageEsp.project(feet.add(Math.cos(aa) * rr, yy, Math.sin(aa) * rr));
                if (last != null && p != null) glow(ctx, last, p, Math.max(1.5f, unit * 0.02f), rgb);
                last = p;
            }
        }
    }

    private static void spirits(DrawContext ctx, Vec3d feet, double h, double r, double time, int rgb) {
        float unit = unitPixels(feet.add(0, h / 2, 0), new Vec3d(0, 1, 0));
        for (int k = 0; k < 4; k++) {
            float[] last = null;
            // the head and a tail of where it has just been
            for (int i = 0; i < 16; i++) {
                double t = time - i * 0.035;
                double a = t * 3.0 + k * Math.PI / 2;
                double y = h * (0.5 + 0.42 * Math.sin(t * 2.0 + k * 1.7));
                float[] p = StorageEsp.project(feet.add(Math.cos(a) * r * 1.2, y, Math.sin(a) * r * 1.2));
                float fade = 1f - i / 16f;
                if (last != null && p != null) glow(ctx, last, p, Math.max(1.5f, unit * 0.09f * fade), rgb);
                last = p;
            }
        }
    }

    /** How many pixels one block is at that distance. */
    private static float unitPixels(Vec3d at, Vec3d along) {
        float[] a = StorageEsp.project(at), b = StorageEsp.project(at.add(along));
        return a == null || b == null ? 40f : (float) Math.hypot(a[0] - b[0], a[1] - b[1]);
    }

    /** A bright core with two soft halos around it. */
    private static void glow(DrawContext ctx, float[] a, float[] b, float width, int rgb) {
        stroke(ctx, a, b, width * 3.2f, 0x22000000 | rgb);
        stroke(ctx, a, b, width * 1.9f, 0x55000000 | rgb);
        stroke(ctx, a, b, width, 0xF2000000 | rgb);
    }

    private static void stroke(DrawContext ctx, float[] a, float[] b, float width, int argb) {
        float dx = b[0] - a[0], dy = b[1] - a[1];
        int length = Math.min(4000, Math.round((float) Math.hypot(dx, dy)) + 1);
        int w = Math.max(1, Math.round(width));
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate(a[0], a[1]);
        ctx.getMatrices().rotate((float) Math.atan2(dy, dx));
        ctx.fill(0, -w / 2, length, -w / 2 + w, argb);
        ctx.getMatrices().popMatrix();
    }
}
