package dev.horizon.modules;

import dev.horizon.Theme;
import dev.horizon.gui.Draw;
import dev.zenoware.SharedRenderEffects;
import dev.zenoware.module.ModeSetting;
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

/** Target card: head, name, animated health bar, armor and distance of the last combat target. */
public final class TargetHud extends HudModule {
    private static final int W = 224, H = 72;
    private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    private static final EquipmentSlot[] HANDS = {EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND};

    private final ModeSetting equipmentPos = addSetting(new ModeSetting("Equipment Pos", "Place the equipment row at the top or bottom of the card", "Above", "Above", "Below"));
    private final ModeSetting healthBar = addSetting(new ModeSetting("Health Bar", "Place health above or below the target name", "Below", "Below", "Above"));
    private final ModeSetting handsItems = addSetting(new ModeSetting("Hands items", "Place hand items left or right of the armor", "Right", "Right", "Left"));

    private LivingEntity shown;
    private float appear;
    private float hpAnim;
    private float ghost;

    public TargetHud() {
        super("TargetHUD", "TargetHUD", "Show information about your last target");
    }

    @Override protected int measureWidth(MinecraftClient mc) { return W; }
    @Override protected int measureHeight(MinecraftClient mc) { return H; }
    @Override protected int defaultX(int sw, int w) { return Math.min((int) (sw * 0.55), sw - w - 4); }
    @Override protected int defaultY(int sh, int h) { return Math.min((int) (sh * 0.62), sh - h - 4); }

    @Override
    public void onDisable() {
        shown = null;
        appear = 0f;
    }

    private static float ease(float t) {
        t = Math.max(0f, Math.min(1f, t));
        return 1f - (1f - t) * (1f - t) * (1f - t);
    }

    /** Applies the card's fade to a colour; never fully transparent so text still draws. */
    private int fa(int color) {
        int a = Math.round(((color >>> 24) & 0xFF) * ease(appear));
        return Math.max(5, a) << 24 | (color & 0xFFFFFF);
    }

