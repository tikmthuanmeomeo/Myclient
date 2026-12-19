package dev.zenoware.module;

/** Not part of Horizon; HotbarSwapSession only asks whether it is active. Never registered. */
public final class LungeSwap extends Module {
    public LungeSwap() { super("LungeSwap", "", Category.COMBAT, -1); }
    public boolean isActive() { return false; }
}
