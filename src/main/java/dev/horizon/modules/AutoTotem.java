package dev.horizon.modules;

import dev.zenoware.module.BooleanSetting;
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

    private final NumberSetting stopTime = addSetting(new NumberSetting("Hold Ticks", "Ticks to keep standing after the swap (20 = 1 second)", 1.0, 1.0, 20.0, 1.0));
    private static AutoTotem instance;

    private final BooleanSetting instant = addSetting(new BooleanSetting("Instant", "Swap in the same tick as the stop. Off: wait until the server has seen you standing", true));
    private Vec3d last;
    private boolean still;
    private int hold;

    public AutoTotem() {
        super("AutoTotem", "Stops, then puts a totem in the off hand", Category.COMBAT, -1);
        instance = this;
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
        still = last != null && Math.hypot(now.x - last.x, now.z - last.z) < 1.0e-3;
        last = now;
        if (hold > 0) {
            if (--hold == 0) locked = false;
            else freeze(p);
            return;
        }
        act(mc, p);
    }

    /** The totem just popped: react now instead of waiting for the next tick. */
    public static void onPop() {
        AutoTotem m = instance;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (m == null || !m.isRuntimeActive() || mc.player == null || mc.interactionManager == null || mc.getNetworkHandler() == null) return;
        m.hold = 0;
        m.act(mc, mc.player);
    }

    private void act(MinecraftClient mc, ClientPlayerEntity p) {
        // Offhand is in charge of the off hand while it is on
        if (Offhand.active()) {
            locked = false;
            return;
        }
        ScreenHandler handler = p.currentScreenHandler;
        int slot = p.getOffHandStack().isOf(Items.TOTEM_OF_UNDYING) ? -1 : totemSlot(p, handler);
        if (slot < 0) {
            locked = false;
            return;
        }
        locked = true;
        freeze(p);
        // careful mode: only once the player has not moved since the last tick, so the server already has them standing
        if (!still && !instant.getValue()) return;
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
