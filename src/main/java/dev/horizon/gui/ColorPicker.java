package dev.horizon.gui;

import dev.zenoware.module.ColorSetting;
import java.awt.Color;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

/** Drawing for the colour picker and the turning 3D box that previews a module's colours. */
final class ColorPicker {
    static final int HEIGHT = 74, SQUARE = 40, BAR = 7, PREVIEW_HEIGHT = 84;

    private static void checker(DrawContext ctx, int x1, int y1, int x2, int y2) {
        for (int x = x1; x < x2; x += 4) {
            for (int y = y1; y < y2; y += 4) {
                ctx.fill(x, y, Math.min(x2, x + 4), Math.min(y2, y + 4), ((x - x1) / 4 + (y - y1) / 4 & 1) == 0 ? 0xFF6A6A6E : 0xFF3A3A3E);
            }
        }
    }

    /** Square at y+14, hue bar at y+57, opacity bar at y+66, each from x to x+w. */
    static void draw(DrawContext ctx, ColorSetting c, int x, int y, int w) {
        int argb = c.getValue();
        checker(ctx, x + w - 24, y + 2, x + w, y + 12);
        ctx.fill(x + w - 24, y + 2, x + w, y + 12, argb);

        int top = y + 14;
        for (int i = 0; i < w; i += 2) {
            int full = 0xFF000000 | Color.HSBtoRGB(c.hue(), i / (float) (w - 1), 1f) & 0xFFFFFF;
            ctx.fillGradient(x + i, top, Math.min(x + w, x + i + 2), top + SQUARE, full, 0xFF000000);
        }
        int mx = x + Math.round(c.saturation() * (w - 1)), my = top + Math.round((1f - c.brightness()) * (SQUARE - 1));
        ctx.fill(mx - 2, my - 2, mx + 3, my + 3, 0xFF000000);
        ctx.fill(mx - 1, my - 1, mx + 2, my + 2, 0xFFFFFFFF);

        int hy = y + 57;
        for (int i = 0; i < w; i += 2) {
            ctx.fill(x + i, hy, Math.min(x + w, x + i + 2), hy + BAR, 0xFF000000 | Color.HSBtoRGB(i / (float) w, 0.9f, 1f) & 0xFFFFFF);
        }
        marker(ctx, x + Math.round(c.hue() * (w - 1)), hy);

        int ay = y + 66;
        checker(ctx, x, ay, x + w, ay + BAR);
        for (int i = 0; i < w; i += 2) {
            ctx.fill(x + i, ay, Math.min(x + w, x + i + 2), ay + BAR, (i * 255 / w) << 24 | argb & 0xFFFFFF);
        }
        marker(ctx, x + Math.round(c.alpha() / 255f * (w - 1)), ay);
    }

    private static void marker(DrawContext ctx, int x, int y) {
        ctx.fill(x - 2, y - 1, x + 2, y + BAR + 1, 0xFF000000);
        ctx.fill(x - 1, y, x + 1, y + BAR, 0xFFFFFFFF);
    }

    /** A turning block drawn with the module's fill, outline and line width, so colours show without enabling it. */
    static void preview(DrawContext ctx, int centerX, int centerY, int fill, int line, double width) {
        double turn = (System.nanoTime() % 8_000_000_000L) / 8.0e9 * Math.PI * 2, tilt = 0.5;
        float scale = (float) MinecraftClient.getInstance().getWindow().getScaleFactor();
        double size = 24 * scale;
        double[][] p = new double[8][];
        for (int i = 0; i < 8; i++) {
            double x = (i & 1) == 0 ? -1 : 1, y = (i & 2) == 0 ? -1 : 1, z = (i & 4) == 0 ? -1 : 1;
            double rx = x * Math.cos(turn) - z * Math.sin(turn), rz = x * Math.sin(turn) + z * Math.cos(turn);
            p[i] = new double[]{rx * size, (y * Math.cos(tilt) - rz * Math.sin(tilt)) * size, y * Math.sin(tilt) + rz * Math.cos(tilt)};
        }
        int[][] faces = {{0, 1, 3, 2}, {4, 5, 7, 6}, {0, 1, 5, 4}, {2, 3, 7, 6}, {0, 2, 6, 4}, {1, 3, 7, 5}};
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate(centerX, centerY);
        ctx.getMatrices().scale(1f / scale, 1f / scale);
        for (int[] f : faces) face(ctx, new double[][]{p[f[0]], p[f[1]], p[f[2]], p[f[3]]}, fill);
        int thick = (int) Math.max(1, Math.round(width * scale / 2));
        for (int i = 0; i < 8; i++) {
            for (int bit = 1; bit <= 4; bit <<= 1) {
                if ((i & bit) == 0) edge(ctx, p[i], p[i | bit], thick, line);
            }
        }
        ctx.getMatrices().popMatrix();
    }

    /** Scanline fill of a convex quad. */
    private static void face(DrawContext ctx, double[][] q, int color) {
        if (color >>> 24 == 0) return;
        double min = q[0][1], max = q[0][1];
        for (double[] v : q) {
            min = Math.min(min, v[1]);
            max = Math.max(max, v[1]);
        }
        for (int y = (int) Math.floor(min); y < max; y++) {
            double left = Double.MAX_VALUE, right = -Double.MAX_VALUE, at = y + 0.5;
            for (int i = 0; i < 4; i++) {
                double[] a = q[i], b = q[(i + 1) % 4];
                if ((a[1] <= at) == (b[1] <= at)) continue;
                double x = a[0] + (b[0] - a[0]) * (at - a[1]) / (b[1] - a[1]);
                left = Math.min(left, x);
                right = Math.max(right, x);
            }
            if (right > left) ctx.fill((int) Math.round(left), y, (int) Math.round(right), y + 1, color);
        }
    }

    private static void edge(DrawContext ctx, double[] a, double[] b, int thick, int color) {
        double dx = b[0] - a[0], dy = b[1] - a[1];
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate((float) a[0], (float) a[1]);
        ctx.getMatrices().rotate((float) Math.atan2(dy, dx));
        ctx.fill(0, -thick / 2, (int) Math.round(Math.hypot(dx, dy)), -thick / 2 + thick, color);
        ctx.getMatrices().popMatrix();
    }

    private ColorPicker() { }
}
