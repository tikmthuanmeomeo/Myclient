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
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntConsumer;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Style;
import net.minecraft.text.StyleSpriteSource;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

/** Click GUI: one vertical list, Combat on top, then Visual, Base Finder and Color. Right click opens a module's settings. */
public class HorizonScreen extends Screen {
    private static final String[] PAGES = {"Combat", "Visual", "Base Finder", "Movement", "Colors"};
    private static final int COLOR_PAGE = 4;
    private static final int[][] ACCENT_PRESETS = {
        {140, 100, 255}, {70, 140, 255}, {60, 210, 230}, {80, 220, 120},
        {240, 200, 60}, {255, 140, 60}, {255, 80, 90}, {255, 110, 200}
    };
    private static final int[][] BG_PRESETS = {
        {16, 16, 24}, {6, 6, 8}, {10, 16, 34}, {24, 12, 36}, {12, 24, 20}, {30, 14, 16}
    };
    // Inter faces copied from Zenoware's ClickUI (assets/horizon/font/*.json)
    private static final Identifier F_TITLE = Identifier.of("horizon", "title");
    private static final Identifier F_MODULE = Identifier.of("horizon", "module");
    private static final Identifier F_BODY = Identifier.of("horizon", "body");
    private static final Identifier F_SECTION = Identifier.of("horizon", "section");

    private static final Set<Module> EXPANDED = new HashSet<>();
    private static final double[] SCROLL = new double[5];
    private static int page;
    private final Map<Module, Float> hover = new HashMap<>();
    private final Map<Object, Float> anim = new HashMap<>();

    /** Eases a 0..1 value toward the on/off target; used by every switch so they slide instead of snapping. */
    private float animate(Object key, boolean target) {
        float goal = target ? 1f : 0f;
        float a = anim.getOrDefault(key, goal);
        a += (goal - a) * 0.28f;
        if (Math.abs(goal - a) < 0.01f) a = goal;
        anim.put(key, a);
        return a;
    }

    private double maxScroll;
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

    // ---------- clip + regions + text ----------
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

    private static Text styled(String s, Identifier font) {
        return Text.literal(s).setStyle(Style.EMPTY.withFont(new StyleSpriteSource.Font(font)));
    }

    private int tw(String s, Identifier font) {
        return textRenderer.getWidth(styled(s, font));
    }

    private int tw(String s) {
        return tw(s, F_BODY);
    }

    private String fit(String s, int maxW, Identifier font) {
        if (tw(s, font) <= maxW) return s;
        while (s.length() > 1 && tw(s + "..", font) > maxW) s = s.substring(0, s.length() - 1);
        return s + "..";
    }

    private String fit(String s, int maxW) {
        return fit(s, maxW, F_BODY);
    }

    private void text(DrawContext ctx, String s, int x, int y, int color, Identifier font) {
        ctx.drawText(textRenderer, styled(s, font), x, y, color, false);
    }

    private void text(DrawContext ctx, String s, int x, int y, int color) {
        text(ctx, s, x, y, color, F_BODY);
    }

    private void textRight(DrawContext ctx, String s, int xRight, int y, int color) {
        text(ctx, s, xRight - tw(s), y, color, F_BODY);
    }

