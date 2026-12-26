package dev.horizon.gui;

import dev.horizon.Config;
import dev.horizon.Theme;
import dev.horizon.modules.HudModule;
import dev.zenoware.Zenoware;
import dev.zenoware.module.BooleanSetting;
import dev.zenoware.module.ModeSetting;
import dev.zenoware.module.NumberSetting;
import dev.zenoware.module.Module;
import dev.zenoware.module.Setting;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

/** HUD editor: a vertical checkbox list; enabled elements are drawn by the HUD itself and can be dragged. */
public class HudEditorScreen extends Screen {
    public static final int PANEL_W = 134, HANDLE_H = 14, ROW_H = 17, SLIDER_X = 66, HINT_H = 14;
    private static int panelX = -1, panelY = -1;

    private boolean movingPanel;
    private HudModule moving;
    // right click: show that element's own options; middle click: bind a key
    private HudModule expanded, binding;
    private NumberSetting sliding;
    private int grabX, grabY;

    public HudEditorScreen() {
        super(Text.literal("HUD Editor"));
    }

    public static List<HudModule> elements() {
        List<HudModule> out = new ArrayList<>();
        for (Module m : Zenoware.getInstance().getModuleManager().all()) {
            if (m instanceof HudModule h) out.add(h);
        }
        return out;
    }

    /** One line of the panel: an element, or one option of the expanded element. */
    private record Row(HudModule element, Setting<?> option) { }

    private List<Row> rows() {
        List<Row> out = new ArrayList<>();
        for (HudModule h : elements()) {
            out.add(new Row(h, null));
            if (h != expanded) continue;
            for (Setting<?> s : h.getSettings()) {
                if (s.isVisible() && (s instanceof BooleanSetting || s instanceof ModeSetting || s instanceof NumberSetting)) out.add(new Row(h, s));
            }
        }
        return out;
    }

    private int rowHeight() {
        return Math.min(ROW_H, Math.max(11, (height - HINT_H - HANDLE_H - 4) / Math.max(1, rows().size())));
    }

    private int panelHeight() {
        return HANDLE_H + rows().size() * rowHeight() + 4;
    }

    public int panelX() { return panelX; }
    public int panelY() { return panelY; }

    @Override
    protected void init() {
        if (panelX < 0) {
            panelX = 74;
            panelY = (height - panelHeight()) / 2;
        }
        clampPanel();
    }

