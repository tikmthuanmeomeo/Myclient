package dev.horizon.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.zenoware.ViewController;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Items;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import org.spongepowered.asm.mixin.Mixin;

/** While a module has turned the head, a pearl still flies where the crosshair points. */
@Mixin(ClientPlayerInteractionManager.class)
public abstract class PearlLookMixin {
    @WrapMethod(method = "method_2919")
    private ActionResult horizon$pearlWhereYouLook(PlayerEntity player, Hand hand, Operation<ActionResult> original) {
        if (!player.getStackInHand(hand).isOf(Items.ENDER_PEARL) || !ViewController.isIndependentView()) {
            return original.call(player, hand);
        }
        float yaw = player.getYaw(), pitch = player.getPitch();
        boolean front = MinecraftClient.getInstance().options.getPerspective().isFrontView();
        player.setYaw(ViewController.yawOffset());
        player.setPitch(front ? -ViewController.getY() : ViewController.getY());
        try {
            return original.call(player, hand);
        } finally {
            player.setYaw(yaw);
            player.setPitch(pitch);
        }
    }
}
