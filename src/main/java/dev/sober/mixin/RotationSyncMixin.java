package dev.sober.mixin;

import dev.sober.modules.RelativeInput;
import dev.sober.modules.RotationManager;
import net.minecraft.client.network.ClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Runs before the silent rotation swaps the angles in (lower priority number = earlier). */
@Mixin(value = ClientPlayerEntity.class, priority = 500)
public class RotationSyncMixin {
    @Inject(method = "method_3136", at = @At("HEAD"), require = 0)
    private void sober$syncRotation(CallbackInfo ci) {
        ClientPlayerEntity player = (ClientPlayerEntity) (Object) this;
        RotationManager.step(player);
        RelativeInput.sync(player);
    }
}
