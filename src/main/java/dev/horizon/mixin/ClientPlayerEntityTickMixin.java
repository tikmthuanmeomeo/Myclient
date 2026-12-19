package dev.horizon.mixin;

import dev.horizon.Horizon;
import dev.horizon.MovementFix;
import dev.zenoware.CombatState;
import dev.zenoware.InteractionCoordinator;
import dev.zenoware.module.Aura;
import dev.zenoware.Zenoware;
import net.minecraft.client.network.ClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Same hooks as Zenoware: modules plan at the head of the player tick, the coordinator aims and acts right after. */
@Mixin(ClientPlayerEntity.class)
public abstract class ClientPlayerEntityTickMixin {
    @Inject(method = "method_5773", at = @At("HEAD"))
    private void horizon$refresh(CallbackInfo ci) {
        Horizon.hookRefreshed = true;
        if (Zenoware.getInstance() != null && Zenoware.getInstance().getModuleManager() != null) {
            Zenoware.getInstance().getModuleManager().refresh();
        }
    }

    @Inject(method = "method_5773", at = @At(value = "INVOKE", target = "Lnet/minecraft/class_742;method_5773()V"))
    private void horizon$coordinate(CallbackInfo ci) {
        Horizon.hookCoordinated = true;
        InteractionCoordinator.tick();
        InteractionCoordinator.process();
    }

    @Inject(method = "method_6007()V", at = @At(value = "INVOKE", target = "Lnet/minecraft/class_744;method_3129()V", shift = At.Shift.AFTER))
    private void horizon$afterInput(CallbackInfo ci) {
        ClientPlayerEntity player = (ClientPlayerEntity) (Object) this;
        player.input.playerInput = Aura.applySprint(player, player.input.playerInput);
        MovementFix.apply(player);
        if (Aura.isRunning()) {
            player.input.playerInput = CombatState.withoutMovement(player.input.playerInput);
        }
        Aura.applyMovementFix(player, "input-final");
    }

    @Inject(method = "method_48300()Z", at = @At("HEAD"), cancellable = true)
    private void horizon$canStartSprinting(CallbackInfoReturnable<Boolean> cir) {
        if (Aura.isRunning()) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "method_5773", at = @At("RETURN"))
    private void horizon$tickEnd(CallbackInfo ci) {
        Aura.applyMovementFix((ClientPlayerEntity) (Object) this, "tick-end");
    }
}
