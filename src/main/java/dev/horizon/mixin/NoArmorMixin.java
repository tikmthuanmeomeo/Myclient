package dev.horizon.mixin;

import dev.horizon.modules.NoRender;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.feature.ArmorFeatureRenderer;
import net.minecraft.client.render.entity.state.BipedEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ArmorFeatureRenderer.class)
public abstract class NoArmorMixin {
    @Inject(method = "method_17157", at = @At("HEAD"), cancellable = true, require = 1)
    private void horizon$noArmor(MatrixStack matrices, OrderedRenderCommandQueue queue, int light, BipedEntityRenderState state,
                                 float limbAngle, float limbDistance, CallbackInfo ci) {
        if (NoRender.armor()) ci.cancel();
    }
}
