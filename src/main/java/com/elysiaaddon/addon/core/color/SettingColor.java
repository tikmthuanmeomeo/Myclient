package com.elysiaaddon.addon.core.color;

public class SettingColor extends Color {
    public SettingColor() {
        super();
    }

    public SettingColor(int r, int g, int b) {
        super(r, g, b);
    }

    public SettingColor(int r, int g, int b, int a) {
        super(r, g, b, a);
    }

    public SettingColor(SettingColor other) {
        super(other);
    }

    public SettingColor copy() {
        return new SettingColor(this);
    }
}
