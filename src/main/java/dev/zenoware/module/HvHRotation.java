package dev.zenoware.module;

import dev.zenoware.module.RotationAngles;
import dev.zenoware.module.RotationEngine;
import dev.zenoware.module.RotationMath;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.MathHelper;

public final class HvHRotation
implements RotationEngine {
    @Override
    public RotationAngles rotate(RotationAngles current, RotationAngles target, LivingEntity entity, boolean inAttackWindow, boolean canHitCurrent) {
        if (current != null && target != null) {
            if (!inAttackWindow && canHitCurrent) {
                return current;
            }
            float yaw = RotationMath.snap(current.yaw, target.yaw);
            float pitch = MathHelper.clamp((float)target.pitch, (float)-90.0f, (float)90.0f);
            return new RotationAngles(yaw, pitch);
        }
        return current != null ? current : target;
    }

    @Override
    public int ticksToReach(RotationAngles current, RotationAngles target) {
        return 0;
    }

    @Override
    public float yawSpeed() {
        return 180.0f;
    }

    @Override
    public float pitchSpeed() {
        return 180.0f;
    }
}

