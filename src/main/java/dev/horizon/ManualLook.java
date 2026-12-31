package dev.horizon;

import net.minecraft.client.MinecraftClient;
import net.minecraft.registry.tag.ItemTags;

/** Moments when the crosshair has to stay the player's own. */
public final class ManualLook {
    /** Holding attack with a pickaxe: the player is mining. */
    public static boolean mining() {
        MinecraftClient mc = MinecraftClient.getInstance();
        return mc.player != null && mc.currentScreen == null && mc.options.attackKey.isPressed()
            && mc.player.getMainHandStack().isIn(ItemTags.PICKAXES);
    }

    private ManualLook() { }
}
