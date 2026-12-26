package dev.horizon.modules;

import dev.zenoware.module.Category;
import dev.zenoware.module.Module;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;

/** Throws one ender pearl where you look, then switches itself off. */
public final class KeyPearl extends Module {
    public KeyPearl() {
        super("Key Pearl", "Throws a pearl and turns off", Category.COMBAT, -1);
    }

    @Override
    public void onTick() {
        MinecraftClient mc = MinecraftClient.getInstance();
        ClientPlayerEntity p = mc.player;
        if (p == null || mc.interactionManager == null || mc.currentScreen instanceof net.minecraft.client.gui.screen.ingame.HandledScreen<?>) return;
        throwPearl(mc, p);
        toggle();
    }

    private void throwPearl(MinecraftClient mc, ClientPlayerEntity p) {
        if (p.getOffHandStack().isOf(Items.ENDER_PEARL)) {
            use(mc, p, Hand.OFF_HAND);
            return;
        }
        PlayerInventory inv = p.getInventory();
        int old = inv.getSelectedSlot();
        for (int i = 0; i < 36; i++) {
            ItemStack stack = inv.getStack(i);
            if (!stack.isOf(Items.ENDER_PEARL)) continue;
            if (p.getItemCooldownManager().isCoolingDown(stack)) return;
            if (i < 9) {
                inv.setSelectedSlot(i);
                use(mc, p, Hand.MAIN_HAND);
                inv.setSelectedSlot(old);
            } else if (p.currentScreenHandler == p.playerScreenHandler) {
                // borrow the current hotbar slot for one throw
                int sync = p.playerScreenHandler.syncId;
                mc.interactionManager.clickSlot(sync, i, old, SlotActionType.SWAP, p);
                use(mc, p, Hand.MAIN_HAND);
                mc.interactionManager.clickSlot(sync, i, old, SlotActionType.SWAP, p);
            }
            return;
        }
        p.sendMessage(Text.literal("Key Pearl: no ender pearl"), true);
    }

    private static void use(MinecraftClient mc, ClientPlayerEntity p, Hand hand) {
        mc.interactionManager.interactItem(p, hand);
        p.swingHand(hand);
    }
}
