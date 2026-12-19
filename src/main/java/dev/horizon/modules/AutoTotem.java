package dev.horizon.modules;

import dev.zenoware.module.Category;
import dev.zenoware.module.Module;
import dev.zenoware.module.NumberSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.CloseHandledScreenC2SPacket;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;

/** Keeps a totem in the off hand: silent inventory swap (no screen) plus a short movement lock, like a real inventory open. */
public final class AutoTotem extends Module {
    private static final int OFFHAND_SLOT = 45;
    private static int lockTicks;

    private final NumberSetting heal = addSetting(new NumberSetting("Heal", "Put a totem in the off hand when health + absorption is at or below this (36 = always)", 36.0, 1.0, 36.0, 1.0));
    private int cooldown;

    public AutoTotem() {
        super("AutoTotem", "Silently swaps a totem into the off hand", Category.COMBAT, -1);
    }

    /** True for each of the 3 ticks after a swap; the player tick hook blanks movement and jumping while it is true. */
    /** True while AutoTotem is in the middle of a swap, so other modules should not touch the hotbar. */
    public static boolean isActive() {
        return lockTicks > 0;
    }

    public static boolean consumeLock() {
        if (lockTicks <= 0) return false;
        lockTicks--;
        return true;
    }

    @Override
    public void onTick() {
        if (cooldown > 0) {
            cooldown--;
            return;
        }
        MinecraftClient mc = MinecraftClient.getInstance();
        ClientPlayerEntity p = mc.player;
        if (p == null || mc.interactionManager == null || mc.getNetworkHandler() == null || !p.isAlive()) return;
        if (mc.currentScreen instanceof HandledScreen<?> || p.currentScreenHandler != p.playerScreenHandler) return;
        if (p.getOffHandStack().isOf(Items.TOTEM_OF_UNDYING)) return;
        if (p.getHealth() + p.getAbsorptionAmount() > heal.getValue()) return;

        int slot = nearestTotem(p);
        if (slot < 0) return;
        lockTicks = 3;
        cooldown = 4;
        mc.interactionManager.clickSlot(p.playerScreenHandler.syncId, slot, 40, SlotActionType.SWAP, p);
        mc.getNetworkHandler().sendPacket(new CloseHandledScreenC2SPacket(p.playerScreenHandler.syncId));
    }

    @Override
    public void onDisable() {
        cooldown = 0;
    }

    /** Totem slot closest to the off-hand slot on the inventory screen, or -1. */
    private static int nearestTotem(ClientPlayerEntity p) {
        Slot off = p.playerScreenHandler.getSlot(OFFHAND_SLOT);
        int best = -1;
        double bestDist = Double.MAX_VALUE;
        for (int i = 9; i <= 44; i++) {
            Slot s = p.playerScreenHandler.getSlot(i);
            ItemStack st = s.getStack();
            if (!st.isOf(Items.TOTEM_OF_UNDYING)) continue;
            double d = Math.pow(s.x - off.x, 2) + Math.pow(s.y - off.y, 2);
            if (d < bestDist) {
                bestDist = d;
                best = i;
            }
        }
        return best;
    }
}