    // ---------- render ----------
    @Override
    public void render(DrawContext ctx, int mx, int my, float delta) {
        super.render(ctx, mx, my, delta);
        regions.clear();
        clipStack.clear();
        hoverTip = "";

        pw = Math.min(width - 24, 580);
        ph = Math.min(height - 24, 360);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        int sb = 132;
        int accent = Theme.accent();

        Draw.rrect(ctx, px - 1, py - 1, px + pw + 1, py + ph + 1, Theme.accentAlpha(0x50));
        Draw.rrect(ctx, px, py, px + pw, py + ph, Theme.panel());
        Draw.rrect(ctx, px, py, px + sb, py + ph, Theme.shade(6));
        ctx.fill(px + sb, py + 4, px + sb + 1, py + ph - 4, Theme.shade(28));

        // sidebar: logo, nav
        Draw.logo(ctx, px + 12, py + 12, 26);
        text(ctx, "Horizon", px + 44, py + 14, 0xFFFFFFFF, F_MODULE);
        text(ctx, "Version 1.0", px + 44, py + 26, Theme.subText(), F_SECTION);
        text(ctx, "MODULES", px + 14, py + 54, Theme.subText(), F_SECTION);
        int ny = py + 68;
        for (int i = 0; i < 4; i++) {
            drawNav(ctx, i, px + 8, ny, sb - 16, mx, my);
            ny += 24;
        }
        text(ctx, "CLIENT", px + 14, ny + 8, Theme.subText(), F_SECTION);
        drawNav(ctx, COLOR_PAGE, px + 8, ny + 22, sb - 16, mx, my);

        // main
        int mx0 = px + sb + 16;
        cx = mx0;
        cw = pw - sb - 32;
        cy = py + 52;
        ch = ph - 52 - 24;
        text(ctx, PAGES[page], mx0, py + 14, 0xFFFFFFFF, F_TITLE);
        String sub;
        if (page == COLOR_PAGE) {
            sub = "Accent and background";
        } else {
            List<Module> mods = modulesFor(page);
            int on = 0;
            for (Module m : mods) if (m.isEnabled()) on++;
            sub = on + " of " + mods.size() + " active";
        }
        text(ctx, sub, mx0, py + 31, Theme.subText(), F_BODY);

        pushClip(cx, cy, cx + cw, cy + ch);
        ctx.enableScissor(cx, cy, cx + cw, cy + ch);
        SCROLL[page] = Math.max(0, Math.min(maxScroll, SCROLL[page]));
        int rw = cw - 8;
        int y0 = cy - (int) SCROLL[page];
        int y = y0;
        if (page == COLOR_PAGE) {
            y += renderColor(ctx, cx, rw, y);
        } else {
            List<Module> mods = modulesFor(page);
            if (mods.isEmpty()) text(ctx, "No modules here yet.", cx + 4, y + 2, Theme.subText());
            for (Module m : mods) y += drawModule(ctx, m, cx, y, rw, mx, my) + 6;
        }
        maxScroll = Math.max(0, (y - y0) - ch);
        ctx.disableScissor();
        popClip();

        if (maxScroll > 0) {
            int barH = (int) Math.max(18, ch * (ch / (double) (y - y0)));
            int barY = cy + (int) ((ch - barH) * (SCROLL[page] / maxScroll));
            ctx.fill(cx + cw - 3, barY, cx + cw - 1, barY + barH, Theme.accentAlpha(0xB0));
        }

        String foot = hoverTip.isEmpty()
            ? (binding != null ? "Press a key for " + binding.getName() + "  (Esc = cancel, Del = clear)"
                : "Left click: toggle   Right click: settings   Middle click: bind key")
            : hoverTip;
        text(ctx, fit(foot, cw), mx0, py + ph - 16, Theme.subText());
    }

    private void drawNav(DrawContext ctx, int idx, int x, int y, int w, int mx, int my) {
        boolean sel = page == idx;
        boolean hov = over(mx, my, x, y, x + w, y + 22);
        if (sel) {
            Draw.rrect(ctx, x, y, x + w, y + 22, Theme.shade(30));
            ctx.fill(x, y + 4, x + 2, y + 18, Theme.accent());
        } else if (hov) {
            Draw.rrect(ctx, x, y, x + w, y + 22, Theme.shade(18));
        }
        text(ctx, PAGES[idx], x + 12, y + 7, sel ? 0xFFFFFFFF : Theme.text(), F_MODULE);
        if (idx != COLOR_PAGE) {
            int on = 0;
            for (Module m : modulesFor(idx)) if (m.isEnabled()) on++;
            if (on > 0) textRight(ctx, String.valueOf(on), x + w - 8, y + 7, Theme.subText());
        }
        final int target = idx;
        addRegion(x, y, x + w, y + 22, b -> { if (b == 0) page = target; }, null, PAGES[idx]);
    }

