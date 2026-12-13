package com.elysiaaddon.addon.core.settings;

public class BoolSetting extends Setting<Boolean> {
    private BoolSetting(String name, String description, Boolean def, IVisible visible) {
        super(name, description, def == null ? Boolean.FALSE : def, visible);
    }

    public static class Builder extends SettingBuilder<Builder, Boolean, BoolSetting> {
        @Override
        public BoolSetting build() {
            return new BoolSetting(name, description, defaultValue, visible);
        }
    }
}
