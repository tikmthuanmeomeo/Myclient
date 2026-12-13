package com.elysiaaddon.addon.gui;

import com.elysiaaddon.addon.core.Category;
import com.elysiaaddon.addon.core.Module;
import com.elysiaaddon.addon.core.ModuleManager;
import com.elysiaaddon.addon.core.color.SettingColor;
import com.elysiaaddon.addon.core.settings.BoolSetting;
import com.elysiaaddon.addon.core.settings.ColorSetting;
import com.elysiaaddon.addon.core.settings.DoubleSetting;
import com.elysiaaddon.addon.core.settings.EnumSetting;
import com.elysiaaddon.addon.core.settings.IntSetting;
import com.elysiaaddon.addon.core.settings.Setting;
import com.elysiaaddon.addon.core.settings.SettingGroup;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;

/** ClickGUI tự thiết kế (mở bằng Right Shift): mỗi Category là 1 panel kéo được, cuộn được. */
public class ClickGuiScreen extends Screen {
    private static final int PANEL_W = 140;
    private static final int HEADER_H = 20;
    private static final int ROW_H = 16;
    private static final int SLIDER_H = 18;
    private static final int GAP = 10;

    private static final int ACCENT = 0xFF7C5CFF;
    private static final int ACCENT_2 = 0xFF3FA9FF;
    private static final int BG_PANEL = 0xE610111A;
    private static final int BG_ROW = 0xCC171826;
    private static final int BG_ROW_HOVER = 0xCC22243A;
    private static final int BG_SETTING = 0xCC0D0E16;
    private static final int TEXT = 0xFFE8E8F2;
    private static final int TEXT_DIM = 0xFF8D90A8;

    // Trạng thái giữ qua các lần mở GUI
    private static final List<Panel> PANELS = new ArrayList<>();
    private static final Set<Module> EXPANDED = new HashSet<>();

    private enum RowType { MODULE, GROUP, SETTING, COLOR_TITLE, COLOR_CHANNEL }

    private static final class Row {
        RowType type;
        int y;
        int h;
        Module module;
        Setting<?> setting;
        String label;
        int channel;
    }

    private static final class Panel {
        final Category category;
        int x;
        int y;
        int scroll;
        boolean open = true;

        Panel(Category category, int x, int y) {
            this.category = category;
            this.x = x;
            this.y = y;
        }
    }

    private Panel draggingPanel;
    private int dragOffX;
    private int dragOffY;
    private Row draggingRow;
    private int draggingRowPanelX;

    public ClickGuiScreen() {
        super(Text.literal("Elysia"));
    }

    @Override
    protected void init() {
        if (PANELS.isEmpty()) {
            int x = 20;
            for (Category c : Category.values()) {
                PANELS.add(new Panel(c, x, 20));
                x += PANEL_W + GAP;
            }
        }
    }

    @Override
    public void removed() {
        com.elysiaaddon.addon.core.ConfigManager.save();
        super.removed();
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    // ---------------------------------------------------------------- layout

    private List<Row> buildRows(Panel p) {
        List<Row> rows = new ArrayList<>();
        int y = 0;
        for (Module m : ModuleManager.get().byCategory(p.category)) {
            Row mr = new Row();
            mr.type = RowType.MODULE;
            mr.module = m;
            mr.label = m.name;
            mr.y = y;
            mr.h = ROW_H;
            rows.add(mr);
            y += ROW_H;
            if (!EXPANDED.contains(m)) continue;
            for (SettingGroup g : m.settings.groups()) {
                boolean any = false;
                for (Setting<?> s : g.all()) {
                    if (s.isVisible()) {
                        any = true;
                        break;
                    }
                }
                if (!any) continue;
                Row gr = new Row();
                gr.type = RowType.GROUP;
                gr.module = m;
                gr.label = g.name;
                gr.y = y;
                gr.h = 12;
                rows.add(gr);
                y += gr.h;
                for (Setting<?> s : g.all()) {
                    if (!s.isVisible()) continue;
                    if (s instanceof ColorSetting) {
                        Row t = new Row();
                        t.type = RowType.COLOR_TITLE;
                        t.module = m;
                        t.setting = s;
                        t.label = s.name;
                        t.y = y;
                        t.h = ROW_H;
                        rows.add(t);
                        y += t.h;
                        for (int ch = 0; ch < 4; ch++) {
                            Row c = new Row();
                            c.type = RowType.COLOR_CHANNEL;
                            c.module = m;
                            c.setting = s;
                            c.channel = ch;
                            c.label = new String[] {"R", "G", "B", "A"}[ch];
                            c.y = y;
                            c.h = 12;
                            rows.add(c);
                            y += c.h;
                        }
                    } else {
                        Row r = new Row();
                        r.type = RowType.SETTING;
                        r.module = m;
                        r.setting = s;
                        r.label = s.name;
                        r.y = y;
                        r.h = (s instanceof DoubleSetting || s instanceof IntSetting) ? SLIDER_H : ROW_H;
                        rows.add(r);
                        y += r.h;
                    }
                }
            }
        }
        return rows;
    }

    private int contentHeight(List<Row> rows) {
        if (rows.isEmpty()) return 0;
        Row last = rows.get(rows.size() - 1);
        return last.y + last.h;
    }

    private int maxBodyHeight(Panel p) {
        return Math.max(40, this.height - p.y - HEADER_H - 8);
    }

    private int clampScroll(Panel p, List<Row> rows) {
        int overflow = Math.max(0, contentHeight(rows) - maxBodyHeight(p));
        p.scroll = Math.max(0, Math.min(overflow, p.scroll));
        return p.scroll;
    }

    // ---------------------------------------------------------------- render

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        ctx.fill(0, 0, this.width, this.height, 0x88000000);
        TextRenderer tr = this.textRenderer;
        String hint = "Elysia  |  Right Shift: dong  |  Chuot trai: bat/tat  |  Chuot phai: mo cai dat";
        ctx.drawText(tr, hint, 8, this.height - 12, TEXT_DIM, true);

        for (Panel p : PANELS) {
            renderPanel(ctx, tr, p, mouseX, mouseY);
        }
    }

