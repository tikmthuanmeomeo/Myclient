package dev.horizon.mixin;

import dev.horizon.gui.MainMenuScreen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Whenever the vanilla title screen is shown, show Horizon's menu in its place. */
@Mixin(MinecraftClient.class)
public abstract class TitleScreenMixin {
    @Inject(method = "method_1507", at = @At("TAIL"), require = 1)
    private void horizon$mainMenu(Screen screen, CallbackInfo ci) {
        MinecraftClient mc = (MinecraftClient) (Object) this;
        // the automated in-game tests look for the vanilla title screen
        if (mc.currentScreen instanceof TitleScreen && System.getProperty("fabric.client.gametest") == null) {
            mc.setScreen(new MainMenuScreen());
        }
    }
}
