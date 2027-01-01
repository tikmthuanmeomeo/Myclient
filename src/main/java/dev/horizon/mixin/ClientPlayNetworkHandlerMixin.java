package dev.horizon.mixin;

import dev.horizon.modules.BackTrack;
import dev.zenoware.module.AutoCrystal;
import net.minecraft.client.MinecraftClient;
import net.minecraft.network.packet.s2c.play.WorldTimeUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.EntityPositionS2CPacket;
import net.minecraft.network.packet.s2c.play.EntityPositionSyncS2CPacket;
import net.minecraft.network.packet.s2c.play.EntityS2CPacket;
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
        dev.zenoware.module.CrystalDriver autoCrystal = AutoCrystal.driver();
        if (autoCrystal != null) autoCrystal.onEntityStatus(packet);

        // a totem popped: empty the hand at once (with a container open the server never resends it)
        MinecraftClient mc = MinecraftClient.getInstance();
        if (packet.getStatus() == 35 && mc.player != null && mc.world != null && packet.getEntity(mc.world) == mc.player
            && !mc.player.getMainHandStack().isOf(net.minecraft.item.Items.TOTEM_OF_UNDYING)) {
            mc.player.setStackInHand(net.minecraft.util.Hand.OFF_HAND, net.minecraft.item.ItemStack.EMPTY);
            dev.horizon.modules.AutoTotem.onPop();
            dev.horizon.modules.Offhand.onPop();
        }
    }

    // BackTrack: these run on the network thread first (vanilla reschedules them), so only act on the main thread
    @Inject(method = "method_11155", at = @At("HEAD"), cancellable = true)
    private void horizon$onEntity(EntityS2CPacket packet, CallbackInfo ci) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (!mc.isOnThread() || mc.world == null) return;
        ClientPlayNetworkHandler self = (ClientPlayNetworkHandler) (Object) this;
        if (BackTrack.hold(packet.getEntity(mc.world), () -> self.onEntity(packet))) ci.cancel();
    }

    @Inject(method = "method_11086", at = @At("HEAD"), cancellable = true)
    private void horizon$onEntityPosition(EntityPositionS2CPacket packet, CallbackInfo ci) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (!mc.isOnThread() || mc.world == null) return;
        ClientPlayNetworkHandler self = (ClientPlayNetworkHandler) (Object) this;
        if (BackTrack.hold(mc.world.getEntityById(packet.entityId()), () -> self.onEntityPosition(packet))) ci.cancel();
    }

    @Inject(method = "method_64553", at = @At("HEAD"), cancellable = true)
    private void horizon$onEntityPositionSync(EntityPositionSyncS2CPacket packet, CallbackInfo ci) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (!mc.isOnThread() || mc.world == null) return;
        ClientPlayNetworkHandler self = (ClientPlayNetworkHandler) (Object) this;
        if (BackTrack.hold(mc.world.getEntityById(packet.id()), () -> self.onEntityPositionSync(packet))) ci.cancel();
    }

    @Inject(method = "method_11079", at = @At("TAIL"), require = 1)
    private void horizon$onWorldTime(WorldTimeUpdateS2CPacket packet, CallbackInfo ci) {
        dev.horizon.modules.TpsTracker.onWorldTime(packet.time());
    }

    @Inject(method = "method_11112", at = @At("TAIL"), require = 1)
    private void horizon$onEntitySpawn(net.minecraft.network.packet.s2c.play.EntitySpawnS2CPacket packet, CallbackInfo ci) {
        dev.zenoware.module.CrystalDriver driver = AutoCrystal.driver();
        if (driver != null) driver.onEntitySpawn(packet);
    }

    @Inject(method = "method_11136", at = @At("TAIL"), require = 1)
    private void horizon$blockUpdate(net.minecraft.network.packet.s2c.play.BlockUpdateS2CPacket packet, CallbackInfo ci) {
        dev.horizon.modules.FeetPlace.onBlockChanged(packet.getPos());
    }

    @Inject(method = "method_11112", at = @At("TAIL"), require = 1)
    private void horizon$feetSpawn(net.minecraft.network.packet.s2c.play.EntitySpawnS2CPacket packet, CallbackInfo ci) {
        dev.horizon.modules.FeetPlace.onSpawn(packet);
    }
}
