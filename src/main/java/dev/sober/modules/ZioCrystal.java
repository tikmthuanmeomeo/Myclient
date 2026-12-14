package dev.sober.modules;

import dev.sober.config.FriendStore;
import dev.sober.mixin.SpeedMineSequenceAccessor;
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
import java.util.concurrent.ThreadLocalRandom;
import java.util.Map;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.component.type.ItemEnchantmentsComponent;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.HandSwingC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractBlockC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractEntityC2SPacket;
import net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket;
import net.minecraft.network.packet.s2c.play.EntitySpawnS2CPacket;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Difficulty;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.explosion.Explosion;

/**
 * Auto Crystal ported from zio 2.4.4: same target/placement/break decision logic
 * (damage policy, lethality, face place, instant break on spawn, sequential place,
 * extrapolated target boxes), rebuilt on the Sober module API.
 */
public class ZioCrystal extends Module {
    private enum Instant { Always, Strict, None }

    private enum Swap { None, Normal, Silent }

    private enum Kind { None, Raytrace, Obsidian }

    private enum Weak { None, Normal, Silent }


    private enum Lethality {
        None(false), Intersection(false), Pop(true), Kill(true);
        final boolean lethal;
        Lethality(boolean lethal) { this.lethal = lethal; }
        boolean isKill() { return this == Kill; }
    }

    private record Placement(BlockPos base, LivingEntity target, double damage, Kind kind) {}

    private record TargetDamage(LivingEntity target, double damage, Lethality lethality) {}

    // sections (click to expand)
    private final Setting<Boolean> secPlace;
    private final Setting<Boolean> secBreak;
    private final Setting<Boolean> secFace;
    private final Setting<Boolean> secBase;
    private final Setting<Boolean> secRotate;
    private final Setting<Boolean> secPrediction;
    private final Setting<Boolean> secTargeting;
    private final Setting<Boolean> secMisc;
    private final Setting<Boolean> secRender;
    // place
    private final Setting<Boolean> place;
    private final Setting<Integer> placeDelay;
    private final Setting<Integer> placeRange;
    private final Setting<Integer> placeWallRange;
    private final Setting<Integer> minDamage;
    private final Setting<Integer> maxSelfDamage;
    private final Setting<Integer> damageRatio;
    private final Setting<Boolean> oneTwelve;
    private final Setting<Boolean> lowerHitBox;
    private final Setting<Boolean> sequential;
    // break
    private final Setting<Boolean> breakCrystals;
    private final Setting<Integer> breakDelay;
    private final Setting<Integer> breakRange;
    private final Setting<Integer> breakWallRange;
    private final Setting<Integer> minBreakDamage;
    private final Setting<Integer> maxBreakSelfDamage;
    private final Setting<Boolean> antiSuicide;
    private final Setting<Instant> instant;
    private final Setting<Integer> ticksExisted;
    private final Setting<Weak> weakness;
    // face place
    private final Setting<Boolean> facePlace;
    private final Setting<Integer> facePlaceHealth;
    private final Setting<Integer> facePlaceArmor;
    private final Setting<Boolean> facePlaceShield;
    // base place
    private final Setting<Boolean> basePlace;
    private final Setting<Integer> basePlaceDelay;
    private final Setting<Boolean> basePlaceAir;
    // rotate
    private final Setting<Boolean> rotate;
    private final Setting<Integer> aimSpeed;
    private final Setting<Integer> aimEase;
    private final Setting<Integer> holdRotation;
    private final Setting<Integer> aimTolerance;
    // prediction
    private final Setting<Boolean> extrapolation;
    private final Setting<Integer> extrapolationTicks;
    // targeting
    private final Setting<Integer> targetRange;
    private final Setting<Integer> crystalRange;
    private final Setting<Boolean> ignoreNakeds;
    private final Setting<Boolean> assumeBestArmor;
    // misc
    private final Setting<Swap> autoSwap;
    private final Setting<Boolean> swapBack;
    private final Setting<Boolean> pauseEating;
    // render
    private final Setting<Boolean> render;
    private final Setting<Color> fill;
    private final Setting<Color> outline;
    private final Setting<Integer> fadeTime;

    private LivingEntity target;
    private final List<PlayerEntity> targets = new ArrayList<>();
    private Placement placement;
    private Vec3d eye;
    private BlockPos lastPlacedBase;
    private BlockPos lastAttackedBase;
    private BlockPos previousPlacement = BlockPos.ORIGIN;
    private long placeAt;
    private long breakAt;
    private long lastRenderAt;
    private BlockPos renderBase;
    private int swapRestoreSlot = -1;
    private long basePlaceAt;
    private boolean obsidianReady;
    private Vec3d aimPoint;
    private Vec3d holdAim;
    private long holdUntil;
    private boolean breakChosen;
    private boolean silentActive;
    private float silentYaw;
    private float silentPitch;
    private float prevSilentYaw;
    private float prevSilentPitch;
    private float silentBodyYaw;
    private int silentSlot = -1;
    private final Map<Integer, Long> attacked = new HashMap<>();
    private String info;
    private final BlockPos.Mutable scan = new BlockPos.Mutable();

