package dev.horizon.mixin;

import dev.zenoware.module.AutoAnchor;
import dev.zenoware.module.Aura;
import dev.zenoware.module.AutoCrystal;
import dev.zenoware.module.CrystalDriver;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.Inject;
import net.minecraft.client.network.ClientPlayerEntity;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
    @ModifyVariable(method = "method_6031", at = @At("HEAD"), argsOnly = true)
    private float horizon$turnHead(float yaw) {
        if ((Object) this != MinecraftClient.getInstance().player) return yaw;
        AutoAnchor anchor = AutoAnchor.getAutoAnchor();
        if (anchor != null) yaw = anchor.headYaw(yaw);
        CrystalDriver crystal = AutoCrystal.driver();
        if (crystal != null) yaw = crystal.headYaw(yaw);
        return yaw;
    }

    @Inject(method = "method_6043()V", at = @At("HEAD"))
    private void horizon$jumpBefore(CallbackInfo ci) {
        if ((Object) this == MinecraftClient.getInstance().player) {
            Aura.applyMovementFix((ClientPlayerEntity) (Object) this, "jump-before");
        }
    }

    @Inject(method = "method_6043()V", at = @At("RETURN"))
    private void horizon$jumpAfter(CallbackInfo ci) {
        if ((Object) this == MinecraftClient.getInstance().player) {
            Aura.applyMovementFix((ClientPlayerEntity) (Object) this, "jump-after");
        }
    }
}
