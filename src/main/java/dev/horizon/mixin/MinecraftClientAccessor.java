package dev.horizon.mixin;

import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value={MinecraftClient.class})
public interface MinecraftClientAccessor {
    @Accessor(value="field_1771")
    public int larpAttackDelay();

    @Accessor(value="field_1771")
    public void larpAttackDelay(int var1);

    @Accessor(value="field_1752")
    public int larpUseDelay();

    @Accessor(value="field_1752")
    public void larpUseDelay(int var1);
}

