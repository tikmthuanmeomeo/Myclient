package dev.horizon.modules;

import dev.zenoware.module.BooleanSetting;
import dev.zenoware.module.Category;
import dev.zenoware.module.Module;
import dev.zenoware.module.NumberSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.PotionContentsComponent;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.util.Hand;

/** Throws splash potions from the hotbar at your feet when a buff is missing or health is low. */
public final class AutoBuff extends Module {
    private final BooleanSetting speedPot = addSetting(new BooleanSetting("Speed Potion", "Keep Speed up", true));
    private final BooleanSetting strength = addSetting(new BooleanSetting("Strength", "Keep Strength up", true));
    private final BooleanSetting fire = addSetting(new BooleanSetting("Fire Resistance", "Keep Fire Resistance up", true));
    private final BooleanSetting heal = addSetting(new BooleanSetting("Heal", "Instant Health when low", true));
    private final NumberSetting healHp = addSetting(new NumberSetting("Heal Health", "Heal below this health", 12.0, 1.0, 20.0, 1.0));
    private final BooleanSetting regen = addSetting(new BooleanSetting("Regen", "Regeneration when low", true));
    private final NumberSetting regenHp = addSetting(new NumberSetting("Regen Health", "Regen below this health", 14.0, 1.0, 20.0, 1.0));
    private final NumberSetting delay = addSetting(new NumberSetting("Delay", "Ticks between throws", 10.0, 2.0, 40.0, 1.0));

    private int cooldown;
    // a thrown potion needs a moment to land; do not throw the same one again meanwhile
    private final Map<RegistryEntry<StatusEffect>, Long> thrown = new HashMap<>();

    public AutoBuff() {
        super("Auto Buff", "Throws splash potions for you", Category.COMBAT, -1);
        this.healHp.visibleWhen(this.heal::getValue);
        this.regenHp.visibleWhen(this.regen::getValue);
    }

    @Override
    public void onEnable() {
        this.cooldown = 0;
        this.thrown.clear();
    }

    @Override
    public void onTick() {
        MinecraftClient mc = MinecraftClient.getInstance();
        ClientPlayerEntity p = mc.player;
        if (p == null || mc.interactionManager == null) return;
        if (this.cooldown > 0) {
            this.cooldown--;
            return;
        }
        if (mc.currentScreen != null || !p.isAlive() || !p.isOnGround() || p.isUsingItem()) return;
        float hp = p.getHealth() + p.getAbsorptionAmount();
        if (this.heal.getValue() && hp < this.healHp.getValue() && this.throwPotion(mc, p, StatusEffects.INSTANT_HEALTH)) return;
        if (this.regen.getValue() && hp < this.regenHp.getValue() && this.missing(mc, p, StatusEffects.REGENERATION)) return;
        if (this.fire.getValue() && this.missing(mc, p, StatusEffects.FIRE_RESISTANCE)) return;
        if (this.strength.getValue() && this.missing(mc, p, StatusEffects.STRENGTH)) return;
        if (this.speedPot.getValue()) this.missing(mc, p, StatusEffects.SPEED);
    }

    private boolean missing(MinecraftClient mc, ClientPlayerEntity p, RegistryEntry<StatusEffect> effect) {
        if (p.hasStatusEffect(effect) || System.currentTimeMillis() - this.thrown.getOrDefault(effect, 0L) < 1500L) return false;
        return this.throwPotion(mc, p, effect);
    }

    private boolean throwPotion(MinecraftClient mc, ClientPlayerEntity p, RegistryEntry<StatusEffect> effect) {
        PlayerInventory inv = p.getInventory();
        for (int i = 0; i < 9; i++) {
            ItemStack stack = inv.getStack(i);
            if (!stack.isOf(Items.SPLASH_POTION)) continue;
            PotionContentsComponent potion = stack.get(DataComponentTypes.POTION_CONTENTS);
            if (potion == null) continue;
            for (StatusEffectInstance e : potion.getEffects()) {
                if (!e.getEffectType().equals(effect)) continue;
                int old = inv.getSelectedSlot();
                float pitch = p.getPitch();
                inv.setSelectedSlot(i);
                p.setPitch(90.0f);
                mc.interactionManager.interactItem(p, Hand.MAIN_HAND);
                p.setPitch(pitch);
                inv.setSelectedSlot(old);
                this.cooldown = this.delay.getValue().intValue();
                this.thrown.put(effect, System.currentTimeMillis());
                return true;
            }
        }
        return false;
    }
}
