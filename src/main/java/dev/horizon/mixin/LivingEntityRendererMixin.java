package dev.horizon.mixin;

import dev.zenoware.module.Aura;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.MathHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Same as Zenoware: while Aura aims, the body follows the movement direction and only the head turns to the target. */
@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin {
    @Inject(method = "method_62355(Lnet/minecraft/class_1309;Lnet/minecraft/class_10042;F)V", at = @At("RETURN"))
    private void horizon$auraBody(LivingEntity entity, LivingEntityRenderState state, float tickDelta, CallbackInfo ci) {
        Aura aura = Aura.getAura();
        if (aura != null && entity == MinecraftClient.getInstance().player) {
            float headYaw = state.bodyYaw + state.relativeHeadYaw;
            state.bodyYaw = aura.strafeYaw(state.bodyYaw, headYaw);
            state.relativeHeadYaw = MathHelper.wrapDegrees(headYaw - state.bodyYaw);
        }
    }
}
