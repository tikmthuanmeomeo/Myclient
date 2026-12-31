package dev.horizon.modules;

import dev.zenoware.ViewController;
import dev.zenoware.Zenoware;
import dev.zenoware.module.BooleanSetting;
import dev.zenoware.module.Category;
import dev.zenoware.module.MCFriend;
import dev.zenoware.module.ModeSetting;
import dev.zenoware.module.Module;
import dev.zenoware.module.NumberSetting;
import java.util.Random;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

/** Kill aura: the camera stays and only the head aims; HvH or Visible movement, 1.9 cooldown or 1.8 CPS hits. */
public final class KillAura extends Module {
    private static final String HVH = "HvH";
    private static final String VISIBLE = "Visible";
    private static final String COOLDOWN = "1.9";
    private static final String CLICKS = "1.8";
    private static final float VISIBLE_TURN = 45.0f;

    private final ModeSetting rotation = addSetting(new ModeSetting("Rotation", "Camera stays in both. HvH: movement follows the head. Visible: movement follows your camera", HVH, HVH, VISIBLE));
    private final ModeSetting hitMode = addSetting(new ModeSetting("Hit Mode", "1.9 waits for full cooldown, 1.8 clicks at a random CPS", COOLDOWN, COOLDOWN, CLICKS));
    private final NumberSetting minCps = addSetting(new NumberSetting("Min CPS", "Lowest clicks per second", 9.0, 1.0, 20.0, 1.0));
    private final NumberSetting maxCps = addSetting(new NumberSetting("Max CPS", "Highest clicks per second", 13.0, 1.0, 20.0, 1.0));
    // defaults of CatLean's "Advanced" aura rotation: every tick a random speed between min and max
    private final NumberSetting yawMin = addSetting(new NumberSetting("Yaw Speed Min", "HvH: slowest yaw turn, degrees per tick", 30.0, 1.0, 180.0, 1.0));
    private final NumberSetting yawMax = addSetting(new NumberSetting("Yaw Speed Max", "HvH: fastest yaw turn, degrees per tick", 60.0, 1.0, 180.0, 1.0));
    private final NumberSetting pitchMin = addSetting(new NumberSetting("Pitch Speed Min", "HvH: slowest pitch turn, degrees per tick", 10.0, 1.0, 180.0, 1.0));
    private final NumberSetting pitchMax = addSetting(new NumberSetting("Pitch Speed Max", "HvH: fastest pitch turn, degrees per tick", 20.0, 1.0, 180.0, 1.0));
    private final BooleanSetting onlySword = addSetting(new BooleanSetting("Only Sword", "Only work while holding a sword", false));
    private final NumberSetting attackRange = addSetting(new NumberSetting("Attack Range", "Reach for visible targets", 3.0, 1.0, 6.0, 0.1));
    private final NumberSetting wallRange = addSetting(new NumberSetting("Wall Range", "Reach through walls, 0 turns it off", 0.0, 0.0, 6.0, 0.1));
    private final BooleanSetting players = addSetting(new BooleanSetting("Players", "Attack players", true));
    private final BooleanSetting mobs = addSetting(new BooleanSetting("Mobs", "Attack mobs", false));

    private final BooleanSetting smartCrit = addSetting(new BooleanSetting("Smart Crit", "While jumping, only hit on the way down so the hit is a crit", false));
    private final BooleanSetting backTrack = addSetting(new BooleanSetting("BackTrack", "Delays the target's movement so it stays where it was a moment ago", false));
    private final NumberSetting backTrackDelay = addSetting(new NumberSetting("BackTrack Delay", "Milliseconds the target is held back", 250.0, 0.0, 1000.0, 50.0));

    private final ModeSetting autoSwap = addSetting(new ModeSetting("Auto Swap", "None: use what you hold. Normal: switch to your weapon. Silent: only the server sees the switch", "None", "None", "Normal", "Silent"));
    // hotbar slot the server was told to hold, -1 = the one you hold
    private int silentSlot = -1;
    // what you held when that was sent; changing slot makes the game tell the server again
    private int silentFrom = -1;
    private boolean noSprint;
    private final Random random = new Random();
    private long nextHit;
    private boolean holdingView;

    private static KillAura instance;

