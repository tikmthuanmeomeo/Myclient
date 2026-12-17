package dev.horizon.mixin;

import dev.zenoware.ViewController;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** While a combat module holds the view lease, mouse movement turns the separate camera instead of the head. */
@Mixin(Entity.class)
public abstract class EntityMixin {
    @Inject(method = "changeLookDirection", at = @At("HEAD"), cancellable = true)
    private void horizon$changeLookDirection(double dx, double dy, CallbackInfo ci) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if ((Object) this == mc.player && ViewController.getOwner() != ViewController.Owner.NONE) {
            ViewController.rotateFreecam(dx, dy);
            ci.cancel();
        }
    }
}
