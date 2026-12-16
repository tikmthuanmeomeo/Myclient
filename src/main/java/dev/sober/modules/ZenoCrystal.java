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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/**
 * Auto Crystal, rebuilt from Zenoware's AutoCrystal: picks the target that takes the most damage, breaks crystals
 * that can hurt it, places crystals on obsidian / bedrock (or places the obsidian first), pauses for eating,
 * weakness and kills, and turns the head with the shared silent rotation while your camera stays free.
 */
public class ZenoCrystal extends Module {
    private enum Rotation { Visible, Crosshair }

    private enum ObsidianMode { Best, Lethal, Damage }

    private record Candidate(BlockPos base, Vec3d hit, Direction face, LivingEntity target, double damage, double self, boolean lethal) {
        double value() {
            return this.damage - this.self * 0.5;
        }
    }

    private record Scored(LivingEntity target, double damage, double self, boolean lethal) {
        double value() {
            return this.damage - this.self * 0.5;
        }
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
    private final Setting<Boolean> swapBack;
    private final Setting<Integer> swapBackDelay;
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

    private final List<LivingEntity> targets = new ArrayList<>();
    private final Map<LivingEntity, Vec3d> motion = new HashMap<>();
    private final Map<Integer, Long> breakPending = new HashMap<>();
    private BlockPos placePending;
    private long placePendingAt;
    private long nextPlaceAt;
    private long nextBreakAt;
    private long obsidianAt;
    private long scanAfter;
    private long pausedUntil;
    private LivingEntity lastTarget;
    private int alignedTicks;
    private int restoreSlot = -1;
    private long restoreAt;
    private BlockPos renderBase;
    private long renderAt;
    private String info;

