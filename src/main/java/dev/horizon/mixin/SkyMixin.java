package dev.horizon.mixin;

import dev.horizon.modules.Sky;
import net.minecraft.client.render.WorldRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(WorldRenderer.class)
public abstract class SkyMixin {
    @Inject(method = "method_22710", at = @At("TAIL"), require = 1)
    private void horizon$sky(CallbackInfo ci) {
        Sky.afterWorld();
    }

    // vanilla clouds would float in front of the painted sky
    @Inject(method = "method_62204", at = @At("HEAD"), cancellable = true, require = 1)
    private void horizon$noClouds(CallbackInfo ci) {
        if (Sky.isOn()) ci.cancel();
    }
}
