package dev.horizon.mixin;

import dev.horizon.modules.NoRender;
import net.minecraft.client.render.fog.FogRenderer;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(FogRenderer.class)
public abstract class NoFogMixin {
    // hand out the empty fog, the same one the game's own debug switch uses
    @ModifyVariable(method = "method_71109", at = @At("HEAD"), argsOnly = true, require = 1)
    private FogRenderer.FogType horizon$noFog(FogRenderer.FogType type) {
        return NoRender.fog() ? FogRenderer.FogType.NONE : type;
    }
}
