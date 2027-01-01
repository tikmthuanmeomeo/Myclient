package dev.horizon.modules;

import dev.zenoware.ExplosionDamage;
import dev.zenoware.module.BooleanSetting;
import dev.zenoware.module.Category;
import dev.zenoware.module.ModeSetting;
import dev.zenoware.module.Module;
import dev.zenoware.module.NumberSetting;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.GenericContainerScreen;
import net.minecraft.client.gui.screen.ingame.ShulkerBoxScreen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

/** Keeps the right item in the off hand, following Zio's Offhand. While it is on, AutoTotem stays out of the way. */
public final class Offhand extends Module {
    private static Offhand instance;

    private final ModeSetting item = addSetting(new ModeSetting("Item", "What to hold when you are safe", "Totem", "Totem", "Crystal", "Gapple"));
    private final NumberSetting delay = addSetting(new NumberSetting("Delay ms", "Time between swaps without direct swap", 25.0, 0.0, 500.0, 5.0));
    private final NumberSetting health = addSetting(new NumberSetting("Health", "Totem at or below this health", 16.0, 0.0, 36.0, 0.5));
    private final BooleanSetting lethal = addSetting(new BooleanSetting("Lethal", "Totem when a crystal or a fall could kill you", true));
    private final BooleanSetting elytra = addSetting(new BooleanSetting("Elytra", "Totem while wearing an elytra", true));
    private final BooleanSetting direct = addSetting(new BooleanSetting("1.17+", "Swap in one click", true));
    private final BooleanSetting containers = addSetting(new BooleanSetting("Containers", "Also while a chest or shulker is open", true));
    private final BooleanSetting gappleBind = addSetting(new BooleanSetting("GappleBind", "Hold right click with a weapon to eat a gapple from the off hand", true));
    private final NumberSetting safe = addSetting(new NumberSetting("Safe", "GappleBind only above this health", 4.0, 0.0, 36.0, 0.5));
    private final NumberSetting safeInBlocks = addSetting(new NumberSetting("SafeInBlocks", "Lower limit while surrounded, 0 = off", 0.0, 0.0, 36.0, 0.5));
    private final BooleanSetting axe = addSetting(new BooleanSetting("Axe", "GappleBind with an axe", true));
    private final BooleanSetting pickaxe = addSetting(new BooleanSetting("Pickaxe", "GappleBind with a pickaxe", true));
    private final BooleanSetting crystals = addSetting(new BooleanSetting("Crystals", "GappleBind while holding crystals", false));
    private final BooleanSetting totems = addSetting(new BooleanSetting("Totems", "GappleBind while holding a totem", false));
    private final BooleanSetting crapple = addSetting(new BooleanSetting("Crapple", "Use golden apples instead of enchanted ones", true));
    private long lastSwap;

    public Offhand() {
        super("Offhand", "Manages your off hand", Category.COMBAT, -1);
        instance = this;
        for (var s : new dev.zenoware.module.Setting<?>[]{safe, safeInBlocks, axe, pickaxe, crystals, totems, crapple}) s.visibleWhen(gappleBind::getValue);
    }

    public static boolean active() {
        return instance != null && instance.isRuntimeActive();
    }

    @Override
    public void onTick() {
        update();
    }

    /** The totem popped: put the next one in at once. */
    public static void onPop() {
        if (active()) instance.update();
    }

    private void update() {
        MinecraftClient mc = MinecraftClient.getInstance();
        ClientPlayerEntity p = mc.player;
        if (p == null || mc.world == null || mc.interactionManager == null || !p.isAlive() || p.isSpectator()) return;
        if (!containers.getValue() && (mc.currentScreen instanceof GenericContainerScreen || mc.currentScreen instanceof ShulkerBoxScreen)) return;
        Item want = choose(mc, p);
        if (p.getOffHandStack().isOf(want)) return;
        ScreenHandler handler = p.currentScreenHandler;
        if (!handler.getCursorStack().isEmpty()) return;
        int slot = find(p, handler, want);
        if (slot < 0) return;
        if (direct.getValue()) {
            mc.interactionManager.clickSlot(handler.syncId, slot, 40, SlotActionType.SWAP, p);
        } else {
            if (handler != p.playerScreenHandler || System.currentTimeMillis() - lastSwap < delay.getValue()) return;
            mc.interactionManager.clickSlot(handler.syncId, slot, 0, SlotActionType.PICKUP, p);
            mc.interactionManager.clickSlot(handler.syncId, 45, 0, SlotActionType.PICKUP, p);
            mc.interactionManager.clickSlot(handler.syncId, slot, 0, SlotActionType.PICKUP, p);
        }
        lastSwap = System.currentTimeMillis();
        // still holding right click on food: start eating the new one
        if (mc.options.useKey.isPressed() && p.getOffHandStack().get(DataComponentTypes.FOOD) != null && mc.currentScreen == null) {
            mc.interactionManager.interactItem(p, Hand.OFF_HAND);
        }
    }

