package dev.horizon.modules;

import dev.horizon.Theme;
import dev.zenoware.Zenoware;
import dev.zenoware.module.BooleanSetting;
import dev.zenoware.module.Category;
import dev.zenoware.module.Module;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;

public final class ModuleList extends HudModule {
    private final BooleanSetting background = addSetting(new BooleanSetting("Background", "Dark bar behind each entry", true));
    private final BooleanSetting sideBar = addSetting(new BooleanSetting("Side Bar", "Accent bar on the right edge", true));

    public ModuleList() {
        super("ModuleList", "Module List", "Shows enabled modules");
    }

    private List<Module> entries(TextRenderer tr) {
        List<Module> on = new ArrayList<>();
        for (Module m : Zenoware.getInstance().getModuleManager().all()) {
            if (m.isEnabled() && !(m instanceof dev.zenoware.module.MCFriend) && m.getCategory() != Category.HUD && m.getCategory() != Category.SKIN) on.add(m);
        }
        on.sort(Comparator.comparingInt((Module m) -> -tr.getWidth(m.getName())));
        return on;
    }

    @Override protected int measureWidth(MinecraftClient mc) {
        List<Module> on = entries(mc.textRenderer);
        return (on.isEmpty() ? mc.textRenderer.getWidth(title()) : mc.textRenderer.getWidth(on.get(0).getName())) + 6;
    }
    @Override protected int measureHeight(MinecraftClient mc) { return Math.max(1, entries(mc.textRenderer).size()) * 11; }
    @Override protected int defaultX(int sw, int w) { return sw - w - 3; }
    @Override protected int defaultY(int sh, int h) { return 3; }

    @Override
    protected void draw(DrawContext ctx, MinecraftClient mc, int left, int top) {
        TextRenderer tr = mc.textRenderer;
        List<Module> on = entries(tr);
        // hug whichever screen side the list sits on
        boolean right = x() + width() / 2 > ctx.getScaledWindowWidth() / 2;
        int y = top;
        int accent = Theme.accent();
        if (on.isEmpty() && editing()) ctx.drawText(tr, title(), left + 3, y + 2, 0xFFFFFFFF, true);
        for (Module m : on) {
            String s = m.getName();
            int w = tr.getWidth(s) + 6;
            int x1 = right ? left + measureWidth(mc) - w : left;
            if (background.getValue()) ctx.fill(x1, y, x1 + w, y + 11, bg(0x121214));
            if (sideBar.getValue()) ctx.fill(right ? x1 + w - 1 : x1, y, right ? x1 + w : x1 + 1, y + 11, accent);
            ctx.drawText(tr, s, x1 + 3, y + 2, 0xFFF2F0EB, true);
            y += 11;
        }
    }
}
