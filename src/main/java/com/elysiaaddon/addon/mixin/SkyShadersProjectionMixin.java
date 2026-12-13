package com.elysiaaddon.addon.mixin;

import com.elysiaaddon.addon.mixin.GameRendererSkyAccessor;
import com.elysiaaddon.addon.render.shader.SkyShaderRenderer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import net.minecraft.client.render.RawProjectionMatrix;
import net.minecraft.client.MinecraftClient;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value={RawProjectionMatrix.class})
public abstract class SkyShadersProjectionMixin {
    @Unique
    private boolean elysia$isLevelBuffer() {
        MinecraftClient mc = MinecraftClient.getInstance();
        return mc != null && mc.gameRenderer != null && ((GameRendererSkyAccessor)mc.gameRenderer).elysia$getLevelProjectionMatrixBuffer() == (Object)this;
    }

    @Inject(method={"set(Lorg/joml/Matrix4f;)Lcom/mojang/blaze3d/buffers/GpuBufferSlice;"}, at={@At(value="HEAD")})
    private void elysia$captureMatrix(Matrix4f matrix4f, CallbackInfoReturnable<GpuBufferSlice> cir) {
        if (matrix4f != null && this.elysia$isLevelBuffer()) {
            SkyShaderRenderer.captureProjection((Matrix4fc)matrix4f);
        }
    }
}

