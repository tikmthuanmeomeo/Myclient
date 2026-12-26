package dev.horizon;

import dev.horizon.gui.Draw;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;

/** Small toasts in the bottom-right corner when a module is switched on or off. */
public final class Notifications {
    private static final long LIFE = 2600L;
    private static final long SLIDE = 260L;
    private static final long FADE = 380L;
    private static final int MAX = 5;

    private record Toast(String name, boolean on, long born) { }

    private static final List<Toast> TOASTS = new ArrayList<>();

    private Notifications() { }

    public static void push(String name, boolean on) {
        TOASTS.add(new Toast(name, on, System.currentTimeMillis()));
        while (TOASTS.size() > MAX) TOASTS.remove(0);
    }

    private static float easeOut(float t) {
        t = Math.max(0f, Math.min(1f, t));
        return 1f - (1f - t) * (1f - t) * (1f - t);
    }

    private static int text(int rgb, float alpha) {
        int a = Math.max(5, Math.round(Math.max(0f, Math.min(1f, alpha)) * 255f));
        return a << 24 | (rgb & 0xFFFFFF);
    }

    public static void render(DrawContext ctx) {
        if (TOASTS.isEmpty()) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.options.hudHidden) return;
        long now = System.currentTimeMillis();
        TOASTS.removeIf(t -> now - t.born() > LIFE);
        TextRenderer tr = mc.textRenderer;
        int screenW = ctx.getScaledWindowWidth();
        int y = ctx.getScaledWindowHeight() - 14;
        for (int i = TOASTS.size() - 1; i >= 0; i--) {
            Toast t = TOASTS.get(i);
            long age = now - t.born();
            float slide = easeOut(age / (float) SLIDE);
            float alpha = age > LIFE - FADE ? (LIFE - age) / (float) FADE : 1f;
            alpha = Math.max(0f, Math.min(1f, alpha)) * Math.min(1f, slide * 1.6f);
            String state = t.on() ? "Enabled" : "Disabled";
            int w = Math.max(104, 44 + Math.max(tr.getWidth(t.name()), tr.getWidth(state)) + 10);
            int h = 28;
            int x = screenW - 10 - w + Math.round((1f - slide) * 36f);
            int top = y - h;
            int accent = t.on() ? Theme.accent() : 0xFF8A8AA0;

            Draw.rounded(ctx, x - 1, top - 1, x + w + 1, top + h + 1, 8, Draw.mulAlpha(accent, 0.5f * alpha));
            Draw.rounded(ctx, x, top, x + w, top + h, 7, Draw.mulAlpha(0xF0101018, alpha));
            float knob = easeOut(age / 320f);
            Draw.pill(ctx, x + 8, top + 7, 26, 14, t.on() ? knob : 1f - knob, accent, 0xFF0C0C12, alpha);
            if (alpha > 0.04f) {
                ctx.drawText(tr, t.name(), x + 42, top + 5, text(0xFFFFFF, alpha), false);
                ctx.drawText(tr, state, x + 42, top + 16, text(accent, alpha * 0.95f), false);
            }
            int lw = Math.round((w - 14) * (1f - age / (float) LIFE));
            if (lw > 1) Draw.rounded(ctx, x + 7, top + h - 3, x + 7 + lw, top + h - 1, 1, Draw.mulAlpha(accent, 0.8f * alpha));
            y = top - 5;
        }
    }
}