    /** True while the Visible mode holds the head: keys must then move relative to the camera, not to the target. */
    public static boolean movesWithCamera() {
        if (instance == null || !instance.holdingView || !instance.isEnabled()) return false;
        Boolean free = MoveFix.freeMode();
        return free != null ? free : instance.rotation.is(VISIBLE);
    }

    /** True while Smart Crit is falling towards a hit: sprinting would cancel the crit. */
    public static boolean wantsNoSprint() {
        return instance != null && instance.isEnabled() && instance.noSprint;
    }

    public KillAura() {
        super("KillAura", "Attacks the nearest target", Category.COMBAT, -1);
        instance = this;
        this.backTrackDelay.visibleWhen(this.backTrack::getValue);
        this.minCps.visibleWhen(() -> this.hitMode.is(CLICKS));
        this.maxCps.visibleWhen(() -> this.hitMode.is(CLICKS));
        for (NumberSetting speed : new NumberSetting[]{this.yawMin, this.yawMax, this.pitchMin, this.pitchMax}) {
            speed.visibleWhen(() -> this.rotation.is(HVH));
        }
    }

    @Override
    public void onEnable() {
        this.nextHit = 0L;
    }

    @Override
    public void onDisable() {
        this.noSprint = false;
        BackTrack.releaseAll();
        this.restoreView();
        this.endSilent();
    }

    @Override
    public void onTick() {
        this.noSprint = false;
        MinecraftClient mc = MinecraftClient.getInstance();
        ClientPlayerEntity player = mc.player;
        if (player == null || mc.world == null || mc.interactionManager == null) return;
        if (mc.currentScreen != null || !player.isAlive() || player.isSpectator()) {
            BackTrack.releaseAll();
            this.restoreView();
            return;
        }
        int weapon = this.autoSwap.is("None") ? -1 : weaponSlot(player);
        if (this.onlySword.getValue() && weapon < 0 && !player.getMainHandStack().isIn(ItemTags.SWORDS)) {
            this.endSilent();
            BackTrack.releaseAll();
            this.releaseSmoothly(player);
            return;
        }
        LivingEntity target = this.findTarget(mc);
        if (target == null) this.endSilent();
        else dev.zenoware.SharedRenderEffects.setTarget(target);
        BackTrack.update(this.backTrack.getValue() ? target : null, this.backTrackDelay.getValue().longValue());
        if (target == null) {
            this.releaseSmoothly(player);
            return;
        }
        // both modes keep the camera where the player looks and turn only the head
        ViewController.Owner owner = ViewController.getOwner();
        // AutoCrystal / AutoAnchor are using the head right now
        if (owner != ViewController.Owner.NONE && owner != ViewController.Owner.AURA) return;
        ViewController.acquire(ViewController.Owner.AURA);
        if (ViewController.getOwner() != ViewController.Owner.AURA) return;
        this.holdingView = true;
        // attack with the rotation the server already has (set and sent last tick), then turn for the next one
        if (!player.isUsingItem() && this.aimedAt(player, target)) {
            if (this.critReady(mc, player) && this.holdWeapon(player, weapon)) this.tryAttack(mc, player, target);
        }
        Box box = target.getBoundingBox();
        if (this.rotation.is(HVH)) {
            // Advanced: steer toward the centre of the hitbox at a random speed
            turn(player, box.getCenter(), this.speed(this.yawMin, this.yawMax), this.speed(this.pitchMin, this.pitchMax));
        } else {
            turn(player, aimPoint(player.getEyePos(), box), VISIBLE_TURN, VISIBLE_TURN);
        }
    }

    /** @return true when the weapon is in hand as far as the server knows, so the hit can go out. */
    private boolean holdWeapon(ClientPlayerEntity player, int weapon) {
        int held = player.getInventory().getSelectedSlot();
        if (weapon < 0 || this.autoSwap.is("Normal")) {
            this.endSilent();
            if (weapon >= 0 && weapon != held) {
                player.getInventory().setSelectedSlot(weapon);
                return false;
            }
            return true;
        }
        if (weapon == held) {
            this.endSilent();
            return true;
        }
        if (this.silentSlot != weapon || this.silentFrom != held) {
            player.networkHandler.sendPacket(new UpdateSelectedSlotC2SPacket(weapon));
            this.silentSlot = weapon;
            this.silentFrom = held;
            // the server applies the weapon's damage on its next tick
            return false;
        }
        return true;
    }