    @Override
    public void render(DrawContext ctx) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.options.hudHidden || mc.player == null || mc.world == null) {
            shown = null;
            appear = 0f;
            return;
        }
        super.render(ctx);
    }

    @Override
    protected void draw(DrawContext ctx, MinecraftClient mc, int x, int y) {
        LivingEntity t = SharedRenderEffects.getLivingEntity();
        // the editor shows yourself so the card can be seen and placed
        if (editing() && t == null) t = mc.player;
        if (t != null && t.getEntityWorld() != mc.world) {
            shown = null;
            appear = 0f;
            t = null;
        }
        if (t != null) {
            if (t != shown) {
                shown = t;
                hpAnim = t.getHealth();
                ghost = hpAnim;
            }
            appear = Math.min(1f, appear + 0.14f);
        } else {
            appear -= 0.09f;
            if (appear <= 0f) {
                shown = null;
                appear = 0f;
                return;
            }
        }
        if (shown == null) return;
        LivingEntity e = shown;
        float hp = Math.max(0f, e.getHealth());
        hpAnim += (hp - hpAnim) * 0.25f;
        if (ghost < hpAnim) ghost = hpAnim;
        else ghost += (hpAnim - ghost) * 0.05f;

        if (editing()) appear = 1f;
        card(ctx, mc, e, x, y + Math.round((1f - ease(appear)) * 8f));
    }

    private void card(DrawContext ctx, MinecraftClient mc, LivingEntity t, int x, int y) {
        TextRenderer tr = mc.textRenderer;
        int accent = Theme.accent();
        float maxHp = Math.max(1.0f, t.getMaxHealth());
        float frac = Math.max(0f, Math.min(1f, hpAnim / maxHp));
        int c1 = accent;
        int c2 = Draw.lerp(accent, 0xFFFFFFFF, 0.35f);
        if (frac < 0.3f) {
            float k = (0.3f - frac) / 0.3f;
            c1 = Draw.lerp(c1, 0xFFFF4D4D, k);
            c2 = Draw.lerp(c2, 0xFFFF8A8A, k);
        }

        // card: soft glow, accent border, dark body
        Draw.rounded(ctx, x - 2, y - 2, x + W + 2, y + H + 2, 10, fa(Theme.accentAlpha(0x1e)));
        Draw.rounded(ctx, x - 1, y - 1, x + W + 1, y + H + 1, 9, fa(Theme.accentAlpha(0x70)));
        Draw.rounded(ctx, x, y, x + W, y + H, 8, fa(0xF00E0E16));
        ctx.fill(x + 10, y + 1, x + W - 10, y + 2, fa(0x18FFFFFF));

        // portrait with an accent frame
        Draw.rounded(ctx, x + 9, y + 9, x + 63, y + 63, 7, fa(Theme.accentAlpha(0x90)));
        Draw.rounded(ctx, x + 10, y + 10, x + 62, y + 62, 6, fa(0xFF181822));
        if (t instanceof AbstractClientPlayerEntity p) {
            PlayerSkinDrawer.draw(ctx, p.getSkin(), x + 13, y + 13, 46);
        } else {
            ctx.drawText(tr, "?", x + 33, y + 31, fa(0xFF9A9AAE), false);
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
        ctx.drawText(tr, hpText, 0, 0, fa(Draw.lerp(0xFFFFFFFF, c1, frac < 0.3f ? 0.6f : 0f)), false);
        m.popMatrix();
        int nameRight = right - hpW - 6;
        if (abs > 0f) {
            String a = String.format(Locale.ROOT, "+%.1f", abs);
            nameRight -= tr.getWidth(a) + 4;
            ctx.drawText(tr, a, nameRight + 4, nameY + 4, fa(0xFFFFD24D), false);
        }
        String name = t.getName().getString();
        while (name.length() > 1 && tr.getWidth(name) > nameRight - left) name = name.substring(0, name.length() - 1);
        ctx.drawText(tr, name, left, nameY + 3, fa(0xFFFFFFFF), false);

        // health bar: track, trailing ghost, gradient fill, absorption
        double total = maxHp + abs;
        Draw.rounded(ctx, left, barY, right, barY + 6, 3, fa(0x30FFFFFF));
        int hpPx = (int) Math.round(width * Math.min(1.0, hpAnim / total));
        int ghostPx = (int) Math.round(width * Math.min(1.0, ghost / total));
        if (ghostPx > hpPx + 1) Draw.rounded(ctx, left, barY, left + ghostPx, barY + 6, 3, fa(0x77FFFFFF));
        if (abs > 0f) {
            int absPx = Math.min(width - hpPx, (int) Math.round(width * abs / total));
            Draw.rounded(ctx, left + Math.max(0, hpPx - 3), barY, left + hpPx + absPx, barY + 6, 3, fa(0xFFFFD24D));
        }
        if (hpPx > 1) Draw.roundedGradientH(ctx, left, barY, left + hpPx, barY + 6, 3, fa(c1), fa(c2));

        // equipment + distance chip
        String dist = String.format(Locale.ROOT, "%.1fm", mc.player.distanceTo(t));
        int distW = tr.getWidth(dist);
        if (t instanceof AbstractClientPlayerEntity) {
            boolean handsLeft = handsItems.is("Left");
            int armorX = handsLeft ? left + 36 + 6 : left;
            int handsX = handsLeft ? left : left + 72 + 6;
            items(ctx, t, ARMOR, armorX, equipY);
            items(ctx, t, HANDS, handsX, equipY);
            Draw.rounded(ctx, right - distW - 8, equipY + 1, right, equipY + 15, 6, fa(0x30FFFFFF));
            ctx.drawText(tr, dist, right - distW - 4, equipY + 4, fa(0xFFC8C8D6), false);
        } else {
            Draw.rounded(ctx, left, equipY + 1, left + distW + 8, equipY + 15, 6, fa(0x30FFFFFF));
            ctx.drawText(tr, dist, left + 4, equipY + 4, fa(0xFFC8C8D6), false);
        }
    }

    private void items(DrawContext ctx, LivingEntity t, EquipmentSlot[] slots, int x, int y) {
        for (int i = 0; i < slots.length; i++) {
            ItemStack s = t.getEquippedStack(slots[i]);
            int ix = x + i * 18;
            Draw.rounded(ctx, ix - 1, y - 1, ix + 17, y + 17, 3, fa(s.isEmpty() ? 0x14FFFFFF : 0x26FFFFFF));
            if (s.isEmpty() || appear < 0.9f) continue;
            ctx.drawItem(s, ix, y);
            if (s.isDamageable()) {
                double left = Math.max(0.0, Math.min(1.0, (s.getMaxDamage() - s.getDamage()) / (double) Math.max(1, s.getMaxDamage())));
                Draw.rounded(ctx, ix, y + 17, ix + 16, y + 19, 1, fa(0xC8000000));
                int c = left > 0.5 ? 0xFF55FF55 : left > 0.25 ? 0xFFFFD24D : 0xFFFF5555;
                int px = (int) Math.round(16 * left);
                if (px > 0) Draw.rounded(ctx, ix, y + 17, ix + px, y + 19, 1, fa(c));
            }
        }
    }
}
