package dev.zenoware;

import dev.zenoware.InteractionCoordinator;
import dev.zenoware.ViewController;
import dev.zenoware.Zenoware;
import dev.zenoware.mixin.ClientPlayerEntityAccessor;
import dev.zenoware.mixin.KeyBindingAccessor;
import dev.zenoware.mixin.MinecraftClientAccessor;
import dev.zenoware.module.MCFriend;
import net.minecraft.util.PlayerInput;
import net.minecraft.entity.vehicle.AbstractBoatEntity;
import net.minecraft.component.type.WeaponComponent;
import net.minecraft.component.type.BlocksAttacksComponent;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.MinecraftClient;
import net.minecraft.world.RaycastContext;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.component.DataComponentTypes;

public final class CombatState {
    private static PlayerEntity y;
    private static Object lock;
    private static int intValue;
    private static LivingEntity livingEntity;
    private static int intValue2;
    private static final double DOUBLE_VALUE;

    public static void setTarget(PlayerEntity player2) {
        MinecraftClient client2 = MinecraftClient.getInstance();
        if (player2 == client2.player) {
            y = player2;
            lock = client2.world;
            intValue = player2.age;
        }
    }

    public static boolean attackedThisTick(ClientPlayerEntity player3) {
        return player3 != null && y == player3 && lock == player3.getEntityWorld() && intValue == player3.age;
    }

    public static void reset() {
        y = null;
        lock = null;
        intValue = -1;
        livingEntity = null;
    }

    public static boolean canActNow(MinecraftClient client3) {
        return CombatState.canAct(client3, ViewController.Owner.NONE);
    }

    public static boolean canAct(MinecraftClient client4, ViewController.Owner owner) {
        ViewController.Owner owner2 = ViewController.getOwner();
        return InteractionCoordinator.canAct() && client4.getOverlay() == null && client4.isWindowFocused() && client4.getCameraEntity() == client4.player && (owner2 == ViewController.Owner.NONE || owner2 == owner);
    }

    public static boolean isBusy(MinecraftClient client5, ClientPlayerEntity player4) {
        if (!(player4.isUsingItem() || player4.isRiding() || client5.interactionManager.isBreakingBlock() || CombatState.wasClicked(client5.options.swapHandsKey) || CombatState.wasClicked(client5.options.dropKey))) {
            PlayerInput playerInput = player4.getLastPlayerInput();
            return !(player4.getVehicle() instanceof AbstractBoatEntity) || playerInput.forward() == playerInput.backward() && playerInput.left() == playerInput.right();
        }
        return false;
    }

    public static boolean wasClicked(KeyBinding keyBinding) {
        return ((KeyBindingAccessor)keyBinding).larpClickCount() > 0;
    }

    public static boolean isAttackPressed(MinecraftClient client6) {
        return CombatState.wasClicked(client6.options.attackKey);
    }

    public static boolean isUsePressed(MinecraftClient client7) {
        return client7.options.useKey.isPressed() || CombatState.wasClicked(client7.options.useKey);
    }

    public static PlayerInput withoutMovement(PlayerInput playerInput2) {
        return !playerInput2.sprint() ? playerInput2 : new PlayerInput(playerInput2.forward(), playerInput2.backward(), playerInput2.left(), playerInput2.right(), playerInput2.jump(), playerInput2.sneak(), false);
    }

    public static int larpAttackDelay(MinecraftClient client8) {
        return ((MinecraftClientAccessor)client8).larpAttackDelay();
    }

    public static void larpAttackDelay2(MinecraftClient client9, int i) {
        ((MinecraftClientAccessor)client9).larpAttackDelay(i);
    }

