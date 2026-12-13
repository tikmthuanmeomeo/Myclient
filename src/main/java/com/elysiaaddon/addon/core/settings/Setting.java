package com.elysiaaddon.addon.core.settings;

public abstract class Setting<T> {
    public final String name;
    public final String description;
    protected T value;
    public final T defaultValue;
    private final IVisible visible;

    protected Setting(String name, String description, T defaultValue, IVisible visible) {
        this.name = name;
        this.description = description;
        this.defaultValue = defaultValue;
        this.value = copyOf(defaultValue);
        this.visible = visible;
    }

    public T get() {
        return value;
    }

    public boolean set(T newValue) {
        this.value = sanitize(newValue);
        return true;
    }

    public void reset() {
        this.value = copyOf(defaultValue);
    }

    public boolean isVisible() {
        return visible == null || visible.isVisible();
    }

    /** Cho phép setting copy giá trị mặc định (vd. màu) để không dùng chung object. */
    protected T copyOf(T v) {
        return v;
    }

    protected T sanitize(T v) {
        return v;
    }
}
