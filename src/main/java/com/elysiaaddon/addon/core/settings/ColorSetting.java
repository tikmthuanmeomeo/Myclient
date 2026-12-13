package com.elysiaaddon.addon.core.settings;

import com.elysiaaddon.addon.core.color.SettingColor;

public class ColorSetting extends Setting<SettingColor> {
    private ColorSetting(String name, String description, SettingColor def, IVisible visible) {
        super(name, description, def == null ? new SettingColor(255, 255, 255, 255) : def, visible);
    }

    @Override
    protected SettingColor copyOf(SettingColor v) {
        return new SettingColor(v);
    }

    @Override
    protected SettingColor sanitize(SettingColor v) {
        return new SettingColor(
            Math.max(0, Math.min(255, v.r)), Math.max(0, Math.min(255, v.g)),
            Math.max(0, Math.min(255, v.b)), Math.max(0, Math.min(255, v.a)));
    }

    public static class Builder extends SettingBuilder<Builder, SettingColor, ColorSetting> {
        @Override
        public ColorSetting build() {
            return new ColorSetting(name, description, defaultValue, visible);
        }
    }
}
