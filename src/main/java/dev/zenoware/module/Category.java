package dev.zenoware.module;

public enum Category {
    COMBAT("Combat"),
    VISUAL("Visual"),
    BASEFINDER("Base Finder"),
    PLAYER("Player"),
    MOVEMENT("Movement"),
    HUD("HUD"),
    SKIN("Skin");

    public final String displayName;

    Category(String displayName) {
        this.displayName = displayName;
    }
}
