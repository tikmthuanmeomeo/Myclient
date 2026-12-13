package com.elysiaaddon.addon.core.events;

import net.minecraft.entity.Entity;

public class AttackEntityEvent {
    public Entity entity;

    public AttackEntityEvent(Entity entity) {
        this.entity = entity;
    }
}
