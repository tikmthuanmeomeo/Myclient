package com.elysiaaddon.addon.core.settings;

@SuppressWarnings({"unchecked", "rawtypes"})
public class EnumSetting<T extends Enum<T>> extends Setting<T> {
    public final T[] values;

    private EnumSetting(String name, String description, T def, IVisible visible) {
        super(name, description, def, visible);
        this.values = (T[]) def.getDeclaringClass().getEnumConstants();
    }

    public void cycle(int dir) {
        int i = value.ordinal() + dir;
        int n = values.length;
        this.value = values[((i % n) + n) % n];
    }

    public static class Builder<T extends Enum<T>> extends SettingBuilder<Builder<T>, T, EnumSetting<T>> {
        @Override
        public EnumSetting<T> build() {
            return new EnumSetting<>(name, description, defaultValue, visible);
        }
    }
}
