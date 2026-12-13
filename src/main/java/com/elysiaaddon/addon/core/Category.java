package com.elysiaaddon.addon.core;

public enum Category {
    MAIN("Main"),
    PVP("PvP"),
    ESP("ESP"),
    VISUAL("Visual");

    public final String title;

    Category(String title) {
        this.title = title;
    }
}
