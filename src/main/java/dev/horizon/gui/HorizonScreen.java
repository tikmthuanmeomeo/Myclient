package dev.horizon.gui;

import dev.horizon.Config;
import dev.horizon.Theme;
import dev.zenoware.Zenoware;
import dev.zenoware.module.BooleanSetting;
import dev.zenoware.module.Category;
import dev.zenoware.module.ModeSetting;
import dev.zenoware.module.Module;
import dev.zenoware.module.NumberSetting;
import dev.zenoware.module.Setting;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.IntConsumer;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

/** Horizontal click GUI: one column per category side by side. Left click toggles, right click opens settings. */
public class HorizonScreen extends Screen {
    private static final String[] COLUMNS = {"Combat", "Visual", "Base Finder", "Color"};
    private static final int COLOR_COL = 3;
    private static final int[][] ACCENT_PRESETS = {
        {140, 100, 255}, {70, 140, 255}, {60, 210, 230}, {80, 220, 120},
        {240, 200, 60}, {255, 140, 60}, {255, 80, 90}, {255, 110, 200}
    };
    private static final int[][] BG_PRESETS = {
        {16, 16, 24}, {6, 6, 8}, {10, 16, 34}, {24, 12, 36}, {12, 24, 20}, {30, 14, 16}
    };
    private static final Set<Module> EXPANDED = new HashSet<>();
    private static final double[] SCROLL = new double[COLUMNS.length];

    private final double[] maxScroll = new double[COLUMNS.length];
    private final int[] colX = new int[COLUMNS.length];
    private int colW, listTop, listBottom;
    private Module binding;
    private String hoverTip = "";

    private int px, py, pw, ph, cx, cy, cw, ch;

    private static final class Region {
        final int x1, y1, x2, y2;
        final IntConsumer click;
        final IntConsumer drag;
        final String tip;

        Region(int x1, int y1, int x2, int y2, IntConsumer click, IntConsumer drag, String tip) {
            this.x1 = x1; this.y1 = y1; this.x2 = x2; this.y2 = y2;
            this.click = click; this.drag = drag; this.tip = tip;
        }
    }

    private final List<Region> regions = new ArrayList<>();
    private Region active;
    private final List<int[]> clipStack = new ArrayList<>();

