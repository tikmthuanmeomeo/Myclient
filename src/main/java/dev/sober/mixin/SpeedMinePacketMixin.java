package dev.sober.mixin;

import dev.sober.SoberClient;
import dev.sober.modules.SpeedMine;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.network.packet.s2c.play.BlockUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.ChunkDeltaUpdateS2CPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Feeds every server block update to SpeedMine, even when the state did not change
 * (the server re-sends the block when it rejects a rebreak). RETURN only runs on the main thread.
 */
@Mixin(ClientPlayNetworkHandler.class)
public class SpeedMinePacketMixin {
    @Inject(method = "method_11136", at = @At("RETURN"), require = 0)
    private void sober$speedMineBlockUpdate(BlockUpdateS2CPacket packet, CallbackInfo ci) {
        SpeedMine module = SoberClient.MODULES.get(SpeedMine.class);
        if (module != null && module.isActive()) {
            module.observeServerBlock(packet.getPos(), packet.getState());
        }
    }

    @Inject(method = "method_11100", at = @At("RETURN"), require = 0)
    private void sober$speedMineDeltaUpdate(ChunkDeltaUpdateS2CPacket packet, CallbackInfo ci) {
        SpeedMine module = SoberClient.MODULES.get(SpeedMine.class);
        if (module != null && module.isActive()) {
            packet.visitUpdates(module::observeServerBlock);
        }
    }
}