    private void renderPanel(DrawContext ctx, TextRenderer tr, Panel p, int mouseX, int mouseY) {
        ctx.fillGradient(p.x, p.y, p.x + PANEL_W, p.y + HEADER_H, ACCENT, ACCENT_2);
        ctx.drawText(tr, p.category.title, p.x + 6, p.y + (HEADER_H - 8) / 2, 0xFFFFFFFF, true);
        ctx.drawText(tr, p.open ? "-" : "+", p.x + PANEL_W - 12, p.y + (HEADER_H - 8) / 2, 0xFFFFFFFF, true);
        if (!p.open) return;

        List<Row> rows = buildRows(p);
        int scroll = clampScroll(p, rows);
        int bodyH = Math.min(contentHeight(rows), maxBodyHeight(p));
        int top = p.y + HEADER_H;
        ctx.fill(p.x, top, p.x + PANEL_W, top + Math.max(bodyH, 2), BG_PANEL);

        ctx.enableScissor(p.x, top, p.x + PANEL_W, top + bodyH);
        for (Row r : rows) {
            int ry = top + r.y - scroll;
            if (ry + r.h < top || ry > top + bodyH) continue;
            renderRow(ctx, tr, p, r, ry, mouseX, mouseY);
        }
        ctx.disableScissor();
    }

    private void renderRow(DrawContext ctx, TextRenderer tr, Panel p, Row r, int ry, int mouseX, int mouseY) {
        int x1 = p.x;
        int x2 = p.x + PANEL_W;
        boolean hover = mouseX >= x1 && mouseX < x2 && mouseY >= ry && mouseY < ry + r.h;
        int textY = ry + (r.h - 8) / 2;

        switch (r.type) {
            case MODULE -> {
                boolean on = r.module.isActive();
                ctx.fill(x1, ry, x2, ry + r.h, hover ? BG_ROW_HOVER : BG_ROW);
                if (on) {
                    ctx.fillGradient(x1, ry, x1 + 3, ry + r.h, ACCENT, ACCENT_2);
                }
                ctx.drawText(tr, r.label, x1 + 8, textY, on ? 0xFFFFFFFF : TEXT, true);
                boolean hasSettings = false;
                for (SettingGroup g : r.module.settings.groups()) {
                    if (!g.all().isEmpty()) hasSettings = true;
                }
                if (hasSettings) {
                    ctx.drawText(tr, EXPANDED.contains(r.module) ? "v" : ">", x2 - 12, textY, TEXT_DIM, true);
                }
            }
            case GROUP -> {
                ctx.fill(x1, ry, x2, ry + r.h, BG_SETTING);
                ctx.drawText(tr, r.label, x1 + 8, textY, ACCENT_2, false);
            }
            case SETTING -> renderSetting(ctx, tr, p, r, ry, hover, textY);
            case COLOR_TITLE -> {
                ctx.fill(x1, ry, x2, ry + r.h, hover ? BG_ROW_HOVER : BG_SETTING);
                ctx.drawText(tr, r.label, x1 + 8, textY, TEXT, false);
                SettingColor c = ((ColorSetting) r.setting).get();
                ctx.fill(x2 - 26, ry + 3, x2 - 6, ry + r.h - 3, 0xFF000000 | (c.getPacked() & 0xFFFFFF));
            }
            case COLOR_CHANNEL -> {
                ctx.fill(x1, ry, x2, ry + r.h, BG_SETTING);
                SettingColor c = ((ColorSetting) r.setting).get();
                int v = channelValue(c, r.channel);
                ctx.drawText(tr, r.label, x1 + 10, ry + 2, TEXT_DIM, false);
                int bx1 = x1 + 24;
                int bx2 = x2 - 30;
                ctx.fill(bx1, ry + 4, bx2, ry + r.h - 4, 0xFF232538);
                int fillTo = bx1 + (int) ((bx2 - bx1) * (v / 255.0));
                ctx.fill(bx1, ry + 4, fillTo, ry + r.h - 4, channelColor(r.channel));
                ctx.drawText(tr, Integer.toString(v), x2 - 26, ry + 2, TEXT_DIM, false);
            }
        }
    }