    private static int find(ClientPlayerEntity p, ScreenHandler handler, Item want) {
        for (Slot s : handler.slots) {
            if (s.inventory == p.getInventory() && s.getIndex() < 36 && s.getStack().isOf(want)) return s.id;
        }
        return -1;
    }

    private static boolean has(ClientPlayerEntity p, Item want) {
        return p.getOffHandStack().isOf(want) || find(p, p.currentScreenHandler, want) >= 0;
    }

    private Item gapple() {
        return crapple.getValue() ? Items.GOLDEN_APPLE : Items.ENCHANTED_GOLDEN_APPLE;
    }

    private Item configured() {
        return item.is("Crystal") ? Items.END_CRYSTAL : item.is("Gapple") ? gapple() : Items.TOTEM_OF_UNDYING;
    }

    private Item choose(MinecraftClient mc, ClientPlayerEntity p) {
        boolean totem = has(p, Items.TOTEM_OF_UNDYING);
        float hp = p.getHealth() + p.getAbsorptionAmount();
        if (totem && lethal.getValue() && inDanger(mc, p, hp)) return Items.TOTEM_OF_UNDYING;
        Item choice = Items.TOTEM_OF_UNDYING;
        if (hp > health.getValue() && p.fallDistance < 10.0 && has(p, configured())) choice = configured();
        if (elytra.getValue() && p.getEquippedStack(EquipmentSlot.CHEST).isOf(Items.ELYTRA)) choice = Items.TOTEM_OF_UNDYING;
        if (!totem) choice = configured();
        return gapple(mc, p, hp, totem) ? gapple() : choice;
    }

    private boolean inDanger(MinecraftClient mc, ClientPlayerEntity p, float hp) {
        if (p.fallDistance > 3.0 && p.fallDistance - 3.0 >= hp) return true;
        for (Entity e : mc.world.getEntities()) {
            if (e instanceof EndCrystalEntity && e.squaredDistanceTo(p) < 144.0 && ExplosionDamage.crystalDamage(p, e.getEntityPos()) >= hp) return true;
        }
        return false;
    }

    private boolean gapple(MinecraftClient mc, ClientPlayerEntity p, float hp, boolean totem) {
        if (!gappleBind.getValue() || item.is("Gapple") || mc.currentScreen != null || !mc.options.useKey.isPressed() || !has(p, gapple())) return false;
        boolean healthy = safe.getValue() < hp;
        if (safeInBlocks.getValue() > 0 && safeInBlocks.getValue() < hp && surrounded(mc, p)) healthy = true;
        ItemStack hand = p.getMainHandStack();
        if (hand.isOf(Items.TOTEM_OF_UNDYING) || !totem) healthy = true;
        if (!healthy) return false;
        return hand.isIn(ItemTags.SWORDS) || axe.getValue() && hand.isIn(ItemTags.AXES) || pickaxe.getValue() && hand.isIn(ItemTags.PICKAXES)
            || totems.getValue() && hand.isOf(Items.TOTEM_OF_UNDYING) || crystals.getValue() && hand.isOf(Items.END_CRYSTAL);
    }

    private static boolean surrounded(MinecraftClient mc, ClientPlayerEntity p) {
        int solid = 0;
        for (Direction d : Direction.Type.HORIZONTAL) {
            BlockPos n = p.getBlockPos().offset(d);
            if (mc.world.getBlockState(n).getBlock().getBlastResistance() >= 600f) solid++;
        }
        return solid > 2 || mc.world.getBlockState(p.getBlockPos()).isOf(Blocks.BEDROCK);
    }
}