    public static void resetCooldowns(MinecraftClient client10) {
        while (client10.options.attackKey.wasPressed()) {
        }
        while (client10.options.useKey.wasPressed()) {
        }
        MinecraftClientAccessor minecraftClientAccessor = (MinecraftClientAccessor)client10;
        minecraftClientAccessor.larpAttackDelay(Math.max(minecraftClientAccessor.larpAttackDelay(), 1));
        minecraftClientAccessor.larpUseDelay(Math.max(minecraftClientAccessor.larpUseDelay(), 2));
    }

    public static boolean isValidTarget(ClientPlayerEntity player5, Entity entity2) {
        if (entity2 instanceof LivingEntity) {
            LivingEntity living = (LivingEntity)entity2;
            if (entity2 != player5 && !(entity2 instanceof ArmorStandEntity) && entity2 != player5.getVehicle() && living.isAlive() && entity2.isAttackable() && !entity2.isRemoved() && entity2.getEntityWorld() == player5.getEntityWorld()) {
                if (entity2 instanceof PlayerEntity) {
                    MCFriend mCFriend;
                    PlayerEntity player6 = (PlayerEntity)entity2;
                    if (player6.isSpectator() || player6.isCreative() || !player5.shouldDamagePlayer(player6) || player5.networkHandler.getPlayerListEntry(player6.getUuid()) == null) {
                        return false;
                    }
                    Zenoware zenoware = Zenoware.getInstance();
                    MCFriend mCFriend2 = mCFriend = zenoware != null && zenoware.getModuleManager() != null ? zenoware.getModuleManager().get(MCFriend.class) : null;
                    if (mCFriend != null && mCFriend.contains(player6.getName().getString())) {
                        return false;
                    }
                }
                return true;
            }
        }
        return false;
    }

    public static boolean hasLineOfSight(ClientPlayerEntity player7, Vec3d vec, Vec3d vec2) {
        BlockHitResult blockHitResult = player7.getEntityWorld().raycast(new RaycastContext(vec, vec2, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, (Entity)player7));
        return blockHitResult.getType() == HitResult.Type.MISS || vec.squaredDistanceTo(blockHitResult.getPos()) >= vec.squaredDistanceTo(vec2) - 0.001;
    }

    /*
     * Enabled force condition propagation
     * Lifted jumps to return sites
     */
    public static EntityHitResult crosshairEntity(MinecraftClient client11) {
        if (client11.player == null) return null;
        if (client11.world == null) return null;
        HitResult hitResult = client11.player.getCrosshairTarget(1.0f, (Entity)client11.player);
        if (!(hitResult instanceof EntityHitResult)) return null;
        EntityHitResult entityHitResult = (EntityHitResult)hitResult;
        if (!CombatState.hasLineOfSight(client11.player, client11.player.getEyePos(), hitResult.getPos())) return null;
        EntityHitResult class_39662 = entityHitResult;
        return class_39662;
    }

    public static float getAttackCooldownProgress(ClientPlayerEntity player8) {
        return player8.getAttackCooldownProgress(0.5f);
    }

    public static double attackDamage(ItemStack stack) {
        double[] ds = new double[]{0.0};
        stack.applyAttributeModifiers(EquipmentSlot.MAINHAND, (arg2, arg) -> {
            if (arg2.equals((Object)EntityAttributes.ATTACK_DAMAGE) && arg.operation() == EntityAttributeModifier.Operation.ADD_VALUE) {
                ds[0] = ds[0] + arg.value();
            }
        });
        return ds[0];
    }

    public static boolean canCrit(ClientPlayerEntity player9, LivingEntity living2) {
        return CombatState.getAttackCooldownProgress(player9) > 0.9f && player9.fallDistance > 0.0 && !player9.isOnGround() && !player9.isClimbing() && !player9.isTouchingWater() && !player9.hasBlindnessEffect() && !player9.hasVehicle() && !player9.isSprinting();
    }

