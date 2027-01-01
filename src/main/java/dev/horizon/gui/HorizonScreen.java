package dev.horizon.gui;

import dev.horizon.Config;
import dev.horizon.Theme;
import dev.zenoware.Zenoware;
import dev.zenoware.module.ColorSetting;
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
import net.minecraft.text.Style;
import net.minecraft.text.StyleSpriteSource;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

/** Click GUI: categories on the left, modules in the middle, settings of the selected module on the right. */
public class HorizonScreen extends Screen {
    private static final String[] PAGES = {"Combat", "Visual", "Base Finder", "Movement", "Player", "Colors"};
    private static final int COLOR_PAGE = 5;
    private static final int[][] ACCENT_PRESETS = {
        {140, 100, 255}, {70, 140, 255}, {60, 210, 230}, {80, 220, 120},
        {240, 200, 60}, {255, 140, 60}, {255, 80, 90}, {255, 110, 200}
    };
    private static final int[][] BG_PRESETS = {
        {22, 22, 24}, {6, 6, 8}, {10, 16, 34}, {24, 12, 36}, {12, 24, 20}, {30, 14, 16}
    };
    // Inter faces copied from Zenoware's ClickUI (assets/horizon/font/*.json)
    private static final Identifier F_LOGO = Identifier.of("horizon", "logo");
    private static final Identifier F_TITLE = Identifier.of("horizon", "title");
    private static final Identifier F_MODULE = Identifier.of("horizon", "module");
    private static final Identifier F_BODY = Identifier.of("horizon", "body");
    private static final Identifier F_SECTION = Identifier.of("horizon", "section");

    // per page: module shown in the settings panel
    private static final Module[] SELECTED = new Module[6];
    private static final double[] SCROLL = new double[6];
    private static final double[] SET_SCROLL = new double[6];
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

    private double maxScroll, maxSetScroll;
    // mouse offset inside the scrollbar thumb while it is dragged, -1 = not grabbed
    private int grab = -1;
    // the floating settings window; empty when closed
    private static final int POP_W = 180;
    private int popX, popY, popW, popH;
    private int sx0, sw0;
    private Module binding;
    private String hoverTip = "";

    private int px, py, pw, ph, cx, cy, cw, ch;

    private interface Drag {
        void to(int mx, int my);
    }

    private static final class Region {
        final int x1, y1, x2, y2;
        final IntConsumer click;
        final Drag drag;
        final String tip;

