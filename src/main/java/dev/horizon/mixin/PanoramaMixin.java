package dev.horizon.mixin;

import dev.horizon.gui.MainMenuScreen;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Screen.class)
public abstract class PanoramaMixin {
    @Shadow public int width;
    @Shadow public int height;

    @Inject(method = "method_57728", at = @At("HEAD"), cancellable = true, require = 1)
    private void horizon$aurora(DrawContext ctx, float delta, CallbackInfo ci) {
        MainMenuScreen.drawAurora(ctx, width, height);
        ci.cancel();
    }
}
