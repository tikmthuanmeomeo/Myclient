package dev.zenoware.module;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

public abstract class Setting<T> {
    private final String name;
    private final String description;
    private T value;
    private final T defaultValue;
    private Consumer<T> changeListener;
    private BooleanSupplier visibilityPredicate = () -> true;
    private String displayNameOverride;

    public Setting<T> visibleWhen(BooleanSupplier condition) {
        this.visibilityPredicate = condition;
        return this;
    }

    public boolean isVisible() {
        return this.visibilityPredicate.getAsBoolean();
    }

    public Setting(String text, String text2, T t) {
        this.name = text;
        this.description = text2;
        this.value = t;
        this.defaultValue = t;
    }

    public String getName() {
        return this.name;
    }

    public String getDisplayName() {
        return this.displayNameOverride != null ? this.displayNameOverride : this.name;
    }

    public Setting<T> displayName(String text3) {
        this.displayNameOverride = text3;
        return this;
    }

    public String getDescription() {
        return this.description;
    }

    public T getValue() {
        return this.value;
    }

    public void setValue(T t2) {
        this.value = t2;
        if (this.changeListener != null) {
            this.changeListener.accept(t2);
        }
    }

    public T getDefaultValue() {
        return this.defaultValue;
    }

    public void reset() {
        this.setValue(this.defaultValue);
    }

    public Setting<T> onChanged(Consumer<T> consumer) {
        this.changeListener = consumer;
        return this;
    }

    public abstract String getValueAsString();
}

