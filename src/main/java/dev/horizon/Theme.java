package dev.horizon;

/** Editable colors of the whole client UI. */
public final class Theme {
    public static int accentR = 140, accentG = 100, accentB = 255;
    public static int bgR = 16, bgG = 16, bgB = 24;
    public static int bgAlpha = 235;
    public static boolean rainbow = false;
    public static boolean notifications = true;

    public static int accent() {
        if (rainbow) {
            float h = (System.currentTimeMillis() % 6000L) / 6000f;
            return 0xFF000000 | hsv(h, 0.55f, 1f);
        }
        return 0xFF000000 | (accentR << 16) | (accentG << 8) | accentB;
    }

    public static int accentAlpha(int alpha) {
        return (alpha << 24) | (accent() & 0xFFFFFF);
    }

    public static int panel() { return (bgAlpha << 24) | (bgR << 16) | (bgG << 8) | bgB; }

    public static int shade(int amount) {
        int r = clamp(bgR + amount), g = clamp(bgG + amount), b = clamp(bgB + amount);
        return (Math.min(255, bgAlpha + 10) << 24) | (r << 16) | (g << 8) | b;
    }

    public static int text() { return 0xFFF2F2F7; }
    public static int subText() { return 0xFF9A9AAE; }

    private static int clamp(int v) { return Math.max(0, Math.min(255, v)); }

    public static int hsv(float h, float s, float v) {
        float r = 0, g = 0, b = 0;
        int i = (int) (h * 6f);
        float f = h * 6f - i;
        float p = v * (1 - s), q = v * (1 - f * s), t = v * (1 - (1 - f) * s);
        switch (i % 6) {
            case 0: r = v; g = t; b = p; break;
            case 1: r = q; g = v; b = p; break;
            case 2: r = p; g = v; b = t; break;
            case 3: r = p; g = q; b = v; break;
            case 4: r = t; g = p; b = v; break;
            default: r = v; g = p; b = q; break;
        }
        return ((int) (r * 255) << 16) | ((int) (g * 255) << 8) | (int) (b * 255);
    }

    private Theme() { }
}
