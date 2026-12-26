package dev.horizon.mixin;

import dev.horizon.modules.SpeedMine;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ClientPlayerInteractionManager.class)
public abstract class SpeedMineMixin {
    @Inject(method = "method_2910", at = @At("HEAD"), cancellable = true, require = 1)
    private void horizon$attack(BlockPos pos, Direction side, CallbackInfoReturnable<Boolean> cir) {
        if (SpeedMine.onAttack(pos, side)) cir.setReturnValue(true);
    }

    // holding the button must not run vanilla mining on top
    @Inject(method = "method_2902", at = @At("HEAD"), cancellable = true, require = 1)
    private void horizon$update(BlockPos pos, Direction side, CallbackInfoReturnable<Boolean> cir) {
        if (SpeedMine.active() && SpeedMine.onAttack(pos, side)) cir.setReturnValue(true);
    }
}
