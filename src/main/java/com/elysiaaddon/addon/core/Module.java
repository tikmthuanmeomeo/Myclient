package com.elysiaaddon.addon.core;

import com.elysiaaddon.addon.ElysiaClient;
import com.elysiaaddon.addon.core.settings.Settings;
import net.minecraft.client.MinecraftClient;

public abstract class Module {
    public final Category category;
    public final String name;
    public final String description;
    public final Settings settings = new Settings();
    protected final MinecraftClient mc = MinecraftClient.getInstance();

    private boolean active;

    protected Module(Category category, String name, String description) {
        this.category = category;
        this.name = name;
        this.description = description;
    }

    public boolean isActive() {
        return active;
    }

    public void toggle() {
        setActive(!active);
    }

    public void setActive(boolean on) {
        if (on == active) return;
        active = on;
        if (on) {
            ElysiaClient.EVENT_BUS.subscribe(this);
            onActivate();
        } else {
            ElysiaClient.EVENT_BUS.unsubscribe(this);
            onDeactivate();
        }
    }

    public void onActivate() {}

    public void onDeactivate() {}

    public String getInfoString() {
        return null;
    }
}