    public ZioCrystal() {
        super("Auto Crystal", "Places and breaks end crystals by damage (zio logic). Click a section to open its options.", Category.COMBAT);
        this.group("Place");
        this.secPlace = this.add(new BoolSetting("Place Options", "Show the place options.", false));
        this.place = this.add(new BoolSetting("Place", "Place crystals.", true)).visible(() -> this.secPlace.get());
        this.placeDelay = this.add(new IntSetting("Place Delay", "Delay between placements in ms.", 0, 0, 1000)).visible(() -> this.secPlace.get());
        this.placeRange = this.add(new DoubleSetting("Place Range", "Max place range.", 6.0, 0.0, 6.0)).visible(() -> this.secPlace.get());
        this.placeWallRange = this.add(new DoubleSetting("Place Wall Range", "Max place range through walls.", 6.0, 0.0, 6.0)).visible(() -> this.secPlace.get());
        this.minDamage = this.add(new DoubleSetting("Min Damage", "Min damage to the target to place (20.1 = lethal only).", 6.0, 0.1, 20.1)).visible(() -> this.secPlace.get());
        this.maxSelfDamage = this.add(new DoubleSetting("Max Self Damage", "Max damage to you when placing.", 12.0, 0.0, 20.0)).visible(() -> this.secPlace.get());
        this.damageRatio = this.add(new DoubleSetting("Damage Ratio", "Min target damage / self damage ratio.", 1.0, 0.5, 2.0)).visible(() -> this.secPlace.get());
        this.oneTwelve = this.add(new BoolSetting("1.12", "Require two blocks of air above the base.", false)).visible(() -> this.secPlace.get());
        this.lowerHitBox = this.add(new BoolSetting("Lower HitBox", "Use a shorter crystal hitbox for placement checks.", false)).visible(() -> this.secPlace.get());
        this.sequential = this.add(new BoolSetting("Sequential", "Place again right after an instant break.", true)).visible(() -> this.secPlace.get());
        this.group("Break");
        this.secBreak = this.add(new BoolSetting("Break Options", "Show the break options.", false));
        this.breakCrystals = this.add(new BoolSetting("Break", "Break crystals.", true)).visible(() -> this.secBreak.get());
        this.breakDelay = this.add(new IntSetting("Break Delay", "Delay between hits in ms.", 0, 0, 1000)).visible(() -> this.secBreak.get());
        this.breakRange = this.add(new DoubleSetting("Break Range", "Max break range.", 6.0, 0.0, 6.0)).visible(() -> this.secBreak.get());
        this.breakWallRange = this.add(new DoubleSetting("Break Wall Range", "Max break range through walls.", 6.0, 0.0, 6.0)).visible(() -> this.secBreak.get());
        this.minBreakDamage = this.add(new DoubleSetting("Min Break Damage", "Min damage to the target to break.", 3.0, 0.1, 20.0)).visible(() -> this.secBreak.get());
        this.maxBreakSelfDamage = this.add(new DoubleSetting("Max Break Self Damage", "Max damage to you when breaking.", 8.0, 0.0, 20.0)).visible(() -> this.secBreak.get());
        this.antiSuicide = this.add(new BoolSetting("Anti Suicide", "Never hit a crystal that would kill you.", true)).visible(() -> this.secBreak.get());
        this.instant = this.add(new EnumSetting<Instant>("Instant", "Hit the crystal the moment its spawn packet arrives.", Instant.Always)).visible(() -> this.secBreak.get());
        this.ticksExisted = this.add(new IntSetting("Ticks Existed", "Min crystal age in ticks before hitting.", 2, 0, 40)).visible(() -> this.secBreak.get());
        this.weakness = this.add(new EnumSetting<Weak>("Weakness", "With the Weakness effect, hit the crystal with a sword/axe/pickaxe from the hotbar.", Weak.None)).visible(() -> this.secBreak.get());
        this.group("Face Place");
        this.secFace = this.add(new BoolSetting("Face Place Options", "Show the face place options.", false));
        this.facePlace = this.add(new BoolSetting("Face Place", "Lower the min damage in low health / armor situations.", false)).visible(() -> this.secFace.get());
        this.facePlaceHealth = this.add(new DoubleSetting("Face Place Health", "Target health to start face placing.", 4.0, 0.0, 36.0)).visible(() -> this.secFace.get() && this.facePlace.get());
        this.facePlaceArmor = this.add(new IntSetting("Face Place Armor %", "Lowest armor durability % to start face placing.", 10, 0, 100)).visible(() -> this.secFace.get() && this.facePlace.get());
        this.facePlaceShield = this.add(new BoolSetting("ShieldBreaker", "Face place targets that are blocking with a shield.", false)).visible(() -> this.secFace.get() && this.facePlace.get());
        this.group("Base Place");
        this.secBase = this.add(new BoolSetting("Base Place Options", "Show the base place options.", false));
        this.basePlace = this.add(new BoolSetting("BasePlace", "Place an obsidian base first where there is none.", false)).visible(() -> this.secBase.get());
        this.basePlaceDelay = this.add(new IntSetting("Base Delay", "Delay between obsidian placements in ms.", 500, 0, 1000)).visible(() -> this.secBase.get() && this.basePlace.get());
        this.basePlaceAir = this.add(new BoolSetting("Air", "Also try to place the obsidian with no support block.", false)).visible(() -> this.secBase.get() && this.basePlace.get());
        this.group("Rotate");
        this.secRotate = this.add(new BoolSetting("Rotate Options", "Show the rotate options.", false));
        this.rotate = this.add(new BoolSetting("Rotate", "Silent rotation like the old Crystal Aura: turn tick by tick toward the block / crystal, only place or hit once aimed.", true)).visible(() -> this.secRotate.get());
        this.aimSpeed = this.add(new IntSetting("Aim Speed", "Max turn per tick in degrees (pitch turns at 60% of this).", 100, 10, 180)).visible(() -> this.secRotate.get() && this.rotate.get());
        this.aimEase = this.add(new IntSetting("Aim Ease", "How much of the remaining angle is turned each tick (x10%). Lower is softer near the target.", 6, 1, 10)).visible(() -> this.secRotate.get() && this.rotate.get());
        this.holdRotation = this.add(new IntSetting("Hold Rotation", "Keep looking at the last spot for this long (ms) when there is nothing to do.", 1500, 200, 5000)).visible(() -> this.secRotate.get() && this.rotate.get());
        this.aimTolerance = this.add(new IntSetting("Aim Tolerance", "Place / hit only when the server rotation is within this many degrees of the target.", 4, 1, 20)).visible(() -> this.secRotate.get() && this.rotate.get());
        this.group("Prediction");
        this.secPrediction = this.add(new BoolSetting("Prediction Options", "Show the prediction options.", false));
        this.extrapolation = this.add(new BoolSetting("Extrapolation", "Predict where the target will be.", true)).visible(() -> this.secPrediction.get());
        this.extrapolationTicks = this.add(new IntSetting("Extrapolation Ticks", "How many ticks ahead to predict.", 4, 1, 8)).visible(() -> this.secPrediction.get() && this.extrapolation.get());
        this.group("Targeting");
        this.secTargeting = this.add(new BoolSetting("Targeting Options", "Show the targeting options.", false));
        this.targetRange = this.add(new DoubleSetting("Target Range", "Max distance to a target.", 12.0, 1.0, 16.0)).visible(() -> this.secTargeting.get());
        this.crystalRange = this.add(new DoubleSetting("Crystal Range", "Max distance from the target to a crystal.", 8.0, 0.1, 12.0)).visible(() -> this.secTargeting.get());
        this.ignoreNakeds = this.add(new BoolSetting("Ignore Nakeds", "Skip targets with no armor.", false)).visible(() -> this.secTargeting.get());
        this.assumeBestArmor = this.add(new BoolSetting("Assume Best Armor", "Assume targets wear full protection armor.", false)).visible(() -> this.secTargeting.get());
        this.group("Misc");
        this.secMisc = this.add(new BoolSetting("Misc Options", "Show the misc options.", false));
        this.autoSwap = this.add(new EnumSetting<Swap>("Auto Swap", "Swap to crystals in the hotbar.", Swap.None)).visible(() -> this.secMisc.get());
        this.swapBack = this.add(new BoolSetting("Swap Back", "Go back to the previous slot after placing.", true)).visible(() -> this.secMisc.get() && this.autoSwap.get() == Swap.Normal);
        this.pauseEating = this.add(new BoolSetting("Pause Eating", "Pause while using an item.", false)).visible(() -> this.secMisc.get());
        this.group("Render");
        this.secRender = this.add(new BoolSetting("Render Options", "Show the render options.", false));
        this.render = this.add(new BoolSetting("Render", "Draw the placed block.", true)).visible(() -> this.secRender.get());
        this.fill = this.add(new ColorSetting("Fill", "Fill color.", new Color(66, 135, 245, 40))).visible(() -> this.secRender.get() && this.render.get());
        this.outline = this.add(new ColorSetting("Outline", "Outline color.", new Color(66, 135, 245, 200))).visible(() -> this.secRender.get() && this.render.get());
        this.fadeTime = this.add(new DoubleSetting("Fade Time", "Fade out time in seconds.", 1.0, 0.1, 1.5)).visible(() -> this.secRender.get() && this.render.get());
    }

