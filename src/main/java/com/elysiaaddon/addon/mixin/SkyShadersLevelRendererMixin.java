package com.elysiaaddon.addon.mixin;

import com.elysiaaddon.addon.ElysiaClient;
import com.elysiaaddon.addon.core.RenderUtils;
import com.elysiaaddon.addon.core.Utils;
import com.elysiaaddon.addon.core.events.Render3DEvent;
import com.elysiaaddon.addon.core.renderer.MeshUniforms;
import com.elysiaaddon.addon.render.shader.SkyShaderRenderer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.util.memory.ObjectAllocator;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value={WorldRenderer.class})
public abstract class SkyShadersLevelRendererMixin {
    @Unique
    private static final Matrix4f elysia$modelView = new Matrix4f();
    @Unique
    private static final Render3DEvent elysia$event = new Render3DEvent();

    @Inject(method={"render"}, at={@At(value="HEAD")})
    private void elysia$skyBeginFrame(ObjectAllocator graphicsResourceAllocator, RenderTickCounter deltaTracker, boolean flag, Camera camera, Matrix4f modelViewMatrix, Matrix4f projectionMatrix, Matrix4f viewProjectionMatrix, GpuBufferSlice gpuBufferSlice, Vector4f vector4f, boolean flag2, CallbackInfo ci) {
        SkyShaderRenderer.beginFrame((Matrix4fc)modelViewMatrix, (Matrix4fc)projectionMatrix);
        // dữ liệu cho MeshRenderer + Render3DEvent
        elysia$modelView.set(modelViewMatrix);
        RenderUtils.projection.set(projectionMatrix);
        MeshUniforms.flipFrame();
        Utils.updateFrameTime();
    }

    /** Phát Render3DEvent sau khi world render xong (tương đương Meteor trước khi vẽ tay). */
    @Inject(method={"render"}, at={@At(value="TAIL")})
    private void elysia$postRender3D(CallbackInfo ci) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null || mc.player == null) {
            return;
        }
        Vec3d cam = mc.gameRenderer.getCamera().getCameraPos();
        float tickDelta = mc.getRenderTickCounter().getTickProgress(false);
        elysia$event.set(Utils.frameTime, tickDelta, cam.x, cam.y, cam.z);

        RenderSystem.getModelViewStack().pushMatrix().mul(elysia$modelView);
        try {
            ElysiaClient.EVENT_BUS.post(elysia$event);
        } finally {
            RenderSystem.getModelViewStack().popMatrix();
        }
    }
}
