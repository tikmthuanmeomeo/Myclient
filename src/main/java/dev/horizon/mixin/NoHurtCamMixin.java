package dev.horizon.mixin;

import dev.horizon.modules.NoRender;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(GameRenderer.class)
public abstract class NoHurtCamMixin {
    @Inject(method = "method_3198", at = @At("HEAD"), cancellable = true, require = 1)
    private void horizon$noHurtCam(MatrixStack matrices, float tickDelta, CallbackInfo ci) {
        if (NoRender.hurtCam()) ci.cancel();
    }
}