    public static boolean isShielding(LivingEntity living3, ClientPlayerEntity player10) {
        if (!living3.isUsingItem()) {
            return false;
        }
        ItemStack stack2 = living3.getActiveItem();
        BlocksAttacksComponent blocksAttacksComponent = (BlocksAttacksComponent)stack2.get(DataComponentTypes.BLOCKS_ATTACKS);
        if (blocksAttacksComponent != null && living3.getItemUseTime() + CombatState.latencyOf(player10) >= blocksAttacksComponent.getBlockDelayTicks()) {
            DamageSource damageSource = player10.getDamageSources().playerAttack((PlayerEntity)player10);
            if (blocksAttacksComponent.bypassedBy().map(arg3 -> damageSource.isIn(arg3)).orElse(false).booleanValue()) {
                return false;
            }
            Vec3d vec3 = player10.getEntityPos().subtract(living3.getEntityPos()).multiply(1.0, 0.0, 1.0).normalize();
            double d = Math.acos(Math.clamp(vec3.dotProduct(Vec3d.fromPolar((float)0.0f, (float)living3.getHeadYaw())), -1.0, 1.0));
            return blocksAttacksComponent.getDamageReductionAmount(damageSource, 1.0f, Math.max(0.0, d - DOUBLE_VALUE)) > 0.0f;
        }
        return false;
    }

    public static int latencyOf(ClientPlayerEntity player11) {
        PlayerListEntry playerListEntry = player11.networkHandler.getPlayerListEntry(player11.getUuid());
        return playerListEntry == null ? 1 : Math.max(0, (playerListEntry.getLatency() + 49) / 50) + 1;
    }

    public static void onHit(LivingEntity living4) {
        ClientPlayerEntity player12 = MinecraftClient.getInstance().player;
        livingEntity = living4;
        intValue2 = living4.age + Math.clamp(player12 == null ? 3L : (long)(CombatState.latencyOf(player12) + 2), 3, 20);
    }

    public static boolean isRecentTarget(LivingEntity living5) {
        return living5 == livingEntity && living5.age < intValue2;
    }

    public static int shieldBreakSlot(ClientPlayerEntity player13) {
        int i2 = -1;
        double d2 = Double.NEGATIVE_INFINITY;
        for (int i3 = 0; i3 < PlayerInventory.getHotbarSize(); ++i3) {
            double d3;
            ItemStack stack3 = player13.getInventory().getStack(i3);
            WeaponComponent weaponComponent = (WeaponComponent)stack3.get(DataComponentTypes.WEAPON);
            if (stack3.willBreakNextUse() || weaponComponent == null || weaponComponent.disableBlockingForSeconds() <= 0.0f || !((d3 = CombatState.attackDamage(stack3)) > d2)) continue;
            i2 = i3;
            d2 = d3;
        }
        return i2;
    }

    public static boolean canAttack(MinecraftClient client12, EntityHitResult entityHitResult2) {
        ClientPlayerEntity player14 = client12.player;
        if (player14 != null && CombatState.larpAttackDelay(client12) <= 0 && !CombatState.attackedThisTick(player14) && CombatState.isBusy(client12, player14) && !player14.isSpectator() && player14.isSprinting() == ((ClientPlayerEntityAccessor)player14).larpWasSprinting()) {
            ItemStack stack4 = player14.getMainHandStack();
            return !stack4.contains(DataComponentTypes.PIERCING_WEAPON) && stack4.isItemEnabled(client12.world.getEnabledFeatures()) && !player14.isBelowMinimumAttackCharge(stack4, 0) ? InteractionCoordinator.canAttack((dev.zenoware.module.Module) null, entityHitResult2.getEntity(), player14.getEntityInteractionRange()) : false;
        }
        return false;
    }

    private CombatState() {
    }

    static {
        intValue = -1;
        DOUBLE_VALUE = Math.toRadians(10.0);
    }

    /** Horizon: kept from the earlier stub, InteractionCoordinator.canAttack relies on it. */
    public static boolean isInWorld(ClientPlayerEntity player) {
        return player != null;
    }
}