    // ------------------------------------------------------------------ lifecycle

    @Override
    public void onEnable() {
        this.resetState();
    }

    @Override
    public void onDisable() {
        this.restoreSwap();
        this.resetState();
    }

    @Override
    public void onGameLeft() {
        this.resetState();
    }

    @Override
    public String getInfoString() {
        return this.info;
    }

    private void resetState() {
        this.target = null;
        this.targets.clear();
        this.placement = null;
        this.eye = null;
        this.lastPlacedBase = null;
        this.lastAttackedBase = null;
        this.renderBase = null;
        this.swapRestoreSlot = -1;
        this.silentSlot = -1;
        this.attacked.clear();
        this.aimPoint = null;
        this.holdAim = null;
        this.silentActive = false;
        this.info = null;
    }

    // ------------------------------------------------------------------ tick

    @Override
    public void onTick() {
        if (mc.player == null || mc.world == null || mc.interactionManager == null || mc.getNetworkHandler() == null) {
            this.aimPoint = null;
            this.silentActive = false;
            return;
        }
        this.aimPoint = null;
        this.breakChosen = false;
        this.runTick();
        this.stepRotation();
    }

    private void runTick() {
        if (this.pauseEating.get() && mc.player.isUsingItem()) {
            return;
        }
        this.eye = mc.player.getEyePos();
        this.refreshTargets();
        if (this.target == null) {
            this.placement = null;
            this.restoreSwap();
            this.info = null;
            return;
        }
        this.placement = this.place.get() ? this.calculatePlacement() : null;
        if (this.placement != null) {
            this.target = this.placement.target();
        }
        this.info = this.target.getName().getString();
        this.runBreakCycle();
        this.runPlacementCycle();
        long now = System.currentTimeMillis();
        if (this.attacked.size() > 64) {
            this.attacked.values().removeIf(t -> now - t > 2000L);
        }
    }

    private void refreshTargets() {
        this.targets.clear();
        for (PlayerEntity player : mc.world.getPlayers()) {
            if (!this.isInvalidTarget(player)) {
                this.targets.add(player);
            }
        }
        if (this.target != null && this.isInvalidTarget(this.target)) {
            this.target = null;
        }
        if (this.target == null) {
            double best = Double.MAX_VALUE;
            for (PlayerEntity player : this.targets) {
                double d = mc.player.distanceTo(player);
                if (d < best) {
                    best = d;
                    this.target = player;
                }
            }
        }
    }

    private boolean isInvalidTarget(LivingEntity candidate) {
        if (candidate == null || candidate == mc.player || !candidate.isAlive() || candidate.isDead()) {
            return true;
        }
        if (candidate instanceof PlayerEntity player) {
            if (player.isSpectator() || FriendStore.getInstance().isFriend(player.getName().getString())) {
                return true;
            }
        }
        return mc.player.distanceTo(candidate) > this.targetRange.get() / 10.0;
    }

    // ------------------------------------------------------------------ placement search

    private Placement calculatePlacement() {
        double range = this.placeRange.get() / 10.0;
        double crystalReach = this.breakRange.get() / 10.0;
        double wallRange = this.placeWallRange.get() / 10.0;
        Placement current = this.placement;
        TargetDamage currentDamage = null;
        if (current != null && this.canPlace(current.base(), current.kind() != Kind.Obsidian)) {
            currentDamage = this.damageForBase(current.base());
        }
        this.obsidianReady = hotbarSlot(Items.OBSIDIAN) != -1 || mc.player.getOffHandStack().isOf(Items.OBSIDIAN);
        Placement best = null;
        int lo = (int) -Math.floor(range);
        int hi = (int) Math.ceil(range);
        for (int ox = lo; ox < hi; ++ox) {
            for (int oy = lo; oy < hi; ++oy) {
                for (int oz = lo; oz < hi; ++oz) {
                    this.scan.set(this.eye.x + ox, this.eye.y + oy, this.eye.z + oz);
                    boolean hasBase = isBase(this.scan);
                    boolean obsidian = false;
                    double distance = this.eye.distanceTo(Vec3d.ofCenter(this.scan));
                    if (distance > range || distance > crystalReach) {
                        continue;
                    }
                    if (!hasBase) {
                        if (!this.basePlace.get() || !this.obsidianReady || !mc.world.getBlockState(this.scan.up()).isAir() || !this.canBasePlace(this.scan)) {
                            continue;
                        }
                        obsidian = true;
                    }
                    if (!this.canPlace(this.scan, hasBase)) {
                        continue;
                    }
                    boolean visible = true;
                    if (this.placeWallRange.get().intValue() != this.placeRange.get().intValue()) {
                        visible = this.canSeeBlock(this.scan);
                    }
                    if (!visible && distance > wallRange) {
                        continue;
                    }
                    BlockPos base = this.scan.toImmutable();
                    double self = this.explosionDamage(explosionPos(base), mc.player, mc.player.getBoundingBox());
                    TargetDamage candidate = this.damageForBase(base);
                    if (candidate == null) {
                        continue;
                    }
                    Lethality lethality = classify(candidate.target(), candidate.damage());
                    if (this.shouldRejectDamage(true, candidate.target(), self, candidate.damage(), lethality)) {
                        continue;
                    }
                    if (currentDamage != null && !current.base().equals(base) && Math.round(currentDamage.damage()) >= candidate.damage()) {
                        continue;
                    }
                    Placement next = new Placement(base, candidate.target(), candidate.damage(), obsidian ? Kind.Obsidian : (visible ? Kind.None : Kind.Raytrace));
                    best = better(next, best);
                }
            }
        }
        return best;
    }

    private static Placement better(Placement a, Placement b) {
        if (b == null) {
            return a;
        }
        if (a.kind().ordinal() < b.kind().ordinal()) {
            return a;
        }
        if (a.kind().ordinal() > b.kind().ordinal()) {
            return b;
        }
        return b.damage() > a.damage() ? b : a;
    }

