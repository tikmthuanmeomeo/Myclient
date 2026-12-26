package dev.horizon;

import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

/** Writes a client-side chat line when a module is switched on or off. Nothing is sent to the server. */
public final class Notifications {
    public static void push(String name, boolean on) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.inGameHud == null) return;
        mc.inGameHud.getChatHud().addMessage(Text.literal("Horizon \u00bb ").formatted(Formatting.DARK_GRAY)
            .append(Text.literal(name + " ").formatted(Formatting.WHITE))
            .append(Text.literal(on ? "ON" : "OFF").formatted(on ? Formatting.GREEN : Formatting.RED)));
    }

    private Notifications() { }
}
