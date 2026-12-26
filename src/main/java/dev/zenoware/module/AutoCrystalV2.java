package dev.zenoware.module;

import dev.horizon.Theme;
import dev.zenoware.BlockPlacementController;
import dev.zenoware.ClickTiming;
import dev.zenoware.ClientLog;
import dev.zenoware.CrystalTimingTrackerV2;
import dev.zenoware.ExplosionDamage;
import dev.zenoware.InteractionCoordinator;
import dev.zenoware.PlacementPreview;
import dev.zenoware.RayBoxMath;
import dev.zenoware.RotationArbiter;
import dev.zenoware.SharedRenderEffects;
import dev.zenoware.ViewController;
import dev.zenoware.Zenoware;
import dev.zenoware.module.AutoCrystal;
import dev.zenoware.module.BooleanSetting;
import dev.zenoware.module.Category;
import dev.zenoware.module.CrystalDriver;
import dev.zenoware.module.MCFriend;
import dev.zenoware.module.ModeSetting;
import dev.zenoware.module.Module;
import dev.zenoware.module.NetworkImpact;
import dev.zenoware.module.NumberSetting;
import dev.zenoware.module.Setting;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import net.minecraft.client.render.DrawStyle;
import net.minecraft.world.debug.gizmo.GizmoDrawing;
import net.minecraft.util.Hand;
import net.minecraft.util.ActionResult;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.world.World;
import net.minecraft.block.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Position;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3i;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.EntitySpawnS2CPacket;
import net.minecraft.network.packet.s2c.play.EntityStatusS2CPacket;
import net.minecraft.block.BlockState;
import net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractBlockC2SPacket;
import net.minecraft.client.MinecraftClient;
import net.minecraft.world.RaycastContext;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.client.render.Camera;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.client.network.PendingUpdateManager;
import net.minecraft.client.network.ClientPlayerEntity;