    private TargetDamage damageForBase(BlockPos base) {
        TargetDamage best = null;
        double crystalReach = this.crystalRange.get() / 10.0;
        for (PlayerEntity candidate : this.targets) {
            Box bounds = this.targetBounds(candidate);
            double minimum = this.minimumDamage(true, candidate);
            double damage = this.explosionDamage(explosionPos(base), candidate, bounds);
            Lethality lethality = classify(candidate, damage);
            boolean holdingCrystal = candidate.isHolding(Items.END_CRYSTAL);
            if (this.ignoreNakeds.get() && !hasArmor(candidate) && !holdingCrystal) {
                continue;
            }
            Vec3d bottom = new Vec3d((bounds.minX + bounds.maxX) / 2.0, bounds.minY, (bounds.minZ + bounds.maxZ) / 2.0);
            if (bottom.distanceTo(Vec3d.of(base)) > crystalReach && !lethality.lethal) {
                continue;
            }
            if ((minimum > damage || damage < 0.5) && !lethality.lethal) {
                continue;
            }
            if (best != null && !(damage > best.damage())) {
                continue;
            }
            best = new TargetDamage(candidate, damage, lethality);
        }
        return best;
    }

    private static Vec3d explosionPos(BlockPos base) {
        return Vec3d.ofCenter(base, 1.0);
    }

    private static boolean isBase(BlockPos pos) {
        BlockState state = mc.world.getBlockState(pos);
        return state.isOf(Blocks.OBSIDIAN) || state.isOf(Blocks.BEDROCK);
    }

    private boolean canSeeBlock(BlockPos base) {
        return this.canSee(this.eye, new Vec3d(base.getX() + 0.5, base.getY() + 1.0, base.getZ() + 0.5), base)
            || this.canSee(this.eye, Vec3d.ofCenter(base), base);
    }

    private boolean canSee(Vec3d from, Vec3d to, BlockPos allowed) {
        BlockHitResult hit = mc.world.raycast(new RaycastContext(from, to, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, mc.player));
        return hit.getType() == HitResult.Type.MISS || allowed != null && hit.getBlockPos().equals(allowed);
    }

    private boolean canPlace(BlockPos base, boolean needBase) {
        if (needBase && !isBase(base)) {
            return false;
        }
        BlockPos space = base.up();
        BlockState spaceState = mc.world.getBlockState(space);
        boolean clear = spaceState.isAir();
        if (!spaceState.getFluidState().isEmpty()) {
            clear = false;
        }
        if (!clear && !spaceState.isOf(Blocks.FIRE)) {
            return false;
        }
        if (this.oneTwelve.get() && !mc.world.getBlockState(base.up(2)).isAir()) {
            return false;
        }
        double top = space.getY() + (this.lowerHitBox.get() ? 1 : 2);
        Box collision = new Box(space).withMaxY(top);
        double ignoreSq = (this.breakRange.get() / 10.0) * (this.breakRange.get() / 10.0);
        for (Entity entity : mc.world.getEntities()) {
            if (entity == null || entity.isRemoved() || !entity.isAlive()) {
                continue;
            }
            Box bounds = entity.getBoundingBox();
            if (entity instanceof PlayerEntity && entity != mc.player) {
                if (this.extrapolation.get()) {
                    Vec3d delta = movement(entity);
                    for (int t = 1; t <= this.extrapolationTicks.get(); ++t) {
                        if (bounds.offset(delta.multiply(t)).intersects(collision)) {
                            return false;
                        }
                    }
                }
            } else if (entity instanceof EndCrystalEntity && mc.player.getEyePos().squaredDistanceTo(entity.getEntityPos()) <= ignoreSq
                || entity instanceof ItemEntity && entity.age < 3) {
                continue;
            }
            if (bounds.intersects(collision)) {
                return false;
            }
        }
        return true;
    }

    // ------------------------------------------------------------------ break

    private void runBreakCycle() {
        if (!this.breakCrystals.get() || System.currentTimeMillis() - this.breakAt < this.breakDelay.get()) {
            return;
        }
        if (this.target == null) {
            return;
        }
        EndCrystalEntity bestCrystal = null;
        double bestDamage = -1337.0;
        Box targetBox = this.targetBounds(this.target);
        long now = System.currentTimeMillis();
        for (Entity entity : mc.world.getEntities()) {
            if (!(entity instanceof EndCrystalEntity crystal) || !this.canAttackCrystal(crystal)) {
                continue;
            }
            Long last = this.attacked.get(crystal.getId());
            if (last != null && now - last < 120L) {
                continue;
            }
            double targetDamage = this.explosionDamage(crystal.getEntityPos(), this.target, targetBox);
            boolean intersects = false;
            if (this.lastPlacedBase != null && !crystal.getBlockPos().equals(this.lastPlacedBase.up())
                && crystal.getBoundingBox().intersects(new Box(this.lastPlacedBase.up()).stretch(0.0, 1.0, 0.0))
                && now - this.placeAt < 200L) {
                intersects = true;
            }
            double selfDamage = this.explosionDamage(crystal.getEntityPos(), mc.player, mc.player.getBoundingBox());
            Lethality lethality = classify(this.target, targetDamage);
            if (intersects) {
                lethality = Lethality.Intersection;
            }
            if (targetDamage <= selfDamage && !lethality.lethal && !intersects || this.shouldRejectDamage(false, this.target, selfDamage, targetDamage, lethality)) {
                continue;
            }
            if (intersects && bestCrystal == null) {
                bestCrystal = crystal;
            }
            if (targetDamage < this.minimumDamage(false, this.target) || !(targetDamage > bestDamage)) {
                continue;
            }
            bestDamage = targetDamage;
            bestCrystal = crystal;
        }
        if (bestCrystal != null) {
            this.breakChosen = true;
            Vec3d crystalPos = bestCrystal.getEntityPos();
            if (this.aimed(new Vec3d(crystalPos.x, crystalPos.y + 1.0, crystalPos.z), bestCrystal.getBoundingBox())) {
                this.attackCrystal(bestCrystal);
            }
        }
    }

    private boolean canAttackCrystal(EndCrystalEntity crystal) {
        if (crystal.age < this.ticksExisted.get() || crystal.isRemoved()) {
            return false;
        }
        boolean visible = mc.player.canSee(crystal);
        double distance = mc.player.getEyePos().distanceTo(crystal.getEntityPos());
        double range = (visible ? this.breakRange.get() : this.breakWallRange.get()) / 10.0;
        return distance <= range;
    }

    private void attackCrystal(EndCrystalEntity crystal) {
        this.sendAttack(crystal);
        this.lastAttackedBase = crystal.getBlockPos().down();
        this.breakAt = System.currentTimeMillis();
    }

