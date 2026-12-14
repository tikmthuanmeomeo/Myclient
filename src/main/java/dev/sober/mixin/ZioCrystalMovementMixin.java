package dev.sober.mixin;

import dev.sober.SoberClient;
import dev.sober.modules.ZioCrystal;
import net.minecraft.client.network.ClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Silent rotate: while the movement packets are built, the player carries the silent angles,
 * afterwards the real camera angles are put back. The server sees the silent rotation, your camera does not move.
 */
@Mixin(ClientPlayerEntity.class)
public class ZioCrystalMovementMixin {
    @Unique
    private float sober$realYaw;
    @Unique
    private float sober$realPitch;
    @Unique
    private boolean sober$swapped;

    @Inject(method = "method_3136", at = @At("HEAD"), require = 0)
    private void sober$silentHead(CallbackInfo ci) {
        ZioCrystal module = SoberClient.MODULES.get(ZioCrystal.class);
        if (module != null && module.isSilentActive()) {
            ClientPlayerEntity player = (ClientPlayerEntity) (Object) this;
            this.sober$realYaw = player.getYaw();
            this.sober$realPitch = player.getPitch();
            player.setYaw(module.silentYaw());
            player.setPitch(module.silentPitch());
            this.sober$swapped = true;
        }
    }

    @Inject(method = "method_3136", at = @At("RETURN"), require = 0)
    private void sober$silentReturn(CallbackInfo ci) {
        if (this.sober$swapped) {
            ClientPlayerEntity player = (ClientPlayerEntity) (Object) this;
            player.setYaw(this.sober$realYaw);
            player.setPitch(this.sober$realPitch);
            this.sober$swapped = false;
        }
    }
}
