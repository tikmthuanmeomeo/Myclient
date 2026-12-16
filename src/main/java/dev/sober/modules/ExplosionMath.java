package dev.sober.modules;

import net.minecraft.client.MinecraftClient;
import net.minecraft.component.type.ItemEnchantmentsComponent;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Difficulty;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.explosion.Explosion;

/** Explosion damage estimate shared by Auto Crystal (power 6) and Auto Anchor (power 5). */
public final class ExplosionMath {
    public static final double CRYSTAL = 6.0;
    public static final double ANCHOR = 5.0;

    private static final MinecraftClient mc = MinecraftClient.getInstance();

    private ExplosionMath() {
    }

    public static double health(LivingEntity entity) {
        return entity.getHealth() + entity.getAbsorptionAmount();
    }

    /** Damage {@code entity} takes from an explosion of the given power at {@code explosion}, with its box at {@code bounds}. */
    public static double damage(Vec3d explosion, LivingEntity entity, Box bounds, double power) {
        return damage(explosion, entity, bounds, power, null);
    }

    /** Same, treating {@code solid} (a block that is about to be placed) as an obstacle for the explosion rays. */
    public static double damage(Vec3d explosion, LivingEntity entity, Box bounds, double power, net.minecraft.util.math.BlockPos solid) {
        if (entity instanceof PlayerEntity p && (p.isCreative() || p.isSpectator())) {
            return 0.0;
        }
        Vec3d bottom = new Vec3d((bounds.minX + bounds.maxX) / 2.0, bounds.minY, (bounds.minZ + bounds.maxZ) / 2.0);
        double diameter = power * 2.0;
        double normalized = bottom.distanceTo(explosion) / diameter;
        if (normalized > 1.0) {
            return 0.0;
        }
        float exposure = exposure(explosion, entity, bounds, solid == null ? null : new Box(solid));
        double impact = (1.0 - normalized) * exposure;
        double raw = (impact * impact + impact) / 2.0 * 7.0 * diameter;
        float damage = (float) (raw + 1.0);
        damage = scaleForDifficulty(damage);
        damage = applyReduction(entity, damage);
        return Math.max(damage, 0.0f);
    }

    /** Upper bound of the damage ignoring walls and armor: used to skip hopeless spots before the expensive raycasts. */
    public static double rawBound(Vec3d explosion, Box bounds, double power) {
        Vec3d bottom = new Vec3d((bounds.minX + bounds.maxX) / 2.0, bounds.minY, (bounds.minZ + bounds.maxZ) / 2.0);
        double diameter = power * 2.0;
        double normalized = bottom.distanceTo(explosion) / diameter;
        if (normalized > 1.0) {
            return 0.0;
        }
        double impact = 1.0 - normalized;
        return (impact * impact + impact) / 2.0 * 7.0 * diameter + 1.0;
    }

    public static float exposure(Vec3d explosion, LivingEntity entity, Box bounds) {
        return exposure(explosion, entity, bounds, null);
    }

    public static float exposure(Vec3d explosion, LivingEntity entity, Box bounds, Box solidBox) {
        double stepX = 1.0 / ((bounds.maxX - bounds.minX) * 2.0 + 1.0);
        double stepY = 1.0 / ((bounds.maxY - bounds.minY) * 2.0 + 1.0);
        double stepZ = 1.0 / ((bounds.maxZ - bounds.minZ) * 2.0 + 1.0);
        double offsetX = (1.0 - Math.floor(1.0 / stepX) * stepX) / 2.0;
        double offsetZ = (1.0 - Math.floor(1.0 / stepZ) * stepZ) / 2.0;
        if (stepX < 0.0 || stepY < 0.0 || stepZ < 0.0) {
            return 0.0f;
        }
        int visible = 0;
        int total = 0;
        for (double fx = 0.0; fx <= 1.0; fx += stepX) {
            for (double fy = 0.0; fy <= 1.0; fy += stepY) {
                for (double fz = 0.0; fz <= 1.0; fz += stepZ) {
                    double sx = MathHelper.lerp(fx, bounds.minX, bounds.maxX) + offsetX;
                    double sy = MathHelper.lerp(fy, bounds.minY, bounds.maxY);
                    double sz = MathHelper.lerp(fz, bounds.minZ, bounds.maxZ) + offsetZ;
                    Vec3d start = new Vec3d(sx, sy, sz);
                    BlockHitResult hit = mc.world.raycast(new RaycastContext(start, explosion, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, entity));
                    if (hit.getType() == HitResult.Type.MISS && (solidBox == null || solidBox.raycast(start, explosion).isEmpty())) {
                        ++visible;
                    }
                    ++total;
                }
            }
        }
        return total == 0 ? 0.0f : (float) visible / (float) total;
    }

    private static float scaleForDifficulty(float damage) {
        Difficulty difficulty = mc.world.getDifficulty();
        return switch (difficulty) {
            case PEACEFUL -> 0.0f;
            case EASY -> Math.min(damage / 2.0f + 1.0f, damage);
            case HARD -> damage * 1.5f;
            default -> damage;
        };
    }

    private static float applyReduction(LivingEntity entity, float damage) {
        DamageSource source = mc.world.getDamageSources().explosion((Explosion) null);
        float armor = entity.getArmor();
        float toughness = (float) entity.getAttributeValue(EntityAttributes.ARMOR_TOUGHNESS);
        damage = net.minecraft.entity.DamageUtil.getDamageLeft(entity, damage, source, armor, toughness);
        if (entity.hasStatusEffect(StatusEffects.RESISTANCE)) {
            StatusEffectInstance resistance = entity.getStatusEffect(StatusEffects.RESISTANCE);
            float level = resistance.getAmplifier() + 1.0f;
            damage = damage * (25.0f - level * 5.0f) / 25.0f;
        }
        int protection = 0;
        if (entity instanceof PlayerEntity player) {
            for (EquipmentSlot slot : new EquipmentSlot[] {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
                ItemStack stack = player.getEquippedStack(slot);
                if (stack.isEmpty()) {
                    continue;
                }
                ItemEnchantmentsComponent enchants = stack.getEnchantments();
                int blast = 0;
                int prot = 0;
                for (it.unimi.dsi.fastutil.objects.Object2IntMap.Entry<RegistryEntry<Enchantment>> e : enchants.getEnchantmentEntries()) {
                    if (e.getKey().matchesKey(Enchantments.BLAST_PROTECTION)) {
                        blast = e.getIntValue();
                    } else if (e.getKey().matchesKey(Enchantments.PROTECTION)) {
                        prot = e.getIntValue();
                    }
                }
                protection += blast * 2 + prot;
            }
        }
        protection = Math.min(protection, 20);
        damage *= 1.0f - (float) protection / 25.0f;
        return Math.max(damage, 0.0f);
    }
}
