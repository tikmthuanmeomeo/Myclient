package dev.horizon.mixin;

import dev.zenoware.module.AutoCrystal;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.network.packet.s2c.play.EntityStatusS2CPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPlayNetworkHandler.class)
public abstract class ClientPlayNetworkHandlerMixin {
    @Inject(method = "onEntityStatus", at = @At("TAIL"))
    private void horizon$onEntityStatus(EntityStatusS2CPacket packet, CallbackInfo ci) {
        AutoCrystal autoCrystal = AutoCrystal.getAutoCrystal();
        if (autoCrystal != null) autoCrystal.onEntityStatus(packet);
    }
}
