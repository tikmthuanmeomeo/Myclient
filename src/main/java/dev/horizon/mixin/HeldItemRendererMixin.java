package dev.horizon.mixin;

import dev.horizon.modules.CsKnife;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Hand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HeldItemRenderer.class)
public abstract class HeldItemRendererMixin {
    @Inject(method = "method_3228", at = @At("HEAD"), cancellable = true)
    private void horizon$csKnife(AbstractClientPlayerEntity player, float tickDelta, float pitch, Hand hand, float swingProgress, ItemStack stack, float equipProgress, MatrixStack matrices, OrderedRenderCommandQueue queue, int light, CallbackInfo ci) {
        CsKnife module = CsKnife.active;
        if (module == null || hand != Hand.MAIN_HAND || !module.accepts(player, stack)) return;
        try {
            module.render(swingProgress, equipProgress, matrices, queue, light);
            ci.cancel();
        } catch (Throwable t) {
            CsKnife.fail(t);
        }
    }
}