        Region(int x1, int y1, int x2, int y2, IntConsumer click, Drag drag, String tip) {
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

    private void addRegion(int x1, int y1, int x2, int y2, IntConsumer click, Drag drag, String tip) {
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

        pw = Math.min(width - 8, 500);
        ph = Math.min(height - 8, 300);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        boolean open = page != COLOR_PAGE && SELECTED[page] != null;
        // beside the GUI when the screen is wide enough, otherwise floating over its right side
        boolean beside = open && width >= pw + POP_W + 14;
        if (beside) px = (width - pw - POP_W - 6) / 2;
        popW = open ? POP_W : 0;
        popH = open ? ph - (beside ? 0 : 24) : 0;
        popX = beside ? px + pw + 6 : px + pw - POP_W - 6;
        popY = beside ? py : py + 6;
        int sb = 92;

        Draw.rounded(ctx, px - 1, py - 1, px + pw + 1, py + ph + 1, 9, 0x1CFFFFFF);
        Draw.rounded(ctx, px, py, px + pw, py + ph, 8, Theme.panel());
        ctx.fill(px + sb, py + 6, px + sb + 1, py + ph - 6, Theme.shade(28));

        text(ctx, "H", px + 10, py + 13, 0xFFFFFFFF, F_LOGO);
        text(ctx, "Horizon", px + 30, py + 13, 0xFFFFFFFF, F_MODULE);
        int ny = py + 36;
        for (int i = 0; i < 5; i++) {
            drawNav(ctx, i, px + 6, ny, sb - 12, mx, my);
            ny += 20;
        }
        // HUD editor button, with Colors pinned to the very bottom below it
        int hy = py + ph - 44;
        int sy = hy - 20;
        ctx.fill(px + 10, sy - 4, px + sb - 10, sy - 3, Theme.shade(28));
        if (over(mx, my, px + 6, sy, px + sb - 6, sy + 18)) Draw.rounded(ctx, px + 6, sy, px + sb - 6, sy + 18, 5, Theme.shade(18));
        text(ctx, "Skin", px + 14, sy + 5, Theme.text(), F_MODULE);
        addRegion(px + 6, sy, px + sb - 6, sy + 18, b -> {
            if (b == 0 && client != null) client.setScreen(new SkinScreen());
        }, null, "Wings, hats and other cosmetics");
        if (over(mx, my, px + 6, hy, px + sb - 6, hy + 18)) Draw.rounded(ctx, px + 6, hy, px + sb - 6, hy + 18, 5, Theme.shade(18));
        text(ctx, "HUD", px + 14, hy + 5, Theme.text(), F_MODULE);
        addRegion(px + 6, hy, px + sb - 6, hy + 18, b -> {
            if (b == 0 && client != null) client.setScreen(new HudEditorScreen());
        }, null, "Open the HUD editor");
        drawNav(ctx, COLOR_PAGE, px + 6, py + ph - 24, sb - 12, mx, my);

        int mx0 = px + sb + 8;
        cy = py + 28;
        ch = ph - 28 - 18;
        text(ctx, PAGES[page], mx0 + 2, py + 11, 0xFFFFFFFF, F_TITLE);
        int body = pw - sb - 16;
        String tipNow;

        if (page == COLOR_PAGE) {
            cx = mx0;
            cw = body;
            clip(ctx, cx, cy, cw, ch);
            SCROLL[page] = Math.max(0, SCROLL[page]);
            int used = renderColor(ctx, cx, cw - 8, cy - (int) SCROLL[page]);
            unclip(ctx);
            maxScroll = Math.max(0, used - ch);
            scrollbar(ctx, cx + cw - 4, cy, ch, used, SCROLL, maxScroll);
            maxSetScroll = 0;
            sx0 = width;
        } else {
            List<Module> mods = modulesFor(page);
            cx = mx0;
            cw = body;
            clip(ctx, cx, cy, cw, ch);
            SCROLL[page] = Math.max(0, Math.min(Math.max(0, mods.size() * 23 - ch), SCROLL[page]));
            int y = cy - (int) SCROLL[page];
            for (Module m : mods) {
                drawModule(ctx, m, cx, y, cw - 8, mx, my);
                y += 23;
            }
            unclip(ctx);
            int used = mods.size() * 23;
            maxScroll = Math.max(0, used - ch);
            scrollbar(ctx, cx + cw - 4, cy, ch, used, SCROLL, maxScroll);

            maxSetScroll = 0;
        }


        if (open) {
            Draw.rounded(ctx, popX - 1, popY - 1, popX + popW + 1, popY + popH + 1, 8, 0x40FFFFFF);
            Draw.rounded(ctx, popX, popY, popX + popW, popY + popH, 7, 0xFF000000 | Theme.shade(4));
            // swallow clicks so nothing underneath reacts
            addRegion(popX, popY, popX + popW, popY + popH, b -> { }, null, "");
            int listY = cy, listH = ch;
            cy = popY;
            ch = popH;
            sx0 = popX;
            sw0 = popW;
            drawSettings(ctx, SELECTED[page], mx, my);
            cy = listY;
            ch = listH;
        }

        tipNow = binding != null ? "Press a key for " + binding.getName() + "  (Esc = cancel, Del = clear)"
            : !hoverTip.isEmpty() ? hoverTip : page == COLOR_PAGE ? "" : "Left: toggle   Right: settings   Middle: bind";
        text(ctx, fit(tipNow, body), mx0 + 2, py + ph - 13, Theme.subText());
    }

    private void clip(DrawContext ctx, int x, int y, int w, int h) {
        pushClip(x, y, x + w, y + h);
        ctx.enableScissor(x, y, x + w, y + h);
    }

    private void unclip(DrawContext ctx) {
        ctx.disableScissor();
        popClip();
    }

    /** Grey scrollbar; drag the thumb with the left button or click the track. */
    private void scrollbar(DrawContext ctx, int x, int y, int h, int content, double[] store, double max) {
        if (max <= 0) return;
        int idx = page;
        int thumb = Math.max(18, (int) (h * (h / (double) content)));
        int ty = y + (int) ((h - thumb) * (Math.min(max, store[idx]) / max));
        Draw.rounded(ctx, x, y, x + 4, y + h, 2, 0x40808080);
        Draw.rounded(ctx, x, ty, x + 4, ty + thumb, 2, 0xFF9A9A9A);
        addRegion(x - 2, y, x + 6, y + h, b -> grab = -1, (mxx, myy) -> {
            if (grab < 0) grab = myy >= ty && myy < ty + thumb ? myy - ty : thumb / 2;
            double t = (myy - grab - y) / (double) Math.max(1, h - thumb);
            store[idx] = Math.max(0, Math.min(1, t)) * max;
        }, "Scroll");
    }

    private void drawSettings(DrawContext ctx, Module m, int mx, int my) {
        maxSetScroll = 0;
        if (m == null) return;
        text(ctx, fit(m.getName(), sw0 - 90, F_MODULE), sx0 + 8, cy + 6, 0xFFFFFFFF, F_MODULE);
        textRight(ctx, "x", sx0 + sw0 - 8, cy + 5, Theme.subText());
        addRegion(sx0 + sw0 - 18, cy + 2, sx0 + sw0 - 2, cy + 17, b -> { if (b == 0) SELECTED[page] = null; }, null, "Close");
        String key = binding == m ? "[press key]" : m.getKeyBind() > 0 ? "Key: " + keyName(m.getKeyBind()) : "Key: none";
        textRight(ctx, key, sx0 + sw0 - 22, cy + 6, Theme.subText());
        addRegion(sx0 + sw0 - 22 - tw(key), cy + 3, sx0 + sw0 - 20, cy + 17, b -> { if (b == 0) binding = m; }, null, "Click to bind a key");
        ctx.fill(sx0 + 8, cy + 19, sx0 + sw0 - 8, cy + 20, Theme.shade(30));

        int top = cy + 23, h = ch - 26;
        List<Setting<?>> vis = new ArrayList<>();
        for (Setting<?> s : m.getSettings()) if (s.isVisible()) vis.add(s);
        // colours first, right under their preview
        vis.sort(java.util.Comparator.comparing(s -> !(s instanceof ColorSetting)));
        int used = 0;
        for (Setting<?> s : vis) used += rowHeight(s);
        // modules with their own colours get a live 3D preview above the settings
        List<ColorSetting> colours = new ArrayList<>();
        double lineWidth = 2.0;
        for (Setting<?> s : m.getSettings()) {
            if (s instanceof ColorSetting colour) colours.add(colour);
            if (s instanceof NumberSetting n && n.getName().equals("Line Width")) lineWidth = n.getValue();
        }
        if (!colours.isEmpty()) used += ColorPicker.PREVIEW_HEIGHT;

        int left = cx, wide = cw;
        cx = sx0 + 2;
        cw = sw0 - 4;
        int savedY = cy, savedH = ch;
        cy = top;
        ch = h;
        clip(ctx, cx, cy, cw, ch);
        SET_SCROLL[page] = Math.max(0, Math.min(Math.max(0, used - h), SET_SCROLL[page]));
        int ry = top - (int) SET_SCROLL[page];
        if (vis.isEmpty()) text(ctx, "No settings", cx + 6, ry + 5, Theme.subText());
        if (!colours.isEmpty()) {
            ctx.fill(cx + 6, ry + 2, cx + cw - 12, ry + ColorPicker.PREVIEW_HEIGHT - 2, 0xFF6E8FB8);
            ColorPicker.preview(ctx, cx + (cw - 6) / 2, ry + ColorPicker.PREVIEW_HEIGHT / 2, colours.get(0).getValue(),
                colours.get(colours.size() - 1).getValue(), lineWidth);
            ry += ColorPicker.PREVIEW_HEIGHT;
        }
        for (Setting<?> s : vis) {
            drawSetting(ctx, s, cx, ry, cw - 7, rowHeight(s), mx, my);
            ry += rowHeight(s);
        }
        unclip(ctx);
        maxSetScroll = Math.max(0, used - h);
        scrollbar(ctx, sx0 + sw0 - 7, top, h, used, SET_SCROLL, maxSetScroll);
        cx = left;
        cw = wide;
        cy = savedY;
        ch = savedH;
    }

    private void drawNav(DrawContext ctx, int idx, int x, int y, int w, int mx, int my) {
        boolean sel = page == idx;
        boolean hov = over(mx, my, x, y, x + w, y + 18);
        if (sel) Draw.rounded(ctx, x, y, x + w, y + 18, 5, Theme.shade(30));
        else if (hov) Draw.rounded(ctx, x, y, x + w, y + 18, 5, Theme.shade(18));
        text(ctx, PAGES[idx], x + 8, y + 5, sel ? 0xFFFFFFFF : Theme.text(), F_MODULE);
        final int target = idx;
        addRegion(x, y, x + w, y + 18, b -> { if (b == 0) { page = target; maxScroll = 0; maxSetScroll = 0; } }, null, PAGES[idx]);
    }

    private List<Module> modulesFor(int idx) {
        Category c = idx == 0 ? Category.COMBAT : idx == 1 ? Category.VISUAL : idx == 2 ? Category.BASEFINDER : idx == 3 ? Category.MOVEMENT : Category.PLAYER;
        List<Module> out = new ArrayList<>();
        for (Module m : Zenoware.getInstance().getModuleManager().all()) {
            if (m.getCategory() == c) out.add(m);
        }
        // MCFriend has no switch in the menu
        out.removeIf(x -> x instanceof dev.zenoware.module.MCFriend);
        return out;
    }

    private int rowHeight(Setting<?> s) {
        if (s instanceof ColorSetting) return ColorPicker.HEIGHT;
        return s instanceof NumberSetting ? 26 : 19;
    }

    private void drawModule(DrawContext ctx, Module m, int x, int y, int w, int mx, int my) {
        int rowH = 21;
        boolean hov = over(mx, my, x, y, x + w, y + rowH) && over(mx, my, cx, cy, cx + cw, cy + ch)
            && !over(mx, my, popX, popY, popX + popW, popY + popH);
        float a = hover.getOrDefault(m, 0f);
        a += ((hov ? 1f : 0f) - a) * 0.3f;
        hover.put(m, a);

        float onA = animate(m, m.isEnabled());
        Draw.rounded(ctx, x, y, x + w, y + rowH, 4, Theme.shade(SELECTED[page] == m ? 26 : 11));
        if (a > 0.02f) Draw.rounded(ctx, x, y, x + w, y + rowH, 5, ((int) (a * 0x1c) << 24) | 0xFFFFFF);
        text(ctx, fit(m.getName(), w - 40, F_MODULE), x + 7, y + 7, Draw.lerp(Theme.subText(), 0xFFFFFFFF, onA), F_MODULE);
        Draw.pill(ctx, x + w - 28, y + 4, 23, 13, onA, Theme.accent(), 0xFF4A4A4E);

        addRegion(x, y, x + w, y + rowH, b -> {
            if (b == 0) { m.toggle(); Config.save(); }
            else if (b == 1) { SELECTED[page] = SELECTED[page] == m ? null : m; SET_SCROLL[page] = 0; }
            else if (b == 2) binding = (binding == m) ? null : m;
        }, null, m.getName() + ": " + m.getDescription());
        if (hov) hoverTip = m.getName() + ": " + m.getDescription();
    }

    private void drawSetting(DrawContext ctx, Setting<?> s, int x, int ry, int w, int rh, int mx, int my) {
        int accent = 0xFFD6D3CC;
        boolean hov = over(mx, my, x, ry, x + w, ry + rh) && over(mx, my, cx, cy, cx + cw, cy + ch);
        if (hov) {
            ctx.fill(x + 2, ry, x + w - 2, ry + rh, Theme.shade(24));
            hoverTip = s.getDisplayName() + ": " + s.getDescription();
        }
        String tip = s.getDisplayName() + ": " + s.getDescription();
        if (s instanceof ColorSetting colour) {
            int x1 = x + 9, wide = w - 18;
            text(ctx, s.getDisplayName(), x1, ry + 3, Theme.text());
            ColorPicker.draw(ctx, colour, x1, ry, wide);
            int top = ry + 14;
            addRegion(x1 - 3, top, x1 + wide + 3, top + ColorPicker.SQUARE, bt -> { }, (mxx, myy) ->
                colour.pick((mxx - x1) / (double) (wide - 1), 1.0 - (myy - top) / (double) (ColorPicker.SQUARE - 1)), tip);
            addRegion(x1 - 3, ry + 56, x1 + wide + 3, ry + 65, bt -> { }, (mxx, myy) -> colour.pickHue((mxx - x1) / (double) (wide - 1)), tip);
            addRegion(x1 - 3, ry + 65, x1 + wide + 3, ry + 74, bt -> { }, (mxx, myy) -> colour.pickAlpha((mxx - x1) / (double) (wide - 1)), tip);
        } else if (s instanceof BooleanSetting b) {
            text(ctx, fit(s.getDisplayName(), w - 56), x + 9, ry + 5, Theme.text());
            boolean v = b.getValue();
            int px1 = x + w - 34, py1 = ry + 3;
            Draw.pill(ctx, px1, py1, 24, 13, animate(b, v), Theme.accent(), 0xFF4A4A4E);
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
            addRegion(x, ry, x + w, ry + rh, bt -> { }, (mxx, myy) -> {
                double tt = Math.max(0, Math.min(1, (mxx - fx1) / (double) (fx2 - fx1)));
                n.setNormalizedValue(tt);
            }, tip);
        } else {
            text(ctx, fit(s.getDisplayName() + ": " + s.getValueAsString(), w - 18), x + 9, ry + 5, Theme.text());
        }
    }

    public static String keyName(int key) {
        if (key >= GLFW.GLFW_KEY_F1 && key <= GLFW.GLFW_KEY_F25) return "F" + (key - GLFW.GLFW_KEY_F1 + 1);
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
        toggleRow(ctx, "Chat notifications", x + 2, y + 24, w - 6, Theme.notifications, () -> Theme.notifications = !Theme.notifications);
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
            Theme.bgR = 22; Theme.bgG = 22; Theme.bgB = 24; Theme.bgAlpha = 235; Theme.rainbow = false;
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
        text(ctx, s, x, y, 0xFFFFFFFF, F_MODULE);
    }

    private int slider(DrawContext ctx, String label, int x, int y, int w, int value, int min, int max, java.util.function.IntConsumer set) {
        text(ctx, label, x, y, Theme.text());
        textRight(ctx, String.valueOf(value), x + w, y, 0xFFD6D3CC);
        int by = y + 12;
        ctx.fill(x, by, x + w, by + 4, Theme.shade(40));
        double t = (value - min) / (double) (max - min);
        int fx = x + (int) (w * t);
        ctx.fill(x, by, fx, by + 4, 0xFFD6D3CC);
        ctx.fill(fx - 1, by - 2, fx + 2, by + 6, 0xFFFFFFFF);
        addRegion(x - 2, y - 2, x + w + 2, by + 8, b -> { }, (mxx, myy) -> {
            double tt = Math.max(0, Math.min(1, (mxx - x) / (double) w));
            set.accept(min + (int) Math.round((max - min) * tt));
        }, label);
        return y + 24;
    }

    private void toggleRow(DrawContext ctx, String label, int x, int y, int w, boolean v, Runnable toggle) {
        text(ctx, label, x, y + 2, Theme.text());
        int px1 = x + w - 28;
        Draw.pill(ctx, px1, y - 1, 24, 13, animate(label, v), Theme.accent(), 0xFF4A4A4E);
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
                    r.drag.to(mx, my);
                }
                return true;
            }
        }
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseDragged(Click click, double dx, double dy) {
        if (active != null && active.drag != null) {
            active.drag.to((int) click.x(), (int) click.y());
            return true;
        }
        return super.mouseDragged(click, dx, dy);
    }

    @Override
    public boolean mouseReleased(Click click) {
        if (active != null) {
            active = null;
            grab = -1;
            Config.save();
            return true;
        }
        return super.mouseReleased(click);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        if (mouseX >= popX && mouseX < popX + popW && mouseY >= popY && mouseY < popY + popH) SET_SCROLL[page] = Math.max(0, Math.min(maxSetScroll, SET_SCROLL[page] - vertical * 22));
        else SCROLL[page] = Math.max(0, Math.min(maxScroll, SCROLL[page] - vertical * 23));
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
