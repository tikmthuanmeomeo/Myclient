package dev.horizon.mixin;

import dev.horizon.modules.AntiTrap;
import dev.horizon.modules.NoRender;
import net.minecraft.client.render.Frustum;
import net.minecraft.client.render.entity.EntityRenderManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(EntityRenderManager.class)
public abstract class EntityHideMixin {
    @Inject(method = "method_3950", at = @At("HEAD"), cancellable = true, require = 1)
    private void horizon$hide(Entity entity, Frustum frustum, double x, double y, double z, CallbackInfoReturnable<Boolean> cir) {
        if (AntiTrap.hides(entity) || NoRender.items() && entity instanceof ItemEntity) cir.setReturnValue(false);
    }
}
