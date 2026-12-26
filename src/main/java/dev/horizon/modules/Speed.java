package dev.horizon.modules;

import dev.zenoware.module.Category;
import dev.zenoware.module.ModeSetting;
import dev.zenoware.module.Module;
import dev.zenoware.module.NumberSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.ClientCommandC2SPacket;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.Hand;
import net.minecraft.util.PlayerInput;
import net.minecraft.util.math.Vec3d;

/** Speed with the CatLean modes that still had logic in its source: Strict Strafe, Grim Entity, Firework. */
public final class Speed extends Module {
    private static final String STRAFE = "Strict Strafe";
    private static final String GRIM = "Grim Entity";
    private static final String FIREWORK = "Firework";
    private static final double BASE = 0.2873;
    private static final int CHEST_SLOT = 6;

    private final ModeSetting mode = addSetting(new ModeSetting("Mode", "Strict Strafe (NCP-like), Grim Entity (faster next to entities), Firework (elytra boost)", GRIM, STRAFE, GRIM, FIREWORK));
    private final NumberSetting boost = addSetting(new NumberSetting("Boost", "Grim Entity: extra speed per nearby entity, x0.01", 8.0, 1.0, 8.0, 1.0));
    private final NumberSetting distance = addSetting(new NumberSetting("Distance", "Grim Entity: how close an entity must be", 1.0, 0.1, 2.0, 0.1));
    private final NumberSetting delay = addSetting(new NumberSetting("Delay", "Firework: ticks between rockets", 20.0, 5.0, 60.0, 1.0));

    private double speed = BASE;
    private int stage = 1;
    private int cooldown;
    // Strict Strafe: horizontal step for this tick, applied when the player actually moves
    private static Vec3d step;

    public Speed() {
        super("Speed", "Move faster", Category.MOVEMENT, -1);
        this.boost.visibleWhen(() -> this.mode.is(GRIM));
        this.distance.visibleWhen(() -> this.mode.is(GRIM));
        this.delay.visibleWhen(() -> this.mode.is(FIREWORK));
    }

    @Override
    public void onEnable() {
        this.speed = BASE;
        this.stage = 1;
        this.cooldown = 0;
        step = null;
    }

    @Override
    public void onDisable() {
        step = null;
    }

    /** Replaces the horizontal movement, so the vanilla jump boost and acceleration are not added on top. */
    public static Vec3d adjust(ClientPlayerEntity p, Vec3d movement) {
        Vec3d s = step;
        if (s == null) return movement;
        step = null;
        p.setVelocity(s.x, p.getVelocity().y, s.z);
        return new Vec3d(s.x, movement.y, s.z);
    }

    @Override
    public void onTick() {
        step = null;
        MinecraftClient mc = MinecraftClient.getInstance();
        ClientPlayerEntity p = mc.player;
        if (p == null || mc.world == null || mc.interactionManager == null || p.input == null) return;
        if (this.cooldown > 0) this.cooldown--;
        if (p.getAbilities().flying || p.hasVehicle() || p.isTouchingWater() || p.isInLava() || p.isSneaking() || p.isClimbing()) return;
        PlayerInput in = p.input.playerInput;
        double forward = (in.forward() ? 1 : 0) - (in.backward() ? 1 : 0);
        double side = (in.left() ? 1 : 0) - (in.right() ? 1 : 0);
        if (forward == 0 && side == 0) {
            this.speed = BASE;
            this.stage = 1;
            return;
        }
        double angle = Math.toRadians(p.getYaw()) - Math.atan2(side, forward);
        double x = -Math.sin(angle);
        double z = Math.cos(angle);
        if (this.mode.is(FIREWORK)) {
            this.firework(mc, p);
        } else if (p.isGliding()) {
            return;
        } else if (this.mode.is(GRIM)) {
            int near = 0;
            for (Entity e : mc.world.getEntities()) {
                if (e != p && e instanceof LivingEntity && !(e instanceof ArmorStandEntity)
                    && p.getBoundingBox().expand(this.distance.getValue()).intersects(e.getBoundingBox())) near++;
            }
            if (near > 0) {
                double add = this.boost.getValue() / 100.0 * near;
                p.addVelocity(x * add, 0.0, z * add);
            }
        } else {
            this.strafe(p, x, z);
        }
    }

    private void strafe(ClientPlayerEntity p, double x, double z) {
        if (p.getHungerManager().getFoodLevel() <= 6) return;
        double base = BASE;
        double cap = 0.57;
        StatusEffectInstance fast = p.getStatusEffect(StatusEffects.SPEED);
        if (fast != null) {
            double k = 1.0 + 0.2 * (fast.getAmplifier() + 1);
            base *= k;
            cap *= k;
        }
        if (p.isOnGround()) {
            p.jump();
            this.speed = Math.max(this.speed, base) * 2.149;
            this.stage = 2;
        } else if (this.stage == 2) {
            this.speed -= 0.66 * (this.speed - base);
            this.stage = 3;
        } else {
            this.speed -= this.speed / 159.0;
        }
        this.speed = Math.max(base, Math.min(this.speed, cap));
        if (p.horizontalCollision) this.speed = base;
        step = new Vec3d(x * this.speed, 0.0, z * this.speed);
    }

    /** Puts an elytra on, starts gliding, fires a hotbar or offhand rocket and puts the chestplate back. */
    private void firework(MinecraftClient mc, ClientPlayerEntity p) {
        if (this.cooldown > 0 || p.isOnGround() || mc.currentScreen != null) return;
        PlayerInventory inv = p.getInventory();
        boolean offhand = p.getOffHandStack().isOf(Items.FIREWORK_ROCKET);
        int rocket = -1;
        for (int i = 0; i < 9; i++) {
            if (inv.getStack(i).isOf(Items.FIREWORK_ROCKET)) { rocket = i; break; }
        }
        if (!offhand && rocket < 0) return;
        boolean wearing = p.getEquippedStack(EquipmentSlot.CHEST).isOf(Items.ELYTRA);
        int elytra = -1;
        if (!wearing) {
            for (int i = 0; i < 36; i++) {
                if (inv.getStack(i).isOf(Items.ELYTRA)) { elytra = i < 9 ? i + 36 : i; break; }
            }
            if (elytra < 0 || !p.playerScreenHandler.getCursorStack().isEmpty()) return;
            this.swapChest(mc, p, elytra);
        }
        if (!p.isGliding()) {
            p.networkHandler.sendPacket(new ClientCommandC2SPacket(p, ClientCommandC2SPacket.Mode.START_FALL_FLYING));
            p.startGliding();
        }
        int old = inv.getSelectedSlot();
        if (!offhand) inv.setSelectedSlot(rocket);
        mc.interactionManager.interactItem(p, offhand ? Hand.OFF_HAND : Hand.MAIN_HAND);
        inv.setSelectedSlot(old);
        if (!wearing) this.swapChest(mc, p, elytra);
        this.cooldown = this.delay.getValue().intValue();
    }

    private void swapChest(MinecraftClient mc, ClientPlayerEntity p, int slot) {
        int id = p.playerScreenHandler.syncId;
        mc.interactionManager.clickSlot(id, slot, 0, SlotActionType.PICKUP, p);
        mc.interactionManager.clickSlot(id, CHEST_SLOT, 0, SlotActionType.PICKUP, p);
        mc.interactionManager.clickSlot(id, slot, 0, SlotActionType.PICKUP, p);
    }
}
