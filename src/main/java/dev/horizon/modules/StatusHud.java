package dev.horizon.modules;

import dev.horizon.gui.Draw;
import dev.zenoware.module.Category;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;

/** Flat bars for armour, health, food and experience in place of the vanilla icons. Movable in the HUD editor. */
public final class StatusHud extends HudModule {
    private static StatusHud instance;
    private static final int W = 182, HALF = 85, BAR = 9, GAP = 2;

    public StatusHud() {
        super("Status HUD", "Status HUD", "Armour, health, food and experience bars", Category.VISUAL);
        instance = this;
    }

    /** True while the vanilla bars must stay hidden. */
    public static boolean replacesVanilla() {
        return instance != null && instance.isRuntimeActive();
    }

    @Override protected int measureWidth(MinecraftClient mc) { return W; }
    @Override protected int measureHeight(MinecraftClient mc) { return BAR * 3 + GAP * 2; }
    @Override protected int defaultX(int sw, int w) { return (sw - w) / 2; }
    @Override protected int defaultY(int sh, int h) { return sh - 23 - h; }

    @Override
    protected void draw(DrawContext ctx, MinecraftClient mc, int x, int y) {
        ClientPlayerEntity p = mc.player;
        // vanilla shows none of these in creative or spectator
        if (!editing() && (mc.interactionManager == null || !mc.interactionManager.hasStatusBars())) return;
        int second = y + BAR + GAP, third = second + BAR + GAP;

        bar(ctx, x, y, HALF, p.getArmor() / 20f, 0xFF45E1DA);

        float max = Math.max(1f, p.getMaxHealth());
        bar(ctx, x, second, HALF, p.getHealth() / max, 0xFFEE342C);
        float extra = p.getAbsorptionAmount();
        if (extra > 0) {
            int w = Math.max(3, Math.round(HALF * Math.min(1f, extra / max)));
            Draw.rounded(ctx, x, second + BAR - 3, x + w, second + BAR, 1, 0xFFFFD24D);
        }
        heart(ctx, x + 3, second + 2);

        bar(ctx, x + W - HALF, second, HALF, p.getHungerManager().getFoodLevel() / 20f, 0xFFBA7F5B);

        bar(ctx, x, third, W, p.experienceProgress, 0xFF87C357);
        String level = String.valueOf(p.experienceLevel);
        ctx.drawText(mc.textRenderer, level, x + W - 3 - mc.textRenderer.getWidth(level), third + 1, 0xFFFFFFFF, true);
    }

    private void bar(DrawContext ctx, int x, int y, int w, float fraction, int color) {
        Draw.rounded(ctx, x, y, x + w, y + BAR, 2, bg(0x17130F));
        int filled = Math.round(w * Math.max(0f, Math.min(1f, fraction)));
        if (filled > 0) Draw.rounded(ctx, x, y, x + Math.max(3, filled), y + BAR, 2, color);
    }

    private static void heart(DrawContext ctx, int x, int y) {
        String[] rows = {".XX.XX.", "XXXXXXX", "XXXXXXX", ".XXXXX.", "..XXX..", "...X..."};
        for (int r = 0; r < rows.length; r++) {
            for (int c = 0; c < rows[r].length(); c++) {
                if (rows[r].charAt(c) == 'X') ctx.fill(x + c, y + r - 1, x + c + 1, y + r, 0xFFFFFFFF);
            }
        }
    }
}
