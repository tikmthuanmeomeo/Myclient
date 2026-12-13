package com.elysiaaddon.addon.core.settings;

public class IntSetting extends Setting<Integer> {
    public final int min, max, sliderMin, sliderMax;

    private IntSetting(String name, String description, Integer def, IVisible visible,
                       int min, int max, int sliderMin, int sliderMax) {
        super(name, description, def == null ? 0 : def, visible);
        this.min = min;
        this.max = max;
        this.sliderMin = sliderMin;
        this.sliderMax = sliderMax;
        this.value = sanitize(this.value);
    }

    @Override
    protected Integer sanitize(Integer v) {
        return Math.max(min, Math.min(max, v));
    }

    public static class Builder extends SettingBuilder<Builder, Integer, IntSetting> {
        private int min = Integer.MIN_VALUE, max = Integer.MAX_VALUE;
        private Integer sliderMin, sliderMax;

        public Builder min(int min) {
            this.min = min;
            return this;
        }

        public Builder max(int max) {
            this.max = max;
            return this;
        }

        public Builder range(int min, int max) {
            this.min = min;
            this.max = max;
            return this;
        }

        public Builder sliderMin(int v) {
            this.sliderMin = v;
            return this;
        }

        public Builder sliderMax(int v) {
            this.sliderMax = v;
            return this;
        }

        @Override
        public IntSetting build() {
            int sMin = sliderMin != null ? sliderMin : (min == Integer.MIN_VALUE ? 0 : min);
            int sMax = sliderMax != null ? sliderMax : (max == Integer.MAX_VALUE ? 10 : max);
            return new IntSetting(name, description, defaultValue, visible, min, max, sMin, sMax);
        }
    }
}