    public ZenoCrystal() {
        super("Auto Crystal", "Places and breaks end crystals by damage (Zenoware logic). The head turns, your camera stays free.", Category.COMBAT);
        this.group("Target");
        this.players = this.add(new BoolSetting("Players", "Target other survival players.", true));
        this.mobs = this.add(new BoolSetting("Mobs", "Also target hostile mobs.", false));
        this.targetRange = this.add(new DoubleSetting("Target Range", "Search distance for opponents.", 10.0, 2.0, 16.0));
        this.predictTicks = this.add(new IntSetting("Predict Ticks", "Score crystals against where a moving target will be after this many ticks.", 2, 0, 10));
        this.group("Damage");
        this.minDamage = this.add(new DoubleSetting("Min Damage", "Minimum damage to the target; a hit that kills or pops always counts.", 4.0, 0.0, 20.0));
        this.facePlaceHealth = this.add(new DoubleSetting("Face Place Health", "Once the target is at this health, crystals down to 1.5 HP count (0 = off).", 8.0, 0.0, 36.0));
        this.antiSelf = this.add(new BoolSetting("Anti Self", "Reject crystals that hurt you too much.", true));
        this.maxSelfDamage = this.add(new DoubleSetting("Max Self Damage", "Maximum damage to you.", 6.0, 0.0, 20.0));
        this.group("Place / Break");
        this.place = this.add(new BoolSetting("Place", "Place crystals on obsidian or bedrock.", true));
        this.breakCrystals = this.add(new BoolSetting("Break", "Break crystals that can hurt a target.", true));
        this.placeRange = this.add(new DoubleSetting("Place Range", "Placement reach.", 4.5, 2.0, 6.0));
        this.breakRange = this.add(new DoubleSetting("Break Range", "Attack reach.", 4.5, 2.0, 6.0));
        this.placeDelayMin = this.add(new IntSetting("Place Delay Min", "Random delay between placements, lower end (ms).", 50, 0, 500));
        this.placeDelayMax = this.add(new IntSetting("Place Delay Max", "Random delay between placements, upper end (ms).", 100, 0, 500));
        this.breakDelayMin = this.add(new IntSetting("Break Delay Min", "Random delay between attacks, lower end (ms).", 50, 0, 500));
        this.breakDelayMax = this.add(new IntSetting("Break Delay Max", "Random delay between attacks, upper end (ms).", 100, 0, 500));
        this.responseTimeout = this.add(new IntSetting("Response Timeout", "Ticks to wait for the server before retrying.", 10, 2, 40));
        this.group("Obsidian");
        this.placeObsidian = this.add(new BoolSetting("Place Obsidian", "Place an obsidian base first when no base is good enough.", true));
        this.obsidianMode = this.add(new EnumSetting<ObsidianMode>("Obsidian Mode", "Best: when none qualifies or it adds Obsidian Gain. Lethal: only where the crystal kills or pops. Damage: only when no base qualifies.", ObsidianMode.Best)).visible(() -> this.placeObsidian.get());
        this.obsidianGain = this.add(new DoubleSetting("Obsidian Gain", "Extra damage a new obsidian base must add over the best existing base.", 3.0, 0.0, 20.0));
        this.obsidianDelay = this.add(new IntSetting("Obsidian Delay", "Ticks after placing obsidian before the crystal goes on it.", 1, 0, 10));
        this.group("Rotation");
        this.rotation = this.add(new EnumSetting<Rotation>("Rotation", "Visible: the head turns (others see it), your camera stays free. Crosshair: only acts when your own aim is already there.", Rotation.Visible));
        this.turnSpeed = this.add(new IntSetting("Turn Speed", "Maximum turn in degrees per tick.", 45, 5, 180)).visible(() -> this.rotation.get() == Rotation.Visible);
        this.aimHold = this.add(new IntSetting("Aim Hold", "Aligned ticks in a row before acting.", 1, 1, 5));
        this.group("Misc");
        this.autoSwitch = this.add(new BoolSetting("Auto Switch", "Use hotbar crystals / obsidian.", true));
        this.swapBack = this.add(new BoolSetting("Swap Back", "Restore your slot afterwards.", true));
        this.swapBackDelay = this.add(new IntSetting("Swap Back Delay", "Wait this long (ms) after the last action before swapping back.", 100, 0, 500));
        this.pauseUsingItem = this.add(new BoolSetting("Pause Using Item", "Pause while eating or using an item.", true));
        this.pauseWeakness = this.add(new BoolSetting("Pause Weakness", "Pause while Weakness stops crystal attacks.", true));
        this.pauseOnKill = this.add(new BoolSetting("Pause On Kill", "Stop after a nearby opponent dies so their drops survive.", false));
        this.killPause = this.add(new IntSetting("Kill Pause", "Seconds to stay paused after a kill.", 10, 1, 60)).visible(() -> this.pauseOnKill.get());
        this.workCrystal = this.add(new BoolSetting("Work with Crystal", "Run while holding an end crystal.", true));
        this.workSword = this.add(new BoolSetting("Work with Sword", "Run while holding a sword.", true));
        this.workTotem = this.add(new BoolSetting("Work with Totem", "Run while holding a totem.", true));
        this.workFist = this.add(new BoolSetting("Work with Fist", "Run with an empty main hand.", true));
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
        this.restoreSwapNow();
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
        this.targets.clear();
        this.motion.clear();
        this.breakPending.clear();
        this.placePending = null;
        this.nextPlaceAt = 0L;
        this.nextBreakAt = 0L;
        this.obsidianAt = 0L;
        this.scanAfter = 0L;
        this.pausedUntil = 0L;
        this.lastTarget = null;
        this.alignedTicks = 0;
        this.restoreSlot = -1;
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
            RotationManager.release();
            return;
        }
        long now = System.currentTimeMillis();
        this.maintainSwapBack(now);
        if (!this.canAct(now)) {
            RotationManager.release();
            return;
        }
        this.refreshTargets();
        if (this.targets.isEmpty()) {
            this.info = "No target";
            RotationManager.release();
            return;
        }
        this.expirePending(now);
        boolean acted = this.runBreak(now);
        if (!acted) {
            acted = this.runPlace(now);
        }
        if (!acted) {
            RotationManager.release();
        }
    }

    private boolean canAct(long now) {
        if (now < this.pausedUntil) {
            this.info = "Paused";
            return false;
        }
        if (mc.currentScreen != null) {
            return false;
        }
        if (this.pauseUsingItem.get() && mc.player.isUsingItem()) {
            this.info = "Using item";
            return false;
        }
        if (this.pauseWeakness.get() && mc.player.hasStatusEffect(StatusEffects.WEAKNESS) && !this.holdingWeapon()) {
            this.info = "Weakness";
            return false;
        }
        if (this.restoreSlot == -1 && !this.heldAllowed()) {
            this.info = "Wrong item in hand";
            return false;
        }
        return true;
    }

