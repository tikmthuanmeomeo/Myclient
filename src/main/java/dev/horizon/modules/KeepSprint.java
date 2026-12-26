package dev.horizon.modules;

import dev.zenoware.module.Category;
import dev.zenoware.module.Module;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.effect.StatusEffects;

/** Sprints again right after a hit. The vanilla hit slowdown stays, so the movement is still what the server predicts. */
public final class KeepSprint extends Module {
    public KeepSprint() {
        super("Keep Sprint", "Resumes sprinting right after a hit", Category.MOVEMENT, -1);
    }

    @Override
    public void onTick() {
        ClientPlayerEntity p = getPlayer();
        if (p == null || p.input == null || KillAura.wantsNoSprint()) return;
        if (!p.input.playerInput.forward() || p.isSprinting() || p.isSneaking() || p.isUsingItem() || p.horizontalCollision
            || p.getHungerManager().getFoodLevel() <= 6 || p.hasStatusEffect(StatusEffects.BLINDNESS)) return;
        p.setSprinting(true);
    }
}
