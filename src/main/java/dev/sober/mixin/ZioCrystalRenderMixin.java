package dev.sober.mixin;

import dev.sober.SoberClient;
import dev.sober.modules.ZioCrystal;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.MathHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Shows Auto Crystal's silent rotation on your own player model (third person), the camera stays put. */
@Mixin(LivingEntityRenderer.class)
public class ZioCrystalRenderMixin {
    @Inject(method = "method_62354(Lnet/minecraft/class_1309;Lnet/minecraft/class_10042;F)V", at = @At("RETURN"), require = 0)
    private void sober$silentRotation(LivingEntity entity, LivingEntityRenderState state, float tickProgress, CallbackInfo ci) {
        if (entity != MinecraftClient.getInstance().player) {
            return;
        }
        ZioCrystal module = SoberClient.MODULES.get(ZioCrystal.class);
        if (module == null || !module.isRenderRotating()) {
            return;
        }
        state.bodyYaw = module.renderBodyYaw();
        state.relativeHeadYaw = MathHelper.wrapDegrees(module.renderYaw() - module.renderBodyYaw());
        state.pitch = module.renderPitch();
    }
}
