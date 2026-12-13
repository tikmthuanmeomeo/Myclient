package com.elysiaaddon.addon.mixin;

import com.elysiaaddon.addon.modules.visual.SkyShaders;
import net.minecraft.util.math.Vec3d;
import net.minecraft.client.option.CloudRenderMode;
import net.minecraft.client.render.CloudRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value={CloudRenderer.class})
public abstract class CloudRendererMixin {
    @Inject(method={"renderClouds"}, at={@At(value="HEAD")}, cancellable=true)
    private void elysia$hideClouds(int i, CloudRenderMode status, float f1, Vec3d vec3, long l, float f2, CallbackInfo ci) {
        if (SkyShaders.active() && SkyShaders.hideClouds()) {
            ci.cancel();
        }
    }
}

