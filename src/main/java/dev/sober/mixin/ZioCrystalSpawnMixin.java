package dev.sober.mixin;

import dev.sober.SoberClient;
import dev.sober.modules.ZioCrystal;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.network.packet.s2c.play.EntitySpawnS2CPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Gives Auto Crystal the spawn packet right after the entity exists on the main thread. */
@Mixin(ClientPlayNetworkHandler.class)
public class ZioCrystalSpawnMixin {
    @Inject(method = "method_11112", at = @At("RETURN"), require = 0)
    private void sober$crystalSpawn(EntitySpawnS2CPacket packet, CallbackInfo ci) {
        ZioCrystal module = SoberClient.MODULES.get(ZioCrystal.class);
        if (module != null && module.isActive()) {
            module.onEntitySpawn(packet);
        }
    }
}