    private void renderSetting(DrawContext ctx, TextRenderer tr, Panel p, Row r, int ry, boolean hover, int textY) {
        int x1 = p.x;
        int x2 = p.x + PANEL_W;
        Setting<?> s = r.setting;
        ctx.fill(x1, ry, x2, ry + r.h, hover ? BG_ROW_HOVER : BG_SETTING);

        if (s instanceof BoolSetting b) {
            ctx.drawText(tr, r.label, x1 + 8, textY, TEXT, false);
            int bx = x2 - 24;
            boolean on = b.get();
            ctx.fill(bx, ry + 4, bx + 16, ry + r.h - 4, on ? ACCENT : 0xFF2A2C42);
            int knob = on ? bx + 9 : bx + 1;
            ctx.fill(knob, ry + 5, knob + 6, ry + r.h - 5, 0xFFFFFFFF);
        } else if (s instanceof EnumSetting<?> e) {
            ctx.drawText(tr, r.label, x1 + 8, textY, TEXT, false);
            String val = e.get().toString();
            ctx.drawText(tr, val, x2 - 8 - tr.getWidth(val), textY, ACCENT_2, false);
        } else if (s instanceof DoubleSetting d) {
            double t = (d.get() - d.sliderMin) / (d.sliderMax - d.sliderMin);
            drawSlider(ctx, tr, p, r, ry, t, String.format("%.2f", d.get()));
        } else if (s instanceof IntSetting i) {
            double t = (i.get() - i.sliderMin) / (double) Math.max(1, i.sliderMax - i.sliderMin);
            drawSlider(ctx, tr, p, r, ry, t, Integer.toString(i.get()));
        }
    }

    private void drawSlider(DrawContext ctx, TextRenderer tr, Panel p, Row r, int ry, double t, String valueText) {
        int x1 = p.x;
        int x2 = p.x + PANEL_W;
        t = Math.max(0.0, Math.min(1.0, t));
        ctx.drawText(tr, r.label, x1 + 8, ry + 1, TEXT, false);
        ctx.drawText(tr, valueText, x2 - 8 - tr.getWidth(valueText), ry + 1, TEXT_DIM, false);
        int bx1 = x1 + 8;
        int bx2 = x2 - 8;
        int by = ry + r.h - 6;
        ctx.fill(bx1, by, bx2, by + 3, 0xFF232538);
        ctx.fillGradient(bx1, by, bx1 + (int) ((bx2 - bx1) * t), by + 3, ACCENT, ACCENT_2);
    }

    private static int channelValue(SettingColor c, int ch) {
        return switch (ch) {
            case 0 -> c.r;
            case 1 -> c.g;
            case 2 -> c.b;
            default -> c.a;
        };
    }

    private static int channelColor(int ch) {
        return switch (ch) {
            case 0 -> 0xFFE04B4B;
            case 1 -> 0xFF4BD36A;
            case 2 -> 0xFF4B8BE0;
            default -> 0xFFB0B0C0;
        };
    }

    // ---------------------------------------------------------------- input

