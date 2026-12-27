package dev.horizon.gui;

import net.minecraft.client.gui.DrawContext;

public final class Draw {
    public static void rrect(DrawContext c, int x1, int y1, int x2, int y2, int color) {
        if (x2 - x1 < 5 || y2 - y1 < 5) {
            c.fill(x1, y1, x2, y2, color);
            return;
        }
        c.fill(x1 + 2, y1, x2 - 2, y2, color);
        c.fill(x1, y1 + 2, x2, y2 - 2, color);
        c.fill(x1 + 1, y1 + 1, x2 - 1, y2 - 1, color);
    }


    public static int lerp(int a, int b, float t) {
        t = Math.max(0f, Math.min(1f, t));
        int out = 0;
        for (int shift = 24; shift >= 0; shift -= 8) {
            int ca = (a >>> shift) & 0xFF, cb = (b >>> shift) & 0xFF;
            out |= Math.round(ca + (cb - ca) * t) << shift;
        }
        return out;
    }

    /** Multiplies the alpha of an ARGB colour. */
    public static int mulAlpha(int color, float alpha) {
        int a = Math.round(((color >>> 24) & 0xFF) * Math.max(0f, Math.min(1f, alpha)));
        return a << 24 | (color & 0xFFFFFF);
    }

    private static int capInset(int r, int i) {
        double d = r - i - 0.5;
        return r - (int) Math.round(Math.sqrt(Math.max(0.0, r * r - d * d)));
    }

    /** Rectangle with real circular corners. */
    public static void rounded(DrawContext c, int x1, int y1, int x2, int y2, int r, int color) {
        int w = x2 - x1, h = y2 - y1;
        if (w <= 0 || h <= 0) return;
        r = Math.min(r, Math.min(w, h) / 2);
        if (r <= 0) {
            c.fill(x1, y1, x2, y2, color);
            return;
        }
        c.fill(x1, y1 + r, x2, y2 - r, color);
        for (int i = 0; i < r; i++) {
            int inset = capInset(r, i);
            c.fill(x1 + inset, y1 + i, x2 - inset, y1 + i + 1, color);
            c.fill(x1 + inset, y2 - 1 - i, x2 - inset, y2 - i, color);
        }
    }

    /** Rounded bar filled with a left-to-right gradient (used for health bars). */
    public static void roundedGradientH(DrawContext c, int x1, int y1, int x2, int y2, int r, int left, int right) {
        int w = x2 - x1;
        if (w <= 0 || y2 <= y1) return;
        r = Math.min(r, Math.min(w, y2 - y1) / 2);
        for (int x = x1; x < x2; x++) {
            int dl = x - x1, dr = x2 - 1 - x;
            int inset = dl < r ? capInset(r, dl) : dr < r ? capInset(r, dr) : 0;
            c.fill(x, y1 + inset, x + 1, y2 - inset, lerp(left, right, w <= 1 ? 0f : dl / (float) (w - 1)));
        }
    }

    /** Animated switch: on = 0..1 slides the knob and fades in the accent colour and a soft glow. */
    public static void pill(DrawContext c, int x, int y, int w, int h, float on, int onColor, int offColor) {
        pill(c, x, y, w, h, on, onColor, offColor, 1f);
    }

    public static void pill(DrawContext c, int x, int y, int w, int h, float on, int onColor, int offColor, float alpha) {
        on = Math.max(0f, Math.min(1f, on));
        // draw in real screen pixels so the ends and the knob are round, not stair steps
        int scale = Math.max(1, (int) net.minecraft.client.MinecraftClient.getInstance().getWindow().getScaleFactor());
        c.getMatrices().pushMatrix();
        c.getMatrices().translate(x, y);
        c.getMatrices().scale(1f / scale, 1f / scale);
        int pw = w * scale, ph = h * scale;
        capsule(c, 0, 0, pw, ph, mulAlpha(lerp(offColor, onColor, on), alpha));
        int gap = Math.max(2, Math.round(ph * 0.12f));
        int knob = ph - gap * 2;
        int kx = gap + Math.round((pw - gap * 2 - knob) * on);
        capsule(c, kx, gap, knob, knob, mulAlpha(0xFFFFFFFF, alpha));
        c.getMatrices().popMatrix();
    }

    /** A shape with fully round ends (a circle when w == h), edges smoothed per pixel row. */
    private static void capsule(DrawContext c, int x, int y, int w, int h, int color) {
        double r = h / 2.0;
        for (int row = 0; row < h; row++) {
            double dy = row + 0.5 - r;
            double inset = r - Math.sqrt(Math.max(0.0, r * r - dy * dy));
            int full = (int) Math.ceil(inset);
            float partial = (float) (full - inset);
            c.fill(x + full, y + row, x + w - full, y + row + 1, color);
            if (partial > 0.02f && full > 0) {
                int soft = mulAlpha(color, partial);
                c.fill(x + full - 1, y + row, x + full, y + row + 1, soft);
                c.fill(x + w - full, y + row, x + w - full + 1, y + row + 1, soft);
            }
        }
    }

    private Draw() { }
}