    private void sendAttack(Entity entity) {
        int weapon = this.weakness.get() == Weak.None ? -1 : this.weaknessSlot();
        boolean silent = false;
        if (weapon != -1) {
            silent = this.beginSwap(weapon, this.weakness.get() == Weak.Silent);
        }
        mc.getNetworkHandler().sendPacket(PlayerInteractEntityC2SPacket.attack(entity, mc.player.isSneaking()));
        mc.getNetworkHandler().sendPacket(new HandSwingC2SPacket(Hand.MAIN_HAND));
        this.endSwap(silent);
        this.attacked.put(entity.getId(), System.currentTimeMillis());
    }

    /** Hotbar slot of a weapon to use while Weakness stops bare hands from breaking crystals, or -1. */
    private int weaknessSlot() {
        StatusEffectInstance weak = mc.player.getStatusEffect(StatusEffects.WEAKNESS);
        if (weak == null) {
            return -1;
        }
        StatusEffectInstance strength = mc.player.getStatusEffect(StatusEffects.STRENGTH);
        if (strength != null && strength.getAmplifier() > weak.getAmplifier()) {
            return -1;
        }
        int held = mc.player.getInventory().getSelectedSlot();
        if (isWeapon(mc.player.getInventory().getStack(held))) {
            return -1;
        }
        int best = -1;
        int bestRank = 0;
        for (int i = 0; i < 9; ++i) {
            ItemStack stack = mc.player.getInventory().getStack(i);
            int rank = stack.isIn(ItemTags.SWORDS) ? 3 : stack.isIn(ItemTags.AXES) ? 2 : stack.isIn(ItemTags.PICKAXES) ? 1 : 0;
            if (rank > bestRank) {
                bestRank = rank;
                best = i;
            }
        }
        return best;
    }

    private static boolean isWeapon(ItemStack stack) {
        return stack.isIn(ItemTags.SWORDS) || stack.isIn(ItemTags.AXES) || stack.isIn(ItemTags.PICKAXES);
    }

    /** Called from the entity spawn packet mixin: hit our crystal as soon as it exists. */
    public void handleSpawn(EntitySpawnS2CPacket packet) {
        if (!this.isActive() || mc.player == null || mc.world == null || this.target == null) {
            return;
        }
        if (packet.getEntityType() != EntityType.END_CRYSTAL || this.instant.get() == Instant.None || !this.breakCrystals.get()) {
            return;
        }
        Vec3d spawn = new Vec3d(packet.getX(), packet.getY(), packet.getZ());
        Entity entity = mc.world.getEntityById(packet.getEntityId());
        if (entity == null) {
            return;
        }
        Vec3d eyePos = mc.player.getEyePos();
        boolean visible = this.breakRange.get().intValue() == this.breakWallRange.get().intValue() || this.canSee(eyePos, spawn, null);
        double range = (visible ? this.breakRange.get() : this.breakWallRange.get()) / 10.0;
        if (eyePos.distanceTo(spawn) > range) {
            return;
        }
        double targetDamage = this.explosionDamage(spawn, this.target, this.targetBounds(this.target));
        double selfDamage = this.explosionDamage(spawn, mc.player, mc.player.getBoundingBox());
        Lethality lethality = classify(this.target, targetDamage);
        if (targetDamage <= selfDamage && !lethality.lethal) {
            return;
        }
        if (targetDamage < this.minimumDamage(false, this.target) || this.shouldRejectDamage(false, this.target, selfDamage, targetDamage, lethality)) {
            return;
        }
        BlockPos crystalPos = BlockPos.ofFloored(spawn);
        if (this.instant.get() == Instant.Strict && this.previousPlacement.equals(crystalPos)) {
            return;
        }
        if (this.rotate.get() && !this.isAimed(new Vec3d(spawn.x, spawn.y + 1.0, spawn.z), new Box(spawn.x - 1.0, spawn.y, spawn.z - 1.0, spawn.x + 1.0, spawn.y + 2.0, spawn.z + 1.0))) {
            return;
        }
        this.sendAttack(entity);
        this.lastAttackedBase = crystalPos;
        this.previousPlacement = crystalPos;
        this.breakAt = System.currentTimeMillis();
        boolean followup = mc.player.isHolding(Items.END_CRYSTAL) || mc.player.getHealth() + mc.player.getAbsorptionAmount() >= 8.0f;
        if (this.sequential.get() && followup && this.placement != null) {
            this.runPlacementCycle();
        }
    }

    // ------------------------------------------------------------------ place

    private void runPlacementCycle() {
        if (!this.place.get() || this.placement == null || this.target == null) {
            this.restoreSwap();
            return;
        }
        if (this.rotate.get() && this.breakChosen) {
            return;
        }
        BlockPos base = this.placement.base();
        if (this.placement.kind() == Kind.Obsidian && !isBase(base)) {
            if (this.basePlace.get()) {
                this.runForcedPlacement(base);
            }
            return;
        }
        if (System.currentTimeMillis() - this.placeAt < this.placeDelay.get()) {
            return;
        }
        if (!isBase(base) || !this.canPlace(base, true)) {
            return;
        }
        double damage = this.explosionDamage(explosionPos(base), this.target, this.targetBounds(this.target));
        if (damage < this.minimumDamage(true, this.target) && !classify(this.target, damage).lethal) {
            this.restoreSwap();
            return;
        }
        BlockPos above = base.up();
        if (mc.world.getBlockState(above).isOf(Blocks.FIRE)) {
            mc.getNetworkHandler().sendPacket(new PlayerActionC2SPacket(PlayerActionC2SPacket.Action.START_DESTROY_BLOCK, above, Direction.DOWN, 0));
            mc.getNetworkHandler().sendPacket(new PlayerActionC2SPacket(PlayerActionC2SPacket.Action.STOP_DESTROY_BLOCK, above, Direction.DOWN, 0));
            return;
        }
        Direction aimDirection = this.selectPlacementDirection(base);
        if (aimDirection == null) {
            return;
        }
        Vec3d aimHit = this.placeHit(base, aimDirection);
        if (!this.aimed(aimHit, null)) {
            return;
        }
        boolean offhand = mc.player.getOffHandStack().isOf(Items.END_CRYSTAL);
        boolean holding = offhand || mc.player.getMainHandStack().isOf(Items.END_CRYSTAL);
        boolean silent = false;
        if (!holding) {
            int slot = hotbarSlot(Items.END_CRYSTAL);
            if (this.autoSwap.get() == Swap.None || slot == -1) {
                return;
            }
            silent = this.beginSwap(slot, this.autoSwap.get() == Swap.Silent);
        }
        this.placeCrystal(base, offhand, aimDirection, aimHit);
        this.endSwap(silent);
    }

