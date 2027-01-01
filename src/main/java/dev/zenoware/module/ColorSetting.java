package dev.zenoware.module;

import java.awt.Color;

/** An ARGB colour picked with a saturation square, a hue bar and an opacity bar. */
public final class ColorSetting extends Setting<Integer> {
    // kept separately so the hue is not lost when the colour goes grey or black
    private float hue, saturation, brightness;
    private int alpha;

    public ColorSetting(String name, String description, int argb) {
        super(name, description, argb);
        read(argb);
    }

    private void read(int argb) {
        float[] hsb = Color.RGBtoHSB(argb >> 16 & 255, argb >> 8 & 255, argb & 255, null);
        hue = hsb[0];
        saturation = hsb[1];
        brightness = hsb[2];
        alpha = argb >>> 24;
    }

    @Override
    public void setValue(Integer argb) {
        read(argb);
        super.setValue(argb);
    }

    private void store() {
        super.setValue(alpha << 24 | Color.HSBtoRGB(hue, saturation, brightness) & 0xFFFFFF);
    }

    public float hue() { return hue; }
    public float saturation() { return saturation; }
    public float brightness() { return brightness; }
    public int alpha() { return alpha; }

    private static float unit(double v) {
        return (float) Math.max(0.0, Math.min(1.0, v));
    }

    public void pick(double saturation, double brightness) {
        this.saturation = unit(saturation);
        this.brightness = unit(brightness);
        store();
    }

    public void pickHue(double hue) {
        // 1.0 would wrap to the same colour as 0 and jump the marker back
        this.hue = Math.min(0.999f, unit(hue));
        store();
    }

    public void pickAlpha(double alpha) {
        this.alpha = Math.round(unit(alpha) * 255f);
        store();
    }

    @Override
    public String getValueAsString() {
        return String.format("#%08X", getValue());
    }

    /** Reads what getValueAsString wrote; anything else is ignored. */
    public void parse(String text) {
        if (text.length() != 9 || text.charAt(0) != '#') return;
        try {
            setValue((int) Long.parseLong(text.substring(1), 16));
        } catch (NumberFormatException ignored) {
        }
    }
}