    public HorizonScreen() {
        super(Text.literal("Horizon"));
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void removed() {
        Config.save();
        super.removed();
    }

    // ---------- clip + regions ----------
    private void pushClip(int x1, int y1, int x2, int y2) {
        if (!clipStack.isEmpty()) {
            int[] t = clipStack.get(clipStack.size() - 1);
            x1 = Math.max(x1, t[0]); y1 = Math.max(y1, t[1]);
            x2 = Math.min(x2, t[2]); y2 = Math.min(y2, t[3]);
        }
        clipStack.add(new int[]{x1, y1, x2, y2});
    }

    private void popClip() {
        clipStack.remove(clipStack.size() - 1);
    }

    private void addRegion(int x1, int y1, int x2, int y2, IntConsumer click, IntConsumer drag, String tip) {
        if (!clipStack.isEmpty()) {
            int[] t = clipStack.get(clipStack.size() - 1);
            x1 = Math.max(x1, t[0]); y1 = Math.max(y1, t[1]);
            x2 = Math.min(x2, t[2]); y2 = Math.min(y2, t[3]);
        }
        if (x2 <= x1 || y2 <= y1) return;
        regions.add(new Region(x1, y1, x2, y2, click, drag, tip));
    }

    private boolean over(int mx, int my, int x1, int y1, int x2, int y2) {
        return mx >= x1 && mx < x2 && my >= y1 && my < y2;
    }

    private String fit(String s, int maxW) {
        if (textRenderer.getWidth(s) <= maxW) return s;
        while (s.length() > 1 && textRenderer.getWidth(s + "..") > maxW) s = s.substring(0, s.length() - 1);
        return s + "..";
    }

    private void text(DrawContext ctx, String s, int x, int y, int color) {
        ctx.drawText(textRenderer, s, x, y, color, false);
    }

    private void textRight(DrawContext ctx, String s, int xRight, int y, int color) {
        ctx.drawText(textRenderer, s, xRight - textRenderer.getWidth(s), y, color, false);
    }

    // ---------- render ----------
    @Override
    public void render(DrawContext ctx, int mx, int my, float delta) {
        super.render(ctx, mx, my, delta);
        regions.clear();
        clipStack.clear();
        hoverTip = "";

        pw = Math.min(width - 20, 900);
        ph = Math.min(height - 20, 420);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        cx = px + 8;
        cy = py + 28;
        cw = pw - 16;
        ch = ph - 28 - 22;

        int accent = Theme.accent();
        Draw.rrect(ctx, px - 1, py - 1, px + pw + 1, py + ph + 1, Theme.accentAlpha(0x70));
        Draw.rrect(ctx, px, py, px + pw, py + ph, Theme.panel());
        Draw.rrect(ctx, px, py, px + pw, py + 24, Theme.shade(8));
        text(ctx, "HORIZON", px + 12, py + 8, accent);

        int gap = 8;
        colW = (cw - gap * (COLUMNS.length - 1)) / COLUMNS.length;
        listTop = cy + 24;
        listBottom = cy + ch;
        for (int i = 0; i < COLUMNS.length; i++) {
            int x = cx + i * (colW + gap);
            colX[i] = x;
            Draw.rrect(ctx, x, cy, x + colW, cy + 20, Theme.shade(14));
            ctx.fill(x + 6, cy + 19, x + colW - 6, cy + 20, accent);
            int tw = textRenderer.getWidth(COLUMNS[i]);
            text(ctx, COLUMNS[i], x + (colW - tw) / 2, cy + 6, Theme.text());

            pushClip(x, listTop, x + colW, listBottom);
            ctx.enableScissor(x, listTop, x + colW, listBottom);
            double sc = Math.max(0, Math.min(maxScroll[i], SCROLL[i]));
            SCROLL[i] = sc;
            int contentH = i == COLOR_COL
                ? renderColor(ctx, x, colW, listTop - (int) sc)
                : renderColumn(ctx, i, x, colW, listTop - (int) sc, mx, my);
            maxScroll[i] = Math.max(0, contentH - (listBottom - listTop));
            ctx.disableScissor();
            popClip();

            if (maxScroll[i] > 0) {
                int trackH = listBottom - listTop;
                int barH = (int) Math.max(14, trackH * (trackH / (double) contentH));
                int barY = listTop + (int) ((trackH - barH) * (sc / maxScroll[i]));
                ctx.fill(x + colW - 2, barY, x + colW, barY + barH, Theme.accentAlpha(0xA0));
            }
        }

        String foot = hoverTip.isEmpty()
            ? (binding != null ? "Press a key for " + binding.getName() + "  (Esc = cancel, Del = clear)"
                : "Left click: toggle  |  Right click: settings  |  Middle click: bind key  |  Scroll: scroll column")
            : hoverTip;
        text(ctx, fit(foot, pw - 24), px + 12, py + ph - 15, Theme.subText());
    }

    private List<Module> modulesFor(int col) {
        Category c = col == 0 ? Category.COMBAT : col == 1 ? Category.VISUAL : Category.BASEFINDER;
        List<Module> out = new ArrayList<>();
        for (Module m : Zenoware.getInstance().getModuleManager().all()) {
            if (m.getCategory() == c) out.add(m);
        }
        return out;
    }

    private int rowHeight(Setting<?> s) {
        return s instanceof NumberSetting ? 24 : 17;
    }

    /** Draws one category column starting at y; returns the content height. */
    private int renderColumn(DrawContext ctx, int col, int x, int w, int y0, int mx, int my) {
        List<Module> mods = modulesFor(col);
        if (mods.isEmpty()) {
            text(ctx, "No modules here yet.", x + 4, y0 + 4, Theme.subText());
            return 20;
        }
        int y = y0;
        for (Module m : mods) {
            y += drawModule(ctx, m, x, y, w, mx, my) + 3;
        }
        return y - y0;
    }

    private int drawModule(DrawContext ctx, Module m, int x, int y, int w, int mx, int my) {
        boolean on = m.isEnabled();
        int rowH = 20;
        boolean hov = over(mx, my, x, y, x + w, y + rowH) && over(mx, my, x, listTop, x + w, listBottom);
        Draw.rrect(ctx, x, y, x + w, y + rowH, on ? Theme.accentAlpha(0xC8) : Theme.shade(hov ? 30 : 18));
        text(ctx, fit(m.getName(), w - 44), x + 8, y + 6, on ? 0xFFFFFFFF : Theme.text());
        String right = binding == m ? "[...]" : (m.getKeyBind() > 0 ? "[" + keyName(m.getKeyBind()) + "]" : (EXPANDED.contains(m) ? "v" : ">"));
        textRight(ctx, right, x + w - 7, y + 6, on ? 0xFFFFFFFF : Theme.subText());
        final Module mod = m;
        addRegion(x, y, x + w, y + rowH, b -> {
            if (b == 0) { mod.toggle(); Config.save(); }
            else if (b == 1) { if (!EXPANDED.remove(mod)) EXPANDED.add(mod); }
            else if (b == 2) binding = (binding == mod) ? null : mod;
        }, null, m.getName() + ": " + m.getDescription());
        if (hov) hoverTip = m.getName() + ": " + m.getDescription();
        if (!EXPANDED.contains(m)) return rowH;

        List<Setting<?>> vis = new ArrayList<>();
        for (Setting<?> s : m.getSettings()) if (s.isVisible()) vis.add(s);
        int total = 0;
        for (Setting<?> s : vis) total += rowHeight(s);
        if (vis.isEmpty()) total = 17;
        int sy = y + rowH;
        ctx.fill(x + 2, sy, x + w - 2, sy + total + 2, Theme.shade(10));
        if (vis.isEmpty()) {
            text(ctx, "No settings", x + 9, sy + 5, Theme.subText());
            return rowH + total + 2;
        }
        int ry = sy + 1;
        for (Setting<?> s : vis) {
            int rh = rowHeight(s);
            drawSetting(ctx, s, x + 2, ry, w - 4, rh, mx, my);
            ry += rh;
        }
        return rowH + total + 2;
    }

    private void drawSetting(DrawContext ctx, Setting<?> s, int x, int ry, int w, int rh, int mx, int my) {
        int accent = Theme.accent();
        boolean hov = over(mx, my, x, ry, x + w, ry + rh) && over(mx, my, cx, cy, cx + cw, cy + ch);
        if (hov) {
            ctx.fill(x + 2, ry, x + w - 2, ry + rh, Theme.shade(24));
            hoverTip = s.getDisplayName() + ": " + s.getDescription();
        }
        String tip = s.getDisplayName() + ": " + s.getDescription();
        if (s instanceof BooleanSetting b) {
            text(ctx, fit(s.getDisplayName(), w - 56), x + 9, ry + 5, Theme.text());
            boolean v = b.getValue();
            int px1 = x + w - 32, py1 = ry + 4;
            Draw.rrect(ctx, px1, py1, px1 + 22, py1 + 10, v ? Theme.accentAlpha(0xFF) : Theme.shade(40));
            int kx = v ? px1 + 13 : px1 + 1;
            ctx.fill(kx, py1 + 1, kx + 8, py1 + 9, 0xFFFFFFFF);
            addRegion(x, ry, x + w, ry + rh, bt -> { if (bt == 0) b.toggle(); }, null, tip);
        } else if (s instanceof ModeSetting mo) {
            text(ctx, fit(s.getDisplayName(), w / 2 - 6), x + 9, ry + 5, Theme.text());
            textRight(ctx, fit(mo.getValue(), w / 2 - 8), x + w - 9, ry + 5, accent);
            addRegion(x, ry, x + w, ry + rh, bt -> { if (bt == 0) mo.next(); else if (bt == 1) mo.previous(); }, null, tip);
        } else if (s instanceof NumberSetting n) {
            text(ctx, fit(s.getDisplayName(), w - 60), x + 9, ry + 3, Theme.text());
            textRight(ctx, n.valueLabel(), x + w - 9, ry + 3, accent);
            int bx1 = x + 9, bx2 = x + w - 9, by = ry + 15;
            ctx.fill(bx1, by, bx2, by + 4, Theme.shade(40));
            double t = Math.max(0, Math.min(1, n.getNormalizedValue()));
            int fillX = bx1 + (int) ((bx2 - bx1) * t);
            ctx.fill(bx1, by, fillX, by + 4, accent);
            ctx.fill(fillX - 1, by - 2, fillX + 2, by + 6, 0xFFFFFFFF);
            final int fx1 = bx1, fx2 = bx2;
            addRegion(x, ry, x + w, ry + rh, bt -> { }, mxx -> {
                double tt = Math.max(0, Math.min(1, (mxx - fx1) / (double) (fx2 - fx1)));
                n.setNormalizedValue(tt);
            }, tip);
        } else {
            text(ctx, fit(s.getDisplayName() + ": " + s.getValueAsString(), w - 18), x + 9, ry + 5, Theme.text());
        }
    }

    private String keyName(int key) {
        String n = GLFW.glfwGetKeyName(key, 0);
        if (n != null) return n.toUpperCase();
        return switch (key) {
            case GLFW.GLFW_KEY_RIGHT_SHIFT -> "RSHIFT";
            case GLFW.GLFW_KEY_LEFT_SHIFT -> "LSHIFT";
            case GLFW.GLFW_KEY_RIGHT_CONTROL -> "RCTRL";
            case GLFW.GLFW_KEY_LEFT_CONTROL -> "LCTRL";
            case GLFW.GLFW_KEY_LEFT_ALT -> "LALT";
            case GLFW.GLFW_KEY_RIGHT_ALT -> "RALT";
            case GLFW.GLFW_KEY_TAB -> "TAB";
            case GLFW.GLFW_KEY_SPACE -> "SPACE";
            default -> "K" + key;
        };
    }

    // ---------- color column ----------
    private int renderColor(DrawContext ctx, int x, int w, int y0) {
        int y = y0 + 2;
        colorTitle(ctx, "Accent color", x + 2, y);
        y += 16;
        y = slider(ctx, "Red", x + 2, y, w - 6, Theme.accentR, 0, 255, v -> { Theme.accentR = v; Theme.rainbow = false; });
        y = slider(ctx, "Green", x + 2, y, w - 6, Theme.accentG, 0, 255, v -> { Theme.accentG = v; Theme.rainbow = false; });
        y = slider(ctx, "Blue", x + 2, y, w - 6, Theme.accentB, 0, 255, v -> { Theme.accentB = v; Theme.rainbow = false; });
        y = swatches(ctx, x + 2, y + 2, w - 6, ACCENT_PRESETS, p -> {
            Theme.accentR = p[0]; Theme.accentG = p[1]; Theme.accentB = p[2]; Theme.rainbow = false;
        });
        toggleRow(ctx, "Rainbow accent", x + 2, y + 4, w - 6, Theme.rainbow, () -> Theme.rainbow = !Theme.rainbow);
        y += 26;

        colorTitle(ctx, "Background color", x + 2, y);
        y += 16;
        y = slider(ctx, "Red", x + 2, y, w - 6, Theme.bgR, 0, 255, v -> Theme.bgR = v);
        y = slider(ctx, "Green", x + 2, y, w - 6, Theme.bgG, 0, 255, v -> Theme.bgG = v);
        y = slider(ctx, "Blue", x + 2, y, w - 6, Theme.bgB, 0, 255, v -> Theme.bgB = v);
        y = slider(ctx, "Opacity", x + 2, y, w - 6, Theme.bgAlpha, 90, 255, v -> Theme.bgAlpha = v);
        y = swatches(ctx, x + 2, y + 2, w - 6, BG_PRESETS, p -> { Theme.bgR = p[0]; Theme.bgG = p[1]; Theme.bgB = p[2]; });

        Draw.rrect(ctx, x + 2, y + 2, x + 2 + 100, y + 20, Theme.shade(30));
        text(ctx, "Reset colors", x + 14, y + 7, Theme.text());
        addRegion(x + 2, y + 2, x + 2 + 100, y + 20, b -> {
            Theme.accentR = 140; Theme.accentG = 100; Theme.accentB = 255;
            Theme.bgR = 16; Theme.bgG = 16; Theme.bgB = 24; Theme.bgAlpha = 235; Theme.rainbow = false;
        }, null, "Restore the default look");
        return y + 24 - y0;
    }

    private int swatches(DrawContext ctx, int x, int y, int w, int[][] presets, java.util.function.Consumer<int[]> apply) {
        int size = Math.max(10, Math.min(18, (w - 4 * (presets.length - 1)) / presets.length));
        for (int i = 0; i < presets.length; i++) {
            final int[] p = presets[i];
            int sx = x + i * (size + 4);
            Draw.rrect(ctx, sx, y, sx + size, y + size, 0xFF000000 | (p[0] << 16) | (p[1] << 8) | p[2]);
            addRegion(sx, y, sx + size, y + size, b -> apply.accept(p), null, "Preset");
        }
        return y + size + 8;
    }

    private void colorTitle(DrawContext ctx, String s, int x, int y) {
        text(ctx, s, x, y, Theme.accent());
        ctx.fill(x, y + 11, x + textRenderer.getWidth(s), y + 12, Theme.accentAlpha(0x60));
    }

    private int slider(DrawContext ctx, String label, int x, int y, int w, int value, int min, int max, java.util.function.IntConsumer set) {
        text(ctx, label, x, y, Theme.text());
        textRight(ctx, String.valueOf(value), x + w, y, Theme.accent());
        int by = y + 12;
        ctx.fill(x, by, x + w, by + 4, Theme.shade(40));
        double t = (value - min) / (double) (max - min);
        int fx = x + (int) (w * t);
        ctx.fill(x, by, fx, by + 4, Theme.accent());
        ctx.fill(fx - 1, by - 2, fx + 2, by + 6, 0xFFFFFFFF);
        addRegion(x - 2, y - 2, x + w + 2, by + 8, b -> { }, mxx -> {
            double tt = Math.max(0, Math.min(1, (mxx - x) / (double) w));
            set.accept(min + (int) Math.round((max - min) * tt));
        }, label);
        return y + 24;
    }

    private void toggleRow(DrawContext ctx, String label, int x, int y, int w, boolean v, Runnable toggle) {
        text(ctx, label, x, y + 2, Theme.text());
        int px1 = x + w - 24;
        Draw.rrect(ctx, px1, y, px1 + 22, y + 10, v ? Theme.accentAlpha(0xFF) : Theme.shade(40));
        int kx = v ? px1 + 13 : px1 + 1;
        ctx.fill(kx, y + 1, kx + 8, y + 9, 0xFFFFFFFF);
        addRegion(x, y - 2, x + w, y + 12, b -> toggle.run(), null, label);
    }

    // ---------- input ----------
    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        int mx = (int) click.x();
        int my = (int) click.y();
        int btn = click.button();
        for (int i = regions.size() - 1; i >= 0; i--) {
            Region r = regions.get(i);
            if (mx >= r.x1 && mx < r.x2 && my >= r.y1 && my < r.y2) {
                r.click.accept(btn);
                if (btn == 0 && r.drag != null) {
                    active = r;
                    r.drag.accept(mx);
                }
                return true;
            }
        }
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseDragged(Click click, double dx, double dy) {
        if (active != null && active.drag != null) {
            active.drag.accept((int) click.x());
            return true;
        }
        return super.mouseDragged(click, dx, dy);
    }

    @Override
    public boolean mouseReleased(Click click) {
        if (active != null) {
            active = null;
            Config.save();
            return true;
        }
        return super.mouseReleased(click);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        for (int i = 0; i < COLUMNS.length; i++) {
            if (mouseX >= colX[i] && mouseX < colX[i] + colW) {
                SCROLL[i] = Math.max(0, Math.min(maxScroll[i], SCROLL[i] - vertical * 24));
                return true;
            }
        }
        return true;
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        int key = input.key();
        if (binding != null) {
            if (key == GLFW.GLFW_KEY_ESCAPE) {
                binding = null;
            } else if (key == GLFW.GLFW_KEY_DELETE || key == GLFW.GLFW_KEY_BACKSPACE) {
                binding.setKeyBind(-1);
                binding = null;
                Config.save();
            } else {
                binding.setKeyBind(key);
                binding = null;
                Config.save();
            }
            return true;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE || key == GLFW.GLFW_KEY_RIGHT_SHIFT) {
            close();
            return true;
        }
        return super.keyPressed(input);
    }
}