    /** Selects a hotbar slot for one action. Returns true when a silent swap must be ended with endSwap. */
    private boolean beginSwap(int slot, boolean silent) {
        if (silent) {
            mc.getNetworkHandler().sendPacket(new UpdateSelectedSlotC2SPacket(slot));
            this.silentSlot = slot;
            return true;
        }
        if (this.swapBack.get() && this.swapRestoreSlot == -1) {
            this.swapRestoreSlot = mc.player.getInventory().getSelectedSlot();
        }
        mc.player.getInventory().setSelectedSlot(slot);
        mc.getNetworkHandler().sendPacket(new UpdateSelectedSlotC2SPacket(slot));
        return false;
    }

    private void endSwap(boolean silent) {
        if (silent) {
            mc.getNetworkHandler().sendPacket(new UpdateSelectedSlotC2SPacket(mc.player.getInventory().getSelectedSlot()));
            this.silentSlot = -1;
        }
    }

    private Vec3d placeHit(BlockPos base, Direction direction) {
        Vec3d hit = Vec3d.ofCenter(base).offset(direction, 0.5);
        if (this.placeRange.get().intValue() == this.placeWallRange.get().intValue() && direction.getAxis() != Direction.Axis.Y) {
            hit = hit.add(0.0, 0.5, 0.0);
        }
        return hit;
    }

    private void placeCrystal(BlockPos base, boolean offhand, Direction direction, Vec3d hit) {
        Hand hand = offhand ? Hand.OFF_HAND : Hand.MAIN_HAND;
        BlockHitResult result = new BlockHitResult(hit, direction, base, false);
        this.sendUse(hand, result);
        mc.player.swingHand(hand);
        this.lastPlacedBase = base;
        this.renderBase = base;
        this.lastRenderAt = System.currentTimeMillis();
        this.placeAt = System.currentTimeMillis();
    }

    private void sendUse(Hand hand, BlockHitResult result) {
        try {
            ((SpeedMineSequenceAccessor) mc.interactionManager).sober$sendSequenced(mc.world, sequence -> new PlayerInteractBlockC2SPacket(hand, result, sequence));
        } catch (Throwable ignored) {
            mc.getNetworkHandler().sendPacket(new PlayerInteractBlockC2SPacket(hand, result, 0));
        }
    }

    // ------------------------------------------------------------------ base place (obsidian)

    private boolean canBasePlace(BlockPos pos) {
        BlockState state = mc.world.getBlockState(pos);
        if (!state.isAir() && !state.isReplaceable()) {
            return false;
        }
        if (this.findSupportDirection(pos) == null && !this.basePlaceAir.get()) {
            return false;
        }
        Box box = new Box(pos);
        for (Entity entity : mc.world.getEntities()) {
            if (entity == null || entity.isRemoved() || entity instanceof EndCrystalEntity || entity instanceof ItemEntity) {
                continue;
            }
            if (entity.getBoundingBox().intersects(box)) {
                return false;
            }
        }
        return true;
    }

    private Direction findSupportDirection(BlockPos pos) {
        Direction best = null;
        double bestDistance = Double.MAX_VALUE;
        double reach = this.placeRange.get() / 10.0;
        for (Direction dir : Direction.values()) {
            BlockPos neighbor = pos.offset(dir);
            BlockState state = mc.world.getBlockState(neighbor);
            if (state.isAir() || state.isReplaceable() || state.getCollisionShape(mc.world, neighbor).isEmpty()) {
                continue;
            }
            double distance = this.eye.distanceTo(Vec3d.ofCenter(neighbor).offset(dir.getOpposite(), 0.5));
            if (distance <= reach && distance < bestDistance) {
                bestDistance = distance;
                best = dir;
            }
        }
        return best;
    }

    private void runForcedPlacement(BlockPos base) {
        long now = System.currentTimeMillis();
        if (now - this.basePlaceAt < Math.max(50L, this.basePlaceDelay.get())) {
            return;
        }
        boolean offhand = mc.player.getOffHandStack().isOf(Items.OBSIDIAN);
        boolean holding = offhand || mc.player.getMainHandStack().isOf(Items.OBSIDIAN);
        int slot = hotbarSlot(Items.OBSIDIAN);
        if (!holding && (slot == -1 || this.autoSwap.get() == Swap.None)) {
            return;
        }
        Direction support = this.findSupportDirection(base);
        BlockHitResult result;
        if (support != null) {
            BlockPos neighbor = base.offset(support);
            Direction face = support.getOpposite();
            result = new BlockHitResult(Vec3d.ofCenter(neighbor).offset(face, 0.5), face, neighbor, false);
        } else if (this.basePlaceAir.get()) {
            result = new BlockHitResult(Vec3d.ofCenter(base), Direction.DOWN, base, false);
        } else {
            return;
        }
        if (!this.aimed(result.getPos(), null)) {
            return;
        }
        boolean silent = false;
        if (!holding) {
            silent = this.beginSwap(slot, true);
        }
        Hand hand = offhand ? Hand.OFF_HAND : Hand.MAIN_HAND;
        this.sendUse(hand, result);
        mc.player.swingHand(hand);
        this.endSwap(silent);
        this.basePlaceAt = now;
    }

    // ------------------------------------------------------------------ rotate (tick by tick, silent, like the old Crystal Aura)

    /** Sets where to look this tick and says whether the server rotation is already there. Always true with Rotate off. */
    private boolean aimed(Vec3d point, Box hitbox) {
        if (!this.rotate.get()) {
            return true;
        }
        this.aimPoint = point;
        return this.isAimed(point, hitbox);
    }

    /** True when the rotation the server has now (last sent) points at the target: within the tolerance, or through the hitbox. */
    private boolean isAimed(Vec3d point, Box hitbox) {
        if (mc.player == null) {
            return false;
        }
        float yaw = this.silentActive ? this.silentYaw : mc.player.getYaw();
        float pitch = this.silentActive ? this.silentPitch : mc.player.getPitch();
        Vec3d eyePos = mc.player.getEyePos();
        float[] wanted = anglesTo(eyePos, point);
        double diff = Math.hypot(MathHelper.wrapDegrees(wanted[0] - yaw), wanted[1] - pitch);
        if (diff <= this.aimTolerance.get()) {
            return true;
        }
        if (hitbox != null) {
            Vec3d look = lookVector(yaw, pitch);
            Vec3d end = eyePos.add(look.multiply(8.0));
            return hitbox.expand(0.05).raycast(eyePos, end).isPresent();
        }
        return false;
    }

