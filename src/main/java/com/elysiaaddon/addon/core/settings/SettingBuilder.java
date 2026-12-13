package com.elysiaaddon.addon.core.settings;

@SuppressWarnings("unchecked")
public abstract class SettingBuilder<B extends SettingBuilder<B, V, S>, V, S extends Setting<V>> {
    protected String name = "unnamed";
    protected String description = "";
    protected V defaultValue;
    protected IVisible visible;

    public B name(String name) {
        this.name = name;
        return (B) this;
    }

    public B description(String description) {
        this.description = description;
        return (B) this;
    }

    public B defaultValue(Object defaultValue) {
        this.defaultValue = (V) defaultValue;
        return (B) this;
    }

    public B visible(IVisible visible) {
        this.visible = visible;
        return (B) this;
    }

    public abstract S build();
}
