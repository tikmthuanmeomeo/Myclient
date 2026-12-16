package dev.sober.modules;

import dev.sober.module.Category;
import dev.sober.module.Module;
import dev.sober.render.Color;
import dev.sober.render.Render3D;
import dev.sober.render.ShapeMode;
import dev.sober.setting.BoolSetting;
import dev.sober.setting.ColorSetting;
import dev.sober.setting.DoubleSetting;
import dev.sober.setting.EnumSetting;
import dev.sober.setting.IntSetting;
import dev.sober.setting.Setting;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/**
 * Auto Crystal, a port of Zenoware's AutoCrystal: the same tick-based cycle (break first, otherwise place, wait for the
 * server to confirm each step), the same damage rules, cached plans, and the same "turn, then click only when the crosshair
 * ray really hits the target" check. The head turns, your camera stays free.
 */
public class ZenoCrystal extends Module {
    private enum Rotation { Visible, Crosshair }

    private enum ObsidianMode { Best, Lethal, Damage }

    private record Snapshot(LivingEntity target, double damage, double self, boolean lethal) {
        double value() {
            return this.lethal ? 1000.0 - this.self : this.damage - this.self * 0.25;
        }
    }

    /** One chosen action. crystal != null: break it. support != null: place obsidian against it. Otherwise: crystal on base. */
    private record Plan(BlockPos base, EndCrystalEntity crystal, LivingEntity victim, long created, Vec3d aim, BlockHitResult support, double value) {
        Plan renewed(long tick) {
            return new Plan(this.base, this.crystal, this.victim, tick, this.aim, this.support, this.value);
        }

        boolean sameAction(Plan other) {
            if (this.crystal != null || other.crystal != null) {
                return this.crystal == other.crystal;
            }
            return this.base != null && this.base.equals(other.base) && (this.support == null) == (other.support == null);
        }
    }

    private record Spot(BlockPos pos, double distance) {
    }

    // targeting
    private final Setting<Boolean> players;
    private final Setting<Boolean> mobs;
    private final Setting<Integer> targetRange;
    private final Setting<Integer> predictTicks;
    // damage
    private final Setting<Integer> minDamage;
    private final Setting<Integer> facePlaceHealth;
    private final Setting<Boolean> antiSelf;
    private final Setting<Integer> maxSelfDamage;
    // place / break
    private final Setting<Boolean> place;
    private final Setting<Boolean> breakCrystals;
    private final Setting<Integer> placeRange;
    private final Setting<Integer> breakRange;
    private final Setting<Integer> placeDelayMin;
    private final Setting<Integer> placeDelayMax;
    private final Setting<Integer> breakDelayMin;
    private final Setting<Integer> breakDelayMax;
    private final Setting<Integer> responseTimeout;
    private final Setting<Integer> scanInterval;
    // obsidian
    private final Setting<Boolean> placeObsidian;
    private final Setting<ObsidianMode> obsidianMode;
    private final Setting<Integer> obsidianGain;
    private final Setting<Integer> obsidianDelay;
    // rotation
    private final Setting<Rotation> rotation;
    private final Setting<Integer> turnSpeed;
    private final Setting<Integer> aimHold;
    // misc
    private final Setting<Boolean> autoSwitch;
    private final Setting<Boolean> pauseUsingItem;
    private final Setting<Boolean> pauseWeakness;
    private final Setting<Boolean> pauseOnKill;
    private final Setting<Integer> killPause;
    private final Setting<Boolean> workCrystal;
    private final Setting<Boolean> workSword;
    private final Setting<Boolean> workTotem;
    private final Setting<Boolean> workFist;
    // render
    private final Setting<Boolean> render;
    private final Setting<Color> fill;
    private final Setting<Color> outline;

    // tick based tracker (same semantics as Zenoware's CrystalTimingTracker)
    private final Map<Integer, Long> pendingBreaks = new HashMap<>();
    private final Map<LivingEntity, Vec3d> motion = new HashMap<>();
    private BlockPos pendingPlace;
    private long pendingPlaceUntil;
    private long breakAfter;
    private long placeAfter;
    private long obsidianWaitUntil;
    private long pausedUntil;

    private Plan plan;
    private Object planKey;
    private long aimedTick = Long.MIN_VALUE;
    private int aimedTicks;
    private LivingEntity lastTarget;
    private Object lastPlayer;
    private Object lastWorld;
    private Vec3d lastCrystalAim;
    private BlockPos renderBase;
    private long renderAt;
    private String info;

