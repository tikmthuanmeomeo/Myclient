package dev.horizon;

import dev.horizon.mixin.ChatHudAccessor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.hud.ChatHud;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

/**
 * "[Horizon] Module" in chat, green when switched on and red when switched off. A module only ever has one such line:
 * the old one is taken out before the new one is added. Nothing is sent to the server.
 */
public final class Notifications {
    public static void push(String name, boolean on) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.inGameHud == null) return;
        ChatHud chat = mc.inGameHud.getChatHud();
        Text onLine = line(name, true), offLine = line(name, false);
        ChatHudAccessor access = (ChatHudAccessor) chat;
        if (access.horizon$messages().removeIf(l -> l.content().equals(onLine) || l.content().equals(offLine))) access.horizon$refresh();
        chat.addMessage(on ? onLine : offLine);
    }

    private static Text line(String name, boolean on) {
        return Text.literal("[Horizon] ").formatted(Formatting.GRAY)
            .append(Text.literal(name).formatted(on ? Formatting.GREEN : Formatting.RED));
    }

    private Notifications() { }
}
