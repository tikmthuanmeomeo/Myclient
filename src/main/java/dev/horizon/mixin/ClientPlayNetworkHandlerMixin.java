package dev.horizon.mixin;

import dev.zenoware.module.AutoCrystal;
import dev.zenoware.module.CrystalDriver;
import dev.zenoware.module.TickRateMonitor;
import net.minecraft.network.packet.s2c.play.EntitySpawnS2CPacket;
import net.minecraft.network.packet.s2c.play.WorldTimeUpdateS2CPacket;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.network.packet.s2c.play.EntityStatusS2CPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPlayNetworkHandler.class)
public abstract class ClientPlayNetworkHandlerMixin {
    @Inject(method = "method_11148", at = @At("TAIL"))
    private void horizon$onEntityStatus(EntityStatusS2CPacket packet, CallbackInfo ci) {
        CrystalDriver autoCrystal = AutoCrystal.driver();
        if (autoCrystal != null) autoCrystal.onEntityStatus(packet);
    }

    @Inject(method = "method_11079(Lnet/minecraft/class_2761;)V", at = @At("TAIL"))
    private void horizon$onWorldTimeUpdate(WorldTimeUpdateS2CPacket packet, CallbackInfo ci) {
        TickRateMonitor.onTimeUpdate();
    }

    @Inject(method = "method_11112", at = @At("TAIL"))
    private void horizon$onEntitySpawn(EntitySpawnS2CPacket packet, CallbackInfo ci) {
        CrystalDriver driver = AutoCrystal.driver();
        if (driver != null) driver.onEntitySpawn(packet);
    }
}
