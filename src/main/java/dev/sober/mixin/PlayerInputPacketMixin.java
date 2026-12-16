package dev.sober.mixin;

import dev.sober.modules.RelativeInput;
import net.minecraft.client.network.ClientCommonNetworkHandler;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.play.PlayerInputC2SPacket;
import net.minecraft.util.PlayerInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Input packets go out relative to the head while a silent rotation runs. */
@Mixin(ClientCommonNetworkHandler.class)
public class PlayerInputPacketMixin {
    @Inject(method = "method_52787", at = @At("HEAD"), cancellable = true, require = 0)
    private void sober$headInput(Packet<?> packet, CallbackInfo ci) {
        if (RelativeInput.guard || !(packet instanceof PlayerInputC2SPacket input)) {
            return;
        }
        PlayerInput raw = input.input();
        if (raw == null) {
            return;
        }
        PlayerInput out = RelativeInput.outgoing(raw);
        if (out != raw) {
            ci.cancel();
            RelativeInput.guard = true;
            try {
                ((ClientCommonNetworkHandler) (Object) this).sendPacket(new PlayerInputC2SPacket(out));
            } finally {
                RelativeInput.guard = false;
            }
        }
    }
}
