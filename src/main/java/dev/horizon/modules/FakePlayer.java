package dev.horizon.modules;

import com.mojang.authlib.GameProfile;
import dev.zenoware.ExplosionDamage;
import dev.zenoware.module.Category;
import dev.zenoware.module.Module;
import net.minecraft.client.network.OtherClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Vec3d;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Client-only dummy player to test AutoCrystal: takes simulated crystal damage, pops, never dies. */
public final class FakePlayer extends Module {
    // negative id so it can never collide with a real server entity id
    private static final int FAKE_ID = -1337;
    private static final double TRACK_RANGE = 12.0;
    private static final float MAX_HEALTH = 20.0f;
    private static final float REGEN_PER_TICK = 0.1f;

    private OtherClientPlayerEntity fake;
    private final Map<Integer, Vec3d> crystals = new HashMap<>();

    public FakePlayer() {
        super("FakePlayer", "Client-side dummy target: takes simulated crystal damage, pops a totem, never dies", Category.COMBAT, -1);
    }

    @Override
    public void onEnable() {
        spawn();
    }

    @Override
    public void onDisable() {
        despawn();
    }

    @Override
    public void onTick() {
        if (mc.world == null || mc.player == null) return;
        if (fake == null || fake.isRemoved() || fake.getEntityWorld() != mc.world) {
            crystals.clear();
            spawn();
            if (fake == null) return;
        }
        trackCrystals();
        if (fake.getHealth() < MAX_HEALTH) fake.heal(REGEN_PER_TICK);
    }

    private void spawn() {
        if (mc.world == null || mc.player == null) return;
        float yaw = mc.player.getYaw();
        double rad = Math.toRadians(yaw);
        Vec3d pos = mc.player.getEntityPos().add(-Math.sin(rad) * 3.0, 0.0, Math.cos(rad) * 3.0);
        OtherClientPlayerEntity e = new OtherClientPlayerEntity(mc.world, new GameProfile(UUID.randomUUID(), "FakePlayer"));
        e.setId(FAKE_ID);
        e.setPosition(pos.x, pos.y, pos.z);
        e.setYaw(yaw + 180.0f);
        e.setHeadYaw(yaw + 180.0f);
        e.setBodyYaw(yaw + 180.0f);
        e.setHealth(MAX_HEALTH);
        e.setStackInHand(Hand.OFF_HAND, new ItemStack(Items.TOTEM_OF_UNDYING));
        mc.world.addEntity(e);
        fake = e;
    }

    private void despawn() {
        crystals.clear();
        if (fake != null && mc.world != null && fake.getEntityWorld() == mc.world) {
            mc.world.removeEntity(fake.getId(), Entity.RemovalReason.DISCARDED);
        }
        fake = null;
    }

    /** A crystal we saw near the fake that is now gone from the world exploded; apply its damage. */
    private void trackCrystals() {
        Set<Integer> seen = new HashSet<>();
        for (Entity entity : mc.world.getEntities()) {
            if (entity instanceof EndCrystalEntity c && !c.isRemoved() && c.squaredDistanceTo(fake) <= TRACK_RANGE * TRACK_RANGE) {
                seen.add(c.getId());
                crystals.put(c.getId(), c.getEntityPos());
            }
        }
        Iterator<Map.Entry<Integer, Vec3d>> it = crystals.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, Vec3d> entry = it.next();
            if (seen.contains(entry.getKey())) continue;
            it.remove();
            Entity still = mc.world.getEntityById(entry.getKey());
            // out of range or unloaded is not an explosion; only a removed crystal is
            if (still != null && !still.isRemoved()) continue;
            applyExplosion(entry.getValue());
        }
    }

    private void applyExplosion(Vec3d center) {
        float damage = ExplosionDamage.crystalDamage(fake, center);
        if (damage <= 0.0f) return;
        float absorption = fake.getAbsorptionAmount();
        float total = fake.getHealth() + absorption;
        if (damage >= total) {
            // would be lethal: pop the totem instead, back to 1 HP, no death
            fake.setAbsorptionAmount(0.0f);
            fake.setHealth(1.0f);
            fake.handleStatus((byte) 35);
            return;
        }
        float fromAbsorption = Math.min(absorption, damage);
        fake.setAbsorptionAmount(absorption - fromAbsorption);
        fake.setHealth(fake.getHealth() - (damage - fromAbsorption));
        fake.handleStatus((byte) 2);
    }
}
