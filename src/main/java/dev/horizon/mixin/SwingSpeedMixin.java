package dev.horizon.mixin;

import dev.horizon.modules.CustomFov;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Makes your own arm swing animation faster or slower. */
@Mixin(LivingEntity.class)
public abstract class SwingSpeedMixin {
    @Inject(method = "method_6028", at = @At("RETURN"), cancellable = true, require = 1)
    private void horizon$swingSpeed(CallbackInfoReturnable<Integer> cir) {
        if ((Object) this != MinecraftClient.getInstance().player) return;
        float speed = CustomFov.swingSpeed();
        if (speed != 1.0f) cir.setReturnValue(Math.max(1, Math.round(cir.getReturnValueI() / speed)));
    }
}
