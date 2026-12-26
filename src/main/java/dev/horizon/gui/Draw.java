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
        if (on > 0.02f) rounded(c, x - 2, y - 2, x + w + 2, y + h + 2, h / 2 + 2, mulAlpha(onColor, 0.22f * on * alpha));
        rounded(c, x, y, x + w, y + h, h / 2, mulAlpha(lerp(offColor, onColor, on), alpha));
        int k = h - 4;
        int kx = x + 2 + Math.round((w - 4 - k) * on);
        rounded(c, kx, y + 2, kx + k, y + 2 + k, k / 2, mulAlpha(0xFFFFFFFF, alpha));
    }

    private Draw() { }

    /** Horizon mark: white H with an accent crossbar. */
    public static void logo(DrawContext c, int x, int y, int size) {
        int bw = Math.max(2, size / 5);
        int rx = x + size - bw;
        c.fill(x, y, x + bw, y + size, 0xFFFFFFFF);
        c.fill(rx, y, rx + bw, y + size, 0xFFFFFFFF);
        int mid = y + size / 2 - Math.max(1, bw / 2);
        c.fill(x + bw, mid, rx, mid + bw, dev.horizon.Theme.accent());
    }
}
