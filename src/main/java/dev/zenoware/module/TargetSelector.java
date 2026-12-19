package dev.zenoware.module;

import dev.zenoware.Zenoware;
import dev.zenoware.module.Aura;
import dev.zenoware.module.MCFriend;
import dev.zenoware.module.PlayerRaycast;
import java.util.ArrayList;
import java.util.Comparator;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.passive.AnimalEntity;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Vec3d;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.MathHelper;
import net.minecraft.client.network.ClientPlayerEntity;

public final class TargetSelector {
    private LivingEntity livingEntity;
    private Integer integer;

    public LivingEntity select(Filter filter) {
        MinecraftClient client2 = MinecraftClient.getInstance();
        if (client2.player != null && client2.world != null) {
            double d = client2.player.getVelocity().length() * 2.0;
            double d2 = filter.searchRange() + Math.min(3.0, d);
            if (filter.focus() && this.integer != null) {
                LivingEntity living;
                Entity class_12972 = client2.world.getEntityById(this.integer.intValue());
                if (class_12972 instanceof LivingEntity && (living = (LivingEntity)class_12972).isAlive() && this.isValid(living, filter) && TargetSelector.distanceTo(living) <= d2 && TargetSelector.isWithinFov(living, filter.fov()) && (filter.ignoreWalls() || client2.player.canSee((Entity)living))) {
                    this.livingEntity = living;
                    return this.livingEntity;
                }
                this.integer = null;
            }
            ArrayList<LivingEntity> list = new ArrayList<LivingEntity>();
            for (Entity entity2 : client2.world.getEntities()) {
                LivingEntity living2;
                if (!(entity2 instanceof LivingEntity) || !this.isValid(living2 = (LivingEntity)entity2, filter) || !(TargetSelector.distanceTo(living2) <= d2) || !TargetSelector.isWithinFov(living2, filter.fov()) || !filter.ignoreWalls() && !client2.player.canSee((Entity)living2)) continue;
                list.add(living2);
            }
            if (list.isEmpty()) {
                this.reset();
                return null;
            }
            list.sort(TargetSelector.comparator(filter.sort()));
            this.livingEntity = (LivingEntity)list.getFirst();
            if (filter.focus()) {
                this.integer = this.livingEntity.getId();
            }
            return this.livingEntity;
        }
        this.reset();
        return null;
    }

    public boolean isValid(LivingEntity living3, Filter filter2) {
        MinecraftClient client3 = MinecraftClient.getInstance();
        if (living3 == client3.player) {
            return false;
        }
        if (!living3.isAlive() || living3.getHealth() <= 0.0f || living3.isRemoved()) {
            return false;
        }
        if (living3 == client3.player.getControllingVehicle()) {
            return false;
        }
        if (living3 instanceof PlayerEntity) {
            PlayerEntity player2 = (PlayerEntity)living3;
            if (player2.isSpectator()) {
                return false;
            }
            if (TargetSelector.isFriend(player2)) {
                return false;
            }
            if (!filter2.players()) {
                return false;
            }
            return !filter2.invisibles() && player2.isInvisible() ? false : filter2.naked() || !TargetSelector.hasArmor(player2);
        }
        if (living3 instanceof AnimalEntity) {
            return filter2.animals();
        }
        return living3 instanceof MobEntity && !(living3 instanceof ArmorStandEntity) ? filter2.mobs() : false;
    }

    private static boolean isFriend(PlayerEntity player3) {
        MCFriend mCFriend = Zenoware.getInstance().getModuleManager().get(MCFriend.class);
        return mCFriend != null && mCFriend.contains(player3.getName().getString());
    }

    private static boolean hasArmor(PlayerEntity player4) {
        for (EquipmentSlot equipmentSlot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            if (player4.getEquippedStack(equipmentSlot).isEmpty()) continue;
            return false;
        }
        return true;
    }

    private static double distanceTo(LivingEntity living4) {
        return PlayerRaycast.eyePoint((Entity)living4).subtract(MinecraftClient.getInstance().player.getEyePos()).length();
    }

    private static double angleTo(LivingEntity living5) {
        ClientPlayerEntity player5 = MinecraftClient.getInstance().player;
        Vec3d vec = player5.getEyePos();
        Vec3d vec2 = Aura.cameraDirection();
        Vec3d vec3 = PlayerRaycast.eyePoint((Entity)living5).subtract(vec).normalize();
        return Math.acos(MathHelper.clamp((double)vec2.dotProduct(vec3), (double)-1.0, (double)1.0)) * 57.29577951308232;
    }

    private static boolean isWithinFov(LivingEntity living6, double d3) {
        return d3 >= 360.0 || TargetSelector.angleTo(living6) <= Math.max(0.0, d3) * 0.5;
    }

    private static Comparator<LivingEntity> comparator(String text) {
        ClientPlayerEntity player6 = MinecraftClient.getInstance().player;
        Comparator<LivingEntity> comparator2 = Comparator.comparingDouble(entity -> player6.squaredDistanceTo((Entity)entity));
        return switch (text) {
            case "Health" -> Comparator.<LivingEntity>comparingDouble(arg -> arg.getHealth() + arg.getAbsorptionAmount()).thenComparing(comparator2);
            case "FOV" -> Comparator.comparingDouble(TargetSelector::angleTo).thenComparing(comparator2);
            case "Armor" -> Comparator.comparingDouble(LivingEntity::getArmor).thenComparingDouble(arg -> arg.getHealth() + arg.getAbsorptionAmount());
            default -> comparator2;
        };
    }

    public LivingEntity getLivingEntity() {
        return this.livingEntity;
    }

    public void reset() {
        this.livingEntity = null;
        this.integer = null;
    }

    public record Filter(double searchRange, boolean players, boolean mobs, boolean animals, boolean invisibles, boolean naked, boolean focus, boolean ignoreWalls, String sort, double fov) {
    }
}

