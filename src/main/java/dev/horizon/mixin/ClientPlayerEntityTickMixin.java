package dev.horizon.mixin;

import dev.horizon.Horizon;
import dev.horizon.MovementFix;
import dev.horizon.modules.Speed;
import dev.zenoware.InteractionCoordinator;
import dev.zenoware.Zenoware;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.MovementType;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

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
        MovementFix.apply((ClientPlayerEntity) (Object) this);
    }

    @ModifyVariable(method = "method_5784", at = @At("HEAD"), argsOnly = true, require = 1)
    private Vec3d horizon$speedMove(Vec3d value, MovementType type, Vec3d movement) {
        return type == MovementType.SELF ? Speed.adjust((ClientPlayerEntity) (Object) this, value) : value;
    }
}