    public ZenoCrystal() {
        super("Auto Crystal", "Places and breaks end crystals by damage (Zenoware logic). The head turns, your camera stays free.", Category.COMBAT);
        this.group("Target");
        this.players = this.add(new BoolSetting("Players", "Target other survival players.", true));
        this.mobs = this.add(new BoolSetting("Mobs", "Also target hostile mobs.", false));
        this.targetRange = this.add(new DoubleSetting("Target Range", "Search distance for opponents.", 10.0, 2.0, 16.0));
        this.predictTicks = this.add(new IntSetting("Predict Ticks", "Score new crystals and obsidian against where a moving target will be after this many ticks.", 2, 0, 10));
        this.group("Damage");
        this.minDamage = this.add(new DoubleSetting("Min Damage", "Minimum damage to the target; a hit that kills or pops always counts.", 4.0, 0.0, 20.0));
        this.facePlaceHealth = this.add(new DoubleSetting("Face Place Health", "Once the target is at this health, crystals down to 1.5 HP count (0 = off).", 8.0, 0.0, 36.0));
        this.antiSelf = this.add(new BoolSetting("Anti Self", "Reject excessive or lethal damage to you.", true));
        this.maxSelfDamage = this.add(new DoubleSetting("Max Self Damage", "Maximum damage to you.", 6.0, 0.0, 20.0)).visible(() -> this.antiSelf.get());
        this.group("Place / Break");
        this.place = this.add(new BoolSetting("Place", "Place crystals on obsidian or bedrock.", true));
        this.breakCrystals = this.add(new BoolSetting("Break", "Attack crystals that can damage a target.", true));
        this.placeRange = this.add(new DoubleSetting("Place Range", "Placement reach.", 4.5, 2.0, 6.0));
        this.breakRange = this.add(new DoubleSetting("Break Range", "Attack reach.", 4.5, 2.0, 6.0));
        this.placeDelayMin = this.add(new IntSetting("Place Delay Min", "Random delay between placements, lower end (ms, at least one tick).", 50, 0, 500));
        this.placeDelayMax = this.add(new IntSetting("Place Delay Max", "Random delay between placements, upper end (ms).", 100, 0, 500));
        this.breakDelayMin = this.add(new IntSetting("Break Delay Min", "Random delay between attacks, lower end (ms, at least one tick).", 50, 0, 500));
        this.breakDelayMax = this.add(new IntSetting("Break Delay Max", "Random delay between attacks, upper end (ms).", 100, 0, 500));
        this.responseTimeout = this.add(new IntSetting("Response Timeout", "Ticks to wait for the server crystal spawn or removal before retrying.", 10, 2, 40));
        this.scanInterval = this.add(new IntSetting("Scan Interval", "Ticks to keep a valid chosen action before scoring again.", 2, 1, 10));
        this.group("Obsidian");
        this.placeObsidian = this.add(new BoolSetting("Place Obsidian", "Place an obsidian base first when no existing base is good enough.", true));
        this.obsidianMode = this.add(new EnumSetting<ObsidianMode>("Obsidian Mode", "Best: when none qualifies or it adds Obsidian Gain. Lethal: only where its crystal kills or pops. Damage: only when no existing base qualifies.", ObsidianMode.Best)).visible(() -> this.placeObsidian.get());
        this.obsidianGain = this.add(new DoubleSetting("Obsidian Gain", "Extra damage a new obsidian base must add over the best existing base.", 3.0, 0.0, 20.0)).visible(() -> this.placeObsidian.get());
        this.obsidianDelay = this.add(new IntSetting("Obsidian Delay", "Ticks after placing obsidian before the crystal goes on it.", 1, 1, 10)).visible(() -> this.placeObsidian.get());
        this.group("Rotation");
        this.rotation = this.add(new EnumSetting<Rotation>("Rotation", "Visible: the head turns (others see it), your camera stays free. Crosshair: waits for your own aim.", Rotation.Visible));
        this.turnSpeed = this.add(new IntSetting("Turn Speed", "Maximum visible turn in degrees per tick.", 45, 5, 180)).visible(() -> this.rotation.get() == Rotation.Visible);
        this.aimHold = this.add(new IntSetting("Aim Hold", "Consecutive aligned ticks before acting.", 1, 1, 5));
        this.group("Misc");
        this.autoSwitch = this.add(new BoolSetting("Auto Switch", "Use hotbar crystals / obsidian and restore the selected slot.", true));
        this.pauseUsingItem = this.add(new BoolSetting("Pause Using Item", "Pause while eating, drinking or using an item.", true));
        this.pauseWeakness = this.add(new BoolSetting("Pause Weakness", "Pause placement too when Weakness prevents crystal attacks.", true));
        this.pauseOnKill = this.add(new BoolSetting("Pause On Kill", "Stop after a nearby opponent dies so their drops survive.", false));
        this.killPause = this.add(new IntSetting("Kill Pause", "Seconds to stay paused after a kill.", 10, 1, 60)).visible(() -> this.pauseOnKill.get());
        this.workCrystal = this.add(new BoolSetting("Work with Crystal", "Start while holding an end crystal.", true));
        this.workSword = this.add(new BoolSetting("Work with Sword", "Start while holding a sword.", true));
        this.workTotem = this.add(new BoolSetting("Work with Totem", "Start while holding a totem.", true));
        this.workFist = this.add(new BoolSetting("Work with Fist", "Start with an empty main hand.", true));
        this.group("Render");
        this.render = this.add(new BoolSetting("Render", "Draw the base being used.", true));
        this.fill = this.add(new ColorSetting("Fill", "Fill color.", new Color(66, 135, 245, 40))).visible(() -> this.render.get());
        this.outline = this.add(new ColorSetting("Outline", "Outline color.", new Color(66, 135, 245, 200))).visible(() -> this.render.get());
    }