    private boolean holdingWeapon() {
        ItemStack stack = mc.player.getMainHandStack();
        return stack.isIn(ItemTags.SWORDS) || stack.isIn(ItemTags.AXES) || stack.isIn(ItemTags.PICKAXES);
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

    private void refreshTargets() {
        this.targets.clear();
        this.motion.clear();
        this.targets.addAll(ZenoUtil.targets(d(this.targetRange), this.players.get(), this.mobs.get(), 4));
        if (this.lastTarget != null && !this.lastTarget.isAlive() && this.pauseOnKill.get()
            && mc.player.distanceTo(this.lastTarget) <= d(this.targetRange) * 1.5) {
            this.pausedUntil = System.currentTimeMillis() + this.killPause.get() * 1000L;
        }
        this.lastTarget = this.targets.isEmpty() ? null : this.targets.get(0);
    }

    private void expirePending(long now) {
        long timeoutMs = this.responseTimeout.get() * 50L;
        this.breakPending.values().removeIf(t -> now - t > timeoutMs);
        if (this.placePending != null && now - this.placePendingAt > timeoutMs) {
            this.placePending = null;
        }
    }

    // ------------------------------------------------------------------ target damage

    private Box boundsFor(LivingEntity entity) {
        Vec3d shift = this.motion.computeIfAbsent(entity, e -> {
            int ticks = this.predictTicks.get();
            if (ticks <= 0) {
                return Vec3d.ZERO;
            }
            Vec3d delta = new Vec3d(e.getX() - e.lastX, 0.0, e.getZ() - e.lastZ);
            if (delta.lengthSquared() < 1.0E-6 || delta.lengthSquared() > 1.0) {
                return Vec3d.ZERO;
            }
            Vec3d moved = delta.multiply(ticks);
            return mc.world.isSpaceEmpty(e, e.getBoundingBox().offset(moved)) ? moved : Vec3d.ZERO;
        });
        return entity.getBoundingBox().offset(shift);
    }

    private double neededDamage(LivingEntity entity) {
        double health = ExplosionMath.health(entity);
        double min = d(this.minDamage);
        double face = d(this.facePlaceHealth);
        if (face > 0.0 && health <= face) {
            min = Math.min(min, 1.5);
        }
        return Math.min(min, health);
    }

    /** Best target for an explosion at {@code explosion}, or null when it is not worth it / too dangerous. */
    private Scored score(Vec3d explosion) {
        List<LivingEntity> eligible = null;
        for (LivingEntity target : this.targets) {
            if (ExplosionMath.rawBound(explosion, this.boundsFor(target), ExplosionMath.CRYSTAL) >= this.neededDamage(target)) {
                if (eligible == null) {
                    eligible = new ArrayList<>(2);
                }
                eligible.add(target);
            }
        }
        if (eligible == null) {
            return null;
        }
        double self = ExplosionMath.damage(explosion, mc.player, mc.player.getBoundingBox(), ExplosionMath.CRYSTAL);
        if (this.antiSelf.get() && (self >= ExplosionMath.health(mc.player) || self > d(this.maxSelfDamage))) {
            return null;
        }
        Scored best = null;
        for (LivingEntity target : eligible) {
            double need = this.neededDamage(target);
            double damage = ExplosionMath.damage(explosion, target, this.boundsFor(target), ExplosionMath.CRYSTAL);
            if (damage < need || damage <= 0.0) {
                continue;
            }
            Scored candidate = new Scored(target, damage, self, damage >= ExplosionMath.health(target));
            if (best == null || candidate.value() > best.value()) {
                best = candidate;
            }
        }
        return best;
    }

    // ------------------------------------------------------------------ break

    private boolean runBreak(long now) {
        if (!this.breakCrystals.get() || now < this.nextBreakAt) {
            return false;
        }
        Vec3d eye = mc.player.getEyePos();
        EndCrystalEntity best = null;
        Scored bestScore = null;
        Vec3d bestPoint = null;
        for (Entity entity : mc.world.getEntities()) {
            if (!(entity instanceof EndCrystalEntity crystal) || crystal.isRemoved() || !crystal.isAlive() || this.breakPending.containsKey(crystal.getId())) {
                continue;
            }
            Box box = crystal.getBoundingBox();
            double reachSq = (d(this.breakRange) + 1.5) * (d(this.breakRange) + 1.5);
            if (eye.squaredDistanceTo(box.getCenter()) > reachSq) {
                continue;
            }
            Vec3d point = this.visiblePoint(eye, box);
            if (point == null || eye.distanceTo(point) > d(this.breakRange)) {
                continue;
            }
            Scored scored = this.score(crystal.getEntityPos());
            if (scored != null && (bestScore == null || scored.value() > bestScore.value())) {
                best = crystal;
                bestScore = scored;
                bestPoint = point;
            }
        }
        if (best == null) {
            return false;
        }
        this.info = bestScore.target().getName().getString();
        if (!this.alignTo(bestPoint)) {
            return true;
        }
        mc.interactionManager.attackEntity(mc.player, best);
        mc.player.swingHand(Hand.MAIN_HAND);
        this.breakPending.put(best.getId(), now);
        this.nextBreakAt = now + ZenoUtil.randomDelay(this.breakDelayMin.get(), this.breakDelayMax.get());
        this.renderBase = best.getBlockPos().down();
        this.renderAt = now;
        return true;
    }

    /** A point of the box we can see (center, then top, then bottom), or null. */
    private Vec3d visiblePoint(Vec3d eye, Box box) {
        Vec3d center = box.getCenter();
        if (ZenoUtil.canSee(eye, center, null)) {
            return center;
        }
        Vec3d top = new Vec3d(center.x, box.maxY - 0.1, center.z);
        if (ZenoUtil.canSee(eye, top, null)) {
            return top;
        }
        Vec3d low = new Vec3d(center.x, box.minY + 0.1, center.z);
        return ZenoUtil.canSee(eye, low, null) ? low : null;
    }

    // ------------------------------------------------------------------ place

    private static boolean isBase(BlockPos pos) {
        BlockState state = mc.world.getBlockState(pos);
        return state.isOf(Blocks.OBSIDIAN) || state.isOf(Blocks.BEDROCK);
    }

    /** Entities that can block a crystal / obsidian spot, gathered once per scan. */
    private final List<Entity> blockers = new ArrayList<>();

    private void gatherBlockers() {
        this.blockers.clear();
        Vec3d at = mc.player.getEntityPos();
        for (Entity entity : mc.world.getEntities()) {
            if (entity == null || entity.isRemoved() || !entity.isAlive() || entity instanceof EndCrystalEntity) {
                continue;
            }
            if (entity.squaredDistanceTo(at) <= 20.0 * 20.0) {
                this.blockers.add(entity);
            }
        }
    }

    private boolean spaceFree(BlockPos base) {
        BlockPos space = base.up();
        BlockState state = mc.world.getBlockState(space);
        boolean clear = state.isAir() || state.isOf(Blocks.FIRE);
        if (!clear || !state.getFluidState().isEmpty()) {
            return false;
        }
        Box collision = new Box(space).withMaxY(space.getY() + 2);
        for (Entity entity : this.blockers) {
            if (entity.getBoundingBox().intersects(collision)) {
                return false;
            }
        }
        return true;
    }

    /** The face of {@code base} to click for a crystal: the top first, then the sides; visible and within reach. */
    private Candidate faceFor(BlockPos base, Scored scored) {
        Vec3d eye = mc.player.getEyePos();
        double reach = d(this.placeRange);
        Direction[] order = {Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST};
        for (Direction face : order) {
            Vec3d hit = Vec3d.ofCenter(base).offset(face, 0.5);
            if (eye.distanceTo(hit) > reach || !ZenoUtil.canSee(eye, hit, base)) {
                continue;
            }
            return new Candidate(base, hit, face, scored.target(), scored.damage(), scored.self(), scored.lethal());
        }
        return null;
    }

    private boolean runPlace(long now) {
        if (!this.place.get() || now < this.nextPlaceAt || now < this.scanAfter) {
            return false;
        }
        this.gatherBlockers();
        boolean haveObsidian = this.placeObsidian.get() && now >= this.obsidianAt
            && (this.autoSwitch.get() ? ZenoUtil.hotbarSlot(Items.OBSIDIAN) != -1 : mc.player.getMainHandStack().isOf(Items.OBSIDIAN));
        double reach = d(this.placeRange);
        Vec3d eye = mc.player.getEyePos();
        Candidate best = null;
        Candidate bestObsidian = null;
        List<BlockPos> airSpots = new ArrayList<>();
        LivingEntity anchorTarget = this.targets.get(0);
        BlockPos center = anchorTarget.getBlockPos();
        BlockPos.Mutable scan = new BlockPos.Mutable();
        for (int dx = -4; dx <= 4; ++dx) {
            for (int dy = -3; dy <= 2; ++dy) {
                for (int dz = -4; dz <= 4; ++dz) {
                    scan.set(center.getX() + dx, center.getY() + dy, center.getZ() + dz);
                    if (eye.squaredDistanceTo(scan.getX() + 0.5, scan.getY() + 1.0, scan.getZ() + 0.5) > (reach + 1.0) * (reach + 1.0)) {
                        continue;
                    }
                    BlockPos base = scan.toImmutable();
                    if (base.equals(this.placePending)) {
                        continue;
                    }
                    if (isBase(base)) {
                        if (!spaceFree(base)) {
                            continue;
                        }
                        Scored scored = this.score(Vec3d.ofCenter(base, 1.0));
                        if (scored == null) {
                            continue;
                        }
                        Candidate candidate = this.faceFor(base, scored);
                        if (candidate != null && (best == null || candidate.value() > best.value())) {
                            best = candidate;
                        }
                    } else if (haveObsidian && this.obsidianSpot(base)) {
                        airSpots.add(base);
                    }
                }
            }
        }
        if (haveObsidian && !airSpots.isEmpty()) {
            airSpots.sort(java.util.Comparator.comparingDouble(b -> -this.cheapBound(b)));
            if (airSpots.size() > 8) {
                airSpots = new ArrayList<>(airSpots.subList(0, 8));
            }
            for (BlockPos base : airSpots) {
                Scored scored = this.score(Vec3d.ofCenter(base, 1.0));
                if (scored == null) {
                    continue;
                }
                BlockHitResult support = ZenoUtil.findPlaceHit(base, reach);
                if (support == null) {
                    continue;
                }
                Candidate candidate = new Candidate(base, support.getPos(), support.getSide(), scored.target(), scored.damage(), scored.self(), scored.lethal());
                if (bestObsidian == null || candidate.value() > bestObsidian.value()) {
                    bestObsidian = candidate;
                }
            }
        }
        boolean useObsidian = bestObsidian != null && this.allowObsidian(best, bestObsidian);
        if (useObsidian) {
            return this.placeObsidianAt(bestObsidian, now);
        }
        if (best == null) {
            if (this.info == null || !this.info.startsWith("Paused")) {
                this.info = "No crystal spot";
            }
            this.scanAfter = now + 100L;
            return false;
        }
        return this.placeCrystalAt(best, now);
    }

    /** Best raw damage bound over all targets for a crystal above {@code base}; used to rank obsidian spots cheaply. */
    private double cheapBound(BlockPos base) {
        double best = 0.0;
        Vec3d at = Vec3d.ofCenter(base, 1.0);
        for (LivingEntity target : this.targets) {
            best = Math.max(best, ExplosionMath.rawBound(at, this.boundsFor(target), ExplosionMath.CRYSTAL));
        }
        return best;
    }

    private boolean obsidianSpot(BlockPos base) {
        BlockState state = mc.world.getBlockState(base);
        if (!state.isAir() && !state.isReplaceable()) {
            return false;
        }
        if (!state.getFluidState().isEmpty()) {
            return false;
        }
        if (!spaceFree(base)) {
            return false;
        }
        Box box = new Box(base);
        for (Entity entity : this.blockers) {
            if (entity.getBoundingBox().intersects(box)) {
                return false;
            }
        }
        return true;
    }

    private boolean allowObsidian(Candidate existing, Candidate obsidian) {
        if (this.autoSwitch.get() ? ZenoUtil.hotbarSlot(Items.OBSIDIAN) == -1 : !mc.player.getMainHandStack().isOf(Items.OBSIDIAN)) {
            return false;
        }
        return switch (this.obsidianMode.get()) {
            case Lethal -> obsidian.lethal();
            case Damage -> existing == null;
            default -> existing == null || obsidian.lethal() && !existing.lethal() || obsidian.damage() >= existing.damage() + d(this.obsidianGain);
        };
    }

    private boolean placeObsidianAt(Candidate candidate, long now) {
        this.info = "Obsidian";
        BlockHitResult support = ZenoUtil.findPlaceHit(candidate.base(), d(this.placeRange));
        if (support == null || !this.alignTo(support.getPos())) {
            return true;
        }
        int slot = ZenoUtil.hotbarSlot(Items.OBSIDIAN);
        boolean holding = mc.player.getMainHandStack().isOf(Items.OBSIDIAN);
        if (!holding) {
            if (!this.autoSwitch.get() || slot == -1) {
                return false;
            }
            this.swapTo(slot);
        }
        ZenoUtil.use(Hand.MAIN_HAND, support);
        this.nextPlaceAt = now + ZenoUtil.randomDelay(this.placeDelayMin.get(), this.placeDelayMax.get());
        this.obsidianAt = now + this.obsidianDelay.get() * 50L;
        this.renderBase = candidate.base();
        this.renderAt = now;
        this.touchSwap(now);
        return true;
    }

    private boolean placeCrystalAt(Candidate candidate, long now) {
        this.info = candidate.target().getName().getString();
        if (!this.alignTo(candidate.hit())) {
            return true;
        }
        boolean offhand = mc.player.getOffHandStack().isOf(Items.END_CRYSTAL);
        boolean holding = offhand || mc.player.getMainHandStack().isOf(Items.END_CRYSTAL);
        if (!holding) {
            int slot = ZenoUtil.hotbarSlot(Items.END_CRYSTAL);
            if (!this.autoSwitch.get() || slot == -1) {
                this.info = "No crystals";
                return false;
            }
            this.swapTo(slot);
        }
        BlockHitResult result = new BlockHitResult(candidate.hit(), candidate.face(), candidate.base(), false);
        ZenoUtil.use(offhand ? Hand.OFF_HAND : Hand.MAIN_HAND, result);
        this.placePending = candidate.base();
        this.placePendingAt = now;
        this.nextPlaceAt = now + ZenoUtil.randomDelay(this.placeDelayMin.get(), this.placeDelayMax.get());
        this.renderBase = candidate.base();
        this.renderAt = now;
        this.touchSwap(now);
        return true;
    }

    // ------------------------------------------------------------------ rotation + swaps

    /** Turns toward the point; true once the rotation is there for Aim Hold ticks in a row (or in Crosshair mode when your aim is). */
    private boolean alignTo(Vec3d point) {
        boolean ok;
        if (this.rotation.get() == Rotation.Visible) {
            RotationManager.aim(point, this.turnSpeed.get());
            ok = RotationManager.aligned(point, 4.0);
        } else {
            ok = RotationManager.cameraAligned(point, 6.0);
        }
        this.alignedTicks = ok ? this.alignedTicks + 1 : 0;
        return ok && this.alignedTicks >= this.aimHold.get();
    }

    private void swapTo(int slot) {
        if (this.swapBack.get() && this.restoreSlot == -1) {
            this.restoreSlot = mc.player.getInventory().getSelectedSlot();
        }
        ZenoUtil.selectSlot(slot);
    }

    private void touchSwap(long now) {
        this.restoreAt = now + this.swapBackDelay.get();
    }

    private void maintainSwapBack(long now) {
        if (this.restoreSlot != -1 && now >= this.restoreAt) {
            this.restoreSwapNow();
        }
    }

    private void restoreSwapNow() {
        if (this.restoreSlot != -1 && mc.player != null && mc.getNetworkHandler() != null) {
            ZenoUtil.selectSlot(this.restoreSlot);
        }
        this.restoreSlot = -1;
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
