package dev.horizon.modules;

import dev.horizon.Theme;
import dev.horizon.gui.Draw;
import dev.horizon.gui.HudEditorScreen;
import dev.zenoware.module.Category;
import dev.zenoware.module.Module;
import dev.zenoware.module.NumberSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

/** An on-screen element that is switched and moved in the HUD editor. */
public abstract class HudModule extends Module {
    // position as a fraction of the free screen space; -1 = default place. Hidden, but saved with the config.
    private final NumberSetting posX = addSetting(new NumberSetting("Pos X", "", -1.0, -1.0, 1.0, 0.0001));
    private final NumberSetting posY = addSetting(new NumberSetting("Pos Y", "", -1.0, -1.0, 1.0, 0.0001));
    private final String title;
    private int lastX, lastY, lastW, lastH;

    protected HudModule(String name, String title, String description) {
        super(name, description, Category.HUD, -1);
        this.title = title;
        posX.visibleWhen(() -> false);
        posY.visibleWhen(() -> false);
    }

    @Override
    protected boolean isInGame() {
        return true;
    }

    public String title() { return title; }
    public int x() { return lastX; }
    public int y() { return lastY; }
    public int width() { return lastW; }
    public int height() { return lastH; }

    protected static boolean editing() {
        return MinecraftClient.getInstance().currentScreen instanceof HudEditorScreen;
    }

    protected abstract int measureWidth(MinecraftClient mc);
    protected abstract int measureHeight(MinecraftClient mc);
    protected abstract int defaultX(int screenW, int w);
    protected abstract int defaultY(int screenH, int h);
    protected abstract void draw(DrawContext ctx, MinecraftClient mc, int x, int y);

    public void render(DrawContext ctx) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.options.hudHidden || mc.player == null || mc.world == null) return;
        int sw = ctx.getScaledWindowWidth(), sh = ctx.getScaledWindowHeight();
        int w = measureWidth(mc), h = measureHeight(mc);
        double fx = posX.getValue(), fy = posY.getValue();
        int x = fx < 0 ? defaultX(sw, w) : (int) Math.round(fx * (sw - w));
        int y = fy < 0 ? defaultY(sh, h) : (int) Math.round(fy * (sh - h));
        lastX = Math.max(0, Math.min(sw - w, x));
        lastY = Math.max(0, Math.min(sh - h, y));
        lastW = w;
        lastH = h;
        draw(ctx, mc, lastX, lastY);
    }

    public void moveTo(int x, int y, int screenW, int screenH) {
        posX.setClampedValue(Math.max(0.0, Math.min(1.0, x / (double) Math.max(1, screenW - lastW))));
        posY.setClampedValue(Math.max(0.0, Math.min(1.0, y / (double) Math.max(1, screenH - lastH))));
    }

    protected static void box(DrawContext ctx, int x, int y, int w, int h) {
        Draw.rounded(ctx, x, y, x + w, y + h, 4, 0xA0101016);
    }

    /** A one-line "label value" chip used by the simple elements. */
    public abstract static class Text extends HudModule {
        private final int row;

        protected Text(String name, String description, int row) {
            super(name, name, description);
            this.row = row;
        }

        protected abstract String value(MinecraftClient mc);

        @Override protected int measureWidth(MinecraftClient mc) { return mc.textRenderer.getWidth(title() + " " + value(mc)) + 10; }
        @Override protected int measureHeight(MinecraftClient mc) { return 14; }
        @Override protected int defaultX(int sw, int w) { return 4; }
        @Override protected int defaultY(int sh, int h) { return 4 + row * 17; }

        @Override
        protected void draw(DrawContext ctx, MinecraftClient mc, int x, int y) {
            box(ctx, x, y, width(), height());
            String label = title() + " ";
            ctx.drawText(mc.textRenderer, label, x + 5, y + 3, Theme.accent(), true);
            ctx.drawText(mc.textRenderer, value(mc), x + 5 + mc.textRenderer.getWidth(label), y + 3, 0xFFFFFFFF, true);
        }
    }
}
