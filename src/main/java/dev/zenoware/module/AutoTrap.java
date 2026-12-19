package dev.zenoware.module;

/** Not part of Horizon; Aura only checks whether it is running, which is never. Never registered. */
public final class AutoTrap extends Module {
    public AutoTrap() { super("AutoTrap", "", Category.COMBAT, -1); }
    public static AutoTrap getAutoTrap() { return null; }
}
