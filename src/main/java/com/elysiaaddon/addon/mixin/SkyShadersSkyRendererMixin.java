package com.elysiaaddon.addon.mixin;

import com.elysiaaddon.addon.modules.visual.SkyShaders;
import com.elysiaaddon.addon.render.shader.SkyShaderRenderer;
import net.minecraft.world.MoonPhase;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.render.SkyRendering;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value={SkyRendering.class})
public abstract class SkyShadersSkyRendererMixin {
    @Inject(method={"renderTopSky(I)V"}, at={@At(value="HEAD")}, cancellable=true)
    private void elysia$skyDisc(int value, CallbackInfo ci) {
        if (SkyShaderRenderer.tryRender(false)) {
            ci.cancel();
        } else if (SkyShaders.active() && SkyShaders.isDome()) {
            ci.cancel();
        }
    }

    @Inject(method={"renderEndSky()V"}, at={@At(value="HEAD")}, cancellable=true)
    private void elysia$endSky(CallbackInfo ci) {
        if (SkyShaderRenderer.tryRender(true)) {
            ci.cancel();
        } else if (SkyShaders.active() && SkyShaders.isDome() && SkyShaders.allowEndSky()) {
            ci.cancel();
        }
    }

    @Inject(method={"renderSkyDark()V"}, at={@At(value="HEAD")}, cancellable=true)
    private void elysia$darkDisc(CallbackInfo ci) {
        if (SkyShaderRenderer.isActiveThisFrame() || SkyShaders.active() && SkyShaders.isDome()) {
            ci.cancel();
        }
    }

    @Inject(method={"renderGlowingSky(Lnet/minecraft/MatrixStack;FI)V"}, at={@At(value="HEAD")}, cancellable=true)
    private void elysia$sunrise(MatrixStack poseStack, float factor, int value, CallbackInfo ci) {
        if (SkyShaderRenderer.isActiveThisFrame() || SkyShaders.active() && SkyShaders.isDome()) {
            ci.cancel();
        }
    }

    @Inject(method={"renderCelestialBodies(Lnet/minecraft/MatrixStack;FFFLnet/minecraft/MoonPhase;FF)V"}, at={@At(value="HEAD")}, cancellable=true)
    private void elysia$sunMoonStars(MatrixStack poseStack, float f1, float f2, float f3, MoonPhase moonPhase, float f4, float f5, CallbackInfo ci) {
        if ((SkyShaderRenderer.isActiveThisFrame() || SkyShaders.active() && SkyShaders.isDome()) && !SkyShaders.keepSunMoon()) {
            ci.cancel();
        }
    }

    @Inject(method={"drawEndLightFlash(Lnet/minecraft/MatrixStack;FFF)V"}, at={@At(value="HEAD")}, cancellable=true)
    private void elysia$endFlash(MatrixStack poseStack, float f1, float f2, float f3, CallbackInfo ci) {
        if (SkyShaderRenderer.isActiveThisFrame() || SkyShaders.active() && SkyShaders.isDome()) {
            ci.cancel();
        }
    }
}

