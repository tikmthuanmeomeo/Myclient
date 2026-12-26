package dev.horizon.mixin;

import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.util.math.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ClientPlayerInteractionManager.class)
public interface InteractionManagerAccessor {
    @Accessor("field_3714")
    BlockPos horizon$breakingPos();

    @Accessor("field_3715")
    float horizon$breakingProgress();

    @Accessor("field_3721")
    void horizon$setLastSelectedSlot(int slot);
}
