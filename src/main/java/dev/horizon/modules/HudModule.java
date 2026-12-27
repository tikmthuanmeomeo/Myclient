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
    private final NumberSetting opacity = addSetting(new NumberSetting("BG Opacity", "Darkness of the background, %; 0 hides it", 60.0, 0.0, 100.0, 5.0));
    private final String title;
    private int lastX, lastY, lastW, lastH;

    protected HudModule(String name, String title, String description) {
        this(name, title, description, Category.HUD);
    }

    protected HudModule(String name, String title, String description, Category category) {
        super(name, description, category, -1);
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

    protected float scale() { return 1f; }

    /** A background colour at this element's opacity. Text and icons never use this. */
    protected int bg(int rgb) {
        return Math.round(opacity.getValue().floatValue() * 2.55f) << 24 | (rgb & 0xFFFFFF);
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
        float scale = scale();
        int w = Math.round(measureWidth(mc) * scale), h = Math.round(measureHeight(mc) * scale);
        double fx = posX.getValue(), fy = posY.getValue();
        int x = fx < 0 ? defaultX(sw, w) : (int) Math.round(fx * (sw - w));
        int y = fy < 0 ? defaultY(sh, h) : (int) Math.round(fy * (sh - h));
        lastX = Math.max(0, Math.min(sw - w, x));
        lastY = Math.max(0, Math.min(sh - h, y));
        lastW = w;
        lastH = h;
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate(lastX, lastY);
        ctx.getMatrices().scale(scale, scale);
        draw(ctx, mc, 0, 0);
        ctx.getMatrices().popMatrix();
    }

    public void moveTo(int x, int y, int screenW, int screenH) {
        posX.setClampedValue(Math.max(0.0, Math.min(1.0, x / (double) Math.max(1, screenW - lastW))));
        posY.setClampedValue(Math.max(0.0, Math.min(1.0, y / (double) Math.max(1, screenH - lastH))));
    }

    protected void box(DrawContext ctx, int x, int y, int w, int h) {
        Draw.rounded(ctx, x, y, x + w, y + h, 4, bg(0x121214));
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
            box(ctx, x, y, measureWidth(mc), measureHeight(mc));
            String label = title() + " ";
            ctx.drawText(mc.textRenderer, label, x + 5, y + 3, 0xFFB4B1AA, true);
            ctx.drawText(mc.textRenderer, value(mc), x + 5 + mc.textRenderer.getWidth(label), y + 3, 0xFFFFFFFF, true);
        }
    }
}
