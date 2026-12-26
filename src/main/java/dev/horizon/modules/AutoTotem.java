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
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.math.Vec3d;

/**
 * Keeps a totem in the off hand without showing any screen. Strict order: freeze movement, make sure the player
 * stands still, swap and close, and only on the next tick give movement back.
 */
public final class AutoTotem extends Module {
    private static final int OFFHAND_SLOT = 45;
    private static boolean locked;

    private final NumberSetting heal = addSetting(new NumberSetting("Heal", "Put a totem in the off hand when health + absorption is at or below this (36 = always)", 36.0, 1.0, 36.0, 1.0));
    private final BooleanSetting instantStop = addSetting(new BooleanSetting("Instant Stop", "Stop dead instead of sliding to a halt. Turn off if a server pulls you back", true));
    private Vec3d last;
    private boolean swapped;

    public AutoTotem() {
        super("AutoTotem", "Stops, then swaps a totem into the off hand", Category.COMBAT, -1);
    }

    /** True while the player must not move or jump. */
    public static boolean isLocked() {
        return locked;
    }

    @Override
    public void onTick() {
        MinecraftClient mc = MinecraftClient.getInstance();
        ClientPlayerEntity p = mc.player;
        if (p == null || mc.interactionManager == null || mc.getNetworkHandler() == null || !p.isAlive()) {
            reset();
            return;
        }
        Vec3d now = p.getEntityPos();
        boolean still = last != null && p.isOnGround() && now.squaredDistanceTo(last) < 1.0e-5;
        last = now;
        // the tick after the swap: movement comes back
        if (swapped) {
            swapped = false;
            locked = false;
            return;
        }
        if (p.currentScreenHandler != p.playerScreenHandler || !needsTotem(p)) {
            locked = false;
            return;
        }
        locked = true;
        if (instantStop.getValue() && p.isOnGround()) p.setVelocity(0.0, p.getVelocity().y, 0.0);
        // already standing (or stopped since last tick): the server has seen that position, swap now
        if (!still) return;
        int slot = nearestTotem(p);
        mc.interactionManager.clickSlot(p.playerScreenHandler.syncId, slot, 40, SlotActionType.SWAP, p);
        mc.getNetworkHandler().sendPacket(new CloseHandledScreenC2SPacket(p.playerScreenHandler.syncId));
        swapped = true;
    }

    private boolean needsTotem(ClientPlayerEntity p) {
        return !p.getOffHandStack().isOf(Items.TOTEM_OF_UNDYING)
            && p.getHealth() + p.getAbsorptionAmount() <= heal.getValue() && nearestTotem(p) >= 0;
    }

    private void reset() {
        locked = false;
        swapped = false;
        last = null;
    }

    @Override
    public void onDisable() {
        reset();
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