    /** DoubleSetting values are stored times ten. */
    private static double d(Setting<Integer> setting) {
        return setting.get() / 10.0;
    }

    // ------------------------------------------------------------------ lifecycle

    @Override
    public void onEnable() {
        this.resetState();
    }

    @Override
    public void onDisable() {
        RotationManager.release();
        this.resetState();
    }

    @Override
    public void onGameLeft() {
        this.resetState();
        RotationManager.reset();
    }

    @Override
    public String getInfoString() {
        return this.info;
    }

    private void resetState() {
        this.pendingBreaks.clear();
        this.motion.clear();
        this.pendingPlace = null;
        this.breakAfter = 0L;
        this.placeAfter = 0L;
        this.obsidianWaitUntil = 0L;
        this.pausedUntil = 0L;
        this.plan = null;
        this.planKey = null;
        this.aimedTick = Long.MIN_VALUE;
        this.aimedTicks = 0;
        this.lastTarget = null;
        this.lastCrystalAim = null;
        this.renderBase = null;
        this.info = null;
    }

    /** Damage a crystal explosion at {@code explosion} would do to {@code entity} (used by Fake Player). */
    public double estimateDamage(Vec3d explosion, LivingEntity entity) {
        return ExplosionMath.damage(explosion, entity, entity.getBoundingBox(), ExplosionMath.CRYSTAL);
    }

    // ------------------------------------------------------------------ tick

    @Override
    public void onTick() {
        if (!ZenoUtil.inGame()) {
            this.resetState();
            RotationManager.release();
            return;
        }
        if (this.lastPlayer != mc.player || this.lastWorld != mc.world) {
            this.resetState();
            this.lastPlayer = mc.player;
            this.lastWorld = mc.world;
        }
        this.motion.clear();
        long tick = mc.world.getTime();
        if (!this.canAct()) {
            this.cancel();
            return;
        }
        if (tick < this.pausedUntil) {
            this.cancel();
            this.info = "Paused after kill";
            return;
        }
        this.watchKills(tick);
        this.prune(tick);
        if (this.plan != null && tick - this.plan.created() < this.scanInterval.get() && this.planValid(this.plan, tick)) {
            this.runPlan(this.plan, tick);
            return;
        }
        // time to score again: keep the current action when it is still valid and nothing is clearly better,
        // so the head does not flip between two nearly equal spots
        Plan old = this.plan != null && this.planValid(this.plan, tick) ? this.plan : null;
        this.plan = null;
        List<LivingEntity> targets = ZenoUtil.targets(d(this.targetRange), this.players.get(), this.mobs.get(), 8);
        if (targets.isEmpty()) {
            this.info = "No target";
            RotationManager.release();
            return;
        }
        Plan fresh = this.makePlan(targets, tick);
        if (old != null && (fresh == null || old.sameAction(fresh) || old.value() >= fresh.value() - 1.0)) {
            this.plan = old.renewed(tick);
        } else {
            this.plan = fresh;
        }
        if (this.plan != null) {
            this.runPlan(this.plan, tick);
        }
    }

    private void cancel() {
        this.plan = null;
        this.aimedTicks = 0;
        RotationManager.release();
    }

    private void watchKills(long tick) {
        if (this.lastTarget != null && !this.lastTarget.isAlive() && this.pauseOnKill.get()
            && mc.player.distanceTo(this.lastTarget) <= d(this.targetRange) * 1.5) {
            this.pausedUntil = tick + this.killPause.get() * 20L;
            this.pendingBreaks.clear();
            this.pendingPlace = null;
            this.plan = null;
            this.lastTarget = null;
            return;
        }
        if (this.lastTarget != null && !this.lastTarget.isAlive()) {
            this.lastTarget = null;
        }
    }

    private boolean canAct() {
        if (mc.currentScreen != null || !mc.isWindowFocused()) {
            this.info = "Paused: screen or focus";
            return false;
        }
        if (this.pauseUsingItem.get() && mc.player.isUsingItem()) {
            this.info = "Using item";
            return false;
        }
        if (this.pauseWeakness.get() && this.hasWeakness()) {
            this.info = "Weakness";
            return false;
        }
        if (!this.heldAllowed()) {
            this.info = "Wrong item in hand";
            return false;
        }
        return true;
    }