    private List<Module> modulesFor(int idx) {
        Category c = idx == 0 ? Category.COMBAT : idx == 1 ? Category.VISUAL : idx == 2 ? Category.BASEFINDER : Category.MOVEMENT;
        List<Module> out = new ArrayList<>();
        for (Module m : Zenoware.getInstance().getModuleManager().all()) {
            if (m.getCategory() == c) out.add(m);
        }
        return out;
    }

    private int rowHeight(Setting<?> s) {
        return s instanceof NumberSetting ? 26 : 19;
    }

    private int drawModule(DrawContext ctx, Module m, int x, int y, int w, int mx, int my) {
        boolean on = m.isEnabled();
        int rowH = 36;
        boolean hov = over(mx, my, x, y, x + w, y + rowH) && over(mx, my, cx, cy, cx + cw, cy + ch);
        float a = hover.getOrDefault(m, 0f);
        a += ((hov ? 1f : 0f) - a) * 0.3f;
        hover.put(m, a);

        float onA = animate(m, on);
        Draw.rounded(ctx, x, y, x + w, y + rowH, 6, Draw.lerp(Theme.shade(16), Theme.accentAlpha(0x38), onA));
        if (a > 0.02f) Draw.rounded(ctx, x, y, x + w, y + rowH, 6, ((int) (a * 0x1c) << 24) | 0xFFFFFF);
        if (onA > 0.02f) {
            int bh = Math.round((rowH - 12) * onA);
            int by = y + rowH / 2 - bh / 2;
            Draw.rounded(ctx, x + 2, by, x + 5, by + bh, 1, Theme.accent());
        }

        String name = fit(m.getName(), w - 130, F_MODULE);
        text(ctx, name, x + 14, y + 7, Draw.lerp(Theme.text(), 0xFFFFFFFF, onA), F_MODULE);
        if (binding == m) {
            text(ctx, "[press key]", x + 20 + tw(name, F_MODULE), y + 7, Theme.accent());
        } else if (m.getKeyBind() > 0) {
            text(ctx, "[" + keyName(m.getKeyBind()) + "]", x + 20 + tw(name, F_MODULE), y + 7, Theme.subText());
        }
        text(ctx, fit(m.getDescription(), w - 110), x + 14, y + 21, Theme.subText(), F_BODY);

        int sx = x + w - 40, sy = y + 11;
        Draw.pill(ctx, sx, sy, 28, 14, onA, Theme.accent(), Theme.shade(44));
        boolean open = EXPANDED.contains(m);
        textRight(ctx, open ? "v" : ">", sx - 8, y + 14, Theme.subText());

        final Module mod = m;
        addRegion(x, y, x + w, y + rowH, b -> {
            if (b == 0) { mod.toggle(); Config.save(); }
            else if (b == 1) { if (!EXPANDED.remove(mod)) EXPANDED.add(mod); }
            else if (b == 2) binding = (binding == mod) ? null : mod;
        }, null, m.getName() + ": " + m.getDescription());
        if (hov) hoverTip = m.getName() + ": " + m.getDescription();
        if (!open) return rowH;

        List<Setting<?>> vis = new ArrayList<>();
        for (Setting<?> s : m.getSettings()) if (s.isVisible()) vis.add(s);
        int total = 0;
        for (Setting<?> s : vis) total += rowHeight(s);
        if (vis.isEmpty()) total = 19;
        int sy2 = y + rowH + 2;
        Draw.rrect(ctx, x + 6, sy2, x + w - 2, sy2 + total + 4, Theme.shade(8));
        ctx.fill(x + 6, sy2 + 3, x + 8, sy2 + total + 1, Theme.accentAlpha(0x80));
        if (vis.isEmpty()) {
            text(ctx, "No settings", x + 16, sy2 + 7, Theme.subText());
            return rowH + 2 + total + 4;
        }
        int ry = sy2 + 2;
        for (Setting<?> s : vis) {
            int rh = rowHeight(s);
            drawSetting(ctx, s, x + 10, ry, w - 16, rh, mx, my);
            ry += rh;
        }
        return rowH + 2 + total + 4;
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
            int px1 = x + w - 34, py1 = ry + 3;
            Draw.pill(ctx, px1, py1, 24, 13, animate(b, v), Theme.accent(), Theme.shade(40));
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

    // ---------- color section ----------
    private int renderColor(DrawContext ctx, int x, int w, int y0) {
        int y = y0 + 2;
        colorTitle(ctx, "Accent color", x + 2, y);
        y += 18;
        y = slider(ctx, "Red", x + 2, y, w - 6, Theme.accentR, 0, 255, v -> { Theme.accentR = v; Theme.rainbow = false; });
        y = slider(ctx, "Green", x + 2, y, w - 6, Theme.accentG, 0, 255, v -> { Theme.accentG = v; Theme.rainbow = false; });
        y = slider(ctx, "Blue", x + 2, y, w - 6, Theme.accentB, 0, 255, v -> { Theme.accentB = v; Theme.rainbow = false; });
        y = swatches(ctx, x + 2, y + 2, w - 6, ACCENT_PRESETS, p -> {
            Theme.accentR = p[0]; Theme.accentG = p[1]; Theme.accentB = p[2]; Theme.rainbow = false;
        });
        toggleRow(ctx, "Rainbow accent", x + 2, y + 4, w - 6, Theme.rainbow, () -> Theme.rainbow = !Theme.rainbow);
        toggleRow(ctx, "Notifications", x + 2, y + 24, w - 6, Theme.notifications, () -> Theme.notifications = !Theme.notifications);
        y += 48;

        colorTitle(ctx, "Background color", x + 2, y);
        y += 18;
        y = slider(ctx, "Red", x + 2, y, w - 6, Theme.bgR, 0, 255, v -> Theme.bgR = v);
        y = slider(ctx, "Green", x + 2, y, w - 6, Theme.bgG, 0, 255, v -> Theme.bgG = v);
        y = slider(ctx, "Blue", x + 2, y, w - 6, Theme.bgB, 0, 255, v -> Theme.bgB = v);
        y = slider(ctx, "Opacity", x + 2, y, w - 6, Theme.bgAlpha, 90, 255, v -> Theme.bgAlpha = v);
        y = swatches(ctx, x + 2, y + 2, w - 6, BG_PRESETS, p -> { Theme.bgR = p[0]; Theme.bgG = p[1]; Theme.bgB = p[2]; });

        Draw.rrect(ctx, x + 2, y + 2, x + 2 + 110, y + 24, Theme.shade(30));
        text(ctx, "Reset colors", x + 14, y + 9, Theme.text(), F_MODULE);
        addRegion(x + 2, y + 2, x + 2 + 110, y + 24, b -> {
            Theme.accentR = 140; Theme.accentG = 100; Theme.accentB = 255;
            Theme.bgR = 16; Theme.bgG = 16; Theme.bgB = 24; Theme.bgAlpha = 235; Theme.rainbow = false;
        }, null, "Restore the default look");
        return y + 28 - y0;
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
        text(ctx, s, x, y, Theme.accent(), F_MODULE);
        ctx.fill(x, y + 12, x + tw(s, F_MODULE), y + 13, Theme.accentAlpha(0x60));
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
        int px1 = x + w - 28;
        Draw.pill(ctx, px1, y - 1, 24, 13, animate(label, v), Theme.accent(), Theme.shade(40));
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
        SCROLL[page] = Math.max(0, Math.min(maxScroll, SCROLL[page] - vertical * 28));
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
