package dev.horizon.gui;

import java.util.List;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Style;
import net.minecraft.text.StyleSpriteSource;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

/** A panel over the aurora with a scrollable list and a row of buttons. */
public abstract class AuroraListScreen extends Screen {
    protected static final Style TITLE = Style.EMPTY.withFont(new StyleSpriteSource.Font(Identifier.of("horizon", "title")));
    protected static final Style NAME = Style.EMPTY.withFont(new StyleSpriteSource.Font(Identifier.of("horizon", "module")));
    private static final int ROW = 34, HEAD = 30, FOOT = 34;

    protected final Screen parent;
    protected int selected = -1;
    private double scroll;
    // mouse offset inside the thumb while it is dragged, -1 = not dragging
    private double grab = -1;

    protected AuroraListScreen(Screen parent, String title) {
        super(Text.literal(title));
        this.parent = parent;
    }

    protected abstract int count();
    protected abstract String name(int i);
    protected abstract Text detail(int i);
    protected abstract String side(int i);
    protected abstract void open(int i);
    protected abstract String emptyText();
    /** Buttons before "Back". The first one acts on the selected row. */
    protected abstract List<String> buttons();
    protected abstract void press(int button);

    private int panelW() { return Math.min(380, width - 16); }
    private int panelH() { return Math.min(300, height - 16); }
    private int px() { return (width - panelW()) / 2; }
    private int py() { return (height - panelH()) / 2; }
    private int listY() { return py() + HEAD; }
    private int listH() { return panelH() - HEAD - FOOT; }
    private double maxScroll() { return Math.max(0, count() * ROW - listH()); }

    private int thumbH() {
        return Math.max(20, (int) (listH() * (listH() / (double) Math.max(1, count() * ROW))));
    }

    private int thumbY() {
        return listY() + (int) ((listH() - thumbH()) * (maxScroll() <= 0 ? 0 : scroll / maxScroll()));
    }

    @Override
    public void renderBackground(DrawContext ctx, int mx, int my, float delta) {
        MainMenuScreen.drawAurora(ctx, width, height);
    }

    @Override
    public void close() {
        client.setScreen(parent);
    }

    @Override
    public void render(DrawContext ctx, int mx, int my, float delta) {
        int x = px(), y = py(), w = panelW(), h = panelH();
        Draw.rounded(ctx, x - 1, y - 1, x + w + 1, y + h + 1, 11, 0x30FFFFFF);
        Draw.rounded(ctx, x, y, x + w, y + h, 10, 0xD80C141C);
        ctx.drawText(textRenderer, title.copy().setStyle(TITLE), x + 14, y + 10, 0xFFFFFFFF, false);

        scroll = Math.max(0, Math.min(maxScroll(), scroll));
        int ly = listY(), lh = listH();
        ctx.enableScissor(x + 6, ly, x + w - 6, ly + lh);
        if (count() == 0) ctx.drawText(textRenderer, emptyText(), x + 16, ly + 10, 0xFFB8C4CC, false);
        for (int i = 0; i < count(); i++) {
            int ry = ly + i * ROW - (int) scroll;
            if (ry + ROW < ly || ry > ly + lh) continue;
            boolean hov = mx >= x + 8 && mx < x + w - 18 && my >= ry && my < ry + ROW - 3 && my >= ly && my < ly + lh;
            Draw.rounded(ctx, x + 8, ry, x + w - 18, ry + ROW - 3, 6, i == selected ? 0xC02C4A5C : hov ? 0x80243440 : 0x60141E26);
            String right = side(i);
            int rw = textRenderer.getWidth(right);
            ctx.drawText(textRenderer, Text.literal(textRenderer.trimToWidth(name(i), w - 60 - rw)).setStyle(NAME), x + 16, ry + 6, 0xFFFFFFFF, false);
            ctx.drawText(textRenderer, right, x + w - 26 - rw, ry + 6, 0xFFB8C4CC, false);
            ctx.enableScissor(x + 16, ry, x + w - 26, ry + ROW);
            ctx.drawText(textRenderer, detail(i), x + 16, ry + 19, 0xFF9AA8B2, false);
            ctx.disableScissor();
        }
        ctx.disableScissor();

        if (maxScroll() > 0) {
            Draw.rounded(ctx, x + w - 13, ly, x + w - 8, ly + lh, 2, 0x40808080);
            Draw.rounded(ctx, x + w - 13, thumbY(), x + w - 8, thumbY() + thumbH(), 2, grab >= 0 ? 0xFFC0C0C0 : 0xFF909090);
        }

        List<String> labels = labels();
        int bw = (w - 16 - (labels.size() - 1) * 5) / labels.size();
        for (int i = 0; i < labels.size(); i++) {
            int bx = x + 8 + i * (bw + 5), by = y + h - FOOT + 7;
            boolean enabled = i != 0 || selected >= 0 && selected < count();
            boolean hov = enabled && mx >= bx && mx < bx + bw && my >= by && my < by + 20;
            Draw.rounded(ctx, bx, by, bx + bw, by + 20, 6, hov ? 0xE0355A6C : 0xB01A2A36);
            String t = labels.get(i);
            ctx.drawText(textRenderer, t, bx + (bw - textRenderer.getWidth(t)) / 2, by + 6, enabled ? 0xFFFFFFFF : 0xFF707C86, false);
        }
    }

    private List<String> labels() {
        List<String> all = new java.util.ArrayList<>(buttons());
        all.add("Back");
        return all;
    }

    private void clickSound() {
        client.getSoundManager().play(PositionedSoundInstance.ui(SoundEvents.UI_BUTTON_CLICK, 1.0f));
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        if (click.button() != 0) return true;
        double mx = click.x(), my = click.y();
        int x = px(), y = py(), w = panelW(), h = panelH();
        if (maxScroll() > 0 && mx >= x + w - 16 && mx < x + w - 5 && my >= listY() && my < listY() + listH()) {
            grab = my >= thumbY() && my < thumbY() + thumbH() ? my - thumbY() : thumbH() / 2.0;
            drag(my);
            return true;
        }
        if (mx >= x + 8 && mx < x + w - 18 && my >= listY() && my < listY() + listH()) {
            int i = (int) ((my - listY() + scroll) / ROW);
            if (i < count()) {
                if (doubled && i == selected) open(i);
                selected = i;
            }
            return true;
        }
        List<String> labels = labels();
        int bw = (w - 16 - (labels.size() - 1) * 5) / labels.size();
        int by = y + h - FOOT + 7;
        for (int i = 0; i < labels.size(); i++) {
            int bx = x + 8 + i * (bw + 5);
            if (mx < bx || mx >= bx + bw || my < by || my >= by + 20) continue;
            if (i == 0 && (selected < 0 || selected >= count())) return true;
            clickSound();
            if (i == labels.size() - 1) close();
            else press(i);
        }
        return true;
    }

    private void drag(double my) {
        double t = (my - grab - listY()) / Math.max(1, listH() - thumbH());
        scroll = Math.max(0, Math.min(1, t)) * maxScroll();
    }

    @Override
    public boolean mouseDragged(Click click, double dx, double dy) {
        if (grab >= 0) drag(click.y());
        return true;
    }

    @Override
    public boolean mouseReleased(Click click) {
        grab = -1;
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        scroll = Math.max(0, Math.min(maxScroll(), scroll - vertical * ROW));
        return true;
    }
}
