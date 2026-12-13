package com.elysiaaddon.addon.core.settings;

public class DoubleSetting extends Setting<Double> {
    public final double min, max, sliderMin, sliderMax;

    private DoubleSetting(String name, String description, Double def, IVisible visible,
                          double min, double max, double sliderMin, double sliderMax) {
        super(name, description, def == null ? 0.0 : def, visible);
        this.min = min;
        this.max = max;
        this.sliderMin = sliderMin;
        this.sliderMax = sliderMax;
        this.value = sanitize(this.value);
    }

    @Override
    protected Double sanitize(Double v) {
        return Math.max(min, Math.min(max, v));
    }

    public static class Builder extends SettingBuilder<Builder, Double, DoubleSetting> {
        private double min = Double.NEGATIVE_INFINITY, max = Double.POSITIVE_INFINITY;
        private Double sliderMin, sliderMax;

        public Builder min(double min) {
            this.min = min;
            return this;
        }

        public Builder max(double max) {
            this.max = max;
            return this;
        }

        public Builder range(double min, double max) {
            this.min = min;
            this.max = max;
            return this;
        }

        public Builder sliderMin(double v) {
            this.sliderMin = v;
            return this;
        }

        public Builder sliderMax(double v) {
            this.sliderMax = v;
            return this;
        }

        @Override
        public DoubleSetting build() {
            double sMin = sliderMin != null ? sliderMin : (Double.isInfinite(min) ? 0.0 : min);
            double sMax = sliderMax != null ? sliderMax : (Double.isInfinite(max) ? 10.0 : max);
            return new DoubleSetting(name, description, defaultValue, visible, min, max, sMin, sMax);
        }
    }
}
