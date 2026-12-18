package dev.horizon.modules;

import dev.horizon.Theme;
import dev.horizon.gui.Draw;
import dev.zenoware.SharedRenderEffects;
import dev.zenoware.module.Category;
import dev.zenoware.module.ModeSetting;
import dev.zenoware.module.Module;
import java.util.Locale;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.PlayerSkinDrawer;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import org.joml.Matrix3x2fStack;

/** Zenoware-style target card: head, name, health bar, armor and distance of the last combat target. */
public final class TargetHud extends Module {
    private static final int W = 224, H = 72;
    private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    private static final EquipmentSlot[] HANDS = {EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND};

    private final ModeSetting equipmentPos = addSetting(new ModeSetting("Equipment Pos", "Place the equipment row at the top or bottom of the card", "Above", "Above", "Below"));
    private final ModeSetting healthBar = addSetting(new ModeSetting("Health Bar", "Place health above or below the target name", "Below", "Below", "Above"));
    private final ModeSetting handsItems = addSetting(new ModeSetting("Hands items", "Place hand items left or right of the armor", "Right", "Right", "Left"));

    private LivingEntity shown;
    private double bar = 1.0;

    public TargetHud() {
        super("TargetHUD", "Show information about your last target", Category.VISUAL, -1);
    }

    @Override
    protected boolean isInGame() {
        return true;
    }

    @Override
    public void onDisable() {
        shown = null;
    }

    public void render(DrawContext ctx) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.options.hudHidden || mc.player == null || mc.world == null) return;
        LivingEntity t = SharedRenderEffects.getLivingEntity();
        if (t == null || t.getEntityWorld() != mc.world) {
            shown = null;
            return;
        }
        if (t != shown) {
            shown = t;
            bar = fraction(t);
        }
        bar += (fraction(t) - bar) * 0.15;

        int x = Math.min((int) (ctx.getScaledWindowWidth() * 0.55), ctx.getScaledWindowWidth() - W - 4);
        int y = Math.min((int) (ctx.getScaledWindowHeight() * 0.62), ctx.getScaledWindowHeight() - H - 4);
        draw(ctx, mc, t, x, y);
    }

    private static double fraction(LivingEntity t) {
        return Math.max(0.0, Math.min(1.0, t.getHealth() / Math.max(1.0f, t.getMaxHealth())));
    }

    private void draw(DrawContext ctx, MinecraftClient mc, LivingEntity t, int x, int y) {
        TextRenderer tr = mc.textRenderer;
        int accent = Theme.accent();
        Draw.rrect(ctx, x, y, x + W, y + H, 0xE6101018);

        // portrait
        if (t instanceof AbstractClientPlayerEntity p) {
            PlayerSkinDrawer.draw(ctx, p.getSkin(), x + 11, y + 11, 50);
        } else {
            Draw.rrect(ctx, x + 11, y + 11, x + 61, y + 61, 0xFF2A2A36);
            ctx.drawText(tr, "?", x + 33, y + 31, 0xFF9A9AAE, false);
        }

        boolean equipAbove = equipmentPos.is("Above");
        boolean healthAbove = healthBar.is("Above");
        int left = x + 72, right = x + W - 11, width = right - left;
        int top = y + 10;
        int equipY = equipAbove ? top : top + 17 + 6 + 5 + 6;
        int rowY = equipAbove ? top + 19 + 6 : top;
        int nameY = healthAbove ? rowY + 5 + 6 : rowY;
        int barY = healthAbove ? rowY : rowY + 17 + 6;

        float hp = Math.max(0f, t.getHealth());
        float abs = Math.max(0f, t.getAbsorptionAmount());

        // health number (big), right aligned
        String hpText = String.format(Locale.ROOT, "%.1f", hp);
        float big = 1.6f;
        int hpW = (int) (tr.getWidth(hpText) * big);
        Matrix3x2fStack m = ctx.getMatrices();
        m.pushMatrix();
        m.translate(right - hpW, nameY - 1);
        m.scale(big, big);
        ctx.drawText(tr, hpText, 0, 0, 0xFFFFFFFF, false);
        m.popMatrix();
        int nameRight = right - hpW - 6;
        if (abs > 0f) {
            String a = String.format(Locale.ROOT, "+%.1f", abs);
            nameRight -= tr.getWidth(a) + 4;
            ctx.drawText(tr, a, nameRight + 4, nameY + 4, 0xFFFFD24D, false);
        }
        String name = t.getName().getString();
        while (name.length() > 1 && tr.getWidth(name) > nameRight - left) name = name.substring(0, name.length() - 1);
        ctx.drawText(tr, name, left, nameY + 3, 0xFFFFFFFF, false);

        // health bar
        double total = Math.max(1.0f, t.getMaxHealth()) + abs;
        ctx.fill(left, barY, right, barY + 5, 0x2EFFFFFF);
        int hpPx = (int) Math.round(width * Math.min(1.0, hp / total));
        int ghostPx = (int) Math.round(width * Math.min(1.0, bar * t.getMaxHealth() / total));
        if (ghostPx > hpPx) ctx.fill(left, barY, left + ghostPx, barY + 5, 0x88FFFFFF);
        ctx.fill(left, barY, left + hpPx, barY + 5, accent);
        if (abs > 0f) {
            int absPx = Math.min(width - hpPx, (int) Math.round(width * abs / total));
            ctx.fill(left + hpPx, barY, left + hpPx + absPx, barY + 5, 0xFFFFD24D);
        }

        // equipment + distance
        String dist = String.format(Locale.ROOT, "%.1fm", mc.player.distanceTo(t));
        if (t instanceof AbstractClientPlayerEntity) {
            boolean handsLeft = handsItems.is("Left");
            int armorX = handsLeft ? left + 36 + 6 : left;
            int handsX = handsLeft ? left : left + 72 + 6;
            items(ctx, t, ARMOR, armorX, equipY);
            items(ctx, t, HANDS, handsX, equipY);
            ctx.drawText(tr, dist, right - tr.getWidth(dist), equipY + 4, 0xFF9A9AAE, false);
        } else {
            ctx.drawText(tr, dist, left, equipY + 4, 0xFF9A9AAE, false);
        }
    }

    private void items(DrawContext ctx, LivingEntity t, EquipmentSlot[] slots, int x, int y) {
        for (int i = 0; i < slots.length; i++) {
            ItemStack s = t.getEquippedStack(slots[i]);
            int ix = x + i * 18;
            if (s.isEmpty()) {
                ctx.fill(ix + 2, y + 2, ix + 14, y + 14, 0x14FFFFFF);
                continue;
            }
            ctx.drawItem(s, ix, y);
            if (s.isDamageable()) {
                double left = Math.max(0.0, Math.min(1.0, (s.getMaxDamage() - s.getDamage()) / (double) Math.max(1, s.getMaxDamage())));
                ctx.fill(ix, y + 17, ix + 16, y + 19, 0xC8000000);
                int c = left > 0.5 ? 0xFF55FF55 : left > 0.25 ? 0xFFFFD24D : 0xFFFF5555;
                ctx.fill(ix, y + 17, ix + (int) Math.round(16 * left), y + 19, c);
            }
        }
    }
}
