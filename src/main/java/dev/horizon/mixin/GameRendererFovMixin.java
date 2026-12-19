package dev.horizon.mixin;

import dev.horizon.modules.CustomFov;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GameRenderer.class)
public abstract class GameRendererFovMixin {
    @Shadow
    public abstract boolean isRenderingPanorama();

    @Inject(method = "method_3196(Lnet/minecraft/class_4184;FZ)F", at = @At("RETURN"), cancellable = true)
    private void horizon$customFov(Camera camera, float tickDelta, boolean changingFov, CallbackInfoReturnable<Float> cir) {
        CustomFov module = CustomFov.active;
        float original = cir.getReturnValue();
        float fov = module == null || this.isRenderingPanorama() ? original : module.fov();
        if (!changingFov) {
            CustomFov.hudFovApplied(original, fov);
        }
        cir.setReturnValue(fov);
    }
}
