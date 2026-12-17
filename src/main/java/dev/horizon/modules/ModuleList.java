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

public final class ModuleList extends Module {
    private final BooleanSetting background = addSetting(new BooleanSetting("Background", "Dark bar behind each entry", true));
    private final BooleanSetting sideBar = addSetting(new BooleanSetting("Side Bar", "Accent bar on the right edge", true));

    public ModuleList() {
        super("ModuleList", "Shows enabled modules at the top right", Category.VISUAL, -1);
    }

    @Override
    protected boolean isInGame() {
        return true;
    }

    public void render(DrawContext ctx) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.options.hudHidden) return;
        TextRenderer tr = mc.textRenderer;
        List<Module> on = new ArrayList<>();
        for (Module m : Zenoware.getInstance().getModuleManager().all()) {
            if (m.isEnabled() && m != this && m.getCategory() != Category.PLAYER) on.add(m);
        }
        on.sort(Comparator.comparingInt((Module m) -> -tr.getWidth(m.getName())));
        int sw = mc.getWindow().getScaledWidth();
        int y = 3;
        int accent = Theme.accent();
        for (Module m : on) {
            String s = m.getName();
            int w = tr.getWidth(s);
            int x2 = sw - 3;
            int x1 = x2 - w - 6;
            if (background.getValue()) ctx.fill(x1, y, x2, y + 11, 0x90000000);
            if (sideBar.getValue()) ctx.fill(x2 - 1, y, x2, y + 11, accent);
            ctx.drawText(tr, s, x1 + 3, y + 2, accent, true);
            y += 11;
        }
    }
}
