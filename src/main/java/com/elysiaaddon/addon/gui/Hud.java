package com.elysiaaddon.addon.gui;

import com.elysiaaddon.addon.core.Module;
import com.elysiaaddon.addon.core.ModuleManager;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;

/** Danh sách module đang bật ở góc phải trên. */
public final class Hud {
    private Hud() {}

    public static void render(DrawContext ctx, RenderTickCounter tickCounter) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.options.hudHidden || mc.currentScreen instanceof ClickGuiScreen) return;
        TextRenderer tr = mc.textRenderer;

        List<Module> active = new ArrayList<>();
        for (Module m : ModuleManager.get().all()) {
            if (m.isActive()) active.add(m);
        }
        active.sort((a, b) -> tr.getWidth(b.name) - tr.getWidth(a.name));

        int sw = ctx.getScaledWindowWidth();
        ctx.drawText(tr, "Elysia", 4, 4, 0xFF7C5CFF, true);
        int y = 3;
        for (Module m : active) {
            String text = m.name;
            int w = tr.getWidth(text);
            int x = sw - w - 5;
            ctx.fill(x - 3, y - 1, sw, y + 10, 0x90000000);
            ctx.fill(sw - 2, y - 1, sw, y + 10, 0xFF7C5CFF);
            ctx.drawText(tr, text, x, y + 1, 0xFFE8E8F2, true);
            y += 11;
        }
    }
}
