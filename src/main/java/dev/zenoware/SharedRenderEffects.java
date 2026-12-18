package dev.zenoware;

import net.minecraft.entity.LivingEntity;

public final class SharedRenderEffects {
    private static LivingEntity target;
    private static long seenAt;

    public static void setTarget(Object entity) {
        if (entity instanceof LivingEntity living) {
            target = living;
            seenAt = System.currentTimeMillis();
        }
    }

    /** Last entity a combat module aimed at, or null once it is dead, gone or stale. */
    public static LivingEntity getLivingEntity() {
        LivingEntity t = target;
        if (t == null || !t.isAlive() || t.isRemoved() || System.currentTimeMillis() - seenAt > 4000L) return null;
        return t;
    }

    private SharedRenderEffects() { }
}
