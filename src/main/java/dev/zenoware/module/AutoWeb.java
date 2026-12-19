package dev.zenoware.module;

/** Not part of Horizon; Aura only checks whether it is running, which is never. Never registered. */
public final class AutoWeb extends Module {
    public AutoWeb() { super("AutoWeb", "", Category.COMBAT, -1); }
    public static AutoWeb getAutoWeb() { return null; }
}
