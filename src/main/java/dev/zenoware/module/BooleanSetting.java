package dev.zenoware.module;

import dev.zenoware.module.Setting;

public class BooleanSetting
extends Setting<Boolean> {
    public BooleanSetting(String text, String text2, boolean flag) {
        super(text, text2, flag);
    }

    public void toggle() {
        this.setValue((Boolean)this.getValue() == false);
    }

    @Override
    public String getValueAsString() {
        return (Boolean)this.getValue() != false ? "ON" : "OFF";
    }
}

