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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntConsumer;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

public class HorizonScreen extends Screen {
    private static final String[] TABS = {"Combat", "Visual", "Base Finder", "Color"};
    private static int lastTab = 0;
    private static final int[][] ACCENT_PRESETS = {
        {140, 100, 255}, {70, 140, 255}, {60, 210, 230}, {80, 220, 120},
        {240, 200, 60}, {255, 140, 60}, {255, 80, 90}, {255, 110, 200}
    };
    private static final int[][] BG_PRESETS = {
        {16, 16, 24}, {6, 6, 8}, {10, 16, 34}, {24, 12, 36}, {12, 24, 20}, {30, 14, 16}
    };

    private int tab = lastTab;
    private double scrollX = 0;
    private final Map<Module, Double> scrollY = new HashMap<>();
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

    private static final class CardRect {
        Module module;
        int x1, y1, x2, y2;
        double maxScroll;
    }

    private final List<Region> regions = new ArrayList<>();
    private final List<CardRect> cards = new ArrayList<>();
    private Region active;
    private final List<int[]> clipStack = new ArrayList<>();
    private double maxScrollX = 0;

    public HorizonScreen() {
        super(Text.literal("Horizon"));
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void removed() {
        lastTab = tab;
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
        cards.clear();
        clipStack.clear();
        hoverTip = "";

        pw = Math.min(width - 30, 860);
        ph = Math.min(height - 30, 400);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        cx = px + 10;
        cy = py + 38;
        cw = pw - 20;
        ch = ph - 38 - 24;

        int accent = Theme.accent();
        Draw.rrect(ctx, px - 1, py - 1, px + pw + 1, py + ph + 1, Theme.accentAlpha(0x70));
        Draw.rrect(ctx, px, py, px + pw, py + ph, Theme.panel());
        Draw.rrect(ctx, px, py, px + pw, py + 30, Theme.shade(8));

        text(ctx, "HORIZON", px + 14, py + 11, accent);
        int tx = px + 14 + textRenderer.getWidth("HORIZON") + 22;
        for (int i = 0; i < TABS.length; i++) {
            final int idx = i;
            int w = textRenderer.getWidth(TABS[i]) + 22;
            boolean sel = tab == i;
            boolean hov = over(mx, my, tx, py + 4, tx + w, py + 28);
            if (sel) {
                Draw.rrect(ctx, tx, py + 5, tx + w, py + 26, Theme.accentAlpha(0x38));
                ctx.fill(tx + 6, py + 26, tx + w - 6, py + 28, accent);
            } else if (hov) {
                Draw.rrect(ctx, tx, py + 5, tx + w, py + 26, Theme.shade(22));
            }
            text(ctx, TABS[i], tx + 11, py + 11, sel ? Theme.text() : Theme.subText());
            regions.add(new Region(tx, py + 4, tx + w, py + 28, b -> { tab = idx; scrollX = 0; }, null, ""));
            tx += w + 4;
        }

        pushClip(cx, cy, cx + cw, cy + ch);
        ctx.enableScissor(cx, cy, cx + cw, cy + ch);
        if (tab == 3) renderColor(ctx, mx, my);
        else renderModules(ctx, mx, my);
        ctx.disableScissor();
        popClip();

        String foot = hoverTip.isEmpty()
            ? (binding != null ? "Press a key for " + binding.getName() + "  (Esc = cancel, Del = clear)"
                : "Left click: toggle  |  Right click module: bind key  |  Scroll: settings  |  Shift+Scroll: move sideways")
            : hoverTip;
        text(ctx, fit(foot, pw - 24), px + 12, py + ph - 16, Theme.subText());

        if (tab != 3 && maxScrollX > 0) {
            int trackX1 = cx, trackX2 = cx + cw;
            int barW = (int) Math.max(30, (double) cw * cw / (cw + maxScrollX));
            int barX = trackX1 + (int) ((trackX2 - trackX1 - barW) * (scrollX / maxScrollX));
            ctx.fill(barX, cy + ch + 2, barX + barW, cy + ch + 4, Theme.accentAlpha(0xA0));
        }
    }

    private List<Module> modulesFor(int t) {
        Category c = t == 0 ? Category.COMBAT : t == 1 ? Category.VISUAL : Category.BASEFINDER;
        List<Module> out = new ArrayList<>();
        for (Module m : Zenoware.getInstance().getModuleManager().all()) {
            if (m.getCategory() == c) out.add(m);
        }
        return out;
    }

    private void renderModules(DrawContext ctx, int mx, int my) {
        List<Module> mods = modulesFor(tab);
        int cardW = 164, gap = 10;
        int total = mods.size() * (cardW + gap) - gap;
        maxScrollX = Math.max(0, total - cw);
        scrollX = Math.max(0, Math.min(maxScrollX, scrollX));
        if (mods.isEmpty()) {
            text(ctx, "No modules here yet.", cx + 10, cy + 10, Theme.subText());
            return;
        }
        for (int i = 0; i < mods.size(); i++) {
            int x = cx + i * (cardW + gap) - (int) scrollX;
            if (x + cardW < cx || x > cx + cw) continue;
            drawCard(ctx, mods.get(i), x, cy + 2, cardW, ch - 6, mx, my);
        }
    }

    private int rowHeight(Setting<?> s) {
        return s instanceof NumberSetting ? 24 : 17;
    }

    private void drawCard(DrawContext ctx, Module m, int x, int y, int w, int h, int mx, int my) {
        boolean on = m.isEnabled();
        int accent = Theme.accent();
        Draw.rrect(ctx, x, y, x + w, y + h, Theme.shade(10));
        int headH = 26;
        boolean headHover = over(mx, my, x, y, x + w, y + headH);
        Draw.rrect(ctx, x, y, x + w, y + headH, on ? Theme.accentAlpha(0xC8) : Theme.shade(headHover ? 30 : 22));
        text(ctx, fit(m.getName(), w - 40), x + 9, y + 9, on ? 0xFFFFFFFF : Theme.text());
        String keyLabel = binding == m ? "[...]" : (m.getKeyBind() > 0 ? "[" + keyName(m.getKeyBind()) + "]" : "");
        if (!keyLabel.isEmpty()) textRight(ctx, keyLabel, x + w - 8, y + 9, on ? 0xFFFFFFFF : Theme.subText());
        final Module mod = m;
        addRegion(x, y, x + w, y + headH, b -> {
            if (b == 0) { mod.toggle(); Config.save(); }
            else if (b == 1) binding = (binding == mod) ? null : mod;
        }, null, m.getName() + ": " + m.getDescription());
        if (headHover) hoverTip = m.getName() + ": " + m.getDescription();

        int areaTop = y + headH + 3, areaBottom = y + h - 3;
        List<Setting<?>> vis = new ArrayList<>();
        for (Setting<?> s : m.getSettings()) if (s.isVisible()) vis.add(s);
        int contentH = 0;
        for (Setting<?> s : vis) contentH += rowHeight(s);
        double maxScroll = Math.max(0, contentH - (areaBottom - areaTop));
        double sc = Math.max(0, Math.min(maxScroll, scrollY.getOrDefault(m, 0.0)));
        scrollY.put(m, sc);

        CardRect cr = new CardRect();
        cr.module = m; cr.x1 = x; cr.y1 = areaTop; cr.x2 = x + w; cr.y2 = areaBottom; cr.maxScroll = maxScroll;
        cards.add(cr);

        if (vis.isEmpty()) {
            text(ctx, "No settings", x + 9, areaTop + 4, Theme.subText());
            return;
        }
        pushClip(x, areaTop, x + w, areaBottom);
        ctx.enableScissor(x, areaTop, x + w, areaBottom);
        int ry = areaTop - (int) sc;
        for (Setting<?> s : vis) {
            int rh = rowHeight(s);
            if (ry + rh >= areaTop && ry <= areaBottom) drawSetting(ctx, s, x, ry, w, rh, mx, my);
            ry += rh;
        }
        ctx.disableScissor();
        popClip();

        if (maxScroll > 0) {
            int trackH = areaBottom - areaTop;
            int barH = (int) Math.max(14, trackH * (trackH / (double) contentH));
            int barY = areaTop + (int) ((trackH - barH) * (sc / maxScroll));
            ctx.fill(x + w - 3, barY, x + w - 1, barY + barH, Theme.accentAlpha(0xA0));
        }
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

    // ---------- color tab ----------
    private void renderColor(DrawContext ctx, int mx, int my) {
        int colW = Math.min(300, (cw - 30) / 2);
        int x1 = cx + 6, x2 = cx + 6 + colW + 18;
        int y = cy + 4;
        colorTitle(ctx, "Accent color", x1, y);
        y += 16;
        y = slider(ctx, "Red", x1, y, colW, Theme.accentR, 0, 255, v -> { Theme.accentR = v; Theme.rainbow = false; });
        y = slider(ctx, "Green", x1, y, colW, Theme.accentG, 0, 255, v -> { Theme.accentG = v; Theme.rainbow = false; });
        y = slider(ctx, "Blue", x1, y, colW, Theme.accentB, 0, 255, v -> { Theme.accentB = v; Theme.rainbow = false; });
        y += 4;
        for (int i = 0; i < ACCENT_PRESETS.length; i++) {
            final int[] p = ACCENT_PRESETS[i];
            int sx = x1 + i * 22;
            Draw.rrect(ctx, sx, y, sx + 18, y + 18, 0xFF000000 | (p[0] << 16) | (p[1] << 8) | p[2]);
            addRegion(sx, y, sx + 18, y + 18, b -> {
                Theme.accentR = p[0]; Theme.accentG = p[1]; Theme.accentB = p[2]; Theme.rainbow = false;
            }, null, "Accent preset");
        }
        y += 26;
        toggleRow(ctx, "Rainbow accent", x1, y, colW, Theme.rainbow, () -> Theme.rainbow = !Theme.rainbow);

        int y2 = cy + 4;
        colorTitle(ctx, "Background color", x2, y2);
        y2 += 16;
        y2 = slider(ctx, "Red", x2, y2, colW, Theme.bgR, 0, 255, v -> Theme.bgR = v);
        y2 = slider(ctx, "Green", x2, y2, colW, Theme.bgG, 0, 255, v -> Theme.bgG = v);
        y2 = slider(ctx, "Blue", x2, y2, colW, Theme.bgB, 0, 255, v -> Theme.bgB = v);
        y2 = slider(ctx, "Opacity", x2, y2, colW, Theme.bgAlpha, 90, 255, v -> Theme.bgAlpha = v);
        y2 += 4;
        for (int i = 0; i < BG_PRESETS.length; i++) {
            final int[] p = BG_PRESETS[i];
            int sx = x2 + i * 22;
            Draw.rrect(ctx, sx, y2, sx + 18, y2 + 18, 0xFF000000 | (p[0] << 16) | (p[1] << 8) | p[2]);
            ctx.fill(sx, y2 + 17, sx + 18, y2 + 18, Theme.shade(60));
            addRegion(sx, y2, sx + 18, y2 + 18, b -> { Theme.bgR = p[0]; Theme.bgG = p[1]; Theme.bgB = p[2]; }, null, "Background preset");
        }

        int bx = x2 + colW + 24;
        if (bx + 120 < cx + cw) {
            int bw = Math.min(130, cx + cw - bx - 6);
            colorTitle(ctx, "Preview", bx, cy + 4);
            int pyy = cy + 22;
            Draw.rrect(ctx, bx, pyy, bx + bw, pyy + 26, Theme.accentAlpha(0xC8));
            text(ctx, "AutoCrystal", bx + 9, pyy + 9, 0xFFFFFFFF);
            Draw.rrect(ctx, bx, pyy + 30, bx + bw, pyy + 56, Theme.shade(22));
            text(ctx, "AutoAnchor", bx + 9, pyy + 39, Theme.text());
            Draw.rrect(ctx, bx, pyy + 60, bx + bw, pyy + 76, Theme.shade(10));
            text(ctx, "Setting", bx + 9, pyy + 64, Theme.text());
            int pxx = bx + bw - 32;
            Draw.rrect(ctx, pxx, pyy + 64, pxx + 22, pyy + 74, Theme.accentAlpha(0xFF));
            ctx.fill(pxx + 13, pyy + 65, pxx + 21, pyy + 73, 0xFFFFFFFF);
        }

        int ry = cy + ch - 24;
        int rw = 110;
        Draw.rrect(ctx, x1, ry, x1 + rw, ry + 18, Theme.shade(30));
        text(ctx, "Reset colors", x1 + 12, ry + 5, Theme.text());
        addRegion(x1, ry, x1 + rw, ry + 18, b -> {
            Theme.accentR = 140; Theme.accentG = 100; Theme.accentB = 255;
            Theme.bgR = 16; Theme.bgG = 16; Theme.bgB = 24; Theme.bgAlpha = 235; Theme.rainbow = false;
        }, null, "Restore the default look");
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
        int mx = (int) click.comp_4798();
        int my = (int) click.comp_4799();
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
            active.drag.accept((int) click.comp_4798());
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
        if (tab == 3) return true;
        boolean shift = org.lwjgl.glfw.GLFW.glfwGetKey(client.getWindow().getHandle(), GLFW.GLFW_KEY_LEFT_SHIFT) == GLFW.GLFW_PRESS
            || org.lwjgl.glfw.GLFW.glfwGetKey(client.getWindow().getHandle(), GLFW.GLFW_KEY_RIGHT_SHIFT) == GLFW.GLFW_PRESS;
        if (horizontal != 0 || shift) {
            double d = horizontal != 0 ? horizontal : vertical;
            scrollX = Math.max(0, Math.min(maxScrollX, scrollX - d * 36));
            return true;
        }
        for (CardRect c : cards) {
            if (mouseX >= c.x1 && mouseX < c.x2 && mouseY >= c.y1 && mouseY < c.y2 && c.maxScroll > 0) {
                double cur = scrollY.getOrDefault(c.module, 0.0);
                scrollY.put(c.module, Math.max(0, Math.min(c.maxScroll, cur - vertical * 18)));
                return true;
            }
        }
        scrollX = Math.max(0, Math.min(maxScrollX, scrollX - vertical * 36));
        return true;
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        int key = input.comp_4795();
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