    private boolean hasWeakness() {
        return mc.player.hasStatusEffect(StatusEffects.WEAKNESS) && mc.player.getAttributeValue(EntityAttributes.ATTACK_DAMAGE) <= 0.0;
    }

    private boolean heldAllowed() {
        ItemStack main = mc.player.getMainHandStack();
        if (main.isEmpty()) {
            return this.workFist.get();
        }
        if (main.isOf(Items.END_CRYSTAL)) {
            return this.workCrystal.get();
        }
        if (main.isIn(ItemTags.SWORDS)) {
            return this.workSword.get();
        }
        if (main.isOf(Items.TOTEM_OF_UNDYING)) {
            return this.workTotem.get();
        }
        return false;
    }

    // ------------------------------------------------------------------ tracker

    private void prune(long tick) {
        this.pendingBreaks.entrySet().removeIf(e -> tick >= e.getValue() || mc.world.getEntityById(e.getKey()) == null);
        if (this.pendingPlace != null && (tick >= this.pendingPlaceUntil || this.crystalAt(this.pendingPlace))) {
            this.pendingPlace = null;
        }
    }

    private boolean crystalAt(BlockPos base) {
        return !mc.world.getEntitiesByClass(EndCrystalEntity.class, new Box(base.up()).stretch(0.0, 1.0, 0.0), c -> !c.isRemoved()).isEmpty();
    }

    private boolean canBreak(long tick, int id) {
        return tick >= this.breakAfter && !this.pendingBreaks.containsKey(id);
    }

    private boolean canPlace(long tick) {
        return tick >= this.placeAfter && this.pendingPlace == null && this.pendingBreaks.isEmpty();
    }

    private static int delayTicks(Setting<Integer> min, Setting<Integer> max) {
        return (int) Math.max(1L, Math.round(ZenoUtil.randomDelay(min.get(), max.get()) / 50.0));
    }

    private long timeout() {
        return MathHelper.clamp(this.responseTimeout.get(), 2, 40);
    }

    // ------------------------------------------------------------------ geometry / reach

    private double reach() {
        return Math.min(d(this.placeRange), mc.player.getBlockInteractionRange());
    }

    private double breakReach() {
        return Math.min(d(this.breakRange), mc.player.getEntityInteractionRange());
    }

