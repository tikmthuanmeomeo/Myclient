package dev.sober.modules;

import com.mojang.authlib.GameProfile;
import dev.sober.SoberClient;
import dev.sober.module.Category;
import dev.sober.module.Module;
import dev.sober.setting.BoolSetting;
import dev.sober.setting.IntSetting;
import dev.sober.setting.Setting;
import dev.sober.setting.StringSetting;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.network.OtherClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.math.Vec3d;

/**
 * Client-side fake player for testing combat modules. It copies your gear, shows up as a normal
 * player to Auto Crystal, and takes simulated damage when an end crystal blows up next to it.
 */
public class FakePlayer extends Module {
    private final Setting<String> name;
    private final Setting<Integer> health;
    private final Setting<Boolean> copyGear;
    private final Setting<Boolean> takeDamage;
    private final Setting<Boolean> totemPop;

    private OtherClientPlayerEntity fake;
    private Map<Integer, Vec3d> crystals = new HashMap<>();
    private Map<Integer, Vec3d> nextCrystals = new HashMap<>();

    public FakePlayer() {
        super("Fake Player", "Spawns a client-side copy of you to test combat modules on.", Category.COMBAT);
        this.name = this.add(new StringSetting("Name", "Name of the fake player.", "FakePlayer"));
        this.health = this.add(new IntSetting("Health", "Health (above 20 counts as absorption).", 20, 1, 36));
        this.copyGear = this.add(new BoolSetting("Copy Gear", "Copy your armor and held items.", true));
        this.takeDamage = this.add(new BoolSetting("Take Damage", "Take simulated damage from crystals that explode near it.", true));
        this.totemPop = this.add(new BoolSetting("Totem Pop", "When it would die, pop a totem and reset its health.", true)).visible(() -> this.takeDamage.get());
    }

    @Override
    public void onEnable() {
        this.spawn();
    }

    @Override
    public void onDisable() {
        this.remove();
    }

    @Override
    public void onGameLeft() {
        this.fake = null;
        this.crystals.clear();
        this.nextCrystals.clear();
    }

    private void spawn() {
        this.remove();
        if (mc.player == null || mc.world == null) {
            return;
        }
        String shown = this.name.get().isBlank() ? "FakePlayer" : this.name.get().trim();
        OtherClientPlayerEntity entity = new OtherClientPlayerEntity(mc.world, new GameProfile(UUID.randomUUID(), shown));
        entity.copyPositionAndRotation(mc.player);
        if (this.copyGear.get()) {
            for (EquipmentSlot slot : new EquipmentSlot[] {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND}) {
                entity.equipStack(slot, mc.player.getEquippedStack(slot).copy());
            }
        }
        this.applyHealth(entity);
        mc.world.addEntity(entity);
        this.fake = entity;
        this.crystals.clear();
        this.nextCrystals.clear();
    }

    private void remove() {
        if (this.fake != null && mc.world != null) {
            mc.world.removeEntity(this.fake.getId(), Entity.RemovalReason.DISCARDED);
        }
        this.fake = null;
    }

    private void applyHealth(OtherClientPlayerEntity entity) {
        int value = this.health.get();
        entity.setHealth(Math.min(20, value));
        entity.setAbsorptionAmount(Math.max(0, value - 20));
    }

    @Override
    public void onTick() {
        if (mc.world == null || this.fake == null) {
            return;
        }
        if (this.fake.isRemoved()) {
            this.fake = null;
            return;
        }
        this.nextCrystals.clear();
        for (Entity entity : mc.world.getEntities()) {
            if (entity instanceof EndCrystalEntity crystal) {
                this.nextCrystals.put(crystal.getId(), crystal.getEntityPos());
            }
        }
        if (this.takeDamage.get()) {
            for (Map.Entry<Integer, Vec3d> old : this.crystals.entrySet()) {
                if (!this.nextCrystals.containsKey(old.getKey())) {
                    this.exploded(old.getValue());
                }
            }
        }
        Map<Integer, Vec3d> swap = this.crystals;
        this.crystals = this.nextCrystals;
        this.nextCrystals = swap;
    }

    private void exploded(Vec3d at) {
        if (this.fake == null || this.fake.getEntityPos().distanceTo(at) > 12.0) {
            return;
        }
        ZenoCrystal crystal = SoberClient.MODULES.get(ZenoCrystal.class);
        if (crystal == null) {
            return;
        }
        double damage = crystal.estimateDamage(at, this.fake);
        if (damage <= 0.0) {
            return;
        }
        float absorption = this.fake.getAbsorptionAmount();
        float left = (float) damage;
        if (absorption > 0.0f) {
            float taken = Math.min(absorption, left);
            this.fake.setAbsorptionAmount(absorption - taken);
            left -= taken;
        }
        float remaining = this.fake.getHealth() - left;
        if (remaining <= 0.0f) {
            if (this.totemPop.get()) {
                mc.particleManager.addEmitter(this.fake, ParticleTypes.TOTEM_OF_UNDYING, 30);
                this.applyHealth(this.fake);
            } else {
                this.fake.setHealth(0.5f);
            }
        } else {
            this.fake.setHealth(remaining);
        }
    }
}
