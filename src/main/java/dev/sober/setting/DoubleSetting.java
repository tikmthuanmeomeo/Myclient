package dev.sober.setting;

/**
 * Slider with one decimal (step 0.1). It extends IntSetting so the Sober GUI draws it as a slider;
 * the stored value is the number times ten, and display() shows it as a decimal.
 */
public class DoubleSetting extends IntSetting {
    public DoubleSetting(String name, String description, double defaultValue, double min, double max) {
        super(name, description, (int) Math.round(defaultValue * 10.0), (int) Math.round(min * 10.0), (int) Math.round(max * 10.0));
    }

    public double getDouble() {
        return this.get() / 10.0;
    }

    @Override
    public String display() {
        int v = this.get();
        return (v / 10) + "." + Math.abs(v % 10);
    }
}
