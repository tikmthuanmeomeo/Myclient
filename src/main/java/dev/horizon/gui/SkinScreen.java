package dev.horizon.gui;

import dev.horizon.Config;
import dev.horizon.Theme;
import dev.horizon.skin.SkinModule;
import dev.horizon.skin.SkinRender;
import dev.zenoware.module.ModeSetting;
import dev.zenoware.module.NumberSetting;
import dev.zenoware.module.Setting;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.text.Text;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Cosmetics: a checkbox panel like the HUD editor, and a preview of your character that can be turned. */
public class SkinScreen extends Screen {
    private static final int PANEL_W = 148, HANDLE_H = 14, ROW_H = 17, SLIDER_X = 56;

    private record Row(SkinModule module, Setting<?> option) { }

    private SkinModule expanded;
    private NumberSetting sliding;
    // start turned away, that is where most of it is
    private float spin = 200f;
    private boolean turning;

    public SkinScreen() {
        super(Text.literal("Skin"));
    }

    private List<Row> rows() {
        List<Row> out = new ArrayList<>();
        for (SkinModule m : SkinModule.all()) {
            out.add(new Row(m, null));
            if (m == expanded) for (Setting<?> s : m.getSettings()) out.add(new Row(m, s));
        }
        return out;
    }

    private int panelX() { return Math.max(4, width / 2 - PANEL_W - 20); }
    private int panelH() { return HANDLE_H + rows().size() * ROW_H + 4; }
    private int panelY() { return Math.max(14, (height - panelH()) / 2); }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void renderBackground(DrawContext ctx, int mx, int my, float delta) {
    }

    @Override
    public void render(DrawContext ctx, int mx, int my, float delta) {
        int x = panelX(), y = panelY();
        Draw.rounded(ctx, x, y, x + PANEL_W, y + panelH(), 7, 0xE01C1C20);
        Draw.rounded(ctx, x + 8, y + 5, x + PANEL_W - 8, y + 8, 1, 0x50FFFFFF);
        int ry = y + HANDLE_H;
        for (Row row : rows()) {
            if (mx >= x && mx < x + PANEL_W && my >= ry && my < ry + ROW_H) ctx.fill(x + 3, ry, x + PANEL_W - 3, ry + ROW_H, 0x18FFFFFF);
            if (row.option() instanceof NumberSetting n) {
                ctx.drawText(textRenderer, n.getDisplayName(), x + 14, ry + 5, 0xFFD6D3CC, false);
                int x1 = x + SLIDER_X, x2 = x + PANEL_W - 9, mid = ry + ROW_H / 2;
                ctx.fill(x1, mid - 1, x2, mid + 2, 0xFF3A3A44);
                int fx = x1 + (int) ((x2 - x1) * Math.max(0, Math.min(1, n.getNormalizedValue())));
                ctx.fill(x1, mid - 1, fx, mid + 2, 0xFFD6D3CC);
                ctx.fill(fx - 1, mid - 4, fx + 2, mid + 5, 0xFFFFFFFF);
            } else if (row.option() instanceof ModeSetting mode) {
                ctx.drawText(textRenderer, mode.getDisplayName(), x + 14, ry + 5, 0xFFD6D3CC, false);
                ctx.drawText(textRenderer, mode.getValue(), x + PANEL_W - 7 - textRenderer.getWidth(mode.getValue()), ry + 5, 0xFFFFFFFF, false);
            } else {
                boolean on = row.module().isEnabled();
                ctx.drawText(textRenderer, row.module().getName(), x + 8, ry + 5, on ? 0xFFFFFFFF : 0xFFB4B1AA, false);
                int bx = x + PANEL_W - 20, by = ry + 2;
                Draw.rounded(ctx, bx, by, bx + 13, by + 13, 4, 0xFF5A5A5E);
                Draw.rounded(ctx, bx + 1, by + 1, bx + 12, by + 12, 3, 0xFF262628);
                if (on) Draw.rounded(ctx, bx + 3, by + 3, bx + 10, by + 10, 2, Theme.accent());
            }
            ry += ROW_H;
        }
        preview(ctx);
        String hint = "Right click: options  -  Drag the character to turn it  -  ESC: back";
        ctx.drawText(textRenderer, hint, (width - textRenderer.getWidth(hint)) / 2, 4, 0xC0FFFFFF, true);
    }

    private int viewX() { return width / 2 - 4; }
    private int viewW() { return Math.min(190, width - viewX() - 4); }

    private void preview(DrawContext ctx) {
        int x1 = viewX(), x2 = x1 + viewW(), y1 = 18, y2 = height - 8;
        Draw.rounded(ctx, x1, y1, x2, y2, 8, 0xB0141418);
        if (client.player == null) return;
        EntityRenderState state = client.getEntityRenderDispatcher().getRenderer(client.player).getAndUpdateRenderState(client.player, 1.0f);
        state.light = 0xF000F0;
        state.shadowPieces.clear();
        state.outlineColor = 0;
        state.displayName = null;
        if (state instanceof LivingEntityRenderState living) {
            living.bodyYaw = spin;
            living.relativeHeadYaw = 0f;
            living.pitch = 0f;
        }
        SkinRender.preview = state instanceof PlayerEntityRenderState p ? p : null;
        float scale = Math.min((y2 - y1) / 3.0f, viewW() / 3.0f);
        ctx.addEntity(state, scale, new Vector3f(0f, state.height / 2f + 0.1f, 0f), new Quaternionf().rotateZ((float) Math.PI),
            null, x1, y1, x2, y2);
    }

    private void slide(double mx) {
        int x1 = panelX() + SLIDER_X, x2 = panelX() + PANEL_W - 9;
        sliding.setNormalizedValue(Math.max(0, Math.min(1, (mx - x1) / (x2 - x1))));
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        double mx = click.x(), my = click.y();
        int x = panelX(), top = panelY() + HANDLE_H;
        if (mx >= x && mx < x + PANEL_W && my >= top) {
            List<Row> rows = rows();
            int i = (int) ((my - top) / ROW_H);
            if (i >= rows.size()) return true;
            Row row = rows.get(i);
            if (row.option() instanceof NumberSetting n) {
                if (click.button() == 0) {
                    sliding = n;
                    slide(mx);
                }
            } else if (row.option() instanceof ModeSetting mode) {
                if (click.button() == 1) mode.previous();
                else mode.next();
            } else if (click.button() == 0) {
                row.module().toggle();
            } else if (click.button() == 1) {
                expanded = expanded == row.module() ? null : row.module();
            }
            Config.save();
            return true;
        }
        turning = click.button() == 0 && mx >= viewX();
        return true;
    }

    @Override
    public boolean mouseDragged(Click click, double dx, double dy) {
        if (sliding != null) slide(click.x());
        else if (turning) spin += (float) dx * 2.0f;
        return true;
    }

    @Override
    public boolean mouseReleased(Click click) {
        if (sliding != null) Config.save();
        sliding = null;
        turning = false;
        return true;
    }

    @Override
    public void close() {
        client.setScreen(new HorizonScreen());
    }

    @Override
    public void removed() {
        SkinRender.preview = null;
        Config.save();
        super.removed();
    }
}
