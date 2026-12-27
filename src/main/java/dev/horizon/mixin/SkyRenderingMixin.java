package dev.horizon.mixin;

import dev.horizon.modules.Sky;
import net.minecraft.client.render.SkyRendering;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Swaps the vanilla sky for the painted one. */
@Mixin(SkyRendering.class)
public abstract class SkyRenderingMixin {
    // overworld dome and End sky: paint ours instead
    @Inject(method = {"method_62302", "method_62312"}, at = @At("HEAD"), cancellable = true, require = 2)
    private void horizon$paint(CallbackInfo ci) {
        if (Sky.isOn()) {
            Sky.paint();
            ci.cancel();
        }
    }

    // sunrise glow, sun, moon, stars and the dark lower half would be drawn over it
    @Inject(method = {"method_62306", "method_62307", "method_62305"}, at = @At("HEAD"), cancellable = true, require = 3)
    private void horizon$hideVanilla(CallbackInfo ci) {
        if (Sky.isOn()) ci.cancel();
    }
}
