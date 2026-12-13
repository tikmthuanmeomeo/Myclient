package dev.sober.mixin;

import dev.sober.SoberClient;
import dev.sober.modules.SpeedMine;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Lets SpeedMine take over block breaking (vanilla start-break is cancelled). */
@Mixin(ClientPlayerInteractionManager.class)
public class SpeedMineAttackMixin {
    @Inject(method = "method_2910", at = @At("HEAD"), cancellable = true, require = 0)
    private void sober$speedMineAttack(BlockPos pos, Direction direction, CallbackInfoReturnable<Boolean> cir) {
        SpeedMine module = SoberClient.MODULES.get(SpeedMine.class);
        if (module != null && module.handleAttack(pos, direction)) {
            cir.setReturnValue(true);
        }
    }
}