    private void clampPanel() {
        panelX = Math.max(0, Math.min(width - PANEL_W, panelX));
        panelY = Math.max(Math.min(HINT_H, height - panelHeight()), Math.min(height - panelHeight(), panelY));
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    // keep the world sharp: no blur or dimming behind the editor
    @Override
    public void renderBackground(DrawContext ctx, int mx, int my, float delta) {
    }

    @Override
    public void render(DrawContext ctx, int mx, int my, float delta) {
        for (HudModule h : elements()) {
            if (h.isEnabled() && h.width() > 0) outline(ctx, h.x() - 1, h.y() - 1, h.width() + 2, h.height() + 2,
                h == moving ? Theme.accent() : 0x70FFFFFF);
        }
        int x = panelX, y = panelY;
        Draw.rounded(ctx, x, y, x + PANEL_W, y + panelHeight(), 7, 0xD81C1C20);
        Draw.rounded(ctx, x + 8, y + 5, x + PANEL_W - 8, y + 8, 1, 0x50FFFFFF);
        int ry = y + HANDLE_H, rh = rowHeight();
        for (Row row : rows()) {
            boolean hov = mx >= x && mx < x + PANEL_W && my >= ry && my < ry + rh;
            if (hov) ctx.fill(x + 3, ry, x + PANEL_W - 3, ry + rh, 0x18FFFFFF);
            int ty = ry + (rh - 8) / 2;
            int bs = Math.min(13, rh - 2), bx = x + PANEL_W - 7 - bs, by = ry + (rh - bs) / 2;
            if (row.option() instanceof NumberSetting n) {
                ctx.drawText(textRenderer, n.getDisplayName(), x + 14, ty, 0xFF70707A, false);
                int x1 = x + SLIDER_X, x2 = x + PANEL_W - 9, mid = ry + rh / 2;
                ctx.fill(x1, mid - 1, x2, mid + 2, 0xFF3A3A44);
                int fx = x1 + (int) ((x2 - x1) * Math.max(0, Math.min(1, n.getNormalizedValue())));
                ctx.fill(x1, mid - 1, fx, mid + 2, Theme.accent());
                ctx.fill(fx - 1, mid - 4, fx + 2, mid + 5, 0xFFFFFFFF);
            } else if (row.option() instanceof ModeSetting mode) {
                ctx.drawText(textRenderer, mode.getDisplayName(), x + 14, ty, 0xFF70707A, false);
                ctx.drawText(textRenderer, mode.getValue(), x + PANEL_W - 7 - textRenderer.getWidth(mode.getValue()), ty, Theme.accent(), false);
            } else {
                boolean option = row.option() != null;
                boolean on = option ? ((BooleanSetting) row.option()).getValue() : row.element().isEnabled();
                String label = option ? row.option().getDisplayName()
                    : binding == row.element() ? "[press key]" : row.element().title();
                ctx.drawText(textRenderer, label, x + (option ? 14 : 8), ty, on ? 0xFFFFFFFF : 0xFF8A8A92, false);
                Draw.rounded(ctx, bx, by, bx + bs, by + bs, 4, 0xFF4A4A62);
                Draw.rounded(ctx, bx + 1, by + 1, bx + bs - 1, by + bs - 1, 3, 0xFF25252C);
                if (on) tick(ctx, bx + bs / 2 - 4, by + bs / 2 - 3, Theme.accent());
            }
            ry += rh;
        }
        String hint = "Drag to move  -  Right click: options  -  ESC: back";
        ctx.drawText(textRenderer, hint, (width - textRenderer.getWidth(hint)) / 2, 4, 0xC0FFFFFF, true);
    }

    private void slide(int mx) {
        int x1 = panelX + SLIDER_X, x2 = panelX + PANEL_W - 9;
        sliding.setNormalizedValue(Math.max(0, Math.min(1, (mx - x1) / (double) (x2 - x1))));
    }

    private static void tick(DrawContext ctx, int x, int y, int color) {
        for (int i = 0; i < 3; i++) ctx.fill(x + i, y + 2 + i, x + i + 1, y + 4 + i, color);
        for (int i = 0; i < 5; i++) ctx.fill(x + 3 + i, y + 4 - i, x + 4 + i, y + 6 - i, color);
    }

    private static void outline(DrawContext ctx, int x, int y, int w, int h, int color) {
        ctx.fill(x, y, x + w, y + 1, color);
        ctx.fill(x, y + h - 1, x + w, y + h, color);
        ctx.fill(x, y + 1, x + 1, y + h - 1, color);
        ctx.fill(x + w - 1, y + 1, x + w, y + h - 1, color);
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        int button = click.button();
        int mx = (int) click.x(), my = (int) click.y();
        if (mx >= panelX && mx < panelX + PANEL_W && my >= panelY && my < panelY + panelHeight()) {
            if (my < panelY + HANDLE_H) {
                if (button == 0) {
                    movingPanel = true;
                    grabX = mx - panelX;
                    grabY = my - panelY;
                }
                return true;
            }
            List<Row> rows = rows();
            int i = (my - panelY - HANDLE_H) / rowHeight();
            if (i >= rows.size()) return true;
            Row row = rows.get(i);
            if (row.option() instanceof NumberSetting n) {
                if (button == 0) {
                    sliding = n;
                    slide(mx);
                }
            } else if (row.option() instanceof BooleanSetting b) {
                b.toggle();
            } else if (row.option() instanceof ModeSetting mode) {
                if (button == 1) mode.previous(); else mode.next();
            } else if (button == 0) {
                row.element().toggle();
            } else if (button == 1) {
                expanded = expanded == row.element() ? null : row.element();
                clampPanel();
            } else if (button == 2) {
                binding = row.element();
            }
            Config.save();
            return true;
        }
        if (button == 1) {
            List<HudModule> all = elements();
            for (int i = all.size() - 1; i >= 0; i--) {
                HudModule h = all.get(i);
                if (h.isEnabled() && mx >= h.x() && mx < h.x() + h.width() && my >= h.y() && my < h.y() + h.height()) {
                    expanded = h;
                    clampPanel();
                    break;
                }
            }
        }
        if (button != 0) return true;
        List<HudModule> list = elements();
        for (int i = list.size() - 1; i >= 0; i--) {
            HudModule h = list.get(i);
            if (h.isEnabled() && mx >= h.x() && mx < h.x() + h.width() && my >= h.y() && my < h.y() + h.height()) {
                moving = h;
                grabX = mx - h.x();
                grabY = my - h.y();
                break;
            }
        }
        return true;
    }

    @Override
    public boolean mouseDragged(Click click, double dx, double dy) {
        int mx = (int) click.x(), my = (int) click.y();
        if (sliding != null) {
            slide(mx);
        } else if (movingPanel) {
            panelX = mx - grabX;
            panelY = my - grabY;
            clampPanel();
        } else if (moving != null) {
            moving.moveTo(mx - grabX, my - grabY, width, height);
        }
        return true;
    }

    @Override
    public boolean mouseReleased(Click click) {
        movingPanel = false;
        if (sliding != null) {
            sliding = null;
            Config.save();
        }
        if (moving != null) {
            moving = null;
            Config.save();
        }
        return true;
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        if (binding != null) {
            int key = input.key();
            if (key != GLFW.GLFW_KEY_ESCAPE) {
                binding.setKeyBind(key == GLFW.GLFW_KEY_DELETE || key == GLFW.GLFW_KEY_BACKSPACE ? -1 : key);
                Config.save();
            }
            binding = null;
            return true;
        }
        if (input.key() == GLFW.GLFW_KEY_ESCAPE) {
            close();
            return true;
        }
        return super.keyPressed(input);
    }

    @Override
    public void close() {
        client.setScreen(new HorizonScreen());
    }

    @Override
    public void removed() {
        moving = null;
        sliding = null;
        Config.save();
        super.removed();
    }
}
