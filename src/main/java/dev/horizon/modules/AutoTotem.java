package dev.horizon.modules;

import dev.zenoware.module.Category;
import dev.zenoware.module.Module;
import dev.zenoware.module.NumberSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.CloseHandledScreenC2SPacket;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.math.Vec3d;

/**
 * Always keeps a totem in the off hand without a screen. Order: stop the player, make sure they are standing, swap,
 * stay still a moment longer, then give movement back.
 */
public final class AutoTotem extends Module {
    private static boolean locked;

    private final NumberSetting stopTime = addSetting(new NumberSetting("Stop Time", "Ticks to keep standing after the swap (20 = 1 second)", 5.0, 1.0, 20.0, 1.0));
    private Vec3d last;
    private int hold;

    public AutoTotem() {
        super("AutoTotem", "Stops, then puts a totem in the off hand", Category.COMBAT, -1);
    }

    /** True while the player must not move or jump. */
    public static boolean isLocked() {
        return locked;
    }

    @Override
    public void onTick() {
        MinecraftClient mc = MinecraftClient.getInstance();
        ClientPlayerEntity p = mc.player;
        if (p == null || mc.interactionManager == null || mc.getNetworkHandler() == null || !p.isAlive() || p.isSpectator()) {
            reset();
            return;
        }
        Vec3d now = p.getEntityPos();
        // only sideways movement counts: falling cannot be stopped
        boolean still = last != null && Math.hypot(now.x - last.x, now.z - last.z) < 1.0e-3;
        last = now;
        if (hold > 0) {
            if (--hold == 0) locked = false;
            else freeze(p);
            return;
        }
        ScreenHandler handler = p.currentScreenHandler;
        int slot = p.getOffHandStack().isOf(Items.TOTEM_OF_UNDYING) ? -1 : totemSlot(p, handler);
        if (slot < 0) {
            locked = false;
            return;
        }
        boolean wasLocked = locked;
        locked = true;
        freeze(p);
        // swap only once the stopped position has been sent to the server
        if (!wasLocked || !still) return;
        mc.interactionManager.clickSlot(handler.syncId, slot, 40, SlotActionType.SWAP, p);
        // never close something the player has open
        if (mc.currentScreen == null && handler == p.playerScreenHandler) {
            mc.getNetworkHandler().sendPacket(new CloseHandledScreenC2SPacket(handler.syncId));
        }
        hold = stopTime.getValue().intValue();
    }

    private static void freeze(ClientPlayerEntity p) {
        p.setSprinting(false);
        p.setVelocity(0.0, p.getVelocity().y, 0.0);
    }

    private void reset() {
        locked = false;
        hold = 0;
        last = null;
    }

    @Override
    public void onDisable() {
        reset();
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
