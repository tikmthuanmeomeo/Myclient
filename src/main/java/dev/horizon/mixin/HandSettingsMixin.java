package dev.horizon.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.horizon.modules.CustomFov;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import org.spongepowered.asm.mixin.Mixin;

/** Hand Size: scales each first-person hand around the place where it is held. */
@Mixin(HeldItemRenderer.class)
public abstract class HandSettingsMixin {
    // wraps the whole method, so the CS Knife (which replaces it) is scaled too and the matrix is always popped
    @WrapMethod(method = "method_3228")
    private void horizon$handSize(AbstractClientPlayerEntity player, float tickDelta, float pitch, Hand hand, float swingProgress,
                                  ItemStack stack, float equipProgress, MatrixStack matrices, OrderedRenderCommandQueue queue,
                                  int light, Operation<Void> original) {
        float size = CustomFov.handSize();
        if (size == 1.0f) {
            original.call(player, tickDelta, pitch, hand, swingProgress, stack, equipProgress, matrices, queue, light);
            return;
        }
        Arm arm = hand == Hand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
        float side = arm == Arm.RIGHT ? 1.0f : -1.0f;
        matrices.push();
        matrices.translate(side * 0.56f, -0.52f, -0.72f);
        matrices.scale(size, size, size);
        matrices.translate(side * -0.56f, 0.52f, 0.72f);
        try {
            original.call(player, tickDelta, pitch, hand, swingProgress, stack, equipProgress, matrices, queue, light);
        } finally {
            matrices.pop();
        }
    }
}
