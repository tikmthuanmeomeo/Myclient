package dev.zenoware;

import dev.zenoware.ExplosionDamage;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.world.World;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3i;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.RaycastContext;
import net.minecraft.util.hit.BlockHitResult;
public final class AnchorDamage {
    public static final double DOUBLE_VALUE = 5.0;

    /*
     * Enabled force condition propagation
     * Lifted jumps to return sites
     */
    public static float damageWithArmor(LivingEntity living, BlockPos pos, BlockPos pos2) {
        if (living instanceof PlayerEntity) {
            PlayerEntity player2 = (PlayerEntity)living;
            if (player2.getAbilities().invulnerable) {
                return 0.0f;
            }
        }
        float f = AnchorDamage.damageAtDistance(living, pos, AnchorDamage.rawDamage(living, pos, pos2));
        return f;
    }

    public static float damageAtDistance(LivingEntity living2, BlockPos pos3, float f) {
        double d;
        if (living2 instanceof PlayerEntity) {
            PlayerEntity player3 = (PlayerEntity)living2;
            if (player3.getAbilities().invulnerable) {
                return 0.0f;
            }
        }
        return (d = living2.getEntityPos().distanceTo(Vec3d.ofCenter((Vec3i)pos3))) > 10.0 ? 0.0f : ExplosionDamage.applyArmor(living2, ExplosionDamage.rawDamage(d, f, 5.0));
    }

    public static float rawDamage(LivingEntity living3, BlockPos pos4, BlockPos pos5) {
        Vec3d vec = Vec3d.ofCenter((Vec3i)pos4);
        if (living3.getEntityPos().distanceTo(vec) > 10.0) {
            return 0.0f;
        }
        World world2 = living3.getEntityWorld();
        return AnchorDamage.exposureFraction(vec, living3.getBoundingBox(), pos4, pos5, (arg, arg2) -> world2.raycast(new RaycastContext(arg, arg2, RaycastContext.ShapeType.field_17558, RaycastContext.FluidHandling.field_1348, (Entity)living3)));
    }

    public static List<BlockPos> candidateSpots(BlockPos pos6, Vec3d vec2) {
        Vec3d vec3 = vec2.subtract(Vec3d.ofCenter((Vec3i)pos6));
        ArrayList<BlockPos> list = new ArrayList<BlockPos>(26);
        for (int i = -1; i <= 1; ++i) {
            for (int i2 = -1; i2 <= 1; ++i2) {
                for (int i3 = -1; i3 <= 1; ++i3) {
                    if (i == 0 && i2 == 0 && i3 == 0 || !((double)i * vec3.x + (double)i2 * vec3.y + (double)i3 * vec3.z > 0.0)) continue;
                    list.add(pos6.method_10069(i, i2, i3));
                }
            }
        }
        return list;
    }

    public static float exposureFraction(Vec3d vec4, Box box, BlockPos pos7, BlockPos pos8, BiFunction<Vec3d, Vec3d, BlockHitResult> fn) {
        double d2 = 1.0 / ((box.maxX - box.minX) * 2.0 + 1.0);
        double d3 = 1.0 / ((box.maxY - box.minY) * 2.0 + 1.0);
        double d4 = 1.0 / ((box.maxZ - box.minZ) * 2.0 + 1.0);
        if (!(d2 < 0.0 || d3 < 0.0 || d4 < 0.0)) {
            double d5 = (1.0 - Math.floor(1.0 / d2) * d2) / 2.0;
            double d6 = (1.0 - Math.floor(1.0 / d4) * d4) / 2.0;
            Box box2 = pos8 == null ? null : new Box(pos8);
            int i4 = 0;
            int i5 = 0;
            for (double d7 = 0.0; d7 <= 1.0; d7 += d2) {
                for (double d8 = 0.0; d8 <= 1.0; d8 += d3) {
                    for (double d9 = 0.0; d9 <= 1.0; d9 += d4) {
                        boolean i6;
                        Vec3d vec5 = new Vec3d(MathHelper.lerp((double)d7, (double)box.minX, (double)box.maxX) + d5, MathHelper.lerp((double)d8, (double)box.minY, (double)box.maxY), MathHelper.lerp((double)d9, (double)box.minZ, (double)box.maxZ) + d6);
                        BlockHitResult blockHitResult = fn.apply(vec5, vec4);
                        boolean bl = i6 = blockHitResult.getType() == HitResult.Type.field_1333;
                        if ((i6 || blockHitResult.getBlockPos().equals((Object)pos7)) && (box2 == null || !box2.contains(vec5) && box2.raycast(vec5, i6 ? vec4 : blockHitResult.getPos()).isEmpty())) {
                            ++i4;
                        }
                        ++i5;
                    }
                }
            }
            return (float)i4 / (float)i5;
        }
        return 0.0f;
    }

    private AnchorDamage() {
    }
}

