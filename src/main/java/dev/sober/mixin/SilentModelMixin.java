package dev.sober.mixin;

import dev.sober.modules.SilentRotation;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.entity.PlayerLikeEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Same spot Meteor uses: your own model follows the silent rotation (body and head), the camera does not. */
@Mixin(PlayerEntityRenderer.class)
public class SilentModelMixin {
    @Inject(method = "method_62604(Lnet/minecraft/class_11890;Lnet/minecraft/class_10055;F)V", at = @At("RETURN"), require = 0)
    private void sober$silentModel(PlayerLikeEntity player, PlayerEntityRenderState state, float tickProgress, CallbackInfo ci) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || (Object) player != (Object) mc.player || !SilentRotation.active()) {
            return;
        }
        state.relativeHeadYaw = 0.0f;
        state.bodyYaw = SilentRotation.renderYaw(tickProgress);
        state.pitch = SilentRotation.renderPitch(tickProgress);
    }
}
