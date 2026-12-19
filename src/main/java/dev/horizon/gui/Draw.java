package dev.horizon.gui;

import net.minecraft.client.gui.DrawContext;

public final class Draw {
    public static void rrect(DrawContext c, int x1, int y1, int x2, int y2, int color) {
        if (x2 - x1 < 5 || y2 - y1 < 5) {
            c.fill(x1, y1, x2, y2, color);
            return;
        }
        c.fill(x1 + 2, y1, x2 - 2, y2, color);
        c.fill(x1, y1 + 2, x2, y2 - 2, color);
        c.fill(x1 + 1, y1 + 1, x2 - 1, y2 - 1, color);
    }

    private Draw() { }

    /** Horizon mark: dark rounded tile, accent ring, white H with an accent crossbar. */
    public static void logo(DrawContext c, int x, int y, int size) {
        int accent = dev.horizon.Theme.accent();
        rrect(c, x, y, x + size, y + size, accent);
        rrect(c, x + 1, y + 1, x + size - 1, y + size - 1, dev.horizon.Theme.shade(6) | 0xFF000000);
        int bw = Math.max(2, size * 3 / 16);
        int top = y + size * 4 / 16, bottom = y + size * 12 / 16;
        int lx = x + size * 4 / 16, rx = x + size * 12 / 16 - bw;
        c.fill(lx, top, lx + bw, bottom, 0xFFFFFFFF);
        c.fill(rx, top, rx + bw, bottom, 0xFFFFFFFF);
        int mid = y + size / 2 - Math.max(1, size / 16);
        c.fill(lx + bw, mid, rx, mid + Math.max(2, size / 8), accent);
    }
}