public final class AutoCrystalV2
extends Module
implements PlacementPreview.Callback,
CrystalDriver {
    private final PlacementPreview placementPreview;
    private ClientPlayerEntity clientPlayerEntity;
    private ClientWorld clientWorld;
    private final NumberSetting range = this.number("Range", "Maximum crystal interaction distance", 4.5, 2.0, 6.0, 0.5);
    private final NumberSetting targetRange = this.number("Target Range", "Search distance for opponents", 10.0, 2.0, 16.0, 1.0);
    private final NumberSetting y = this.number("Break Delay", "Ticks between executed attacks", 0.0, 0.0, 10.0, 1.0);
    private final NumberSetting placeDelay = this.number("Place Delay", "Ticks between placement attempts", 0.0, 0.0, 10.0, 1.0);
    private final NumberSetting minDamage = this.number("Min Damage", "Minimum estimated target damage in HP; a hit that kills or pops always qualifies", 4.0, 0.0, 20.0, 0.5);
    private final NumberSetting facePlaceHealth = this.number("Face Place Health", "Once a target's health and absorption fall to this, crystals down to 1.5 HP qualify; 0 turns it off", 8.0, 0.0, 36.0, 0.5);
    private final NumberSetting predictTicks = this.number("Predict Ticks", "Score new crystals and obsidian against where a moving target will be after this many ticks", 2.0, 0.0, 10.0, 1.0);
    private final NumberSetting x = this.number("Max Self Damage", "Maximum estimated self damage in HP", 6.0, 0.0, 36.0, 0.5);
    private final BooleanSetting antiSelf = this.bool("Anti Self", "Reject excessive or lethal estimated self damage", true);
    private final BooleanSetting players = this.bool("Players", "Target other survival players", true);
    private final BooleanSetting mobs = this.bool("Mobs", "Also target hostile mobs for combat or testing", false);
    private final BooleanSetting autoSwitch = this.bool("Auto Switch", "Use hotbar crystals and restore the selected slot", true);
    private final BooleanSetting pauseUsingItem = this.bool("Pause Using Item", "Pause while eating, drinking or using an item", true);
    private final BooleanSetting place = this.bool("Place", "Place crystals on existing obsidian or bedrock", true);
    private final BooleanSetting placeObsidian = this.bool("Place Obsidian", "Place an obsidian base first when no existing base is good enough", true);
    private final ModeSetting obsidianMode = this.hidden(new ModeSetting("Obsidian Mode", "Best places obsidian when no base qualifies, or when a new one kills or adds Obsidian Gain; Lethal only where its crystal kills or pops; Damage only when no existing base qualifies", "Best", "Best", "Lethal", "Damage"));
    private final NumberSetting obsidianGain = this.number("Obsidian Gain", "Extra target damage in HP a new obsidian base must add over the best existing base", 3.0, 0.0, 20.0, 0.5);
    private final NumberSetting obsidianDelay = this.number("Obsidian Delay", "Ticks after placing obsidian before the crystal goes on it", 0.0, 0.0, 10.0, 1.0);
    private final BooleanSetting breakValue = this.bool("Break", "Attack crystals that can damage a target", true);
    private final ModeSetting rotation = this.hidden(new ModeSetting("Rotation", "Visible turns the player while your camera stays free; Crosshair waits for your aim", "Visible", "Visible", "Crosshair"));
    private final NumberSetting turnSpeed = this.number("Turn Speed", "Maximum visible turn in degrees per tick", 45.0, 5.0, 180.0, 5.0);
    private final NumberSetting aimHold = this.number("Aim Hold", "Consecutive aligned ticks before acting", 1.0, 1.0, 5.0, 1.0);
    private final NumberSetting placeRange = this.number("Place Range", "Placement reach, capped by Range and native block reach", 4.5, 2.0, 6.0, 0.5);
    private final NumberSetting breakRange = this.number("Break Range", "Attack reach, capped by Range and native entity reach", 3.0, 2.0, 6.0, 0.5);
    private final NumberSetting scanInterval = this.number("Scan Interval", "Ticks to retain a valid selected action before rescoring", 2.0, 1.0, 10.0, 1.0);
    private final NumberSetting responseTimeout = this.number("Response Timeout", "Ticks to wait for server crystal spawn or removal before retrying", 10.0, 2.0, 40.0, 1.0);
    private final BooleanSetting pauseWeakness = this.bool("Pause Weakness", "Pause placement too when weakness prevents crystal attacks", true);
    private final BooleanSetting pauseOnKill = this.bool("Pause On Kill", "Stop placing and breaking after a nearby opponent dies, so explosions spare their drops", false);
    private final NumberSetting killPause = this.number("Kill Pause", "Seconds to stay paused after a kill", 10.0, 1.0, 60.0, 1.0);
    private final BooleanSetting workWithCrystal = this.bool("Work with Crystal", "Start while holding an end crystal", true);
    private final BooleanSetting workWithSword = this.bool("Work with Sword", "Start while holding a sword", true);
    private final BooleanSetting workWithTotem = this.bool("Work with Totem", "Start while holding a totem", true);
    private final BooleanSetting workWithFist = this.bool("Work with Fist", "Start with an empty main hand", true);
    private final NumberSetting switchDelayMin = this.delaySetting("Switch Delay Min", 1.0);
    private final NumberSetting switchDelayMax = this.delaySetting("Switch Delay Max", 50.0);
    private final NumberSetting placeDelayMin = this.delaySetting("Place Delay Min", 50.0);
    private final NumberSetting placeDelayMax = this.delaySetting("Place Delay Max", 100.0);
    private final NumberSetting breakDelayMin = this.delaySetting("Break Delay Min", 50.0);
    private final NumberSetting breakDelayMax = this.delaySetting("Break Delay Max", 100.0);
    private final BooleanSetting swapBack = this.bool("Swap Back", "Restore your starting slot after releasing use", true);
    private final NumberSetting swapBackDelayMin = this.delaySetting("Swap Back Delay Min", 50.0);
    private final NumberSetting z = this.delaySetting("Swap Back Delay Max", 100.0);
    private static final double[][] DOUBLES = new double[][]{{0.5, 0.5}, {0.15, 0.15}, {0.15, 0.85}, {0.85, 0.15}, {0.85, 0.85}};
    private static final Direction[] DIRECTIONS = new Direction[]{Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST, Direction.DOWN};
    private static final int INT_VALUE = 24;
    private static final int INT_VALUE2 = 96;
    private static final double STICKY_SWITCH_GAIN = 2.0;
    private static final int ZERO_DELAY_PENDING_TIMEOUT_CAP = 6;
    public static final double DOUBLE_VALUE = 1.5;
    private Snapshot2 snapshot2;
    private long longValue;
    private String text = "";
    private final Map<LivingEntity, Vec3d> vec3dByLivingEntity = new IdentityHashMap<LivingEntity, Vec3d>();
    private BlockPos blockPos;
    private LivingEntity livingEntity;
    private Object lock;
    private Object lock2;
    private int intValue;
    private String text2 = "";
    private Object lock3;
    private BlockPos lastAimedBase;
    private LivingEntity livingEntity2;
    private long longValue2;
    private long longValue3;
    private final ClickTiming clickTiming = new ClickTiming();
    private static AutoCrystalV2 autoCrystal;
    private final CrystalTimingTrackerV2 crystalTimingTracker = new CrystalTimingTrackerV2();
    private String text3 = "Waiting for a target";
    private BlockPos lockedPlaceBase;
    private long lockedPlaceExpireTick;
    private BlockPos stickyBase;
    private BlockPos pendingObsidianPos;
    private long lastPlaceMs;
    private long lastBreakMs;
    private long lastBasePlaceMs;
    private final BooleanSetting zPlace = this.hidden(new BooleanSetting("Place", "Place crystals on obsidian or bedrock", true));
    private final NumberSetting zPlaceDelay = this.hidden(new NumberSetting("Place Delay", "Milliseconds between placements", 0.0, 0.0, 1000.0, 5.0));
    private final NumberSetting zPlaceRange = this.hidden(new NumberSetting("Place Range", "Placement reach, capped by native block reach", 6.0, 0.0, 6.0, 0.5));
    private final NumberSetting zPlaceMin = this.hidden(new NumberSetting("Place Min Damage", "Minimum damage to the target for a placement", 6.0, 0.1, 20.1, 0.1));
    private final NumberSetting zPlaceMaxSelf = this.hidden(new NumberSetting("Place Max Self Damage", "Maximum damage to you for a placement", 12.0, 0.0, 20.0, 0.5));
    private final NumberSetting zDamageRatio = this.hidden(new NumberSetting("Damage Ratio", "Minimum target damage divided by self damage", 1.0, 0.5, 2.0, 0.1));
    private final BooleanSetting zSequential = this.hidden(new BooleanSetting("Sequential", "Place the next crystal in the same tick as the attack instead of waiting for the old one to disappear", true));
    private final BooleanSetting zBreak = this.hidden(new BooleanSetting("Break", "Attack crystals that damage a target", true));
    private final NumberSetting zBreakDelay = this.hidden(new NumberSetting("Break Delay", "Milliseconds between attacks", 0.0, 0.0, 1000.0, 5.0));
    private final NumberSetting zBreakRange = this.hidden(new NumberSetting("Break Range", "Attack reach, capped by native entity reach", 6.0, 0.0, 6.0, 0.5));
    private final NumberSetting zBreakMin = this.hidden(new NumberSetting("Break Min Damage", "Minimum damage to the target for an attack", 3.0, 0.1, 20.0, 0.1));
    private final NumberSetting zBreakMaxSelf = this.hidden(new NumberSetting("Break Max Self Damage", "Maximum damage to you for an attack", 8.0, 0.0, 20.0, 0.5));
    private final BooleanSetting zAntiSuicide = this.hidden(new BooleanSetting("Anti Suicide", "Never act when the crystal would kill you (unless a totem saves you and it kills the target)", true));
    private final NumberSetting zTicksExisted = this.hidden(new NumberSetting("Ticks Existed", "Only attack crystals at least this many ticks old", 0.0, 0.0, 40.0, 1.0));
    private final BooleanSetting zInstant = this.hidden(new BooleanSetting("Instant", "Attack a crystal the moment the server spawns it, without waiting for the next tick", true));
    private final BooleanSetting zBasePlace = this.hidden(new BooleanSetting("Base Place", "Place an obsidian base first when no base qualifies", false));
    private final NumberSetting zBasePlaceDelay = this.hidden(new NumberSetting("Base Place Delay", "Milliseconds before the crystal goes on the new base", 500.0, 0.0, 1000.0, 10.0));
    private final BooleanSetting zFacePlace = this.hidden(new BooleanSetting("Face Place", "Lower the damage needed when the target is weak", false));
    private final NumberSetting zFacePlaceHealth = this.hidden(new NumberSetting("Face Place Health", "Target health (with absorption) that enables face place", 4.0, 0.0, 36.0, 0.5));
    private final NumberSetting zFacePlaceArmor = this.hidden(new NumberSetting("Face Place Armor", "Lowest armor durability percent that enables face place", 10.0, 0.0, 100.0, 1.0));
    private final BooleanSetting zShieldBreaker = this.hidden(new BooleanSetting("Shield Breaker", "Face place while the target blocks with a shield", false));
    private final BooleanSetting zPauseMining = this.hidden(new BooleanSetting("Pause Mining", "Pause while you break a block", false));
    private final BooleanSetting zPauseEating = this.hidden(new BooleanSetting("Pause Eating", "Pause while you eat or use an item", false));
    private final BooleanSetting zPauseMending = this.hidden(new BooleanSetting("Pause Mending", "Pause while you throw experience bottles", false));
    private final NumberSetting zTargetRange = this.hidden(new NumberSetting("Target Range", "Search distance for opponents", 12.0, 1.0, 16.0, 1.0));
    private final BooleanSetting zIgnoreNakeds = this.hidden(new BooleanSetting("Ignore Nakeds", "Skip targets without armor", false));
    private final BooleanSetting zAntiFriendKill = this.hidden(new BooleanSetting("Anti Friend Kill", "Never act when a crystal would kill a friend", false));
    private final ModeSetting zAutoSwap = this.hidden(new ModeSetting("Auto Swap", "None keeps your slot, Normal swaps and restores it, Silent only tells the server", "None", "None", "Normal", "Silent"));
    private final BooleanSetting zSwapBack = this.hidden(new BooleanSetting("Swap Back", "Restore your slot after acting (Normal)", true));
    private final NumberSetting zSwapDelay = this.hidden(new NumberSetting("Swap Delay", "Ticks to wait after a swap before acting", 0.0, 0.0, 10.0, 1.0));
    private final BooleanSetting zRender = this.hidden(new BooleanSetting("Render", "Highlight the block you place on", true));
    private final NumberSetting zFillOpacity = this.hidden(new NumberSetting("Fill Opacity", "Opacity of the fill in percent", 26.0, 0.0, 100.0, 1.0));
    private final NumberSetting zLineWidth = this.hidden(new NumberSetting("Line Width", "Outline width", 1.0, 0.1, 3.0, 0.1));
    private final BooleanSetting zRenderDamage = this.hidden(new BooleanSetting("Render Damage", "Show the expected damage", false));
    private final BooleanSetting zFade = this.hidden(new BooleanSetting("Fade", "Fade the highlight out", true));
    private final NumberSetting zFadeTime = this.hidden(new NumberSetting("Fade Time", "Seconds the highlight stays", 1.0, 0.1, 1.5, 0.1));
    private BlockPos renderPos;
    private long renderTime;
    private double renderDamage;
    private double plannedDamage;
    private boolean silentSwapped;
    private boolean forceAccept;

    private static int nextPredictionSequence(ClientWorld world) {
        if (world == null) return 0;
        try (PendingUpdateManager pending = world.getPendingUpdateManager().incrementSequence()) {
            return pending.getSequence();
        }
    }

    private static void syncSelectedSlot() {
        if (mc.interactionManager != null && mc.player != null) {
            ((dev.horizon.mixin.SequencedPacketInvoker) mc.interactionManager).horizon$syncSlot();
        }
    }

    private static void setLastSelectedSlot(int slot) {
        if (mc.interactionManager != null) {
            ((dev.horizon.mixin.InteractionManagerAccessor) mc.interactionManager).horizon$setLastSelectedSlot(slot);
        }
    }

    @Override
    public PlacementPreview placementHighlight() {
        return this.placementPreview;
    }

    public static AutoCrystalV2 getAutoCrystal() {
        return autoCrystal;
    }

    public List<Setting<?>> placeSettings() {
        return List.of(this.place, this.breakValue, this.range, this.placeRange, this.breakRange, this.placeDelay, this.y, this.responseTimeout, this.scanInterval, this.autoSwitch);
    }

    public List<Setting<?>> breakSettings() {
        return List.of(this.placeObsidian, this.obsidianMode, this.obsidianGain, this.obsidianDelay);
    }

    public List<Setting<?>> targetSettings() {
        return List.of(this.players, this.mobs, this.targetRange, this.predictTicks);
    }

    public List<Setting<?>> rotationSettings() {
        return List.of(this.rotation, this.turnSpeed, this.aimHold);
    }

    public List<Setting<?>> damageSettings() {
        return List.of(this.minDamage, this.facePlaceHealth, this.antiSelf, this.x, this.pauseUsingItem, this.pauseWeakness, this.pauseOnKill, this.killPause);
    }

    public AutoCrystalV2() {
        super("AutoCrystal V2", "Zio style crystal logic (damage rules, face place, pauses, silent swap) with the Zenoware rotation", Category.COMBAT, -1);
        autoCrystal = this;
        this.turnSpeed.visibleWhen(() -> this.rotation.is("Visible"));
        this.placeRange.visibleWhen(this.place::getValue);
        this.placeDelay.visibleWhen(this.place::getValue);
        this.placeObsidian.visibleWhen(this.place::getValue);
        this.obsidianMode.visibleWhen(() -> (Boolean)this.place.getValue() != false && (Boolean)this.placeObsidian.getValue() != false);
        this.obsidianGain.visibleWhen(() -> (Boolean)this.place.getValue() != false && (Boolean)this.placeObsidian.getValue() != false && this.obsidianMode.is("Best"));
        this.obsidianDelay.visibleWhen(() -> (Boolean)this.place.getValue() != false && (Boolean)this.placeObsidian.getValue() != false);
        this.breakRange.visibleWhen(this.breakValue::getValue);
        this.y.visibleWhen(this.breakValue::getValue);
        this.x.visibleWhen(this.antiSelf::getValue);
        this.killPause.visibleWhen(this.pauseOnKill::getValue);
        this.pauseOnKill.onChanged(bl -> {
            if (!bl.booleanValue()) {
                this.longValue3 = 0L;
            }
        });
        this.rotation.onChanged(string -> {
            this.cancel();
            this.clearLockedPlace();
            this.claimView();
        });
        for (Setting setting2 : List.of(this.workWithCrystal, this.workWithSword, this.workWithTotem, this.workWithFist, this.switchDelayMin, this.switchDelayMax, this.placeDelayMin, this.placeDelayMax, this.breakDelayMin, this.breakDelayMax, this.swapBack, this.swapBackDelayMin, this.z)) {
            setting2.visibleWhen(() -> false);
        }
        this.registerSettings();
        this.placementPreview = new PlacementPreview(this, setting -> this.addSetting(setting), 0.5, 0.3);
    }

    private <T extends Setting<?>> T hidden(T t) {
        return t;
    }

    private void registerSettings() {
        for (Setting setting : List.of(this.rotation, this.turnSpeed, this.aimHold, this.zPlace, this.zSequential, this.zPlaceDelay, this.zPlaceRange, this.zPlaceMin, this.zPlaceMaxSelf, this.zDamageRatio, this.zBreak, this.zInstant, this.zBreakDelay, this.zBreakRange, this.zBreakMin, this.zBreakMaxSelf, this.zAntiSuicide, this.zTicksExisted, this.zBasePlace, this.zBasePlaceDelay, this.zFacePlace, this.zFacePlaceHealth, this.zFacePlaceArmor, this.zShieldBreaker, this.zPauseMining, this.zPauseEating, this.zPauseMending, this.zTargetRange, this.zIgnoreNakeds, this.zAntiFriendKill, this.predictTicks, this.zAutoSwap, this.zSwapBack, this.zSwapDelay, this.zRender, this.zFillOpacity, this.zLineWidth, this.zRenderDamage, this.zFade, this.zFadeTime)) {
            this.addSetting(setting);
        }
        this.zSequential.visibleWhen(() -> (Boolean)this.zPlace.getValue() != false && (Boolean)this.zBreak.getValue() != false);
        this.zInstant.visibleWhen(this.zBreak::getValue);
        this.zPlaceDelay.visibleWhen(this.zPlace::getValue);
        this.zPlaceRange.visibleWhen(this.zPlace::getValue);
        this.zPlaceMin.visibleWhen(this.zPlace::getValue);
        this.zPlaceMaxSelf.visibleWhen(this.zPlace::getValue);
        this.zDamageRatio.visibleWhen(this.zPlace::getValue);
        this.zBreakDelay.visibleWhen(this.zBreak::getValue);
        this.zBreakRange.visibleWhen(this.zBreak::getValue);
        this.zBreakMin.visibleWhen(this.zBreak::getValue);
        this.zBreakMaxSelf.visibleWhen(this.zBreak::getValue);
        this.zTicksExisted.visibleWhen(this.zBreak::getValue);
        this.zBasePlaceDelay.visibleWhen(this.zBasePlace::getValue);
        this.zFacePlaceHealth.visibleWhen(this.zFacePlace::getValue);
        this.zFacePlaceArmor.visibleWhen(this.zFacePlace::getValue);
        this.zShieldBreaker.visibleWhen(this.zFacePlace::getValue);
        this.zSwapBack.visibleWhen(() -> this.zAutoSwap.is("Normal"));
        this.zSwapDelay.visibleWhen(() -> !this.zAutoSwap.is("None"));
        this.zFillOpacity.visibleWhen(this.zRender::getValue);
        this.zLineWidth.visibleWhen(this.zRender::getValue);
        this.zRenderDamage.visibleWhen(this.zRender::getValue);
        this.zFade.visibleWhen(this.zRender::getValue);
        this.zFadeTime.visibleWhen(this.zRender::getValue);
    }

    private static <T> void put(Setting<T> setting, T t) {
        if (!Objects.equals(setting.getValue(), t)) {
            setting.setValue(t);
        }
    }

    private void syncLegacy() {
        AutoCrystalV2.put(this.place, (Boolean)this.zPlace.getValue());
        AutoCrystalV2.put(this.breakValue, (Boolean)this.zBreak.getValue());
        AutoCrystalV2.put(this.range, 6.0);
        AutoCrystalV2.put(this.placeRange, (Double)this.zPlaceRange.getValue());
        AutoCrystalV2.put(this.breakRange, (Double)this.zBreakRange.getValue());
        double d = (Double)this.zPlaceDelay.getValue();
        double d2 = (Double)this.zBreakDelay.getValue();
        double d3 = (Double)this.zBasePlaceDelay.getValue();
        AutoCrystalV2.put(this.placeDelayMin, d);
        AutoCrystalV2.put(this.placeDelayMax, d);
        AutoCrystalV2.put(this.breakDelayMin, d2);
        AutoCrystalV2.put(this.breakDelayMax, d2);
        AutoCrystalV2.put(this.placeDelay, d <= 0.0 ? 0.0 : Math.floor(d / 50.0));
        AutoCrystalV2.put(this.y, d2 <= 0.0 ? 0.0 : Math.floor(d2 / 50.0));
        AutoCrystalV2.put(this.placeObsidian, (Boolean)this.zBasePlace.getValue());
        AutoCrystalV2.put(this.obsidianDelay, d3 <= 0.0 ? 0.0 : Math.floor(d3 / 50.0));
        AutoCrystalV2.put(this.autoSwitch, !this.zAutoSwap.is("None"));
        AutoCrystalV2.put(this.swapBack, this.zAutoSwap.is("Silent") || (Boolean)this.zSwapBack.getValue() != false);
        AutoCrystalV2.put(this.switchDelayMin, (Double)this.zSwapDelay.getValue() * 50.0);
        AutoCrystalV2.put(this.switchDelayMax, (Double)this.zSwapDelay.getValue() * 50.0);
        AutoCrystalV2.put(this.pauseUsingItem, (Boolean)this.zPauseEating.getValue());
        AutoCrystalV2.put(this.targetRange, (Double)this.zTargetRange.getValue());
        AutoCrystalV2.put(this.players, true);
        AutoCrystalV2.put(this.mobs, false);
        if (!this.obsidianMode.is("Best")) {
            this.obsidianMode.setValue("Best");
        }
    }

    private boolean placeDelayReady() {
        double d = (Double)this.zPlaceDelay.getValue();
        return d <= 0.0 || (double)(System.currentTimeMillis() - this.lastPlaceMs) >= d;
    }

    private boolean breakDelayReady() {
        double d = (Double)this.zBreakDelay.getValue();
        return d <= 0.0 || (double)(System.currentTimeMillis() - this.lastBreakMs) >= d;
    }

    private boolean basePlaceDelayReady() {
        double d = (Double)this.zBasePlaceDelay.getValue();
        return d <= 0.0 || (double)(System.currentTimeMillis() - this.lastBasePlaceMs) >= d;
    }

    private int pendingPlaceTimeoutTicks() {
        int n = ((Double)this.responseTimeout.getValue()).intValue();
        if ((Double)this.zPlaceDelay.getValue() <= 0.0) {
            return Math.max(2, Math.min(n, 6));
        }
        return Math.clamp((long)n, 2, 40);
    }

    private int breakDelayTicks() {
        double d = (Double)this.zBreakDelay.getValue();
        return d <= 0.0 ? 0 : (int)Math.floor(d / 50.0);
    }

    private int placeDelayTicks() {
        double d = (Double)this.zPlaceDelay.getValue();
        return d <= 0.0 ? 0 : (int)Math.floor(d / 50.0);
    }

    private int obsidianDelayTicks() {
        double d = (Double)this.zBasePlaceDelay.getValue();
        return d <= 0.0 ? 0 : (int)Math.floor(d / 50.0);
    }

    private boolean canPlaceNow(long l) {
        if (!this.placeDelayReady()) {
            return false;
        }
        if (((Boolean)this.zSequential.getValue()).booleanValue()) {
            return this.crystalTimingTracker.canPlaceSequential(l);
        }
        return this.crystalTimingTracker.canPlace(l);
    }

    private boolean canAct() {
        if (!this.baseCanAct()) {
            return false;
        }
        if (((Boolean)this.zPauseMining.getValue()).booleanValue() && AutoCrystalV2.mc.interactionManager != null && AutoCrystalV2.mc.interactionManager.isBreakingBlock()) {
            return false;
        }
        return (Boolean)this.zPauseMending.getValue() == false || !AutoCrystalV2.mc.options.useKey.isPressed() || !AutoCrystalV2.mc.player.getMainHandStack().isOf(Items.EXPERIENCE_BOTTLE) && !AutoCrystalV2.mc.player.getOffHandStack().isOf(Items.EXPERIENCE_BOTTLE);
    }

    private static boolean hasArmor(PlayerEntity class_16572) {
        for (EquipmentSlot class_13042 : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            if (class_16572.getEquippedStack(class_13042).isEmpty()) continue;
            return true;
        }
        return false;
    }

    private static float lowestArmorPercent(PlayerEntity class_16572) {
        float f = 100.0f;
        for (EquipmentSlot class_13042 : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            ItemStack class_17992 = class_16572.getEquippedStack(class_13042);
            if (class_17992.isEmpty() || !class_17992.isDamageable() || class_17992.getMaxDamage() <= 0) continue;
            f = Math.min(f, (float)(class_17992.getMaxDamage() - class_17992.getDamage()) * 100.0f / (float)class_17992.getMaxDamage());
        }
        return f;
    }

    private boolean facePlaceActive(LivingEntity class_13092) {
        PlayerEntity class_16572;
        if (!((Boolean)this.zFacePlace.getValue()).booleanValue()) {
            return false;
        }
        if (AutoCrystalV2.totalHealth(class_13092) <= (Double)this.zFacePlaceHealth.getValue()) {
            return true;
        }
        if (class_13092 instanceof PlayerEntity && (double)AutoCrystalV2.lowestArmorPercent(class_16572 = (PlayerEntity)class_13092) <= (Double)this.zFacePlaceArmor.getValue()) {
            return true;
        }
        return (Boolean)this.zShieldBreaker.getValue() != false && class_13092.isUsingItem() && class_13092.getActiveItem().isOf(Items.SHIELD);
    }

    private double minDamageFor(LivingEntity class_13092, boolean bl) {
        if (this.facePlaceActive(class_13092)) {
            return 0.6;
        }
        if (AutoCrystalV2.mc.world.getBlockState(class_13092.getBlockPos()).isOf(Blocks.NETHER_PORTAL)) {
            return 0.6;
        }
        double d = bl ? (Double)this.zBreakMin.getValue() : (Double)this.zPlaceMin.getValue();
        return Math.min(d, AutoCrystalV2.totalHealth(class_13092));
    }

    private boolean rejectDamage(Snapshot snapshot, double d, boolean bl) {
        LivingEntity class_13092 = snapshot.target();
        double d2 = snapshot.damage();
        boolean bl2 = class_13092.getOffHandStack().isOf(Items.TOTEM_OF_UNDYING) || class_13092.getMainHandStack().isOf(Items.TOTEM_OF_UNDYING);
        boolean bl3 = snapshot.lethal() && !bl2;
        boolean bl4 = AutoCrystalV2.mc.player.isHolding(Items.TOTEM_OF_UNDYING);
        double d3 = AutoCrystalV2.mc.player.getHealth() + AutoCrystalV2.mc.player.getAbsorptionAmount();
        if (d >= d3 && ((Boolean)this.zAntiSuicide.getValue()).booleanValue() && (!bl3 || !bl4)) {
            return true;
        }
        if (bl3) {
            return false;
        }
        if (!bl && d > 0.0 && d2 / d < (Double)this.zDamageRatio.getValue()) {
            return true;
        }
        if (!(d2 >= AutoCrystalV2.totalHealth(class_13092))) {
            if (!(d2 >= this.minDamageFor(class_13092, bl))) {
                return true;
            }
            double d4 = bl ? (Double)this.zBreakMaxSelf.getValue() : (Double)this.zPlaceMaxSelf.getValue();
            if (!(d <= d4)) {
                return true;
            }
        }
        return false;
    }

    private boolean wouldKillFriend(Vec3d VanillaChestLootTableGenerator, BlockPos class_23382) {
        MCFriend mCFriend = Zenoware.getInstance().getModuleManager().get(MCFriend.class);
        if (mCFriend == null) {
            return false;
        }
        for (PlayerEntity class_16572 : AutoCrystalV2.mc.world.getPlayers()) {
            if (class_16572 == AutoCrystalV2.mc.player || !mCFriend.contains(class_16572.getName().getString()) || !((double)ExplosionDamage.crystalDamageAtBlock((LivingEntity)class_16572, VanillaChestLootTableGenerator, class_23382, Vec3d.ZERO) >= AutoCrystalV2.totalHealth((LivingEntity)class_16572))) continue;
            return true;
        }
        return false;
    }

    private List<LivingEntity> collectTargets() {
        ArrayList<LivingEntity> arrayList = new ArrayList<LivingEntity>();
        for (Entity class_12972 : AutoCrystalV2.mc.world.getEntities()) {
            LivingEntity class_13093;
            if (!(class_12972 instanceof LivingEntity) || !this.isValidTarget(class_13093 = (LivingEntity)class_12972)) continue;
            arrayList.add(class_13093);
        }
        arrayList.sort(Comparator.comparingDouble(class_13092 -> AutoCrystalV2.mc.player.squaredDistanceTo((Entity)class_13092)));
        return arrayList.size() > 8 ? new ArrayList<LivingEntity>(arrayList.subList(0, 8)) : arrayList;
    }

    private boolean ready() {
        return this.isEnabled() && this.isRuntimeActive() && this.isInGame() && AutoCrystalV2.mc.player != null && AutoCrystalV2.mc.world != null && AutoCrystalV2.mc.interactionManager != null && InteractionCoordinator.mayAct(this) && this.canAct();
    }

    private boolean isCrystalOnBase(EndCrystalEntity class_15112, BlockPos class_23382) {
        if (class_15112 == null || class_23382 == null) {
            return false;
        }
        BlockPos class_23383 = class_23382.up();
        if (class_15112.getBlockPos().equals((Object)class_23383)) {
            return true;
        }
        return class_15112.getEntityPos().squaredDistanceTo(Vec3d.ofBottomCenter((Vec3i)class_23383)) <= 0.36;
    }

    private EndCrystalEntity findCrystalOnBase(BlockPos class_23382) {
        if (class_23382 == null || AutoCrystalV2.mc.world == null) {
            return null;
        }
        Box HorizontalFacingBlock = new Box(class_23382.up()).stretch(0.0, 1.0, 0.0);
        for (Entity class_12973 : AutoCrystalV2.mc.world.getOtherEntities((Entity)null, HorizontalFacingBlock, class_12972 -> class_12972 instanceof EndCrystalEntity && class_12972.isAlive() && !class_12972.isRemoved())) {
            EndCrystalEntity class_15112 = (EndCrystalEntity)class_12973;
            if (!this.isCrystalOnBase(class_15112, class_23382)) continue;
            return class_15112;
        }
        return null;
    }

    private boolean isLockedBaseValid(BlockPos class_23382) {
        if (class_23382 == null || AutoCrystalV2.mc.world == null || AutoCrystalV2.mc.player == null) {
            return false;
        }
        BlockState class_26802 = AutoCrystalV2.mc.world.getBlockState(class_23382);
        if (!class_26802.isOf(Blocks.OBSIDIAN) && !class_26802.isOf(Blocks.BEDROCK)) {
            return false;
        }
        Vec3d VanillaChestLootTableGenerator = AutoCrystalV2.mc.player.getEyePos();
        double d = Math.max(this.reach(), this.breakReach()) + 1.0;
        if (VanillaChestLootTableGenerator.squaredDistanceTo(Vec3d.ofCenter((Vec3i)class_23382)) > d * d) {
            return false;
        }
        return (Boolean)this.breakValue.getValue() == false || !(RayBoxMath.distanceTo(VanillaChestLootTableGenerator, AutoCrystalV2.crystalBox(class_23382)) > this.breakReach() + 1.0E-6);
    }

    private Vec3d lockedCrystalAimPoint(BlockPos class_23382) {
        EndCrystalEntity class_15112 = this.findCrystalOnBase(class_23382);
        if (class_15112 != null) {
            Optional<Vec3d> optional = this.breakPoint(class_15112, null);
            if (optional.isPresent()) {
                return optional.get();
            }
            return class_15112.getBoundingBox().getCenter();
        }
        return AutoCrystalV2.crystalBox(class_23382).getCenter();
    }

    private void lockOntoPlacedCrystal(BlockPos class_23382, long l) {
        this.lockedPlaceBase = class_23382.toImmutable();
        this.lockedPlaceExpireTick = l + (long)this.pendingPlaceTimeoutTicks();
        this.stickyBase = class_23382.toImmutable();
        this.blockPos = class_23382.toImmutable();
        this.lastAimedBase = class_23382.toImmutable();
        if (AutoCrystalV2.mc.player != null && AutoCrystalV2.mc.world != null) {
            this.lock = AutoCrystalV2.mc.player;
            this.lock2 = AutoCrystalV2.mc.world;
            this.intValue = AutoCrystalV2.mc.player.age;
        }
    }

    private void clearLockedPlace() {
        this.lockedPlaceBase = null;
        this.lockedPlaceExpireTick = 0L;
    }

    private void aimZenowareAt(Vec3d VanillaChestLootTableGenerator) {
        if (!this.rotation.is("Visible") || VanillaChestLootTableGenerator == null || AutoCrystalV2.mc.player == null || AutoCrystalV2.mc.world == null) {
            return;
        }
        if (!ViewController.isOwner(ViewController.Owner.AUTOCRYSTAL)) {
            this.clickTiming.reset();
            return;
        }
        ViewController.acquire(ViewController.Owner.AUTOCRYSTAL);
        this.lock = AutoCrystalV2.mc.player;
        this.lock2 = AutoCrystalV2.mc.world;
        this.intValue = AutoCrystalV2.mc.player.age;
        float[] fArray = RotationArbiter.anglesBetween(AutoCrystalV2.mc.player.getEyePos(), VanillaChestLootTableGenerator);
        float[] fArray2 = ClickTiming.jitterAngles(AutoCrystalV2.mc.player.getYaw(), AutoCrystalV2.mc.player.getPitch(), fArray[0], fArray[1], (Double)this.turnSpeed.getValue());
        RotationArbiter.apply(RotationArbiter.Owner.AUTOCRYSTAL, fArray2[0], fArray2[1], 1.0);
        RotationArbiter.release();
    }

    private BlockHitResult rayHitBlockIgnoringCrystals(BlockPos class_23382, double d, Vec3d VanillaChestLootTableGenerator) {
        Vec3d WallPlayerSkullBlock;
        if (!InteractionCoordinator.canAct() || AutoCrystalV2.mc.player == null || AutoCrystalV2.mc.world == null) {
            return null;
        }
        double d2 = Math.max(0.0, Math.min(d, AutoCrystalV2.mc.player.getBlockInteractionRange()));
        Vec3d VanillaEntityLootTableGenerator = AutoCrystalV2.mc.player.getEyePos();
        BlockHitResult class_39652 = AutoCrystalV2.mc.world.raycast(new RaycastContext(VanillaEntityLootTableGenerator, WallPlayerSkullBlock = VanillaEntityLootTableGenerator.add(VanillaChestLootTableGenerator.normalize().multiply(d2)), RaycastContext.ShapeType.OUTLINE, RaycastContext.FluidHandling.NONE, (Entity)AutoCrystalV2.mc.player));
        if (class_39652.getType() == HitResult.Type.BLOCK && class_39652.getBlockPos().equals((Object)class_23382)) {
            for (Entity class_12972 : AutoCrystalV2.mc.world.getOtherEntities((Entity)AutoCrystalV2.mc.player, new Box(VanillaEntityLootTableGenerator, WallPlayerSkullBlock).expand(1.0))) {
                if (class_12972 instanceof EndCrystalEntity || !class_12972.canHit() || class_12972.isSpectator() || !RayBoxMath.intersects(VanillaEntityLootTableGenerator, class_39652.getPos(), class_12972.getBoundingBox())) continue;
                return null;
            }
            return class_39652;
        }
        return null;
    }

    private BlockHitResult findSequentialPlaceHit(BlockPos class_23382) {
        double d = this.reach();
        Vec3d VanillaChestLootTableGenerator = AutoCrystalV2.mc.player.getEyePos();
        BlockHitResult class_39652 = this.rayHitBlockIgnoringCrystals(class_23382, d, AutoCrystalV2.mc.player.getRotationVector());
        if (class_39652 != null) {
            return class_39652;
        }
        BlockHitResult class_39653 = null;
        double d2 = Double.MAX_VALUE;
        for (Vec3d WallPlayerSkullBlock : AutoCrystalV2.adjacentFaces(class_23382, VanillaChestLootTableGenerator)) {
            double d3;
            BlockHitResult class_39654 = this.rayHitBlockIgnoringCrystals(class_23382, d, WallPlayerSkullBlock.subtract(VanillaChestLootTableGenerator));
            if (class_39654 == null || !((d3 = VanillaChestLootTableGenerator.squaredDistanceTo(class_39654.getPos())) < d2)) continue;
            d2 = d3;
            class_39653 = class_39654;
        }
        return class_39653;
    }

    private void sequentialPlace(BlockPos class_23382) {
        if (!(class_23382 != null && ((Boolean)this.zSequential.getValue()).booleanValue() && ((Boolean)this.zPlace.getValue()).booleanValue() && this.ready() && this.crystalSlot() != -1)) {
            return;
        }
        long l = AutoCrystalV2.mc.world.getTime();
        if (!this.canPlaceNow(l)) {
            return;
        }
        ClientWorld NarrationMessageBuilder = AutoCrystalV2.mc.world;
        BlockState class_26802 = NarrationMessageBuilder.getBlockState(class_23382);
        if (!class_26802.isOf(Blocks.OBSIDIAN) && !class_26802.isOf(Blocks.BEDROCK) || !NarrationMessageBuilder.isAir(class_23382.up())) {
            return;
        }
        for (Entity class_12972 : NarrationMessageBuilder.getOtherEntities(null, new Box(class_23382.up()).stretch(0.0, 1.0, 0.0))) {
            if (class_12972 instanceof EndCrystalEntity) continue;
            return;
        }
        double d = this.reach();
        if (AutoCrystalV2.mc.player.getEyePos().squaredDistanceTo(Vec3d.ofCenter((Vec3i)class_23382)) > (d + 1.0) * (d + 1.0)) {
            return;
        }
        Snapshot snapshot = this.evaluateAt(Vec3d.ofBottomCenter((Vec3i)class_23382.up()), this.collectTargets(), null, class_23382, true, false);
        if (snapshot == null) {
            return;
        }
        this.plannedDamage = snapshot.damage();
        this.placeCrystal(class_23382, true);
    }

    @Override
    public void onEntitySpawn(EntitySpawnS2CPacket class_26042) {
        if (class_26042.getEntityType() != EntityType.END_CRYSTAL || !((Boolean)this.zInstant.getValue()).booleanValue() || !((Boolean)this.zBreak.getValue()).booleanValue()) {
            return;
        }
        MinecraftClient class_3102 = mc;
        if (class_3102.world == null || class_3102.player == null) {
            return;
        }
        Entity class_12972 = class_3102.world.getEntityById(class_26042.getEntityId());
        if (class_12972 instanceof EndCrystalEntity) {
            EndCrystalEntity class_15112 = (EndCrystalEntity)class_12972;
            if (this.ready()) {
                this.instantBreak(class_15112);
            }
        }
    }

    private void instantBreak(EndCrystalEntity class_15112) {
        if (this.hasWeakness() || !this.breakDelayReady()) {
            return;
        }
        if (this.lockedPlaceBase != null && !this.isCrystalOnBase(class_15112, this.lockedPlaceBase)) {
            return;
        }
        long l = AutoCrystalV2.mc.world.getTime();
        if (!this.crystalTimingTracker.canBreak(l, class_15112.getId())) {
            return;
        }
        if (InteractionCoordinator.distanceTo((Entity)class_15112) > this.breakReach() || !InteractionCoordinator.isTurnOf((Entity)class_15112, this.breakReach())) {
            return;
        }
        if (this.evaluate(class_15112.getEntityPos(), this.collectTargets()) == null) {
            return;
        }
        BlockPos class_23382 = class_15112.getBlockPos().down();
        AutoCrystalV2.mc.interactionManager.attackEntity((PlayerEntity)AutoCrystalV2.mc.player, (Entity)class_15112);
        AutoCrystalV2.mc.player.swingHand(Hand.MAIN_HAND);
        this.lastBreakMs = System.currentTimeMillis();
        this.crystalTimingTracker.recordBreakExact(l, class_15112.getId(), this.breakDelayTicks(), ((Double)this.responseTimeout.getValue()).intValue());
        this.crystalTimingTracker.clearPendingPlace();
        if (this.lockedPlaceBase != null && this.isCrystalOnBase(class_15112, this.lockedPlaceBase)) {
            this.clearLockedPlace();
        }
        this.text3 = "Instant break";
        this.sequentialPlace(class_23382);
    }

    private boolean silent() {
        return this.zAutoSwap.is("Silent");
    }

    private void swapTo(int n) {
        if (this.silent()) {
            mc.getNetworkHandler().sendPacket((Packet)new UpdateSelectedSlotC2SPacket(n));
            this.silentSwapped = true;
        } else {
            AutoCrystalV2.mc.player.getInventory().setSelectedSlot(n);
            AutoCrystalV2.syncInteractionManagerSlot();
        }
    }

    private void swapBackTo(int n) {
        if (this.silentSwapped) {
            mc.getNetworkHandler().sendPacket((Packet)new UpdateSelectedSlotC2SPacket(n));
            AutoCrystalV2.setLastSelectedSlot(n);
            this.silentSwapped = false;
        } else {
            AutoCrystalV2.mc.player.getInventory().setSelectedSlot(n);
            AutoCrystalV2.syncInteractionManagerSlot();
        }
    }

    private ActionResult sendSilentInteractBlock(Hand class_12682, BlockHitResult class_39652) {
        int n = AutoCrystalV2.nextPredictionSequence(AutoCrystalV2.mc.world);
        mc.getNetworkHandler().sendPacket((Packet)new PlayerInteractBlockC2SPacket(class_12682, class_39652, n));
        return ActionResult.SUCCESS;
    }

    /*
     * WARNING - Removed try catching itself - possible behaviour change.
     */
    private ActionResult swapAndPlace(int n, Hand class_12682, BlockHitResult class_39652) {
        boolean bl;
        int n2 = AutoCrystalV2.mc.player.getInventory().getSelectedSlot();
        boolean bl2 = n >= 0 && n != n2;
        boolean bl3 = bl = bl2 && this.silent();
        if (bl) {
            try {
                this.swapTo(n);
                ActionResult class_12692 = this.sendSilentInteractBlock(class_12682, class_39652);
                return class_12692;
            }
            finally {
                this.swapBackTo(n2);
            }
        }
        try {
            if (bl2) {
                this.swapTo(n);
            } else {
                AutoCrystalV2.syncInteractionManagerSlot();
            }
            ActionResult class_12693 = AutoCrystalV2.mc.interactionManager.interactBlock(AutoCrystalV2.mc.player, class_12682, class_39652);
            return class_12693;
        }
        finally {
            if (bl2 && ((Boolean)this.zSwapBack.getValue()).booleanValue()) {
                this.swapBackTo(n2);
            }
        }
    }

    private boolean accepted(ActionResult class_12692, boolean bl) {
        return class_12692.isAccepted() || this.forceAccept || bl && this.silentSwapped && class_12692 != ActionResult.FAIL;
    }

    private void markRender(BlockPos class_23382) {
        this.renderPos = class_23382.toImmutable();
        this.renderTime = System.currentTimeMillis();
        this.renderDamage = this.plannedDamage;
    }

    public void renderWorld(Camera class_41842) {
        float f;
        if (!((Boolean)this.zRender.getValue()).booleanValue() || this.renderPos == null) {
            return;
        }
        float f2 = (float)(System.currentTimeMillis() - this.renderTime) / 1000.0f;
        float f3 = ((Double)this.zFadeTime.getValue()).floatValue();
        float f4 = (Boolean)this.zFade.getValue() != false ? 1.0f - f2 / f3 : (f = f2 < f3 ? 1.0f : 0.0f);
        if (f <= 0.01f) {
            return;
        }
        int n = Theme.accent() & 0xFFFFFF;
        int n2 = Math.round(255.0f * ((Double)this.zFillOpacity.getValue()).floatValue() / 100.0f * f) << 24 | n;
        int n3 = Math.round(230.0f * f) << 24 | n;
        Box HorizontalFacingBlock = new Box(this.renderPos).expand(0.002);
        GizmoDrawing.box((Box)HorizontalFacingBlock, (DrawStyle)DrawStyle.filled((int)n2));
        float f5 = ((Double)this.zLineWidth.getValue()).floatValue();
        double[] dArray = new double[]{HorizontalFacingBlock.minX, HorizontalFacingBlock.maxX};
        double[] dArray2 = new double[]{HorizontalFacingBlock.minY, HorizontalFacingBlock.maxY};
        double[] dArray3 = new double[]{HorizontalFacingBlock.minZ, HorizontalFacingBlock.maxZ};
        for (int i = 0; i < 2; ++i) {
            for (int j = 0; j < 2; ++j) {
                GizmoDrawing.line((Vec3d)new Vec3d(dArray[0], dArray2[i], dArray3[j]), (Vec3d)new Vec3d(dArray[1], dArray2[i], dArray3[j]), (int)n3, (float)f5);
                GizmoDrawing.line((Vec3d)new Vec3d(dArray[i], dArray2[0], dArray3[j]), (Vec3d)new Vec3d(dArray[i], dArray2[1], dArray3[j]), (int)n3, (float)f5);
                GizmoDrawing.line((Vec3d)new Vec3d(dArray[i], dArray2[j], dArray3[0]), (Vec3d)new Vec3d(dArray[i], dArray2[j], dArray3[1]), (int)n3, (float)f5);
            }
        }
        if (((Boolean)this.zRenderDamage.getValue()).booleanValue() && this.renderDamage > 0.0) {
            GizmoDrawing.blockLabel((String)String.format(Locale.ROOT, "%.1f", this.renderDamage), (BlockPos)this.renderPos.up(), (int)0, (int)-1, (float)0.5f);
        }
    }

    public static AutoCrystalV2 active() {
        AutoCrystalV2 autoCrystalV2 = autoCrystal;
        return autoCrystalV2 != null && autoCrystalV2.isRuntimeActive() ? autoCrystalV2 : null;
    }

    private NumberSetting number(String string, String string2, double d, double d2, double d3, double d4) {
        return new NumberSetting(string, string2, d, d2, d3, d4);
    }

    private BooleanSetting bool(String string, String string2, boolean bl) {
        return new BooleanSetting(string, string2, bl);
    }

    private NumberSetting delaySetting(String string, double d) {
        return this.number(string, "Random delay endpoint in milliseconds; reversed endpoints are ordered automatically", d, 0.0, 500.0, 1.0);
    }

    public static long delayMs(double d, double d2, double d3) {
        long l = Math.round(Math.min(d, d2));
        long l2 = Math.round(Math.max(d, d2));
        return l + Math.min(l2 - l, (long)(Math.clamp(d3, 0.0, 1.0) * (double)(l2 - l + 1L)));
    }

    @Override
    public Module.TickPhase getTickPhase() {
        return Module.TickPhase.INTENT;
    }

    @Override
    public Set<NetworkImpact> getNetworkImpacts() {
        return Set.of(NetworkImpact.VANILLA_INPUT, NetworkImpact.SERVER_STATE_MODIFYING);
    }

    @Override
    public String getStatus() {
        return this.isEnabled() ? this.text3 : "";
    }

    @Override
    public void onEnable() {
        AutoCrystal autoCrystal = AutoCrystal.getAutoCrystal();
        if (autoCrystal != null && autoCrystal.isEnabled()) {
            autoCrystal.disable();
        }
        this.reset();
        this.placementPreview.onToggle();
        ClientLog.info("AutoCrystal", "Autonomous target selection enabled; native reach, damage limits and final look-ray validation; obsidian bases {}", (Boolean)this.placeObsidian.getValue() != false ? this.obsidianMode.getValue() : "off");
    }

    @Override
    public void onDisable() {
        this.reset();
        ClientLog.info("AutoCrystal", "Autonomous actions cancelled; target and server-response waits cleared", new Object[0]);
    }

    private void reset() {
        if (this.silentSwapped && AutoCrystalV2.mc.player != null && mc.getNetworkHandler() != null) {
            this.swapBackTo(AutoCrystalV2.mc.player.getInventory().getSelectedSlot());
        }
        this.crystalTimingTracker.reset();
        this.cancel();
        this.clearLockedPlace();
        this.stickyBase = null;
        this.pendingObsidianPos = null;
        this.lastAimedBase = null;
        this.lastPlaceMs = 0L;
        this.lastBreakMs = 0L;
        this.lastBasePlaceMs = 0L;
        this.claimView();
        this.placementPreview.clearFades();
        this.clientPlayerEntity = null;
        this.clientWorld = null;
        this.blockPos = null;
        this.livingEntity = null;
        this.longValue3 = 0L;
        this.longValue = 0L;
        this.vec3dByLivingEntity.clear();
        this.text3 = "Waiting for a target";
    }

    @Override
    public boolean allowsScreenInteractions() {
        return true;
    }

    private boolean baseCanAct() {
        return !(!this.isRuntimeActive() || !this.isInGame() || !InteractionCoordinator.mayAct(this) || !mc.isWindowFocused() || !this.isVisibleMode() || (Boolean)this.pauseUsingItem.getValue() != false && AutoCrystalV2.mc.player.isUsingItem() || (Boolean)this.pauseWeakness.getValue() != false && this.hasWeakness());
    }

    private boolean isVisibleMode() {
        ViewController.Owner owner = ViewController.getOwner();
        return this.rotation.is("Visible") ? ViewController.isOwner(ViewController.Owner.AUTOCRYSTAL) : owner == ViewController.Owner.NONE;
    }

    private void claimView() {
        this.lock2 = null;
        this.lock = null;
        ViewController.tick(ViewController.Owner.AUTOCRYSTAL);
    }

    @Override
    public boolean isRendering() {
        if (!this.isEnabled()) {
            return false;
        }
        if (this.isRuntimeActive() && this.rotation.is("Visible") && AutoCrystalV2.mc.player != null && AutoCrystalV2.mc.world != null && this.lock == AutoCrystalV2.mc.player && this.lock2 == AutoCrystalV2.mc.world && AutoCrystalV2.mc.player.age >= this.intValue && (!((Boolean)this.pauseUsingItem.getValue()).booleanValue() || !AutoCrystalV2.mc.player.isUsingItem())) {
            int n = AutoCrystalV2.mc.player.age - this.intValue;
            long l = AutoCrystalV2.mc.world.getTime();
            boolean bl = this.lockedPlaceBase != null && l <= this.lockedPlaceExpireTick;
            return bl || n <= 1 || (this.crystalTimingTracker.hasPendingPlace() || this.crystalTimingTracker.hasPendingBreak()) && (double)n <= (Double)this.responseTimeout.getValue();
        }
        return false;
    }

    @Override
    public float headYaw(float f) {
        if (this.isEnabled() && this.isRuntimeActive() && ViewController.getOwner() == ViewController.Owner.AUTOCRYSTAL) {
            AutoCrystalV2.mc.player.setHeadYaw(AutoCrystalV2.mc.player.getYaw());
            return AutoCrystalV2.mc.player.getYaw();
        }
        return f;
    }

    private boolean isValidTarget(LivingEntity class_13092) {
        return class_13092.isAlive() && !class_13092.isRemoved() && this.isEligible(class_13092);
    }

    private boolean isEligible(LivingEntity class_13092) {
        if (class_13092 == AutoCrystalV2.mc.player || class_13092.isSpectator() || class_13092.getEntityWorld() != AutoCrystalV2.mc.world || (double)AutoCrystalV2.mc.player.distanceTo((Entity)class_13092) > (Double)this.targetRange.getValue() || AutoCrystalV2.mc.player.isTeammate((Entity)class_13092)) {
            return false;
        }
        if (class_13092 instanceof PlayerEntity) {
            PlayerEntity class_16572 = (PlayerEntity)class_13092;
            if (((Boolean)this.players.getValue()).booleanValue() && !class_16572.getAbilities().invulnerable) {
                MCFriend mCFriend = Zenoware.getInstance().getModuleManager().get(MCFriend.class);
                return mCFriend == null || !mCFriend.contains(class_16572.getName().getString());
            }
            return false;
        }
        return (Boolean)this.mobs.getValue() != false && class_13092 instanceof Monster;
    }

    public static double cappedDamage(double d, double d2, double d3) {
        double d4 = d3 > 0.0 && d <= d3 ? Math.min(d2, 1.5) : d2;
        return Math.min(d4, d);
    }

    public static boolean isLethal(String string, double d, boolean bl, double d2, boolean bl2, double d3) {
        if (Double.isNaN(d)) {
            return true;
        }
        if (bl) {
            return false;
        }
        return switch (string) {
            case "Lethal" -> bl2;
            case "Damage" -> false;
            default -> bl2 || d2 >= d + d3;
        };
    }

    private Snapshot evaluate(Vec3d VanillaChestLootTableGenerator, List<LivingEntity> list) {
        return this.evaluateAt(VanillaChestLootTableGenerator, list, null, null, false, false);
    }

    private static double totalHealth(LivingEntity class_13092) {
        return class_13092.getHealth() + class_13092.getAbsorptionAmount();
    }

    private double effectiveHealth(LivingEntity class_13092) {
        return this.minDamageFor(class_13092, false);
    }

    private Vec3d velocityOf(LivingEntity class_13093) {
        int n = ((Double)this.predictTicks.getValue()).intValue();
        if (n <= 0) {
            return Vec3d.ZERO;
        }
        return this.vec3dByLivingEntity.computeIfAbsent(class_13093, class_13092 -> {
            Vec3d VanillaChestLootTableGenerator = new Vec3d(class_13092.getX() - class_13092.lastX, 0.0, class_13092.getZ() - class_13092.lastZ);
            if (!(VanillaChestLootTableGenerator.lengthSquared() < 1.0E-6) && !(VanillaChestLootTableGenerator.lengthSquared() > 1.0)) {
                Vec3d WallPlayerSkullBlock = VanillaChestLootTableGenerator.multiply((double)n);
                return AutoCrystalV2.mc.world.isSpaceEmpty((Entity)class_13092, class_13092.getBoundingBox().offset(WallPlayerSkullBlock)) ? WallPlayerSkullBlock : Vec3d.ZERO;
            }
            return Vec3d.ZERO;
        });
    }

    private Snapshot evaluateAt(Vec3d VanillaChestLootTableGenerator, List<LivingEntity> list, State state, BlockPos class_23382, boolean bl, boolean bl2) {
        boolean bl3 = !bl;
        double d = ExplosionDamage.crystalDamageAt((LivingEntity)AutoCrystalV2.mc.player, VanillaChestLootTableGenerator, class_23382);
        if (((Boolean)this.zAntiFriendKill.getValue()).booleanValue() && this.wouldKillFriend(VanillaChestLootTableGenerator, class_23382)) {
            return null;
        }
        Snapshot snapshot = null;
        for (LivingEntity class_13092 : list) {
            boolean bl4;
            PlayerEntity class_16572;
            if (!this.isValidTarget(class_13092) || ((Boolean)this.zIgnoreNakeds.getValue()).booleanValue() && class_13092 instanceof PlayerEntity && !AutoCrystalV2.hasArmor(class_16572 = (PlayerEntity)class_13092) && !class_16572.isHolding(Items.END_CRYSTAL)) continue;
            double d2 = ExplosionDamage.crystalDamageAtBlock(class_13092, VanillaChestLootTableGenerator, class_23382, bl ? this.velocityOf(class_13092) : Vec3d.ZERO);
            boolean bl5 = bl4 = d2 >= AutoCrystalV2.totalHealth(class_13092);
            if ((this.minDamageFor(class_13092, bl3) > d2 || d2 < 0.5) && !bl4) {
                if (state == null) continue;
                state.doubleValue2 = Math.max(state.doubleValue2, d2);
                continue;
            }
            if (snapshot != null && !(d2 > snapshot.damage())) continue;
            snapshot = new Snapshot(class_13092, d2, d, bl4);
        }
        if (snapshot == null) {
            return null;
        }
        if (this.rejectDamage(snapshot, d, bl3)) {
            if (state != null) {
                ++state.intValue2;
                state.doubleValue = Math.min(state.doubleValue, d);
            }
            return null;
        }
        return snapshot;
    }

    private Optional<Vec3d> breakPoint(EndCrystalEntity class_15112, Vec3d VanillaChestLootTableGenerator) {
        return InteractionCoordinator.aimPoint((Entity)class_15112, this.breakReach(), VanillaChestLootTableGenerator == null ? class_15112.getBoundingBox().getCenter() : VanillaChestLootTableGenerator, VanillaChestLootTableGenerator);
    }

    public static Box crystalBox(BlockPos class_23382) {
        return EntityType.END_CRYSTAL.getDimensions().getBoxAt(Vec3d.ofBottomCenter((Vec3i)class_23382.up()));
    }

    public static List<Vec3d> adjacentFaces(BlockPos class_23382, Vec3d VanillaChestLootTableGenerator) {
        ArrayList<Vec3d> arrayList = new ArrayList<Vec3d>(15);
        Vec3d WallPlayerSkullBlock = Vec3d.ofCenter((Vec3i)class_23382);
        for (Direction class_23502 : DIRECTIONS) {
            int n;
            int n2;
            int n3 = class_23502.getOffsetX();
            if ((VanillaChestLootTableGenerator.x - WallPlayerSkullBlock.x - (double)n3 * 0.5) * (double)n3 + (VanillaChestLootTableGenerator.y - WallPlayerSkullBlock.y - (double)(n2 = class_23502.getOffsetY()) * 0.5) * (double)n2 + (VanillaChestLootTableGenerator.z - WallPlayerSkullBlock.z - (double)(n = class_23502.getOffsetZ()) * 0.5) * (double)n <= 0.0) continue;
            for (double[] dArray : DOUBLES) {
                double d = dArray[0];
                double d2 = dArray[1];
                arrayList.add(switch (class_23502.getAxis()) {
                    default -> throw new MatchException(null, null);
                    case Direction.Axis.Y -> new Vec3d((double)class_23382.getX() + d, (double)(class_23382.getY() + (n2 > 0 ? 1 : 0)), (double)class_23382.getZ() + d2);
                    case Direction.Axis.X -> new Vec3d((double)(class_23382.getX() + (n3 > 0 ? 1 : 0)), (double)class_23382.getY() + d, (double)class_23382.getZ() + d2);
                    case Direction.Axis.Z -> new Vec3d((double)class_23382.getX() + d, (double)class_23382.getY() + d2, (double)(class_23382.getZ() + (n > 0 ? 1 : 0)));
                });
            }
        }
        return arrayList;
    }

    @Override
    public void onTick() {
        this.syncLegacy();
        this.placementPreview.setTarget(null);
        if (!this.isInGame()) {
            this.reset();
        } else {
            String string;
            if (this.clientPlayerEntity != AutoCrystalV2.mc.player || this.clientWorld != AutoCrystalV2.mc.world) {
                this.reset();
                this.clientPlayerEntity = AutoCrystalV2.mc.player;
                this.clientWorld = AutoCrystalV2.mc.world;
            }
            this.breakCrystal();
            String string2 = string = this.text3.contains(":") ? this.text3.substring(0, this.text3.indexOf(58)) : this.text3;
            if (!string.equals(this.text2)) {
                this.text2 = string;
                ClientLog.debug("AutoCrystal", "Status: {}", this.text3);
            }
        }
    }

    /*
     * Enabled aggressive block sorting
     */
    private void breakCrystal() {
        Object object;
        EndCrystalEntity class_15112;
        Object object2;
        Object object32;
        Object object4;
        this.vec3dByLivingEntity.clear();
        if (!this.canAct()) {
            this.cancel();
            this.text3 = "Paused: held-use optimizer, screen, focus, camera, item use or weakness";
            return;
        }
        long l = AutoCrystalV2.mc.world.getTime();
        if (l < this.longValue3) {
            this.cancel();
            this.clearLockedPlace();
            this.text3 = String.format(Locale.ROOT, "Paused after kill: %.1f s left", (double)(this.longValue3 - l) / 20.0);
            return;
        }
        if (this.pendingObsidianPos != null && ((object4 = AutoCrystalV2.mc.world.getBlockState(this.pendingObsidianPos)).isOf(Blocks.OBSIDIAN) || object4.isOf(Blocks.BEDROCK) || l >= this.longValue)) {
            this.pendingObsidianPos = null;
            this.longValue = 0L;
        }
        this.crystalTimingTracker.prune(l, n -> AutoCrystalV2.mc.world.getEntityById(n) != null, class_23382 -> !AutoCrystalV2.mc.world.getOtherEntities((Entity)null, new Box(class_23382.up()).stretch(0.0, 1.0, 0.0), class_12972 -> class_12972 instanceof EndCrystalEntity).isEmpty());
        if (!this.crystalTimingTracker.hasPendingPlace() && !this.crystalTimingTracker.hasPendingBreak() && this.lockedPlaceBase == null) {
            this.blockPos = null;
        } else {
            this.placementPreview.setTarget(this.lockedPlaceBase != null ? this.lockedPlaceBase : this.blockPos);
            if (this.livingEntity != null && this.isValidTarget(this.livingEntity)) {
                SharedRenderEffects.setTarget(this.livingEntity);
            }
        }
        if (!(this.lockedPlaceBase == null || ((Boolean)this.breakValue.getValue()).booleanValue() && !this.hasWeakness() && l <= this.lockedPlaceExpireTick && this.isLockedBaseValid(this.lockedPlaceBase))) {
            this.clearLockedPlace();
        }
        if (this.snapshot2 != null && (double)(l - this.snapshot2.created()) < (Double)this.scanInterval.getValue() && this.isPlanValid(this.snapshot2) && (this.lockedPlaceBase == null || this.snapshot2.crystal() != null && this.isCrystalOnBase(this.snapshot2.crystal(), this.lockedPlaceBase))) {
            this.executePlan(this.snapshot2, l);
            return;
        }
        this.snapshot2 = null;
        object4 = new ArrayList();
        for (Object object32 : AutoCrystalV2.mc.world.getEntities()) {
            if (!(object32 instanceof LivingEntity) || !this.isValidTarget((LivingEntity)(object2 = (LivingEntity)object32))) continue;
            ((ArrayList)object4).add(object2);
        }
        ((ArrayList)object4).sort(Comparator.comparingDouble(class_13092 -> AutoCrystalV2.mc.player.squaredDistanceTo((Entity)class_13092)));
        if (((ArrayList)object4).size() > 8) {
            object4 = new ArrayList(((ArrayList)object4).subList(0, 8));
        }
        if (((ArrayList)object4).isEmpty()) {
            this.clearLockedPlace();
            this.stickyBase = null;
            this.text3 = "No target (enable Mobs to test on hostile mobs)";
            return;
        }
        if (this.lockedPlaceBase != null && ((Boolean)this.breakValue.getValue()).booleanValue() && !this.hasWeakness()) {
            class_15112 = this.findCrystalOnBase(this.lockedPlaceBase);
            if (class_15112 == null) {
                this.placementPreview.setTarget(this.lockedPlaceBase);
                this.longValue2 = l;
                this.text3 = "Waiting for crystal spawn";
                return;
            }
            object32 = this.evaluate(class_15112.getEntityPos(), (List<LivingEntity>)object4);
            if (object32 == null) {
                this.clearLockedPlace();
            } else {
                object2 = this.breakPoint(class_15112, null);
                if (((Optional)object2).isEmpty() || InteractionCoordinator.distanceTo((Entity)class_15112) > this.breakReach()) {
                    this.clearLockedPlace();
                } else {
                    if (class_15112.age >= ((Double)this.zTicksExisted.getValue()).intValue() && this.breakDelayReady() && this.crystalTimingTracker.canBreak(l, class_15112.getId())) {
                        this.snapshot2 = new Snapshot2(null, class_15112, ((Snapshot)object32).target(), l, (Vec3d)((Optional)object2).get(), null);
                        this.executePlan(this.snapshot2, l);
                        return;
                    }
                    this.placementPreview.setTarget(this.lockedPlaceBase);
                    this.longValue2 = l;
                    this.text3 = "Holding aim on placed crystal";
                    return;
                }
            }
        }
        if (((Boolean)this.breakValue.getValue()).booleanValue() && !this.hasWeakness() && this.breakDelayReady()) {
            class_15112 = null;
            object32 = null;
            object2 = null;
            for (Entity class_12972 : AutoCrystalV2.mc.world.getEntities()) {
                BlockPos class_23383;
                if (!(class_12972 instanceof EndCrystalEntity)) continue;
                EndCrystalEntity class_15113 = (EndCrystalEntity)class_12972;
                if (class_15113.age < ((Double)this.zTicksExisted.getValue()).intValue() || !this.crystalTimingTracker.canBreak(l, class_15113.getId()) || InteractionCoordinator.distanceTo((Entity)class_15113) > this.breakReach() || (object = this.evaluate(class_15113.getEntityPos(), (List<LivingEntity>)object4)) == null || object32 != null && ((Snapshot)object).value() <= ((Snapshot)object32).value() || (class_23383 = this.breakPoint(class_15113, null)).isEmpty()) continue;
                class_15112 = class_15113;
                object32 = object;
                object2 = (Vec3d)class_23383.get();
            }
            if (class_15112 != null) {
                this.snapshot2 = new Snapshot2(null, class_15112, ((Snapshot)object32).target(), l, (Vec3d)object2, null);
                this.executePlan(this.snapshot2, l);
                return;
            }
        }
        if (!((Boolean)this.zSequential.getValue()).booleanValue() && this.crystalTimingTracker.hasPendingBreak()) {
            this.text3 = "Waiting for crystal removal";
            return;
        }
        if (!((Boolean)this.place.getValue()).booleanValue()) {
            this.text3 = "No suitable crystal to break";
            return;
        }
        if (!((Boolean)this.zSequential.getValue()).booleanValue() && this.crystalTimingTracker.hasPendingPlace()) {
            this.text3 = "Waiting for crystal spawn";
            return;
        }
        if (!this.canPlaceNow(l)) {
            this.text3 = "Placement cooldown";
            return;
        }
        if (this.crystalSlot() == -1) {
            this.text3 = "No crystals in hands or hotbar";
            return;
        }
        class_15112 = null;
        object32 = null;
        object2 = null;
        State state = new State();
        if (this.stickyBase != null) {
            Entity class_12972;
            class_12972 = this.baseHit(this.stickyBase, null);
            if (class_12972 != null) {
                ++state.intValue;
                Snapshot snapshot = this.evaluateAt(Vec3d.ofBottomCenter((Vec3i)this.stickyBase.up()), (List<LivingEntity>)object4, state, null, true, false);
                if (snapshot != null) {
                    class_15112 = class_12972;
                    object32 = snapshot;
                    object2 = this.stickyBase;
                } else {
                    this.stickyBase = null;
                }
            } else {
                this.stickyBase = null;
            }
        }
        int n2 = (int)Math.ceil(this.reach());
        BlockPos class_23384 = BlockPos.ofFloored((Position)AutoCrystalV2.mc.player.getEyePos());
        for (BlockPos class_23383 : BlockPos.iterate((BlockPos)class_23384.add(-n2, -n2, -n2), (BlockPos)class_23384.add(n2, n2, n2))) {
            BlockPos class_23385;
            BlockHitResult class_39652;
            if (this.stickyBase != null && class_23383.equals((Object)this.stickyBase) || (class_39652 = this.baseHit(class_23385 = class_23383.toImmutable(), null)) == null) continue;
            ++state.intValue;
            Snapshot snapshot = this.evaluateAt(Vec3d.ofBottomCenter((Vec3i)class_23385.up()), (List<LivingEntity>)object4, state, null, true, false);
            if (snapshot == null) continue;
            if (object32 == null) {
                class_15112 = class_39652;
                object32 = snapshot;
                object2 = class_23385;
                continue;
            }
            if (this.stickyBase != null && object2.equals((Object)this.stickyBase)) {
                boolean bl;
                boolean bl2 = snapshot.lethal() && !((Snapshot)object32).lethal();
                boolean bl3 = bl = snapshot.lethal() == ((Snapshot)object32).lethal() && snapshot.damage() >= ((Snapshot)object32).damage() + 2.0;
                if (!bl2 && !bl) continue;
                class_15112 = class_39652;
                object32 = snapshot;
                object2 = class_23385;
                continue;
            }
            if (!(snapshot.value() > ((Snapshot)object32).value())) continue;
            class_15112 = class_39652;
            object32 = snapshot;
            object2 = class_23385;
        }
        if (((Boolean)this.placeObsidian.getValue()).booleanValue() && (object32 == null || !((Snapshot)object32).lethal() && !this.obsidianMode.is("Damage"))) {
            object = this.plan((List<LivingEntity>)object4, (Snapshot)object32, l, state);
            if (object != null) {
                this.snapshot2 = object;
                this.executePlan(this.snapshot2, l);
                return;
            }
            if (class_15112 == null) {
                this.text3 = this.text;
                return;
            }
        }
        if (class_15112 == null) {
            this.stickyBase = null;
            this.text3 = this.noPlanReason(state);
            return;
        }
        this.stickyBase = object2;
        this.plannedDamage = ((Snapshot)object32).damage();
        this.snapshot2 = new Snapshot2(class_15112.getBlockPos(), null, ((Snapshot)object32).target(), l, class_15112.getPos(), null);
        this.executePlan(this.snapshot2, l);
    }

    private Snapshot2 plan(List<LivingEntity> list, Snapshot snapshot, long l, State state) {
        Vec3d VanillaChestLootTableGenerator;
        Object object22;
        double d;
        boolean bl = this.obsidianMode.is("Lethal");
        double d2 = d = snapshot == null ? Double.NaN : snapshot.damage();
        if (l < this.longValue || !this.basePlaceDelayReady()) {
            this.text = "Waiting for a crystal on the new obsidian";
            return null;
        }
        if (BlockPlacementController.slotOf(Items.OBSIDIAN, (Boolean)this.autoSwitch.getValue()) == -1) {
            this.text = this.noPlanReason(state) + "; no obsidian in hands or hotbar";
            return null;
        }
        Vec3d WallPlayerSkullBlock = AutoCrystalV2.mc.player.getEyePos();
        double d3 = this.reach();
        int n = (int)Math.ceil(d3);
        BlockPos class_23382 = BlockPos.ofFloored((Position)WallPlayerSkullBlock);
        ArrayList<PosDistance> arrayList = new ArrayList<PosDistance>();
        for (Object object22 : BlockPos.iterate((BlockPos)class_23382.add(-n, -n, -n), (BlockPos)class_23382.add(n, n, n))) {
            if (this.pendingObsidianPos != null && object22.equals((Object)this.pendingObsidianPos) || !this.canPlaceCrystal((BlockPos)object22, WallPlayerSkullBlock, d3)) continue;
            VanillaChestLootTableGenerator = Vec3d.ofBottomCenter((Vec3i)object22.up());
            double d4 = Double.MAX_VALUE;
            for (LivingEntity object3 : list) {
                double snapshot2;
                double d5 = object3.getEntityPos().add(this.velocityOf(object3)).distanceTo(VanillaChestLootTableGenerator);
                double d6 = snapshot2 = bl ? AutoCrystalV2.totalHealth(object3) : this.effectiveHealth(object3);
                if (snapshot != null && this.obsidianMode.is("Best")) {
                    snapshot2 = Math.max(snapshot2, Math.min(AutoCrystalV2.totalHealth(object3), d + (Double)this.obsidianGain.getValue()));
                }
                if (!((double)ExplosionDamage.rawCrystalDamage(d5, 1.0) * 1.5 >= snapshot2)) continue;
                d4 = Math.min(d4, d5);
            }
            if (!(d4 < Double.MAX_VALUE)) continue;
            arrayList.add(new PosDistance(object22.toImmutable(), d4));
        }
        arrayList.sort(Comparator.comparingDouble(PosDistance::distance));
        State state2 = new State();
        object22 = null;
        VanillaChestLootTableGenerator = null;
        BlockPos class_23383 = null;
        int n2 = 0;
        for (PosDistance posDistance : arrayList.subList(0, Math.min(96, arrayList.size()))) {
            BlockHitResult class_39652;
            if (n2 >= 24) break;
            BlockPos class_23384 = posDistance.pos();
            if (!this.isBlocked(class_23384) || !this.isVisible(class_23384, WallPlayerSkullBlock, d3) || (class_39652 = BlockPlacementController.findHit(class_23384, Items.OBSIDIAN, d3, true, (Boolean)this.autoSwitch.getValue())) == null) continue;
            ++state2.intValue;
            ++n2;
            Snapshot snapshot2 = this.evaluateAt(Vec3d.ofBottomCenter((Vec3i)class_23384.up()), list, state2, class_23384, true, bl);
            if (snapshot2 == null || !AutoCrystalV2.isLethal((String)this.obsidianMode.getValue(), d, false, snapshot2.damage(), snapshot2.lethal(), (Double)this.obsidianGain.getValue()) || object22 != null && snapshot2.value() <= ((Snapshot)object22).value()) continue;
            object22 = snapshot2;
            VanillaChestLootTableGenerator = class_39652;
            class_23383 = class_23384;
        }
        if (object22 == null) {
            this.text = this.statusText(state2, bl);
            return null;
        }
        return new Snapshot2(class_23383, null, ((Snapshot)object22).target(), l, VanillaChestLootTableGenerator.getPos(), (BlockHitResult)VanillaChestLootTableGenerator);
    }

    private boolean canPlaceCrystal(BlockPos class_23382, Vec3d VanillaChestLootTableGenerator, double d) {
        if (!(VanillaChestLootTableGenerator.squaredDistanceTo(Vec3d.ofCenter((Vec3i)class_23382)) > (d + 1.0) * (d + 1.0)) && BlockPlacementController.isPlaceable2(class_23382) && AutoCrystalV2.mc.world.isAir(class_23382.up())) {
            if (((Boolean)this.breakValue.getValue()).booleanValue() && RayBoxMath.distanceTo(VanillaChestLootTableGenerator, AutoCrystalV2.crystalBox(class_23382)) > this.breakReach()) {
                return false;
            }
            for (Direction class_23502 : Direction.values()) {
                if (!BlockPlacementController.isPlaceable(class_23382.offset(class_23502))) continue;
                return true;
            }
            return false;
        }
        return false;
    }

    private boolean isBlocked(BlockPos class_23382) {
        return AutoCrystalV2.mc.world.getOtherEntities((Entity)null, new Box(class_23382).stretch(0.0, 2.0, 0.0)).isEmpty();
    }

    private boolean isVisible(BlockPos class_23382, Vec3d VanillaChestLootTableGenerator, double d) {
        for (Vec3d WallPlayerSkullBlock : AutoCrystalV2.adjacentFaces(class_23382, VanillaChestLootTableGenerator)) {
            if (VanillaChestLootTableGenerator.squaredDistanceTo(WallPlayerSkullBlock) > d * d || AutoCrystalV2.mc.world.raycast(new RaycastContext(VanillaChestLootTableGenerator, WallPlayerSkullBlock, RaycastContext.ShapeType.OUTLINE, RaycastContext.FluidHandling.NONE, (Entity)AutoCrystalV2.mc.player)).getType() != HitResult.Type.MISS) continue;
            return true;
        }
        return false;
    }

    private BlockHitResult supportHit(BlockHitResult class_39652, BlockPos class_23382, Vec3d VanillaChestLootTableGenerator) {
        BlockHitResult class_39653 = BlockPlacementController.rayHit(class_39652.getBlockPos(), VanillaChestLootTableGenerator, this.reach());
        if (class_39653 != null && class_39653.getSide() == class_39652.getSide() && BlockPlacementController.isPlaceable(class_39653.getBlockPos())) {
            BlockPlacementController.TargetState targetState = BlockPlacementController.targetState(class_39653, Items.OBSIDIAN, (Boolean)this.autoSwitch.getValue());
            return targetState != null && targetState.target().equals((Object)class_23382) ? class_39653 : null;
        }
        return null;
    }

    private String statusText(State state, boolean bl) {
        if (state.intValue == 0) {
            return "No reachable obsidian or bedrock base, or open spot to place one";
        }
        return bl && !Double.isNaN(state.doubleValue4) && state.intValue2 < state.intValue ? String.format(Locale.ROOT, "No lethal obsidian spot: best %.1f HP against %.1f HP health", state.doubleValue3, state.doubleValue4) : this.noPlanReason(state);
    }

    @Override
    public void onEntityStatus(EntityStatusS2CPacket class_26632) {
        LivingEntity class_13092;
        Entity class_12972;
        if (this.isEnabled() && class_26632.getStatus() == 3 && ((Boolean)this.pauseOnKill.getValue()).booleanValue() && this.isRuntimeActive() && this.isInGame() && (class_12972 = class_26632.getEntity((World)AutoCrystalV2.mc.world)) instanceof LivingEntity && this.isEligible(class_13092 = (LivingEntity)class_12972)) {
            this.longValue3 = AutoCrystalV2.mc.world.getTime() + Math.round((Double)this.killPause.getValue() * 20.0);
            this.crystalTimingTracker.reset();
            this.cancel();
            this.clearLockedPlace();
            this.stickyBase = null;
            this.claimView();
            this.blockPos = null;
            this.livingEntity = null;
            this.text3 = String.format(Locale.ROOT, "Paused after kill: %.1f s left", this.killPause.getValue());
            ClientLog.info("AutoCrystal", "{} died nearby; placing and breaking paused for {} s to protect drops", class_13092.getName().getString(), ((Double)this.killPause.getValue()).intValue());
        }
    }

    private String noPlanReason(State state) {
        if (state.intValue == 0) {
            return "No reachable obsidian or bedrock base";
        }
        return state.intValue2 == state.intValue ? String.format(Locale.ROOT, "Self damage too high: lowest %.1f HP, Max Self Damage %.1f", state.doubleValue, this.x.getValue()) : String.format(Locale.ROOT, "Target damage too low: best %.1f HP, Min Damage %.1f", state.doubleValue2, this.minDamage.getValue());
    }

    private void cancel() {
        this.snapshot2 = null;
        this.lock3 = null;
        this.livingEntity2 = null;
        this.clickTiming.reset();
        InteractionCoordinator.cancel(this);
    }

    private double reach() {
        return Math.min((Double)this.range.getValue(), Math.min((Double)this.placeRange.getValue(), AutoCrystalV2.mc.player.getBlockInteractionRange()));
    }

    private double breakReach() {
        return Math.min((Double)this.range.getValue(), Math.min((Double)this.breakRange.getValue(), AutoCrystalV2.mc.player.getEntityInteractionRange()));
    }

    private boolean hasWeakness() {
        return AutoCrystalV2.mc.player.hasStatusEffect(StatusEffects.WEAKNESS) && AutoCrystalV2.mc.player.getAttributeValue(EntityAttributes.ATTACK_DAMAGE) <= 0.0;
    }

    private boolean isPlanValid(Snapshot2 snapshot2) {
        if (this.canAct() && this.isValidTarget(snapshot2.victim())) {
            long l = AutoCrystalV2.mc.world.getTime();
            if (snapshot2.crystal() != null) {
                return (Boolean)this.breakValue.getValue() != false && !this.hasWeakness() && this.breakDelayReady() && this.crystalTimingTracker.canBreak(l, snapshot2.crystal().getId()) && this.breakPoint(snapshot2.crystal(), snapshot2.aim()).isPresent() && this.evaluate(snapshot2.crystal().getEntityPos(), List.of(snapshot2.victim())) != null;
            }
            if (snapshot2.support() != null) {
                Vec3d VanillaChestLootTableGenerator = AutoCrystalV2.mc.player.getEyePos();
                return (Boolean)this.place.getValue() != false && (Boolean)this.placeObsidian.getValue() != false && this.canPlaceNow(l) && l >= this.longValue && this.basePlaceDelayReady() && this.crystalSlot() != -1 && BlockPlacementController.slotOf(Items.OBSIDIAN, (Boolean)this.autoSwitch.getValue()) != -1 && this.canPlaceCrystal(snapshot2.base(), VanillaChestLootTableGenerator, this.reach()) && this.isBlocked(snapshot2.base()) && this.isVisible(snapshot2.base(), VanillaChestLootTableGenerator, this.reach()) && this.supportHit(snapshot2.support(), snapshot2.base(), snapshot2.aim().subtract(VanillaChestLootTableGenerator)) != null && this.evaluateAt(Vec3d.ofBottomCenter((Vec3i)snapshot2.base().up()), List.of(snapshot2.victim()), null, snapshot2.base(), true, this.obsidianMode.is("Lethal")) != null;
            }
            return (Boolean)this.place.getValue() != false && this.canPlaceNow(l) && this.crystalSlot() != -1 && this.baseHit(snapshot2.base(), null) != null && this.evaluateAt(Vec3d.ofBottomCenter((Vec3i)snapshot2.base().up()), List.of(snapshot2.victim()), null, null, true, false) != null;
        }
        return false;
    }

    private boolean isAimed(Snapshot2 snapshot2) {
        if (snapshot2.support() != null) {
            return this.supportHit(snapshot2.support(), snapshot2.base(), AutoCrystalV2.mc.player.getRotationVector()) != null;
        }
        return snapshot2.crystal() != null ? InteractionCoordinator.isTurnOf((Entity)snapshot2.crystal(), this.breakReach()) : InteractionCoordinator.rayHitBlock(snapshot2.base(), this.reach()) != null;
    }

    @Override
    public void tick() {
        if (!(this.isEnabled() && this.isRuntimeActive() && this.isInGame())) {
            return;
        }
        long l = AutoCrystalV2.mc.world.getTime();
        if (this.snapshot2 != null && this.longValue2 == l) {
            if (InteractionCoordinator.isTurnOf(this) && this.isPlanValid(this.snapshot2)) {
                this.aimZenowareAt(this.snapshot2.aim());
                this.clickTiming.recordClick(AutoCrystalV2.mc.player.age, this.isAimed(this.snapshot2));
                this.text3 = this.clickTiming.isTickLimitReached(AutoCrystalV2.mc.player.age, ((Double)this.aimHold.getValue()).intValue()) ? "Aim ready" : (!this.rotation.is("Visible") ? "Waiting for your crosshair" : (this.snapshot2.support() != null ? "Aiming at obsidian spot" : "Aiming at crystal action"));
            } else {
                this.clickTiming.reset();
            }
        } else if (this.lockedPlaceBase != null && l <= this.lockedPlaceExpireTick && this.rotation.is("Visible") && InteractionCoordinator.isTurnOf(this) && this.canAct()) {
            Vec3d VanillaChestLootTableGenerator = this.lockedCrystalAimPoint(this.lockedPlaceBase);
            this.aimZenowareAt(VanillaChestLootTableGenerator);
            EndCrystalEntity class_15112 = this.findCrystalOnBase(this.lockedPlaceBase);
            boolean bl = class_15112 != null && InteractionCoordinator.isTurnOf((Entity)class_15112, this.breakReach());
            this.clickTiming.recordClick(AutoCrystalV2.mc.player.age, bl);
        }
    }

    private boolean isReady(Snapshot2 snapshot2) {
        return this.snapshot2 == snapshot2 && this.longValue2 == AutoCrystalV2.mc.world.getTime() && this.isPlanValid(snapshot2) && this.clickTiming.isTickLimitReached(AutoCrystalV2.mc.player.age, ((Double)this.aimHold.getValue()).intValue()) && this.isAimed(snapshot2);
    }

    private void executePlan(Snapshot2 snapshot2, long l) {
        boolean bl;
        BlockPos class_23382 = snapshot2.base() != null ? snapshot2.base() : snapshot2.crystal().getBlockPos().down();
        this.placementPreview.setTarget(class_23382);
        SharedRenderEffects.setTarget(snapshot2.victim());
        this.livingEntity = snapshot2.victim();
        this.longValue2 = l;
        Pos pos = snapshot2.support() != null ? new Pos(snapshot2.base()) : (snapshot2.crystal() == null ? snapshot2.base() : snapshot2.crystal());
        boolean bl2 = bl = Objects.equals(this.lastAimedBase, class_23382) && snapshot2.support() == null;
        if (!(bl || Objects.equals(this.lock3, pos) && this.livingEntity2 == snapshot2.victim())) {
            this.clickTiming.reset();
        }
        this.lock3 = pos;
        this.lastAimedBase = class_23382.toImmutable();
        this.livingEntity2 = snapshot2.victim();
        if (snapshot2.crystal() != null) {
            InteractionCoordinator.queueAttackFull(this, (Entity)snapshot2.crystal(), this.breakReach(), false, () -> this.isReady(snapshot2), 1, () -> {
                long l = AutoCrystalV2.mc.world.getTime();
                this.lastBreakMs = System.currentTimeMillis();
                this.crystalTimingTracker.recordBreakExact(l, snapshot2.crystal().getId(), this.breakDelayTicks(), ((Double)this.responseTimeout.getValue()).intValue());
                this.crystalTimingTracker.clearPendingPlace();
                if (this.lockedPlaceBase != null && this.isCrystalOnBase(snapshot2.crystal(), this.lockedPlaceBase)) {
                    this.clearLockedPlace();
                }
                this.blockPos = class_23382;
                this.text3 = "Waiting for crystal removal";
                this.sequentialPlace(class_23382);
                if (this.lockedPlaceBase != null && this.lockedPlaceBase.equals((Object)class_23382)) {
                    this.snapshot2 = null;
                    this.lock3 = null;
                    this.livingEntity2 = null;
                    InteractionCoordinator.cancel(this);
                } else {
                    this.cancel();
                }
            }, string -> {
                if (this.isReady(snapshot2)) {
                    this.text3 = "Waiting: " + string;
                }
            });
        } else if (snapshot2.support() != null) {
            InteractionCoordinator.submit(this, () -> this.placeBase(snapshot2), () -> this.isReady(snapshot2));
        } else {
            InteractionCoordinator.submit(this, () -> this.placeCrystal(snapshot2.base()), () -> this.isReady(snapshot2));
        }
    }

    private void placeBase(Snapshot2 snapshot2) {
        BlockHitResult class_39652 = this.supportHit(snapshot2.support(), snapshot2.base(), AutoCrystalV2.mc.player.getRotationVector());
        int n = BlockPlacementController.slotOf(Items.OBSIDIAN, (Boolean)this.autoSwitch.getValue());
        if (class_39652 != null && n != -1) {
            int n2 = AutoCrystalV2.mc.player.getInventory().getSelectedSlot();
            boolean bl = n >= 0 && n != n2;
            Hand class_12682 = n == -2 ? Hand.OFF_HAND : Hand.MAIN_HAND;
            ActionResult class_12692 = this.swapAndPlace(n, class_12682, class_39652);
            long l = AutoCrystalV2.mc.world.getTime();
            if (class_12692.isAccepted() || bl && this.silent() && class_12692 != ActionResult.FAIL) {
                AutoCrystalV2.mc.player.swingHand(class_12682);
                this.lastBasePlaceMs = System.currentTimeMillis();
                this.pendingObsidianPos = snapshot2.base().toImmutable();
                this.crystalTimingTracker.delayPlaceExact(l, this.obsidianDelayTicks());
                int n3 = (Double)this.zBasePlaceDelay.getValue() <= 0.0 ? Math.max(2, Math.min(((Double)this.responseTimeout.getValue()).intValue(), 6)) : ((Double)this.responseTimeout.getValue()).intValue();
                this.longValue = l + (long)n3;
                this.stickyBase = snapshot2.base().toImmutable();
                this.text3 = "Placed obsidian; crystal next";
                ClientLog.debug("AutoCrystal", "Obsidian base at {} for {} ({} mode)", snapshot2.base().toShortString(), snapshot2.victim().getName().getString(), this.obsidianMode.getValue());
            } else {
                this.crystalTimingTracker.delayPlaceExact(l, this.placeDelayTicks());
                this.text3 = "Obsidian placement rejected; retrying";
            }
            this.cancel();
        }
    }

    private int crystalSlot() {
        if (AutoCrystalV2.mc.player.getOffHandStack().isOf(Items.END_CRYSTAL)) {
            return -2;
        }
        int n = AutoCrystalV2.mc.player.getInventory().getSelectedSlot();
        if (AutoCrystalV2.mc.player.getMainHandStack().isOf(Items.END_CRYSTAL)) {
            return n;
        }
        if (((Boolean)this.autoSwitch.getValue()).booleanValue()) {
            for (int i = 0; i < 9; ++i) {
                if (!AutoCrystalV2.mc.player.getInventory().getStack(i).isOf(Items.END_CRYSTAL)) continue;
                return i;
            }
        }
        return -1;
    }

    private BlockHitResult baseHit(BlockPos class_23382, Vec3d VanillaChestLootTableGenerator) {
        if (AutoCrystalV2.mc.world.isChunkLoaded(class_23382) && AutoCrystalV2.mc.world.getWorldBorder().contains(class_23382)) {
            BlockState class_26802 = AutoCrystalV2.mc.world.getBlockState(class_23382);
            if ((class_26802.isOf(Blocks.OBSIDIAN) || class_26802.isOf(Blocks.BEDROCK)) && AutoCrystalV2.mc.world.isAir(class_23382.up()) && AutoCrystalV2.mc.world.getOtherEntities(null, new Box(class_23382.up()).stretch(0.0, 1.0, 0.0)).isEmpty()) {
                BlockHitResult class_39652;
                Vec3d WallPlayerSkullBlock = AutoCrystalV2.mc.player.getEyePos();
                double d = this.reach();
                if (WallPlayerSkullBlock.squaredDistanceTo(Vec3d.ofCenter((Vec3i)class_23382)) > (d + 1.0) * (d + 1.0)) {
                    return null;
                }
                if (((Boolean)this.breakValue.getValue()).booleanValue() && RayBoxMath.distanceTo(WallPlayerSkullBlock, AutoCrystalV2.crystalBox(class_23382)) > this.breakReach()) {
                    return null;
                }
                if (VanillaChestLootTableGenerator != null && (class_39652 = InteractionCoordinator.rayHitBlockFrom(class_23382, d, VanillaChestLootTableGenerator.subtract(WallPlayerSkullBlock))) != null) {
                    return class_39652;
                }
                for (Vec3d VanillaEntityLootTableGenerator : AutoCrystalV2.adjacentFaces(class_23382, WallPlayerSkullBlock)) {
                    BlockHitResult class_39653 = InteractionCoordinator.rayHitBlockFrom(class_23382, d, VanillaEntityLootTableGenerator.subtract(WallPlayerSkullBlock));
                    if (class_39653 == null) continue;
                    return class_39653;
                }
                return null;
            }
            return null;
        }
        return null;
    }

    private void placeCrystal(BlockPos class_23382) {
        this.placeCrystal(class_23382, false);
    }

    /*
     * WARNING - Removed try catching itself - possible behaviour change.
     */
    private void placeCrystal(BlockPos class_23382, boolean bl) {
        BlockHitResult class_39652 = bl ? this.findSequentialPlaceHit(class_23382) : InteractionCoordinator.rayHitBlock(class_23382, this.reach());
        int n = this.crystalSlot();
        if (class_39652 != null && n != -1 && (bl || this.baseHit(class_23382, class_39652.getPos()) != null)) {
            this.forceAccept = bl;
            int n2 = AutoCrystalV2.mc.player.getInventory().getSelectedSlot();
            boolean bl2 = n >= 0 && n != n2;
            try {
                Hand class_12682 = n == -2 ? Hand.OFF_HAND : Hand.MAIN_HAND;
                ActionResult class_12692 = this.swapAndPlace(n, class_12682, class_39652);
                boolean bl3 = this.accepted(class_12692, bl2);
                long l = AutoCrystalV2.mc.world.getTime();
                this.crystalTimingTracker.recordPlaceExact(l, class_23382, this.placeDelayTicks(), bl3, this.pendingPlaceTimeoutTicks());
                if (bl3) {
                    AutoCrystalV2.mc.player.swingHand(class_12682);
                    this.lastPlaceMs = System.currentTimeMillis();
                    this.lockOntoPlacedCrystal(class_23382, l);
                    this.markRender(class_23382);
                    this.longValue = 0L;
                    this.pendingObsidianPos = null;
                    this.text3 = "Waiting for crystal spawn";
                } else {
                    this.text3 = "Placement rejected; retrying";
                }
                this.snapshot2 = null;
                this.lock3 = null;
                this.livingEntity2 = null;
                InteractionCoordinator.cancel(this);
            }
            finally {
                this.forceAccept = false;
            }
        }
    }

    private record Snapshot(LivingEntity target, double damage, double self, boolean lethal) {
        double value() {
            return this.lethal ? 1000.0 - this.self : this.damage - this.self * 0.25;
        }
    }

    private static final class State {
        int intValue;
        int intValue2;
        double doubleValue = Double.MAX_VALUE;
        double doubleValue2;
        double doubleValue3;
        double doubleValue4 = Double.NaN;

        private State() {
        }
    }

    private record Snapshot2(BlockPos base, EndCrystalEntity crystal, LivingEntity victim, long created, Vec3d aim, BlockHitResult support) {
    }

    private record PosDistance(BlockPos pos, double distance) {
    }

    private record Pos(BlockPos pos) {
    }
}

