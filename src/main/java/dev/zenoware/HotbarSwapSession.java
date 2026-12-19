package dev.zenoware;

import dev.zenoware.CombatState;
import dev.zenoware.HotbarSlotLock;
import dev.zenoware.Zenoware;
import dev.zenoware.module.AutoTotem;
import dev.zenoware.module.LungeSwap;
import dev.zenoware.module.Module;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;

public final class HotbarSwapSession {
    private static HotbarSwapSession hotbarSwapSession;
    private final Module module;
    private final HotbarSlotLock hotbarSlotLock = new HotbarSlotLock();
    private ClientPlayerEntity clientPlayerEntity;
    private Object x;

    public HotbarSwapSession(Module module2) {
        this.module = module2;
    }

    public boolean isActive() {
        return this.hotbarSlotLock.isLocked();
    }

    public boolean isSwapped() {
        return this.isActive() && this.isPlayerValid() && hotbarSwapSession == this && this.hotbarSlotLock.isLockedSlot(this.clientPlayerEntity.getInventory().getSelectedSlot());
    }

    public static boolean isAvailable(Module module3) {
        if (hotbarSwapSession != null && !hotbarSwapSession.isPlayerValid()) {
            hotbarSwapSession.release();
        }
        if (!(hotbarSwapSession != null && HotbarSwapSession.hotbarSwapSession.module != module3 || AutoTotem.isActive())) {
            Zenoware zenoware = Zenoware.getInstance();
            LungeSwap lungeSwap = zenoware != null && zenoware.getModuleManager() != null ? zenoware.getModuleManager().get(LungeSwap.class) : null;
            return lungeSwap == null || lungeSwap == module3 || !lungeSwap.isActive();
        }
        return false;
    }

    public boolean swapTo(ClientPlayerEntity player2, int i) {
        if (i >= 0 && i < 9 && player2 != null && HotbarSwapSession.isAvailable(this.module)) {
            MinecraftClient client2 = MinecraftClient.getInstance();
            if (player2 == client2.player && player2.getEntityWorld() == client2.world) {
                int i2;
                if (this.isActive() && !this.isPlayerValid()) {
                    this.release();
                }
                if ((i2 = player2.getInventory().getSelectedSlot()) == i && !this.isActive()) {
                    return true;
                }
                this.hotbarSlotLock.lock(i2, i);
                this.clientPlayerEntity = player2;
                this.x = client2.world;
                hotbarSwapSession = this;
                player2.getInventory().setSelectedSlot(i);
                return true;
            }
            return false;
        }
        return false;
    }

    public void tick(MinecraftClient client3, boolean flag) {
        if (this.isActive()) {
            if (!this.isPlayerValid()) {
                this.release();
            } else if (AutoTotem.isActive()) {
                if (hotbarSwapSession == this) {
                    hotbarSwapSession = null;
                }
            } else if (client3.currentScreen == null && !CombatState.isInWorld(this.clientPlayerEntity)) {
                this.restore(client3, flag);
            }
        }
    }

    public void restore(MinecraftClient client4, boolean flag2) {
        boolean flag3 = this.isPlayerValid();
        int i3 = this.hotbarSlotLock.restore(flag3 ? this.clientPlayerEntity.getInventory().getSelectedSlot() : -1, flag2 && flag3);
        if (i3 >= 0) {
            this.clientPlayerEntity.getInventory().setSelectedSlot(i3);
        }
        this.release();
    }

    private boolean isPlayerValid() {
        MinecraftClient client5 = MinecraftClient.getInstance();
        return this.clientPlayerEntity != null && this.clientPlayerEntity == client5.player && this.x == client5.world && this.clientPlayerEntity.isAlive();
    }

    private void release() {
        if (hotbarSwapSession == this) {
            hotbarSwapSession = null;
        }
        this.hotbarSlotLock.reset();
        this.clientPlayerEntity = null;
        this.x = null;
    }
}

