package dev.horizon.mixin;

import dev.horizon.modules.HandOutline;
import net.minecraft.client.render.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public abstract class HandOutlineMixin {
    @Inject(method = "method_3188", require = 1,
        at = @At(value = "INVOKE", target = "Lnet/minecraft/class_757;method_3172(FZLorg/joml/Matrix4f;)V", shift = At.Shift.AFTER))
    private void horizon$handOutline(CallbackInfo ci) {
        HandOutline.afterHand();
    }
}