    private static double distanceToBox(Vec3d p, Box box) {
        double dx = Math.max(Math.max(box.minX - p.x, 0.0), p.x - box.maxX);
        double dy = Math.max(Math.max(box.minY - p.y, 0.0), p.y - box.maxY);
        double dz = Math.max(Math.max(box.minZ - p.z, 0.0), p.z - box.maxZ);
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /** Where a crystal standing on {@code base} would be. */
    private static Box crystalBox(BlockPos base) {
        return new Box(base.getX() - 0.5, base.getY() + 1.0, base.getZ() - 0.5, base.getX() + 1.5, base.getY() + 3.0, base.getZ() + 1.5);
    }

    private static boolean isBase(BlockState state) {
        return state.isOf(Blocks.OBSIDIAN) || state.isOf(Blocks.BEDROCK);
    }

    private boolean entitiesFree(Box box) {
        return mc.world.getOtherEntities(null, box).isEmpty();
    }

    // ------------------------------------------------------------------ damage

    private static double health(LivingEntity e) {
        return ExplosionMath.health(e);
    }

    private double effectiveHealth(LivingEntity e) {
        double health = health(e);
        double face = d(this.facePlaceHealth);
        double min = d(this.minDamage);
        double capped = face > 0.0 && health <= face ? Math.min(min, 1.5) : min;
        return Math.min(capped, health);
    }

    private Vec3d velocityOf(LivingEntity e) {
        int ticks = this.predictTicks.get();
        if (ticks <= 0) {
            return Vec3d.ZERO;
        }
        return this.motion.computeIfAbsent(e, entity -> {
            Vec3d delta = new Vec3d(entity.getX() - entity.lastX, 0.0, entity.getZ() - entity.lastZ);
            if (delta.lengthSquared() < 1.0E-6 || delta.lengthSquared() > 1.0) {
                return Vec3d.ZERO;
            }
            Vec3d moved = delta.multiply(ticks);
            return mc.world.isSpaceEmpty(entity, entity.getBoundingBox().offset(moved)) ? moved : Vec3d.ZERO;
        });
    }

    private boolean selfSafe(double self) {
        return Double.isFinite(self) && self <= d(this.maxSelfDamage) && self < health(mc.player);
    }

    /**
     * Best target for an explosion at {@code explosion}: it must take at least its needed damage and, with Anti Self on,
     * you must stay safe. {@code solid} is an obsidian block that is about to exist; {@code lethalOnly} keeps only kills/pops.
     */
    private Snapshot evaluateAt(Vec3d explosion, List<LivingEntity> targets, BlockPos solid, boolean predict, boolean lethalOnly) {
        List<LivingEntity> candidates = new ArrayList<>();
        for (LivingEntity target : targets) {
            if (!ZenoUtil.validTarget(target, d(this.targetRange), this.players.get(), this.mobs.get())) {
                continue;
            }
            Box bounds = predict ? target.getBoundingBox().offset(this.velocityOf(target)) : target.getBoundingBox();
            if (ExplosionMath.rawBound(explosion, bounds, ExplosionMath.CRYSTAL) >= this.effectiveHealth(target)) {
                candidates.add(target);
            }
        }
        if (candidates.isEmpty()) {
            return null;
        }
        double self = ExplosionMath.damage(explosion, mc.player, mc.player.getBoundingBox(), ExplosionMath.CRYSTAL, solid);
        if (this.antiSelf.get() && !this.selfSafe(self)) {
            return null;
        }
        Snapshot best = null;
        for (LivingEntity target : candidates) {
            Box bounds = predict ? target.getBoundingBox().offset(this.velocityOf(target)) : target.getBoundingBox();
            double damage = ExplosionMath.damage(explosion, target, bounds, ExplosionMath.CRYSTAL, solid);
            if (damage <= 0.0 || damage < this.effectiveHealth(target)) {
                continue;
            }
            if (lethalOnly && damage < health(target)) {
                continue;
            }
            Snapshot snap = new Snapshot(target, damage, self, damage >= health(target));
            if (best == null || snap.value() > best.value()) {
                best = snap;
            }
        }
        return best;
    }

    // ------------------------------------------------------------------ planning

    private Plan makePlan(List<LivingEntity> targets, long tick) {
        Vec3d eye = mc.player.getEyePos();
        this.lastTarget = targets.get(0);
        // 1. break a crystal that hurts a target
        if (this.breakCrystals.get() && !this.hasWeakness()) {
            EndCrystalEntity bestCrystal = null;
            Snapshot bestSnap = null;
            Vec3d bestAim = null;
            for (Entity entity : mc.world.getEntities()) {
                if (!(entity instanceof EndCrystalEntity crystal) || crystal.isRemoved() || !this.canBreak(tick, crystal.getId())) {
                    continue;
                }
                if (distanceToBox(eye, crystal.getBoundingBox()) > this.breakReach()) {
                    continue;
                }
                Vec3d aim = ZenoUtil.entityAimPoint(crystal, this.breakReach(), this.lastCrystalAim);
                if (aim == null) {
                    continue;
                }
                Snapshot snap = this.evaluateAt(crystal.getEntityPos(), targets, null, false, false);
                if (snap != null && (bestSnap == null || snap.value() > bestSnap.value())) {
                    bestCrystal = crystal;
                    bestSnap = snap;
                    bestAim = aim;
                }
            }
            if (bestCrystal != null) {
                this.lastCrystalAim = bestAim;
                return new Plan(null, bestCrystal, bestSnap.target(), tick, bestAim, null, bestSnap.value());
            }
        }
        // 2. waiting states
        if (!this.pendingBreaks.isEmpty()) {
            this.info = "Waiting for crystal removal";
            return null;
        }
        if (!this.place.get()) {
            this.info = "No suitable crystal to break";
            return null;
        }
        if (this.pendingPlace != null) {
            this.info = "Waiting for crystal spawn";
            return null;
        }
        if (tick < this.placeAfter) {
            this.info = "Placement cooldown";
            return null;
        }
        if (this.crystalSlot() == -1) {
            this.info = "No crystals in hands or hotbar";
            return null;
        }
        // 3. crystal on an existing base
        double reach = this.reach();
        int r = (int) Math.ceil(reach);
        BlockPos center = BlockPos.ofFloored(eye);
        BlockHitResult bestHit = null;
        Snapshot bestSnap = null;
        for (BlockPos pos : BlockPos.iterate(center.add(-r, -r, -r), center.add(r, r, r))) {
            if (!isBase(mc.world.getBlockState(pos))) {
                continue;
            }
            BlockHitResult hit = this.baseHit(pos, null);
            if (hit == null) {
                continue;
            }
            Snapshot snap = this.evaluateAt(Vec3d.ofBottomCenter(pos.up()), targets, null, true, false);
            if (snap != null && (bestSnap == null || snap.value() > bestSnap.value())) {
                bestHit = new BlockHitResult(hit.getPos(), hit.getSide(), pos.toImmutable(), false);
                bestSnap = snap;
            }
        }
        // 4. obsidian base first
        if (this.placeObsidian.get() && (bestSnap == null || !bestSnap.lethal() && this.obsidianMode.get() != ObsidianMode.Damage)) {
            Plan obsidian = this.planObsidian(targets, bestSnap, tick);
            if (obsidian != null) {
                return obsidian;
            }
            if (bestHit == null) {
                return null;
            }
        }
        if (bestHit == null) {
            this.info = "No reachable obsidian or bedrock base, or the damage is too low";
            return null;
        }
        return new Plan(bestHit.getBlockPos(), null, bestSnap.target(), tick, bestHit.getPos(), null, bestSnap.value());
    }

    private Plan planObsidian(List<LivingEntity> targets, Snapshot existing, long tick) {
        boolean lethalMode = this.obsidianMode.get() == ObsidianMode.Lethal;
        double existingDamage = existing == null ? Double.NaN : existing.damage();
        if (tick < this.obsidianWaitUntil) {
            this.info = "Waiting for a crystal on the new obsidian";
            return null;
        }
        if (this.slotFor(Items.OBSIDIAN) == -1) {
            this.info = "No obsidian in hands or hotbar";
            return null;
        }
        Vec3d eye = mc.player.getEyePos();
        double reach = this.reach();
        int r = (int) Math.ceil(reach);
        BlockPos center = BlockPos.ofFloored(eye);
        List<Spot> spots = new ArrayList<>();
        for (BlockPos pos : BlockPos.iterate(center.add(-r, -r, -r), center.add(r, r, r))) {
            if (!this.crystalSpot(pos, eye, reach)) {
                continue;
            }
            Vec3d explosion = Vec3d.ofBottomCenter(pos.up());
            double nearest = Double.MAX_VALUE;
            for (LivingEntity target : targets) {
                double dist = target.getEntityPos().add(this.velocityOf(target)).distanceTo(explosion);
                double need = lethalMode ? health(target) : this.effectiveHealth(target);
                if (existing != null && this.obsidianMode.get() == ObsidianMode.Best) {
                    need = Math.max(need, Math.min(health(target), existingDamage + d(this.obsidianGain)));
                }
                if (rawCrystal(dist) * 1.5 >= need) {
                    nearest = Math.min(nearest, dist);
                }
            }
            if (nearest < Double.MAX_VALUE) {
                spots.add(new Spot(pos.toImmutable(), nearest));
            }
        }
        spots.sort(Comparator.comparingDouble(Spot::distance));
        Snapshot bestSnap = null;
        BlockHitResult bestSupport = null;
        BlockPos bestPos = null;
        int evaluated = 0;
        for (Spot spot : spots.subList(0, Math.min(96, spots.size()))) {
            if (evaluated >= 24) {
                break;
            }
            BlockPos pos = spot.pos();
            if (!this.entitiesFree(new Box(pos).stretch(0.0, 2.0, 0.0)) || !this.visibleSpot(pos, eye, reach)) {
                continue;
            }
            BlockHitResult support = ZenoUtil.findPlaceHit(pos, reach);
            if (support == null) {
                continue;
            }
            ++evaluated;
            Snapshot snap = this.evaluateAt(Vec3d.ofBottomCenter(pos.up()), targets, pos, true, lethalMode);
            if (snap == null || !this.obsidianAllowed(existingDamage, snap)) {
                continue;
            }
            if (bestSnap == null || snap.value() > bestSnap.value()) {
                bestSnap = snap;
                bestSupport = support;
                bestPos = pos;
            }
        }
        if (bestSnap == null) {
            this.info = "No obsidian spot is good enough";
            return null;
        }
        return new Plan(bestPos, null, bestSnap.target(), tick, bestSupport.getPos(), bestSupport, bestSnap.value());
    }

    private boolean obsidianAllowed(double existingDamage, Snapshot snap) {
        if (Double.isNaN(existingDamage)) {
            return true;
        }
        return switch (this.obsidianMode.get()) {
            case Lethal -> snap.lethal();
            case Damage -> false;
            default -> snap.lethal() || snap.damage() >= existingDamage + d(this.obsidianGain);
        };
    }

    private static double rawCrystal(double distance) {
        double diameter = ExplosionMath.CRYSTAL * 2.0;
        if (distance > diameter) {
            return 0.0;
        }
        double impact = 1.0 - Math.min(1.0, distance / diameter);
        return (impact * impact + impact) / 2.0 * 7.0 * diameter + 1.0;
    }

    /** An empty spot an obsidian base could go (air above for the crystal, a solid block to click, within reach). */
    private boolean crystalSpot(BlockPos pos, Vec3d eye, double reach) {
        if (eye.squaredDistanceTo(Vec3d.ofCenter(pos)) > (reach + 1.0) * (reach + 1.0)) {
            return false;
        }
        BlockState state = mc.world.getBlockState(pos);
        if (!(state.isAir() || state.isReplaceable()) || !state.getFluidState().isEmpty() || !mc.world.isAir(pos.up())) {
            return false;
        }
        if (this.breakCrystals.get() && distanceToBox(eye, crystalBox(pos)) > this.breakReach()) {
            return false;
        }
        for (Direction d : Direction.values()) {
            BlockState n = mc.world.getBlockState(pos.offset(d));
            if (!n.isAir() && !n.isReplaceable() && n.getFluidState().isEmpty()) {
                return true;
            }
        }
        return false;
    }

    private boolean visibleSpot(BlockPos pos, Vec3d eye, double reach) {
        for (Vec3d p : ZenoUtil.adjacentFaces(pos, eye)) {
            if (eye.squaredDistanceTo(p) <= reach * reach && ZenoUtil.canSee(eye, p, null)) {
                return true;
            }
        }
        return false;
    }

    /** A real ray hit on the base block for a crystal, or null when the base is unusable. */
    private BlockHitResult baseHit(BlockPos pos, Vec3d prefer) {
        if (!mc.world.isPosLoaded(pos) || !mc.world.getWorldBorder().contains(pos)) {
            return null;
        }
        if (!isBase(mc.world.getBlockState(pos)) || !mc.world.isAir(pos.up())) {
            return null;
        }
        if (!this.entitiesFree(new Box(pos.up()).stretch(0.0, 1.0, 0.0))) {
            return null;
        }
        Vec3d eye = mc.player.getEyePos();
        double reach = this.reach();
        if (eye.squaredDistanceTo(Vec3d.ofCenter(pos)) > (reach + 1.0) * (reach + 1.0)) {
            return null;
        }
        if (this.breakCrystals.get() && distanceToBox(eye, crystalBox(pos)) > this.breakReach()) {
            return null;
        }
        return ZenoUtil.visibleHit(pos, reach, prefer);
    }

    // ------------------------------------------------------------------ validation / execution

    private boolean planValid(Plan plan, long tick) {
        if (!ZenoUtil.validTarget(plan.victim(), d(this.targetRange), this.players.get(), this.mobs.get())) {
            return false;
        }
        if (plan.crystal() != null) {
            EndCrystalEntity crystal = plan.crystal();
            if (crystal.isRemoved() || !this.breakCrystals.get() || this.hasWeakness() || !this.canBreak(tick, crystal.getId())) {
                return false;
            }
            if (distanceToBox(mc.player.getEyePos(), crystal.getBoundingBox()) > this.breakReach()) {
                return false;
            }
            Vec3d aim = ZenoUtil.entityAimPoint(crystal, this.breakReach(), plan.aim());
            return aim != null && this.evaluateAt(crystal.getEntityPos(), List.of(plan.victim()), null, false, false) != null;
        }
        if (!this.place.get() || !this.canPlace(tick) || this.crystalSlot() == -1) {
            return false;
        }
        if (plan.support() != null) {
            BlockState state = mc.world.getBlockState(plan.base());
            return this.placeObsidian.get() && tick >= this.obsidianWaitUntil && this.slotFor(Items.OBSIDIAN) != -1
                && (state.isAir() || state.isReplaceable()) && !mc.world.getBlockState(plan.support().getBlockPos()).isAir();
        }
        return this.baseHit(plan.base(), plan.aim()) != null
            && this.evaluateAt(Vec3d.ofBottomCenter(plan.base().up()), List.of(plan.victim()), null, true, false) != null;
    }

    private float[] rotationNow() {
        if (this.rotation.get() == Rotation.Visible) {
            return RotationManager.current();
        }
        return new float[] {mc.player.getYaw(), mc.player.getPitch()};
    }

    private boolean isAimed(Plan plan) {
        float[] rot = this.rotationNow();
        if (plan.crystal() != null) {
            return ZenoUtil.rayEntity(plan.crystal(), this.breakReach(), rot[0], rot[1]);
        }
        if (plan.support() != null) {
            BlockHitResult hit = ZenoUtil.rayBlock(plan.support().getBlockPos(), this.reach(), rot[0], rot[1]);
            return hit != null && hit.getSide() == plan.support().getSide();
        }
        return ZenoUtil.rayBlock(plan.base(), this.reach(), rot[0], rot[1]) != null;
    }

    private void runPlan(Plan plan, long tick) {
        this.planKey = plan.crystal() != null ? plan.crystal() : plan.base();
        this.info = plan.victim().getName().getString();
        this.renderBase = plan.base() != null ? plan.base() : plan.crystal().getBlockPos().down();
        this.renderAt = System.currentTimeMillis();
        if (this.rotation.get() == Rotation.Visible) {
            RotationManager.turnNow(plan.aim(), this.turnSpeed.get());
        }
        boolean aimed = this.isAimed(plan);
        if (this.aimedTick != tick) {
            this.aimedTicks = aimed ? (this.aimedTick == tick - 1 ? Math.min(5, this.aimedTicks + 1) : 1) : 0;
            this.aimedTick = tick;
        }
        if (!aimed || this.aimedTicks < this.aimHold.get()) {
            this.info = this.rotation.get() == Rotation.Visible ? "Turning" : "Waiting for your crosshair";
            return;
        }
        if (plan.crystal() != null) {
            this.attack(plan, tick);
        } else if (plan.support() != null) {
            this.placeObsidianBase(plan, tick);
        } else {
            this.placeCrystal(plan, tick);
        }
    }

    private void attack(Plan plan, long tick) {
        EndCrystalEntity crystal = plan.crystal();
        mc.interactionManager.attackEntity(mc.player, crystal);
        mc.player.swingHand(Hand.MAIN_HAND);
        this.breakAfter = tick + delayTicks(this.breakDelayMin, this.breakDelayMax);
        this.pendingBreaks.put(crystal.getId(), tick + this.timeout());
        this.info = "Waiting for crystal removal";
        this.plan = null;
        this.aimedTicks = 0;
    }

    private void placeCrystal(Plan plan, long tick) {
        float[] rot = this.rotationNow();
        BlockHitResult hit = ZenoUtil.rayBlock(plan.base(), this.reach(), rot[0], rot[1]);
        int slot = this.crystalSlot();
        if (hit == null || slot == -1) {
            return;
        }
        ActionResult result = this.useOn(slot, hit);
        this.placeAfter = tick + delayTicks(this.placeDelayMin, this.placeDelayMax);
        if (result.isAccepted()) {
            this.pendingPlace = plan.base().toImmutable();
            this.pendingPlaceUntil = tick + this.timeout();
            this.obsidianWaitUntil = 0L;
            this.info = "Waiting for crystal spawn";
        } else {
            this.info = "Placement rejected, retrying";
        }
        this.plan = null;
        this.aimedTicks = 0;
    }

    private void placeObsidianBase(Plan plan, long tick) {
        float[] rot = this.rotationNow();
        BlockHitResult hit = ZenoUtil.rayBlock(plan.support().getBlockPos(), this.reach(), rot[0], rot[1]);
        int slot = this.slotFor(Items.OBSIDIAN);
        if (hit == null || hit.getSide() != plan.support().getSide() || slot == -1) {
            return;
        }
        ActionResult result = this.useOn(slot, hit);
        if (result.isAccepted()) {
            this.placeAfter = tick + Math.max(1, this.obsidianDelay.get());
            this.obsidianWaitUntil = tick + this.timeout();
            this.info = "Placed obsidian, crystal next";
        } else {
            this.placeAfter = tick + delayTicks(this.placeDelayMin, this.placeDelayMax);
            this.info = "Obsidian placement rejected, retrying";
        }
        this.plan = null;
        this.aimedTicks = 0;
    }

    // ------------------------------------------------------------------ items

    /** -2 = offhand, current slot if the main hand has it, a hotbar slot when Auto Switch is on, otherwise -1. */
    private int slotFor(Item item) {
        if (item == Items.END_CRYSTAL && mc.player.getOffHandStack().isOf(item)) {
            return -2;
        }
        int selected = mc.player.getInventory().getSelectedSlot();
        if (mc.player.getMainHandStack().isOf(item)) {
            return selected;
        }
        if (this.autoSwitch.get()) {
            return ZenoUtil.hotbarSlot(item);
        }
        return -1;
    }

    private int crystalSlot() {
        return this.slotFor(Items.END_CRYSTAL);
    }

    /** Uses the item of {@code slot} on the block for one interaction, then puts your slot back (like Zenoware). */
    private ActionResult useOn(int slot, BlockHitResult hit) {
        int previous = mc.player.getInventory().getSelectedSlot();
        boolean swap = slot >= 0 && slot != previous;
        try {
            if (swap) {
                mc.player.getInventory().setSelectedSlot(slot);
            }
            Hand hand = slot == -2 ? Hand.OFF_HAND : Hand.MAIN_HAND;
            ActionResult result = mc.interactionManager.interactBlock(mc.player, hand, hit);
            if (result.isAccepted()) {
                mc.player.swingHand(hand);
            }
            return result;
        } finally {
            if (swap) {
                mc.player.getInventory().setSelectedSlot(previous);
            }
        }
    }

    // ------------------------------------------------------------------ render

    @Override
    public void onRender(Render3D renderer) {
        if (!this.render.get() || this.renderBase == null) {
            return;
        }
        double age = (System.currentTimeMillis() - this.renderAt) / 1000.0;
        if (age >= 1.0) {
            this.renderBase = null;
            return;
        }
        double alpha = MathHelper.clamp(1.0 - age, 0.0, 1.0);
        double x = this.renderBase.getX();
        double y = this.renderBase.getY();
        double z = this.renderBase.getZ();
        renderer.box(x, y, z, x + 1.0, y + 1.0, z + 1.0, this.fill.get().scaleAlpha(alpha), this.outline.get().scaleAlpha(alpha), ShapeMode.Both);
    }
}
