package dev.zenoware.module;

import dev.zenoware.module.RotationMath;
import java.util.Optional;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.Entity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.item.ItemStack;
import net.minecraft.item.consume.UseAction;
import net.minecraft.block.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.RaycastContext;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.component.DataComponentTypes;

public final class PlayerRaycast {
    private PlayerRaycast() {
    }

    public static double distanceToBox(ClientPlayerEntity player2, Box box) {
        Vec3d vec = player2.getEyePos();
        Vec3d vec2 = new Vec3d(MathHelper.clamp((double)vec.x, (double)box.minX, (double)box.maxX), MathHelper.clamp((double)vec.y, (double)box.minY, (double)box.maxY), MathHelper.clamp((double)vec.z, (double)box.minZ, (double)box.maxZ));
        return vec2.subtract(vec).length();
    }

    public static boolean isMovementRestricted(ClientPlayerEntity player3) {
        return player3 != null && player3.getEntityWorld() != null ? !(player3.hasStatusEffect(StatusEffects.LEVITATION) || player3.hasStatusEffect(StatusEffects.BLINDNESS) || player3.isTouchingWater() || player3.isInLava() || player3.getAbilities().flying || player3.isGliding() || player3.isClimbing() || player3.hasVehicle()) : false;
    }

    public static boolean canCrit(ClientPlayerEntity player4) {
        if (!PlayerRaycast.isMovementRestricted(player4)) {
            return false;
        }
        return PlayerRaycast.isUnderCobweb() ? !player4.isOnGround() : player4.fallDistance > 0.0 && !player4.isOnGround();
    }

    public static boolean canHit(ClientPlayerEntity player5, Box box2, float f, float f2, double d, boolean flag) {
        Vec3d vec6;
        BlockHitResult blockHitResult;
        Vec3d vec3 = player5.getEyePos();
        Vec3d vec4 = RotationMath.directionOf(f, f2);
        Vec3d vec5 = vec3.add(vec4.multiply(d + 1.0));
        double d2 = d;
        if (!flag && (blockHitResult = player5.getEntityWorld().raycast(new RaycastContext(vec3, vec5, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, (Entity)player5))).getType() != HitResult.Type.MISS) {
            d2 = vec3.distanceTo(blockHitResult.getPos());
        }
        return box2.raycast(vec3, vec6 = vec3.add(vec4.multiply(d2))).isPresent() || box2.contains(vec3);
    }

    public static EntityHitResult raycastEntity(ClientPlayerEntity player6, float f3, float f4, double d3, boolean flag2) {
        if (player6 != null && player6.getEntityWorld() != null && !(d3 <= 0.0)) {
            BlockHitResult blockHitResult2;
            Vec3d vec7 = player6.getEyePos();
            Vec3d vec8 = RotationMath.directionOf(f3, f4);
            Vec3d vec9 = vec7.add(vec8.multiply(d3));
            double d4 = d3 * d3;
            if (!flag2 && (blockHitResult2 = player6.getEntityWorld().raycast(new RaycastContext(vec7, vec9, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, (Entity)player6))).getType() != HitResult.Type.MISS) {
                d4 = vec7.squaredDistanceTo(blockHitResult2.getPos());
            }
            Box box3 = player6.getBoundingBox().stretch(vec8.multiply(d3)).expand(1.0);
            return ProjectileUtil.raycast((Entity)player6, (Vec3d)vec7, (Vec3d)vec9, (Box)box3, arg -> arg != player6 && arg.canHit() && arg.isAlive() && !arg.isSpectator(), (double)d4);
        }
        return null;
    }

    public static boolean hasLineOfSight(Vec3d vec10, double d5, Box box4) {
        ClientPlayerEntity player7 = MinecraftClient.getInstance().player;
        if (player7 == null) {
            return false;
        }
        Vec3d vec11 = player7.getEyePos();
        if (box4.contains(vec11)) {
            return true;
        }
        Optional optional = box4.raycast(vec11, vec11.add(vec10.multiply(d5)));
        return optional.isPresent();
    }

    public static boolean isBlocking() {
        ClientPlayerEntity player8 = MinecraftClient.getInstance().player;
        if (player8 != null && player8.isUsingItem()) {
            ItemStack stack = player8.getActiveItem();
            if (stack.isEmpty()) {
                return false;
            }
            if (stack.contains(DataComponentTypes.FOOD)) {
                return true;
            }
            UseAction useAction = stack.getUseAction();
            return useAction == UseAction.EAT || useAction == UseAction.DRINK;
        }
        return false;
    }

    public static boolean isUnderCobweb() {
        MinecraftClient client2 = MinecraftClient.getInstance();
        if (client2.player != null && client2.world != null) {
            BlockPos pos = client2.player.getBlockPos();
            if (!(client2.world.getBlockState(pos).isOf(Blocks.COBWEB) || client2.world.getBlockState(pos.up()).isOf(Blocks.COBWEB) || client2.world.getBlockState(BlockPos.ofFloored((double)client2.player.getX(), (double)(client2.player.getY() + 0.5), (double)client2.player.getZ())).isOf(Blocks.COBWEB) || client2.world.getBlockState(BlockPos.ofFloored((double)client2.player.getX(), (double)(client2.player.getY() + (double)1.2f), (double)client2.player.getZ())).isOf(Blocks.COBWEB))) {
                Box box5 = client2.player.getBoundingBox();
                for (int i = pos.getX() - 2; i <= pos.getX() + 2; ++i) {
                    for (int i2 = pos.getY() - 1; i2 <= pos.getY() + 4; ++i2) {
                        for (int i3 = pos.getZ() - 2; i3 <= pos.getZ() + 2; ++i3) {
                            BlockPos pos2 = new BlockPos(i, i2, i3);
                            if (!box5.intersects(new Box(pos2)) || !client2.world.getBlockState(pos2).isOf(Blocks.COBWEB)) continue;
                            return true;
                        }
                    }
                }
                return false;
            }
            return true;
        }
        return false;
    }

    public static Vec3d eyePoint(Entity entity2) {
        Vec3d vec12 = MinecraftClient.getInstance().player.getEyePos();
        Box box6 = entity2.getBoundingBox();
        return new Vec3d(MathHelper.clamp((double)vec12.x, (double)box6.minX, (double)box6.maxX), MathHelper.clamp((double)vec12.y, (double)box6.minY, (double)box6.maxY), MathHelper.clamp((double)vec12.z, (double)box6.minZ, (double)box6.maxZ));
    }
}

