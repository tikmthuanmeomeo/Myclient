package dev.zenoware.module;

import dev.zenoware.module.Setting;
import java.math.BigDecimal;
import java.util.Locale;
import java.util.Objects;

public class NumberSetting
extends Setting<Double> {
    private final double minValue;
    private final double maxValue;
    private final double step;
    private NumberSetting y;
    private NumberSetting numberSetting;
    private String text;

    public NumberSetting(String text2, String text3, double d, double d2, double d3, double d4) {
        super(text2, text3, d);
        this.minValue = d2;
        this.maxValue = d3;
        this.step = d4;
    }

    public void setClampedValue(Double doubleValue2) {
        if (doubleValue2 == null || !Double.isFinite(doubleValue2)) {
            throw new IllegalArgumentException("Non-finite number");
        }
        doubleValue2 = Math.max(this.minValue, Math.min(this.maxValue, doubleValue2));
        doubleValue2 = this.minValue + (double)Math.round((doubleValue2 - this.minValue) / this.step) * this.step;
        doubleValue2 = (double)Math.round(doubleValue2 * 1000.0) / 1000.0;
        super.setValue(Math.clamp(doubleValue2, this.minValue, this.maxValue));
    }

    public NumberSetting linkRange(NumberSetting numberSetting2) {
        if (numberSetting2 != this && numberSetting2.minValue == this.minValue && numberSetting2.maxValue == this.maxValue && numberSetting2.step == this.step) {
            this.y = numberSetting2;
            numberSetting2.numberSetting = this;
            return this;
        }
        throw new IllegalArgumentException("Range bounds must share limits and step");
    }

    public NumberSetting getY() {
        return this.y;
    }

    public boolean isRange() {
        return this.numberSetting != null;
    }

    public NumberSetting withSuffix(String text4) {
        this.text = Objects.requireNonNull(text4);
        return this;
    }

    public boolean hasSuffix() {
        return this.text != null;
    }

    public String getSuffix() {
        return this.text;
    }

    private String formatValue(double d) {
        return String.format(Locale.US, "%." + this.decimals() + "f", d);
    }

    private int decimals() {
        if (this.step >= 1.0) {
            return 0;
        }
        if (this.step >= 0.1) {
            return 1;
        }
        return this.step >= 0.01 ? 2 : 3;
    }

    public String valueLabel() {
        if (this.y != null) {
            return this.formatValue((Double)this.getValue()) + " - " + this.formatValue((Double)this.y.getValue());
        }
        return this.text != null ? this.formatValue((Double)this.getValue()) + this.text : this.getValueAsString();
    }

    public String rangeLabel() {
        if (this.y != null) {
            return this.formatValue(this.maxValue) + " - " + this.formatValue(this.maxValue);
        }
        return this.text != null ? this.formatValue(this.maxValue) + this.text : this.getValueAsString();
    }

    public double getMin() {
        return this.minValue;
    }

    public double getMax() {
        return this.maxValue;
    }

    public double getStep() {
        return this.step;
    }

    public double getNormalizedValue() {
        return ((Double)this.getValue() - this.minValue) / (this.maxValue - this.minValue);
    }

    public void setNormalizedValue(double d5) {
        this.setClampedValue(this.minValue + (this.maxValue - this.minValue) * Math.max(0.0, Math.min(1.0, d5)));
    }

    public String getEditValueAsString() {
        return BigDecimal.valueOf((Double)this.getValue()).stripTrailingZeros().toPlainString();
    }

    public void setFromEditString(String text5) {
        double d6 = Double.parseDouble(text5);
        if (Double.compare(d6, (Double)this.getValue()) != 0) {
            this.setClampedValue(d6);
        }
    }

    @Override
    public String getValueAsString() {
        return this.step >= 1.0 ? String.valueOf((int)((Double)this.getValue()).doubleValue()) : this.formatValue((Double)this.getValue());
    }
}

