package com.elysiaaddon.addon.mixin;

import net.minecraft.client.render.RawProjectionMatrix;
import net.minecraft.client.render.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value={GameRenderer.class})
public interface GameRendererSkyAccessor {
    @Accessor(value="worldProjectionMatrix")
    public RawProjectionMatrix elysia$getLevelProjectionMatrixBuffer();
}

