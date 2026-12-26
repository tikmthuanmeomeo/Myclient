package dev.horizon.modules;

import dev.zenoware.module.Category;
import dev.zenoware.module.Module;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.CloseHandledScreenC2SPacket;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;

/** Always keeps a totem in the off hand: swaps the moment it is empty, without stopping the player or showing a screen. */
public final class AutoTotem extends Module {
    public AutoTotem() {
        super("AutoTotem", "Always keeps a totem in the off hand", Category.COMBAT, -1);
    }

    @Override
    public void onTick() {
        MinecraftClient mc = MinecraftClient.getInstance();
        ClientPlayerEntity p = mc.player;
        if (p == null || mc.interactionManager == null || mc.getNetworkHandler() == null || !p.isAlive() || p.isSpectator()) return;
        if (p.getOffHandStack().isOf(Items.TOTEM_OF_UNDYING)) return;
        // works with a chest or other container open too: button 40 swaps with the off hand everywhere
        ScreenHandler handler = p.currentScreenHandler;
        int slot = totemSlot(p, handler);
        if (slot < 0) return;
        mc.interactionManager.clickSlot(handler.syncId, slot, 40, SlotActionType.SWAP, p);
        // never close something the player has open
        if (mc.currentScreen == null && handler == p.playerScreenHandler) {
            mc.getNetworkHandler().sendPacket(new CloseHandledScreenC2SPacket(handler.syncId));
        }
    }

    /** A totem in the player's own inventory, as a slot of the open handler, or -1. */
    private static int totemSlot(ClientPlayerEntity p, ScreenHandler handler) {
        for (Slot s : handler.slots) {
            ItemStack stack = s.getStack();
            // main inventory and hotbar only
            if (s.inventory == p.getInventory() && s.getIndex() < 36 && stack.isOf(Items.TOTEM_OF_UNDYING)) return s.id;
        }
        return -1;
    }
}
