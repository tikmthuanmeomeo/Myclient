package dev.zenoware.module;

import net.minecraft.entity.LivingEntity;

/** Horizon does not ship the elytra module; Aura only asks whether it is chasing, so this is always idle. */
public final class ElytraTarget {
    private ElytraTarget() { }
    public static ElytraTarget getElytraTarget() { return null; }
    public boolean isRuntimeActive() { return false; }
    public LivingEntity getTarget() { return null; }
    public boolean isFiringTick() { return false; }
    public boolean isSwitchingFirework() { return false; }
}
