package com.elysiaaddon.addon.mixin;

import com.elysiaaddon.addon.modules.visual.SkyShaders;
import com.elysiaaddon.addon.render.shader.SkyShaderRenderer;
import net.minecraft.client.render.Camera;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.client.render.fog.FogRenderer;
import net.minecraft.client.render.RenderTickCounter;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value={FogRenderer.class})
public abstract class SkyShadersFogMixin {
    @Inject(method={"applyFog"}, at={@At(value="RETURN")})
    private void elysia$skyFog(Camera camera, int value, RenderTickCounter deltaTracker, float factor, ClientWorld clientLevel, CallbackInfoReturnable<Vector4f> cir) {
        Vector4f fogColor = (Vector4f)cir.getReturnValue();
        if (fogColor != null && SkyShaders.active() && SkyShaders.matchFog() && (SkyShaderRenderer.wasActiveLastFrame() || SkyShaders.isDome())) {
            float[] horizon = SkyShaders.getHorizonColor();
            fogColor.set(horizon[0], horizon[1], horizon[2], fogColor.w);
        }
    }
}

