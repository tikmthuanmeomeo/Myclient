package dev.sober.mixin;

import dev.sober.modules.SilentRotation;
import net.minecraft.client.network.ClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * While the movement packets are built the player carries the silent angles, afterwards the real camera angles are put back.
 * The server (and other players) see the head turn, your camera does not.
 */
@Mixin(ClientPlayerEntity.class)
public class SilentMovementMixin {
    @Unique
    private float sober$realYaw;
    @Unique
    private float sober$realPitch;
    @Unique
    private boolean sober$swapped;

    @Inject(method = "method_3136", at = @At("HEAD"), require = 0)
    private void sober$silentHead(CallbackInfo ci) {
        this.sober$swapped = false;
        if (!SilentRotation.active()) {
            return;
        }
        ClientPlayerEntity player = (ClientPlayerEntity) (Object) this;
        this.sober$realYaw = player.getYaw();
        this.sober$realPitch = player.getPitch();
        player.setYaw(SilentRotation.yaw());
        player.setPitch(SilentRotation.pitch());
        this.sober$swapped = true;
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