    private static float[] anglesTo(Vec3d from, Vec3d to) {
        double dx = to.x - from.x;
        double dy = to.y - from.y;
        double dz = to.z - from.z;
        float yaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
        float pitch = (float) MathHelper.clamp(-Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz))), -90.0, 90.0);
        return new float[] {yaw, pitch};
    }

    private static Vec3d lookVector(float yaw, float pitch) {
        float pr = pitch * 0.017453292f;
        float yr = -yaw * 0.017453292f;
        float cy = MathHelper.cos(yr);
        float sy = MathHelper.sin(yr);
        float cp = MathHelper.cos(pr);
        float sp = MathHelper.sin(pr);
        return new Vec3d(sy * cp, -sp, cy * cp);
    }

    /** Smallest turn the game's mouse can make (sensitivity step); rotations are rounded to it so they look like real mouse input. */
    private static double gcdStep() {
        double sensitivity = mc.options.getMouseSensitivity().getValue();
        double f = sensitivity * 0.6 + 0.2;
        return f * f * f * 8.0 * 0.15;
    }

    private static float gcdFix(float previous, float next) {
        double gcd = gcdStep();
        if (gcd <= 0.0) {
            return next;
        }
        return (float) (previous + Math.round((next - previous) / gcd) * gcd);
    }

    /**
     * Once per tick, after the cycles. Turns the silent rotation toward this tick's target (or the held one),
     * at most Aim Speed degrees (pitch 60% of it, speed varied 60-100%) and by the Aim Ease share of the remaining angle.
     * With nothing to look at it turns back to the view you really have.
     */
    private void stepRotation() {
        if (!this.rotate.get()) {
            this.silentActive = false;
            this.holdAim = null;
            return;
        }
        long now = System.currentTimeMillis();
        Vec3d aim = this.aimPoint;
        if (aim != null) {
            this.holdAim = aim;
            this.holdUntil = now + this.holdRotation.get();
        } else if (this.holdAim != null && this.target != null && now < this.holdUntil) {
            aim = this.holdAim;
        } else {
            this.holdAim = null;
        }
        float realYaw = mc.player.getYaw();
        float realPitch = mc.player.getPitch();
        float currentYaw = this.silentActive ? this.silentYaw : realYaw;
        float currentPitch = this.silentActive ? this.silentPitch : realPitch;
        float targetYaw;
        float targetPitch;
        if (aim != null) {
            float[] wanted = anglesTo(mc.player.getEyePos(), aim);
            targetYaw = wanted[0];
            targetPitch = wanted[1];
        } else if (this.silentActive) {
            targetYaw = realYaw;
            targetPitch = realPitch;
        } else {
            return;
        }
        double yawDelta = MathHelper.wrapDegrees(targetYaw - currentYaw);
        double pitchDelta = targetPitch - currentPitch;
        if (Math.abs(yawDelta) < 0.2 && Math.abs(pitchDelta) < 0.2) {
            if (aim == null) {
                this.silentActive = false;
            }
            return;
        }
        double yawSpeed = this.aimSpeed.get() * (0.6 + 0.4 * ThreadLocalRandom.current().nextDouble());
        double pitchSpeed = yawSpeed * 0.6;
        double ease = this.aimEase.get() / 10.0;
        double yawMove = limitedStep(yawDelta, ease, yawSpeed);
        double pitchMove = limitedStep(pitchDelta, ease, pitchSpeed);
        float newYaw = gcdFix(currentYaw, (float) (currentYaw + yawMove));
        float newPitch = (float) MathHelper.clamp(gcdFix(currentPitch, (float) (currentPitch + pitchMove)), -90.0, 90.0);
        if (!this.silentActive) {
            this.silentActive = true;
            this.silentYaw = currentYaw;
            this.silentPitch = currentPitch;
            this.silentBodyYaw = mc.player.bodyYaw;
        }
        this.prevSilentYaw = this.silentYaw;
        this.prevSilentPitch = this.silentPitch;
        this.silentYaw = newYaw;
        this.silentPitch = newPitch;
        float diff = MathHelper.wrapDegrees(newYaw - this.silentBodyYaw);
        if (Math.abs(diff) > 50.0f) {
            this.silentBodyYaw += diff - Math.signum(diff) * 50.0f;
        }
    }

    /** Turn this tick: the ease share of the remaining angle, at least a couple of degrees, never more than the limit or the angle itself. */
    private static double limitedStep(double delta, double ease, double limit) {
        double size = Math.abs(delta);
        double move = Math.max(size * ease, Math.min(size, 2.0));
        move = Math.min(move, Math.min(limit, size));
        return Math.signum(delta) * move;
    }

    public boolean isSilentActive() {
        return this.silentActive && this.isActive();
    }

    public float silentYaw() {
        return this.silentYaw;
    }

    public float silentPitch() {
        return this.silentPitch;
    }

    /** Model angles for rendering, blended between the last two ticks so the model turns smoothly. */
    public float renderYaw(float tickProgress) {
        return this.prevSilentYaw + MathHelper.wrapDegrees(this.silentYaw - this.prevSilentYaw) * tickProgress;
    }

    public float renderPitch(float tickProgress) {
        return this.prevSilentPitch + (this.silentPitch - this.prevSilentPitch) * tickProgress;
    }

    public float silentBodyYaw() {
        return this.silentBodyYaw;
    }

    private Direction selectPlacementDirection(BlockPos base) {
        Direction best = null;
        double bestDistance = Double.MAX_VALUE;
        boolean sameRange = this.placeRange.get().intValue() == this.placeWallRange.get().intValue();
        for (Direction dir : Direction.values()) {
            Vec3d faceCenter = Vec3d.ofCenter(base).offset(dir, 0.5);
            double distance = this.eye.distanceTo(faceCenter);
            if (!sameRange && distance >= this.placeRange.get() / 10.0 && !this.canSee(this.eye, faceCenter, base)) {
                continue;
            }
            if (distance < bestDistance) {
                bestDistance = distance;
                best = dir;
            }
        }
        return best;
    }

    private static int hotbarSlot(Item item) {
        for (int i = 0; i < 9; ++i) {
            if (mc.player.getInventory().getStack(i).isOf(item)) {
                return i;
            }
        }
        return -1;
    }

    private void restoreSwap() {
        if (mc.player == null) {
            return;
        }
        if (this.swapRestoreSlot != -1) {
            mc.player.getInventory().setSelectedSlot(this.swapRestoreSlot);
            this.swapRestoreSlot = -1;
        }
        if (this.silentSlot != -1 && mc.getNetworkHandler() != null) {
            mc.getNetworkHandler().sendPacket(new UpdateSelectedSlotC2SPacket(mc.player.getInventory().getSelectedSlot()));
            this.silentSlot = -1;
        }
    }

    /** Damage a crystal explosion at {@code explosion} would do to {@code entity} (used by Fake Player). */
    public double estimateDamage(Vec3d explosion, LivingEntity entity) {
        return this.explosionDamage(explosion, entity, entity.getBoundingBox());
    }

    // ------------------------------------------------------------------ damage policy (zio CrystalDamagePolicy)

    private double minimumDamage(boolean placePolicy, LivingEntity entity) {
        double health = health(entity);
        if (this.facePlace.get()) {
            if (health <= this.facePlaceHealth.get() / 10.0) {
                return 0.6;
            }
            if (entity instanceof PlayerEntity player && lowestArmorPercent(player) <= this.facePlaceArmor.get()) {
                return 0.6;
            }
            if (entity.isBlocking() && this.facePlaceShield.get()) {
                return 0.6;
            }
        }
        if (mc.world.getBlockState(entity.getBlockPos()).isOf(Blocks.NETHER_PORTAL)) {
            return 0.6;
        }
        double place = this.minDamage.get() / 10.0;
        double hit = this.minBreakDamage.get() / 10.0;
        if (this.minDamage.get() >= 201) {
            place = health;
        }
        return Math.min(placePolicy ? place : hit, health);
    }

    private boolean shouldRejectDamage(boolean placePolicy, LivingEntity entity, double selfDamage, double targetDamage, Lethality lethality) {
        boolean holdingTotem = mc.player.isHolding(Items.TOTEM_OF_UNDYING);
        if (selfDamage >= health(mc.player) && this.antiSuicide.get() && (!lethality.isKill() || !holdingTotem)) {
            return true;
        }
        if (!placePolicy && lethality == Lethality.Intersection) {
            return false;
        }
        if (lethality.isKill()) {
            return false;
        }
        if (placePolicy && selfDamage > 0.0 && targetDamage / selfDamage < this.damageRatio.get() / 10.0) {
            return true;
        }
        if (!(targetDamage >= health(entity))) {
            if (!(targetDamage >= this.minimumDamage(placePolicy, entity))) {
                return true;
            }
            double maxSelf = (placePolicy ? this.maxSelfDamage.get() : this.maxBreakSelfDamage.get()) / 10.0;
            return !(selfDamage <= maxSelf);
        }
        return false;
    }

    private static Lethality classify(LivingEntity entity, double damage) {
        boolean lethal = damage >= health(entity);
        boolean totem = entity.getOffHandStack().isOf(Items.TOTEM_OF_UNDYING) || entity.getMainHandStack().isOf(Items.TOTEM_OF_UNDYING);
        return lethal ? (totem ? Lethality.Pop : Lethality.Kill) : Lethality.None;
    }

    private static double health(LivingEntity entity) {
        return entity.getHealth() + entity.getAbsorptionAmount();
    }

    private static boolean hasArmor(LivingEntity entity) {
        for (EquipmentSlot slot : new EquipmentSlot[] {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            if (!entity.getEquippedStack(slot).isEmpty()) {
                return true;
            }
        }
        return false;
    }

    private static float lowestArmorPercent(PlayerEntity player) {
        float lowest = 100.0f;
        for (EquipmentSlot slot : new EquipmentSlot[] {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            ItemStack stack = player.getEquippedStack(slot);
            if (stack.isEmpty() || stack.getMaxDamage() <= 0) {
                continue;
            }
            float remaining = (float) (stack.getMaxDamage() - stack.getDamage()) / (float) stack.getMaxDamage();
            lowest = Math.min(lowest, Math.max(1.0f, remaining * 100.0f));
        }
        return lowest;
    }

    // ------------------------------------------------------------------ explosion damage (zio DamageUtils)

    private Box targetBounds(LivingEntity entity) {
        Box bounds = entity.getBoundingBox();
        if (this.extrapolation.get() && entity instanceof PlayerEntity && entity != mc.player) {
            return bounds.offset(movement(entity).multiply(this.extrapolationTicks.get()));
        }
        return bounds;
    }

    private static Vec3d movement(Entity entity) {
        double dx = entity.getX() - entity.lastX;
        double dz = entity.getZ() - entity.lastZ;
        double max = 1.0;
        return new Vec3d(MathHelper.clamp(dx, -max, max), 0.0, MathHelper.clamp(dz, -max, max));
    }

    private double explosionDamage(Vec3d explosion, LivingEntity entity, Box bounds) {
        if (entity == mc.player && mc.player.isCreative()) {
            return 0.0;
        }
        Vec3d bottom = new Vec3d((bounds.minX + bounds.maxX) / 2.0, bounds.minY, (bounds.minZ + bounds.maxZ) / 2.0);
        double diameter = 12.0;
        double normalized = bottom.distanceTo(explosion) / diameter;
        if (normalized > 1.0) {
            return 0.0;
        }
        float exposure = this.exposure(explosion, entity, bounds);
        double impact = (1.0 - normalized) * exposure;
        double raw = (impact * impact + impact) / 2.0 * 7.0 * diameter;
        float damage = (float) (raw + 1.0);
        damage = scaleForDifficulty(damage);
        damage = this.applyReduction(entity, damage);
        return Math.max(damage, 0.0f);
    }

    private float exposure(Vec3d explosion, LivingEntity entity, Box bounds) {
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
                    BlockHitResult hit = mc.world.raycast(new RaycastContext(new Vec3d(sx, sy, sz), explosion, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, entity));
                    if (hit.getType() == HitResult.Type.MISS) {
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

    private float applyReduction(LivingEntity entity, float damage) {
        DamageSource source = mc.world.getDamageSources().explosion((Explosion) null);
        float armor = entity.getArmor();
        float toughness = (float) entity.getAttributeValue(EntityAttributes.ARMOR_TOUGHNESS);
        damage = net.minecraft.entity.DamageUtil.getDamageLeft(entity, damage, source, armor, toughness);
        boolean best = this.assumeBestArmor.get() && entity != mc.player;
        if (entity.hasStatusEffect(StatusEffects.RESISTANCE) || best) {
            StatusEffectInstance resistance = entity.getStatusEffect(StatusEffects.RESISTANCE);
            float amplifier = resistance != null ? resistance.getAmplifier() : 1.0f;
            float level = amplifier + 1.0f;
            damage = damage * (25.0f - level * 5.0f) / 25.0f;
        }
        int protection = 0;
        if (entity instanceof PlayerEntity player) {
            int units = 1;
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
                ++units;
            }
            if (best) {
                protection = (int) ((float) units / 4.0f * 20.0f);
            }
        }
        protection = Math.min(protection, 20);
        damage *= 1.0f - (float) protection / 25.0f;
        return Math.max(damage, 0.0f);
    }

    // ------------------------------------------------------------------ render

    @Override
    public void onRender(Render3D renderer) {
        if (!this.render.get() || this.renderBase == null) {
            return;
        }
        double age = (System.currentTimeMillis() - this.lastRenderAt) / 1000.0;
        double life = this.fadeTime.get() / 10.0;
        if (age >= life) {
            this.renderBase = null;
            return;
        }
        double alpha = MathHelper.clamp(1.0 - age / life, 0.0, 1.0);
        double x = this.renderBase.getX();
        double y = this.renderBase.getY();
        double z = this.renderBase.getZ();
        renderer.box(x, y, z, x + 1.0, y + 1.0, z + 1.0, this.fill.get().scaleAlpha(alpha), this.outline.get().scaleAlpha(alpha), ShapeMode.Both);
    }
}