    private void endSilent() {
        if (this.silentSlot < 0) return;
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player != null) player.networkHandler.sendPacket(new UpdateSelectedSlotC2SPacket(player.getInventory().getSelectedSlot()));
        this.silentSlot = -1;
    }

    /** A sword in the hotbar, else an axe, else -1. */
    private static int weaponSlot(ClientPlayerEntity player) {
        for (int i = 0; i < 9; i++) if (player.getInventory().getStack(i).isIn(ItemTags.SWORDS)) return i;
        for (int i = 0; i < 9; i++) if (player.getInventory().getStack(i).isIn(ItemTags.AXES)) return i;
        return -1;
    }

    /** On the ground without jumping: hit normally. Jumping or airborne: wait for the falling part. */
    private boolean critReady(MinecraftClient mc, ClientPlayerEntity player) {
        if (!this.smartCrit.getValue()) return true;
        // no crit is possible in these states, so do not hold the hit back
        if (player.getAbilities().flying || player.isTouchingWater() || player.isInLava() || player.isClimbing()
            || player.hasVehicle() || player.isGliding() || player.hasStatusEffect(StatusEffects.BLINDNESS)) return true;
        if (player.isOnGround()) return !mc.options.jumpKey.isPressed();
        if (player.getVelocity().y > 0.1) return false;
        // one tick ahead: the server has to hear that sprinting stopped before the hit
        this.noSprint = true;
        if (player.isSprinting()) {
            player.setSprinting(false);
            return false;
        }
        return player.getVelocity().y < 0.0 && player.fallDistance > 0.0;
    }

    private float speed(NumberSetting min, NumberSetting max) {
        double low = Math.min(min.getValue(), max.getValue());
        double high = Math.max(min.getValue(), max.getValue());
        return (float) (low + this.random.nextDouble() * (high - low));
    }

    /** Rotation changes in whole mouse steps, the way a real mouse moves (anticheat checks this). */
    private static float mouseStep(float delta) {
        double f = MinecraftClient.getInstance().options.getMouseSensitivity().getValue() * 0.6 + 0.2;
        double step = f * f * f * 1.2;
        return (float) (Math.round(delta / step) * step);
    }

    /** Gives the head back: the yaw returns to where the camera looks and the old perspective comes back. */
    private void restoreView() {
        if (!this.holdingView) return;
        if (ViewController.getOwner() == ViewController.Owner.AURA) {
            ViewController.tick(ViewController.Owner.AURA);
        }
        this.holdingView = false;
    }

    /** In HvH the head goes back to the camera direction in small steps instead of one large snap. */
    private void releaseSmoothly(ClientPlayerEntity player) {
        if (!this.holdingView) return;
        if (!this.rotation.is(HVH) || ViewController.getOwner() != ViewController.Owner.AURA) {
            this.restoreView();
            return;
        }
        boolean front = MinecraftClient.getInstance().options.getPerspective().isFrontView();
        float yaw = MathHelper.wrapDegrees(ViewController.yawOffset() - player.getYaw());
        float pitch = (front ? -ViewController.getY() : ViewController.getY()) - player.getPitch();
        float step = this.speed(this.yawMin, this.yawMax);
        float pitchStep = this.speed(this.pitchMin, this.pitchMax);
        if (Math.abs(yaw) <= step && Math.abs(pitch) <= pitchStep) {
            this.restoreView();
            return;
        }
        player.setYaw(player.getYaw() + MathHelper.clamp(yaw, -step, step));
        player.setPitch(MathHelper.clamp(player.getPitch() + MathHelper.clamp(pitch, -pitchStep, pitchStep), -90.0f, 90.0f));
    }

    private LivingEntity findTarget(MinecraftClient mc) {
        Vec3d eye = mc.player.getEyePos();
        MCFriend friends = Zenoware.getInstance().getModuleManager().get(MCFriend.class);
        LivingEntity best = null;
        double bestDistance = Double.MAX_VALUE;
        for (Entity entity : mc.world.getEntities()) {
            if (!(entity instanceof LivingEntity living) || entity == mc.player || !living.isAlive() || living.isSpectator()) continue;
            if (living instanceof PlayerEntity) {
                if (!this.players.getValue() || friends != null && friends.contains(living.getName().getString())) continue;
            } else if (!(living instanceof MobEntity) || !this.mobs.getValue()) {
                continue;
            }
            Box box = living.getBoundingBox();
            double distance = eye.distanceTo(closest(eye, box));
            if (distance >= bestDistance || distance > Math.max(this.attackRange.getValue(), this.wallRange.getValue())) continue;
            boolean visible = clear(mc, eye, aimPoint(eye, box)) || clear(mc, eye, closest(eye, box));
            double limit = visible ? this.attackRange.getValue() : this.wallRange.getValue();
            if (limit <= 0.0 || distance > limit) continue;
            best = living;
            bestDistance = distance;
        }
        return best;
    }

    private static Vec3d closest(Vec3d from, Box box) {
        return new Vec3d(MathHelper.clamp(from.x, box.minX, box.maxX), MathHelper.clamp(from.y, box.minY, box.maxY), MathHelper.clamp(from.z, box.minZ, box.maxZ));
    }

    /** Middle of the hitbox, at eye height when the box covers it. */
    private static Vec3d aimPoint(Vec3d eye, Box box) {
        double margin = (box.maxY - box.minY) * 0.1;
        return new Vec3d((box.minX + box.maxX) * 0.5, MathHelper.clamp(eye.y, box.minY + margin, box.maxY - margin), (box.minZ + box.maxZ) * 0.5);
    }

    private static boolean clear(MinecraftClient mc, Vec3d from, Vec3d to) {
        return mc.world.raycast(new RaycastContext(from, to, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, mc.player)).getType() == HitResult.Type.MISS;
    }

    private boolean aimedAt(ClientPlayerEntity player, LivingEntity target) {
        return this.looksAt(player, target.getBoundingBox().expand(0.1));
    }

    private boolean looksAt(ClientPlayerEntity player, Box box) {
        Vec3d eye = player.getEyePos();
        if (box.contains(eye)) return true;
        double length = Math.max(this.attackRange.getValue(), this.wallRange.getValue()) + 2.0;
        return box.raycast(eye, eye.add(player.getRotationVector().multiply(length))).isPresent();
    }

    private static void turn(ClientPlayerEntity player, Vec3d point, float maxYaw, float maxPitch) {
        Vec3d delta = point.subtract(player.getEyePos());
        float yaw = (float) Math.toDegrees(Math.atan2(delta.z, delta.x)) - 90.0f;
        float pitch = (float) -Math.toDegrees(Math.atan2(delta.y, Math.sqrt(delta.x * delta.x + delta.z * delta.z)));
        float yawStep = mouseStep(MathHelper.clamp(MathHelper.wrapDegrees(yaw - player.getYaw()), -maxYaw, maxYaw));
        float pitchStep = mouseStep(MathHelper.clamp(pitch - player.getPitch(), -maxPitch, maxPitch));
        player.setYaw(player.getYaw() + yawStep);
        player.setPitch(MathHelper.clamp(player.getPitch() + pitchStep, -90.0f, 90.0f));
    }

    private void tryAttack(MinecraftClient mc, ClientPlayerEntity player, LivingEntity target) {
        long now = System.currentTimeMillis();
        // client-only entities (FakePlayer, negative id) get a swing but no packet
        boolean real = target.getId() >= 0;
        if (this.hitMode.is(COOLDOWN)) {
            if (player.getAttackCooldownProgress(0.5f) < 1.0f || !real && now < this.nextHit) return;
            this.nextHit = now + 600L;
        } else {
            if (now < this.nextHit) return;
            double low = Math.min(this.minCps.getValue(), this.maxCps.getValue());
            double high = Math.max(this.minCps.getValue(), this.maxCps.getValue());
            long interval = Math.round(1000.0 / (low + this.random.nextDouble() * (high - low)));
            // keep the average CPS right although clicks can only happen on ticks
            this.nextHit = (now - this.nextHit > 100L ? now : this.nextHit) + interval;
        }
        if (real) mc.interactionManager.attackEntity(player, target);
        player.swingHand(Hand.MAIN_HAND);
    }
}
