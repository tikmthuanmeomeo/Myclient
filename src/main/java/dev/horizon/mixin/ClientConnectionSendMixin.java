package dev.horizon.mixin;

import dev.zenoware.CriticalHitState;
import io.netty.channel.ChannelFutureListener;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.packet.Packet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Smart Crit needs to see every packet we send (ground state, sprint) to know what the server believes. */
@Mixin(ClientConnection.class)
public abstract class ClientConnectionSendMixin {
    @Inject(method = "method_52906(Lnet/minecraft/class_2596;Lio/netty/channel/ChannelFutureListener;Z)V", at = @At("HEAD"))
    private void horizon$onSend(Packet<?> packet, ChannelFutureListener listener, boolean flush, CallbackInfo ci) {
        CriticalHitState.onPacket(packet);
    }
}
