package dev.horizon.mixin;

import dev.horizon.modules.BlockOverlay;
import dev.zenoware.Zenoware;
import dev.zenoware.module.AutoCrystalV2;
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

    private static boolean horizon$crystalFailed;

    /** Draw inside the client's gizmo scope so the lines and faces end up in this frame's gizmo collector. */
    @Inject(method = "method_22710", at = @At("HEAD"))
    private void horizon$blockOverlay(CallbackInfo ci) {
        BlockOverlay module = horizon$overlayFailed ? null : horizon$overlay();
        AutoCrystalV2 crystal = horizon$crystalFailed ? null : AutoCrystalV2.active();
        if (module == null && crystal == null) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        try (GizmoDrawing.CollectorScope scope = mc.newGizmoScope()) {
            if (module != null) {
                try {
                    module.renderWorld(mc.gameRenderer.getCamera());
                } catch (Throwable t) {
                    horizon$overlayFailed = true;
                    System.err.println("[Horizon] BlockOverlay disabled after an error: " + t);
                }
            }
            if (crystal != null) {
                try {
                    crystal.renderWorld(mc.gameRenderer.getCamera());
                } catch (Throwable t) {
                    horizon$crystalFailed = true;
                    System.err.println("[Horizon] AutoCrystal V2 render disabled after an error: " + t);
                }
            }
        } catch (Throwable t) {
            horizon$overlayFailed = true;
            horizon$crystalFailed = true;
            System.err.println("[Horizon] World overlays disabled after an error: " + t);
        }
    }

    @Inject(method = "method_62210", at = @At("HEAD"), cancellable = true)
    private void horizon$hideVanillaOutline(CallbackInfo ci) {
        if (!horizon$overlayFailed && horizon$overlay() != null) {
            ci.cancel();
        }
    }
}
