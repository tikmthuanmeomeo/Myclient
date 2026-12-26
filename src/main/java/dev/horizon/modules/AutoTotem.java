package dev.horizon.modules;

import dev.zenoware.module.Category;
import dev.zenoware.module.ModeSetting;
import dev.zenoware.module.Module;
import dev.zenoware.module.NumberSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.util.InputUtil;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.CloseHandledScreenC2SPacket;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.math.Vec3d;

/**
 * Keeps a totem in the off hand. Strict order: freeze movement, wait until the player really stands still, then swap,
 * and only afterwards give movement back.
 */
public final class AutoTotem extends Module {
    private static final int OFFHAND_SLOT = 45;
    private static final String INVENTORY = "Inventory";
    private static boolean locked;

    private enum Stage { IDLE, STOPPING, OPEN, POINT, SWAP, CLOSE, RELEASE }

    private final ModeSetting mode = addSetting(new ModeSetting("Mode", "Inventory: open it, point at the totem, press F. Silent: no screen", INVENTORY, INVENTORY, "Silent"));
    private final NumberSetting heal = addSetting(new NumberSetting("Heal", "Put a totem in the off hand when health + absorption is at or below this (36 = always)", 36.0, 1.0, 36.0, 1.0));
    private Stage stage = Stage.IDLE;
    private InventoryScreen opened;
    private Vec3d last;
    private int still, wait, slot;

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
            reset(mc);
            return;
        }
        if (wait > 0) {
            wait--;
            return;
        }
        // the user opened something else in the middle: give up cleanly
        if (stage != Stage.IDLE && mc.currentScreen != null && mc.currentScreen != opened) {
            reset(mc);
            return;
        }
        switch (stage) {
            case IDLE -> {
                if (mc.currentScreen != null || p.currentScreenHandler != p.playerScreenHandler || !needsTotem(p)) return;
                locked = true;
                last = null;
                still = 0;
                stage = Stage.STOPPING;
            }
            case STOPPING -> {
                Vec3d now = p.getEntityPos();
                boolean stopped = last != null && p.isOnGround() && now.squaredDistanceTo(last) < 1.0e-5;
                last = now;
                still = stopped ? still + 1 : 0;
                // two quiet ticks in a row, so the server has seen us standing too
                if (still < 2) return;
                slot = needsTotem(p) ? nearestTotem(p) : -1;
                if (slot < 0) stage = Stage.RELEASE;
                else stage = mode.is(INVENTORY) ? Stage.OPEN : Stage.SWAP;
            }
            case OPEN -> {
                opened = new InventoryScreen(p);
                mc.setScreen(opened);
                wait = 1;
                stage = Stage.POINT;
            }
            case POINT -> {
                if (mc.currentScreen != opened) {
                    reset(mc);
                    return;
                }
                pointAt(mc, p.playerScreenHandler.getSlot(slot));
                wait = 2;
                stage = Stage.SWAP;
            }
            case SWAP -> {
                // exactly what pressing F over that slot does
                if (p.playerScreenHandler.getSlot(slot).getStack().isOf(Items.TOTEM_OF_UNDYING)) {
                    mc.interactionManager.clickSlot(p.playerScreenHandler.syncId, slot, 40, SlotActionType.SWAP, p);
                }
                if (opened == null) mc.getNetworkHandler().sendPacket(new CloseHandledScreenC2SPacket(p.playerScreenHandler.syncId));
                wait = 1;
                stage = Stage.CLOSE;
            }
            case CLOSE -> {
                closeOwn(mc);
                wait = 1;
                stage = Stage.RELEASE;
            }
            case RELEASE -> {
                locked = false;
                stage = Stage.IDLE;
                wait = 2;
            }
        }
    }

    private boolean needsTotem(ClientPlayerEntity p) {
        return !p.getOffHandStack().isOf(Items.TOTEM_OF_UNDYING)
            && p.getHealth() + p.getAbsorptionAmount() <= heal.getValue() && nearestTotem(p) >= 0;
    }

    private static void pointAt(MinecraftClient mc, Slot s) {
        // the survival inventory is 176x166, centred
        double scale = mc.getWindow().getScaleFactor();
        double left = (mc.getWindow().getScaledWidth() - 176) / 2.0, top = (mc.getWindow().getScaledHeight() - 166) / 2.0;
        InputUtil.setCursorParameters(mc.getWindow(), InputUtil.GLFW_CURSOR_NORMAL, (left + s.x + 8) * scale, (top + s.y + 8) * scale);
    }

    private void closeOwn(MinecraftClient mc) {
        if (opened != null && mc.currentScreen == opened && mc.player != null) mc.player.closeHandledScreen();
        opened = null;
    }

    private void reset(MinecraftClient mc) {
        closeOwn(mc);
        locked = false;
        stage = Stage.IDLE;
        wait = 0;
    }

    @Override
    public void onDisable() {
        reset(MinecraftClient.getInstance());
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
