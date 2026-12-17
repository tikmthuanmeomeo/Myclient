package dev.zenoware;

import net.minecraft.client.network.ClientPlayerEntity;

public final class CombatState {
    public static boolean isInWorld(ClientPlayerEntity player) {
        return player != null;
    }
    private CombatState() { }
}