    private Panel panelAt(double mx, double my) {
        for (int i = PANELS.size() - 1; i >= 0; i--) {
            Panel p = PANELS.get(i);
            if (mx < p.x || mx >= p.x + PANEL_W || my < p.y) continue;
            if (my < p.y + HEADER_H) return p;
            if (!p.open) continue;
            List<Row> rows = buildRows(p);
            int bodyH = Math.min(contentHeight(rows), maxBodyHeight(p));
            if (my < p.y + HEADER_H + Math.max(bodyH, 2)) return p;
        }
        return null;
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        double mx = click.x();
        double my = click.y();
        int button = click.button();
        Panel p = panelAt(mx, my);
        if (p == null) return super.mouseClicked(click, doubled);

        // đưa panel được bấm lên trên cùng
        PANELS.remove(p);
        PANELS.add(p);

        if (my < p.y + HEADER_H) {
            if (button == 0) {
                draggingPanel = p;
                dragOffX = (int) mx - p.x;
                dragOffY = (int) my - p.y;
            } else if (button == 1) {
                p.open = !p.open;
            }
            return true;
        }

        List<Row> rows = buildRows(p);
        int scroll = clampScroll(p, rows);
        int top = p.y + HEADER_H;
        for (Row r : rows) {
            int ry = top + r.y - scroll;
            if (my < ry || my >= ry + r.h) continue;
            handleRowClick(p, r, mx, button);
            break;
        }
        return true;
    }

    private void handleRowClick(Panel p, Row r, double mx, int button) {
        switch (r.type) {
            case MODULE -> {
                if (button == 0) {
                    r.module.toggle();
                } else if (button == 1) {
                    if (EXPANDED.contains(r.module)) {
                        EXPANDED.remove(r.module);
                    } else {
                        EXPANDED.add(r.module);
                    }
                }
            }
            case SETTING -> {
                Setting<?> s = r.setting;
                if (s instanceof BoolSetting b) {
                    if (button == 0) b.set(!b.get());
                } else if (s instanceof EnumSetting<?> e) {
                    if (button == 0) e.cycle(1);
                    else if (button == 1) e.cycle(-1);
                } else if ((s instanceof DoubleSetting || s instanceof IntSetting) && button == 0) {
                    draggingRow = r;
                    draggingRowPanelX = p.x;
                    applySlider(r, mx, p.x);
                }
            }
            case COLOR_CHANNEL -> {
                if (button == 0) {
                    draggingRow = r;
                    draggingRowPanelX = p.x;
                    applySlider(r, mx, p.x);
                }
            }
            default -> { }
        }
    }

    private void applySlider(Row r, double mx, int panelX) {
        Setting<?> s = r.setting;
        if (r.type == RowType.COLOR_CHANNEL) {
            double t = clamp01((mx - (panelX + 24)) / (double) (PANEL_W - 24 - 30));
            ColorSetting cs = (ColorSetting) s;
            SettingColor c = new SettingColor(cs.get());
            int v = (int) Math.round(t * 255.0);
            switch (r.channel) {
                case 0 -> c.r = v;
                case 1 -> c.g = v;
                case 2 -> c.b = v;
                default -> c.a = v;
            }
            cs.set(c);
            return;
        }
        double t = clamp01((mx - (panelX + 8)) / (double) (PANEL_W - 16));
        if (s instanceof DoubleSetting d) {
            double v = d.sliderMin + t * (d.sliderMax - d.sliderMin);
            d.set(Math.round(v * 100.0) / 100.0);
        } else if (s instanceof IntSetting i) {
            int v = (int) Math.round(i.sliderMin + t * (i.sliderMax - i.sliderMin));
            i.set(v);
        }
    }

    private static double clamp01(double v) {
        return Math.max(0.0, Math.min(1.0, v));
    }

    @Override
    public boolean mouseDragged(Click click, double offsetX, double offsetY) {
        if (draggingPanel != null && click.button() == 0) {
            draggingPanel.x = (int) click.x() - dragOffX;
            draggingPanel.y = Math.max(0, (int) click.y() - dragOffY);
            return true;
        }
        if (draggingRow != null) {
            applySlider(draggingRow, click.x(), draggingRowPanelX);
            return true;
        }
        return super.mouseDragged(click, offsetX, offsetY);
    }

    @Override
    public boolean mouseReleased(Click click) {
        draggingPanel = null;
        draggingRow = null;
        return super.mouseReleased(click);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        Panel p = panelAt(mouseX, mouseY);
        if (p != null && p.open) {
            p.scroll -= (int) (verticalAmount * 14);
            clampScroll(p, buildRows(p));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        if (input.getKeycode() == org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT_SHIFT) {
            this.close();
            return true;
        }
        return super.keyPressed(input);
    }
}
