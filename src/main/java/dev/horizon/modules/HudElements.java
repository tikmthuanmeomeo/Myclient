package dev.horizon.modules;

import dev.horizon.Theme;
import dev.horizon.gui.Draw;
import dev.horizon.gui.HorizonScreen;
import dev.zenoware.Zenoware;
import dev.zenoware.module.Module;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;

/** The HUD elements that have no module of their own elsewhere. */
public final class HudElements {
    public static HudModule[] create() {
        return new HudModule[]{
            new HudModule.Text("FPS", "Frames per second", 0) {
                @Override protected String value(MinecraftClient mc) { return String.valueOf(mc.getCurrentFps()); }
            },
            new HudModule.Text("Ping", "Latency to the server", 1) {
                @Override protected String value(MinecraftClient mc) {
                    PlayerListEntry e = mc.getNetworkHandler() == null || mc.player == null ? null
                        : mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
                    return e == null ? "-" : e.getLatency() + " ms";
                }
            },
            new HudModule.Text("TPS", "Server ticks per second", 2) {
                @Override protected String value(MinecraftClient mc) { return TpsTracker.text(); }
            },
            new Keystrokes(),
            new Keybinds(),
            new InvHud(),
            new Counter("Totem Counter", Items.TOTEM_OF_UNDYING, 0),
            new Counter("Crystal Counter", Items.END_CRYSTAL, 1),
            new Counter("Obsidian Counter", Items.OBSIDIAN, 2)
        };
    }

    private static final class Keystrokes extends HudModule {
        Keystrokes() { super("Keystrokes", "Keystrokes", "WASD, mouse buttons and jump"); }

        @Override protected int measureWidth(MinecraftClient mc) { return 62; }
        @Override protected int measureHeight(MinecraftClient mc) { return 74; }
        @Override protected int defaultX(int sw, int w) { return 4; }
        @Override protected int defaultY(int sh, int h) { return sh - h - 30; }

        @Override
        protected void draw(DrawContext ctx, MinecraftClient mc, int x, int y) {
            key(ctx, mc, mc.options.forwardKey, "W", x + 21, y, 20, 20);
            key(ctx, mc, mc.options.leftKey, "A", x, y + 21, 20, 20);
            key(ctx, mc, mc.options.backKey, "S", x + 21, y + 21, 20, 20);
            key(ctx, mc, mc.options.rightKey, "D", x + 42, y + 21, 20, 20);
            key(ctx, mc, mc.options.attackKey, "LMB", x, y + 42, 30, 18);
            key(ctx, mc, mc.options.useKey, "RMB", x + 32, y + 42, 30, 18);
            key(ctx, mc, mc.options.jumpKey, "___", x, y + 61, 62, 13);
        }

        private void key(DrawContext ctx, MinecraftClient mc, KeyBinding k, String label, int x, int y, int w, int h) {
            boolean down = k.isPressed();
            Draw.rounded(ctx, x, y, x + w, y + h, 3, down ? 0xF0ECEAE4 : bg(0x121214));
            ctx.drawText(mc.textRenderer, label, x + (w - mc.textRenderer.getWidth(label)) / 2 + 1, y + (h - 8) / 2, down ? 0xFF18181A : 0xFFFFFFFF, !down);
        }
    }

    /** Modules that are on and have a key bound. */
    private static final class Keybinds extends HudModule {
        Keybinds() { super("Keybinds", "Keybinds", "Enabled modules that have a key"); }

        private static List<Module> active() {
            List<Module> out = new ArrayList<>();
            for (Module m : Zenoware.getInstance().getModuleManager().all()) {
                if (m.isEnabled() && m.getKeyBind() > 0) out.add(m);
            }
            return out;
        }

        @Override protected int measureWidth(MinecraftClient mc) {
            int w = 72;
            for (Module m : active()) {
                w = Math.max(w, mc.textRenderer.getWidth(m.getName()) + mc.textRenderer.getWidth(HorizonScreen.keyName(m.getKeyBind())) + 24);
            }
            return w;
        }
        @Override protected int measureHeight(MinecraftClient mc) { return 15 + active().size() * 11; }
        @Override protected int defaultX(int sw, int w) { return 76; }
        @Override protected int defaultY(int sh, int h) { return 4; }

        @Override
        protected void draw(DrawContext ctx, MinecraftClient mc, int x, int y) {
            List<Module> on = active();
            if (on.isEmpty() && !editing()) return;
            int w = measureWidth(mc);
            box(ctx, x, y, w, measureHeight(mc));
            ctx.drawText(mc.textRenderer, title(), x + 6, y + 4, 0xFFB4B1AA, true);
            int ly = y + 15;
            for (Module m : on) {
                String key = HorizonScreen.keyName(m.getKeyBind());
                ctx.drawText(mc.textRenderer, m.getName(), x + 6, ly, 0xFFFFFFFF, true);
                ctx.drawText(mc.textRenderer, key, x + w - 6 - mc.textRenderer.getWidth(key), ly, 0xFFB4B1AA, true);
                ly += 11;
            }
        }
    }

    private static final class InvHud extends HudModule {
        InvHud() { super("Inv HUD", "Inv HUD", "Your 27 inventory slots"); }

        @Override protected int measureWidth(MinecraftClient mc) { return 9 * 18 + 6; }
        @Override protected int measureHeight(MinecraftClient mc) { return 3 * 18 + 6; }
        @Override protected int defaultX(int sw, int w) { return sw - w - 4; }
        @Override protected int defaultY(int sh, int h) { return sh * 3 / 10; }

        @Override
        protected void draw(DrawContext ctx, MinecraftClient mc, int x, int y) {
            box(ctx, x, y, measureWidth(mc), measureHeight(mc));
            PlayerInventory inv = mc.player.getInventory();
            for (int i = 0; i < 27; i++) {
                int ix = x + 4 + (i % 9) * 18, iy = y + 4 + (i / 9) * 18;
                ItemStack s = inv.getStack(i + 9);
                if (s.isEmpty()) continue;
                ctx.drawItem(s, ix, iy);
                ctx.drawStackOverlay(mc.textRenderer, s, ix, iy);
            }
        }
    }

    private static final class Counter extends HudModule {
        private final Item item;
        private final int slot;

        Counter(String name, Item item, int slot) {
            super(name, name, "How many you carry");
            this.item = item;
            this.slot = slot;
        }

        @Override protected int measureWidth(MinecraftClient mc) { return 44; }
        @Override protected int measureHeight(MinecraftClient mc) { return 20; }
        @Override protected int defaultX(int sw, int w) { return 4; }
        @Override protected int defaultY(int sh, int h) { return 56 + slot * 22; }

        @Override
        protected void draw(DrawContext ctx, MinecraftClient mc, int x, int y) {
            PlayerInventory inv = mc.player.getInventory();
            int total = 0;
            for (int i = 0; i < inv.size(); i++) {
                if (inv.getStack(i).isOf(item)) total += inv.getStack(i).getCount();
            }
            box(ctx, x, y, measureWidth(mc), measureHeight(mc));
            ctx.drawItem(new ItemStack(item), x + 3, y + 2);
            ctx.drawText(mc.textRenderer, String.valueOf(total), x + 23, y + 6, total == 0 ? 0xFFFF6B6B : 0xFFFFFFFF, true);
        }
    }

    private HudElements() { }
}
