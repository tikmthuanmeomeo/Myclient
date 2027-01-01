package dev.horizon.mixin;

import dev.horizon.modules.BlockOverlay;
import dev.zenoware.Zenoware;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.world.debug.gizmo.GizmoDrawing;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(WorldRenderer.class)
public abstract class WorldRendererBlockOverlayMixin {
    private static boolean horizon$overlayFailed;

    private static BlockOverlay horizon$overlay() {
        Zenoware zenoware = Zenoware.getInstance();
        if (zenoware == null || zenoware.getModuleManager() == null) return null;
        BlockOverlay module = zenoware.getModuleManager().get(BlockOverlay.class);
        return module != null && module.isRuntimeActive() ? module : null;
    }

    /** Draw inside the client's gizmo scope so the lines and faces end up in this frame's gizmo collector. */
    @Inject(method = "method_22710", at = @At("HEAD"))
    private void horizon$blockOverlay(CallbackInfo ci) {
        if (horizon$overlayFailed) return;
        BlockOverlay module = horizon$overlay();
        if (module == null) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        try (GizmoDrawing.CollectorScope scope = mc.newGizmoScope()) {
            module.renderWorld(mc.gameRenderer.getCamera());
        } catch (Throwable t) {
            horizon$overlayFailed = true;
            System.err.println("[Horizon] BlockOverlay disabled after an error: " + t);
        }
    }

    @Inject(method = "method_22710", at = @At("HEAD"))
    private void horizon$speedMine(CallbackInfo ci) {
        try (GizmoDrawing.CollectorScope scope = MinecraftClient.getInstance().newGizmoScope()) {
            dev.horizon.modules.SpeedMine.renderWorld();
            dev.horizon.modules.StorageEsp.renderWorld();
            dev.horizon.modules.FeetPlace.renderWorld();
            dev.horizon.modules.AutoMine.renderWorld();
            dev.zenoware.module.AutoCrystalV2 crystal = dev.zenoware.module.AutoCrystalV2.active();
            if (crystal != null) crystal.renderWorld(MinecraftClient.getInstance().gameRenderer.getCamera());
        }
    }

    @Inject(method = "method_62210", at = @At("HEAD"), cancellable = true)
    private void horizon$hideVanillaOutline(CallbackInfo ci) {
        if (!horizon$overlayFailed && horizon$overlay() != null) {
            ci.cancel();
        }
    }

    @Inject(method = "method_22710", at = @At("HEAD"), require = 1)
    private void horizon$captureMatrices(net.minecraft.client.util.memory.ObjectAllocator allocator, net.minecraft.client.render.RenderTickCounter counter,
                                         boolean outline, net.minecraft.client.render.Camera camera, org.joml.Matrix4f view,
                                         org.joml.Matrix4f projection, org.joml.Matrix4f culling,
                                         com.mojang.blaze3d.buffers.GpuBufferSlice fog, org.joml.Vector4f fogColor, boolean sky, CallbackInfo ci) {
        dev.horizon.modules.StorageEsp.capture(view, projection);
    }
}
