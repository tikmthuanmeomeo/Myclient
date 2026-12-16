package dev.sober.mixin;

import dev.sober.modules.RelativeInput;
import net.minecraft.client.input.Input;
import net.minecraft.util.PlayerInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Sprinting follows the head: "forward" only counts when it is forward relative to the silent rotation. */
@Mixin(Input.class)
public class InputForwardMixin {
    @Inject(method = "method_20622", at = @At("RETURN"), cancellable = true, require = 0)
    private void sober$headForward(CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ() && RelativeInput.active()) {
            PlayerInput raw = ((Input) (Object) this).playerInput;
            if (raw != null && !RelativeInput.forwardNow(raw)) {
                cir.setReturnValue(false);
            }
        }
    }
}
