package dev.zenoware.module;

import net.minecraft.network.packet.c2s.play.PlayerInteractBlockC2SPacket;
import net.minecraft.client.network.PendingUpdateManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.network.packet.s2c.play.EntitySpawnS2CPacket;
import dev.zenoware.Zenoware;
import net.minecraft.block.Blocks;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.DrawStyle;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket;
import net.minecraft.world.debug.gizmo.GizmoDrawing;
import dev.zenoware.BlockPlacementController;
import dev.zenoware.ClickTiming;
import dev.zenoware.ClientLog;
import dev.zenoware.CrystalTimingTracker;
import dev.zenoware.ExplosionDamage;
import dev.zenoware.InteractionCoordinator;
import dev.zenoware.PlacementPreview;
import dev.zenoware.RayBoxMath;
import dev.zenoware.RotationArbiter;
import dev.zenoware.SharedRenderEffects;
import dev.zenoware.ViewController;
import dev.zenoware.Zenoware;
import dev.zenoware.module.BooleanSetting;
import dev.zenoware.module.Category;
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
import net.minecraft.util.Hand;
import net.minecraft.util.ActionResult;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.player.PlayerEntity;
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
import net.minecraft.network.packet.s2c.play.EntityStatusS2CPacket;
import net.minecraft.block.BlockState;
import net.minecraft.world.RaycastContext;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.client.world.ClientWorld;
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
    private final NumberSetting y = this.number("Break Delay", "Ticks between executed attacks", 2.0, 0.0, 10.0, 1.0);
    private final NumberSetting placeDelay = this.number("Place Delay", "Ticks between placement attempts", 2.0, 0.0, 10.0, 1.0);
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
    private final NumberSetting obsidianDelay = this.number("Obsidian Delay", "Ticks after placing obsidian before the crystal goes on it", 1.0, 0.0, 10.0, 1.0);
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
    private LivingEntity livingEntity2;
    private long longValue2;
    private long longValue3;
    private final ClickTiming clickTiming = new ClickTiming();
    private static AutoCrystalV2 autoCrystal;
    private final CrystalTimingTracker crystalTimingTracker = new CrystalTimingTracker();
    private String text3 = "Waiting for a target";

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
        this.pauseOnKill.onChanged(arg -> {
            if (!arg.booleanValue()) {
                this.longValue3 = 0L;
            }
        });
        this.rotation.onChanged(arg -> {
            this.cancel();
            this.claimView();
        });
        for (Setting setting : List.of(this.workWithCrystal, this.workWithSword, this.workWithTotem, this.workWithFist, this.switchDelayMin, this.switchDelayMax, this.placeDelayMin, this.placeDelayMax, this.breakDelayMin, this.breakDelayMax, this.swapBack, this.swapBackDelayMin, this.z)) {
            setting.visibleWhen(() -> false);
        }
        this.registerSettings();
        this.placementPreview = new PlacementPreview(this, arg -> this.addSetting(arg), 0.5, 0.3);
    }

    // ===== Zio style settings (what the player sees); syncLegacy() feeds them into the engine's own fields =====
    private final BooleanSetting zPlace = this.hidden(new BooleanSetting("Place", "Place crystals on obsidian or bedrock", true));
    private final NumberSetting zPlaceDelay = this.hidden(new NumberSetting("Place Delay", "Milliseconds between placements", 0.0, 0.0, 1000.0, 5.0));
    private final NumberSetting zPlaceRange = this.hidden(new NumberSetting("Place Range", "Placement reach, capped by native block reach", 6.0, 0.0, 6.0, 0.5));
    private final NumberSetting zPlaceMin = this.hidden(new NumberSetting("Place Min Damage", "Minimum damage to the target for a placement", 6.0, 0.1, 20.1, 0.1));
    private final NumberSetting zPlaceMaxSelf = this.hidden(new NumberSetting("Place Max Self Damage", "Maximum damage to you for a placement", 12.0, 0.0, 20.0, 0.5));
    private final NumberSetting zDamageRatio = this.hidden(new NumberSetting("Damage Ratio", "Minimum target damage divided by self damage", 1.0, 0.5, 2.0, 0.1));
    private final NumberSetting zSwitchMargin = this.hidden(new NumberSetting("Switch Margin", "Extra damage another position must deal before the module leaves the one it is using", 2.0, 0.0, 10.0, 0.5));
    private final BooleanSetting zSequential = this.hidden(new BooleanSetting("Sequential", "Place the next crystal in the same tick as the attack instead of waiting for the old one to disappear", true));
    private final BooleanSetting zBreak = this.hidden(new BooleanSetting("Break", "Attack crystals that damage a target", true));
    private final NumberSetting zBreakDelay = this.hidden(new NumberSetting("Break Delay", "Milliseconds between attacks", 0.0, 0.0, 1000.0, 5.0));
    private final NumberSetting zBreakRange = this.hidden(new NumberSetting("Break Range", "Attack reach, capped by native entity reach", 6.0, 0.0, 6.0, 0.5));
    private final NumberSetting zBreakMin = this.hidden(new NumberSetting("Break Min Damage", "Minimum damage to the target for an attack", 3.0, 0.1, 20.0, 0.1));
    private final NumberSetting zBreakMaxSelf = this.hidden(new NumberSetting("Break Max Self Damage", "Maximum damage to you for an attack", 8.0, 0.0, 20.0, 0.5));
    private final BooleanSetting zAntiSuicide = this.hidden(new BooleanSetting("Anti Suicide", "Never act when the crystal would kill you (unless a totem saves you and it kills the target)", true));
    private final NumberSetting zTicksExisted = this.hidden(new NumberSetting("Ticks Existed", "Only attack crystals at least this many ticks old (0 = as fast as possible)", 0.0, 0.0, 40.0, 1.0));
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
    private boolean placedOk;
    private BlockPos commitBase;
    private long commitTick;
    private Vec3d commitAim;

    private <T extends Setting<?>> T hidden(T setting) {
        return setting;
    }

    private void registerSettings() {
        for (Setting<?> s : List.<Setting<?>>of(
            this.rotation, this.turnSpeed, this.aimHold,
            this.zPlace, this.zSequential, this.zSwitchMargin, this.zPlaceDelay, this.zPlaceRange, this.zPlaceMin, this.zPlaceMaxSelf, this.zDamageRatio,
            this.zBreak, this.zInstant, this.zBreakDelay, this.zBreakRange, this.zBreakMin, this.zBreakMaxSelf, this.zAntiSuicide, this.zTicksExisted,
            this.zBasePlace, this.zBasePlaceDelay,
            this.zFacePlace, this.zFacePlaceHealth, this.zFacePlaceArmor, this.zShieldBreaker,
            this.zPauseMining, this.zPauseEating, this.zPauseMending,
            this.zTargetRange, this.zIgnoreNakeds, this.zAntiFriendKill, this.predictTicks,
            this.zAutoSwap, this.zSwapBack, this.zSwapDelay,
            this.zRender, this.zFillOpacity, this.zLineWidth, this.zRenderDamage, this.zFade, this.zFadeTime)) {
            this.addSetting(s);
        }
        this.zSequential.visibleWhen(() -> this.zPlace.getValue() && this.zBreak.getValue());
        this.zInstant.visibleWhen(this.zBreak::getValue);
        this.zSwitchMargin.visibleWhen(this.zPlace::getValue);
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
        this.zFadeTime.visibleWhen(() -> this.zRender.getValue());
    }

    private static <T> void put(Setting<T> setting, T value) {
        if (!java.util.Objects.equals(setting.getValue(), value)) setting.setValue(value);
    }

    /** Copies the Zio style settings into the fields the placement / execution engine reads. */
    private void syncLegacy() {
        put(this.place, this.zPlace.getValue());
        put(this.breakValue, this.zBreak.getValue());
        put(this.range, 6.0);
        put(this.placeRange, this.zPlaceRange.getValue());
        put(this.breakRange, this.zBreakRange.getValue());
        double placeMs = this.zPlaceDelay.getValue();
        double breakMs = this.zBreakDelay.getValue();
        put(this.placeDelayMin, placeMs);
        put(this.placeDelayMax, placeMs);
        put(this.breakDelayMin, breakMs);
        put(this.breakDelayMax, breakMs);
        put(this.placeDelay, (double) Math.round(placeMs / 50.0));
        put(this.y, (double) Math.round(breakMs / 50.0));
        put(this.placeObsidian, this.zBasePlace.getValue());
        put(this.obsidianDelay, (double) Math.round(this.zBasePlaceDelay.getValue() / 50.0));
        put(this.autoSwitch, !this.zAutoSwap.is("None"));
        put(this.swapBack, this.zAutoSwap.is("Silent") || this.zSwapBack.getValue());
        put(this.switchDelayMin, this.zSwapDelay.getValue() * 50.0);
        put(this.switchDelayMax, this.zSwapDelay.getValue() * 50.0);
        put(this.pauseUsingItem, this.zPauseEating.getValue());
        put(this.targetRange, this.zTargetRange.getValue());
        int ping = 50;
        if (AutoCrystalV2.mc.getNetworkHandler() != null && AutoCrystalV2.mc.player != null) {
            net.minecraft.client.network.PlayerListEntry entry = AutoCrystalV2.mc.getNetworkHandler().getPlayerListEntry(AutoCrystalV2.mc.player.getUuid());
            if (entry != null) ping = entry.getLatency();
        }
        put(this.responseTimeout, (double) Math.max(3, Math.min(10, (int) Math.ceil(ping / 50.0) + 2)));
        put(this.players, true);
        put(this.mobs, false);
        if (!this.obsidianMode.is("Best")) this.obsidianMode.setValue("Best");
    }

    private boolean canAct() {
        if (!this.baseCanAct()) return false;
        if (this.zPauseMining.getValue() && AutoCrystalV2.mc.interactionManager != null && AutoCrystalV2.mc.interactionManager.isBreakingBlock()) return false;
        if (this.zPauseMending.getValue() && AutoCrystalV2.mc.options.useKey.isPressed()
            && (AutoCrystalV2.mc.player.getMainHandStack().isOf(Items.EXPERIENCE_BOTTLE) || AutoCrystalV2.mc.player.getOffHandStack().isOf(Items.EXPERIENCE_BOTTLE))) return false;
        return true;
    }

    // ===== Zio damage rules =====
    private static boolean hasArmor(PlayerEntity p) {
        for (EquipmentSlot s : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            if (!p.getEquippedStack(s).isEmpty()) return true;
        }
        return false;
    }

    private static float lowestArmorPercent(PlayerEntity p) {
        float lowest = 100.0f;
        for (EquipmentSlot s : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            ItemStack stack = p.getEquippedStack(s);
            if (stack.isEmpty() || !stack.isDamageable() || stack.getMaxDamage() <= 0) continue;
            lowest = Math.min(lowest, (stack.getMaxDamage() - stack.getDamage()) * 100.0f / stack.getMaxDamage());
        }
        return lowest;
    }

    private boolean facePlaceActive(LivingEntity target) {
        if (!this.zFacePlace.getValue()) return false;
        if (AutoCrystalV2.totalHealth(target) <= this.zFacePlaceHealth.getValue()) return true;
        if (target instanceof PlayerEntity p && lowestArmorPercent(p) <= this.zFacePlaceArmor.getValue()) return true;
        return this.zShieldBreaker.getValue() && target.isUsingItem() && target.getActiveItem().isOf(Items.SHIELD);
    }

    /** Minimum damage a crystal must do to this target (place or hit rules). */
    private double minDamageFor(LivingEntity target, boolean hit) {
        if (this.facePlaceActive(target)) return 0.6;
        if (AutoCrystalV2.mc.world.getBlockState(target.getBlockPos()).isOf(Blocks.NETHER_PORTAL)) return 0.6;
        double minimum = hit ? this.zBreakMin.getValue() : this.zPlaceMin.getValue();
        return Math.min(minimum, AutoCrystalV2.totalHealth(target));
    }

    private boolean rejectDamage(Snapshot snapshot, double self, boolean hit) {
        LivingEntity target = snapshot.target();
        double damage = snapshot.damage();
        boolean targetTotem = target.getOffHandStack().isOf(Items.TOTEM_OF_UNDYING) || target.getMainHandStack().isOf(Items.TOTEM_OF_UNDYING);
        boolean kill = snapshot.lethal() && !targetTotem;
        boolean holdingTotem = AutoCrystalV2.mc.player.isHolding(Items.TOTEM_OF_UNDYING);
        double playerHealth = AutoCrystalV2.mc.player.getHealth() + AutoCrystalV2.mc.player.getAbsorptionAmount();
        if (self >= playerHealth && this.zAntiSuicide.getValue() && (!kill || !holdingTotem)) return true;
        if (kill) return false;
        if (!hit && self > 0.0 && damage / self < this.zDamageRatio.getValue()) return true;
        if (!(damage >= AutoCrystalV2.totalHealth(target))) {
            if (!(damage >= this.minDamageFor(target, hit))) return true;
            double maxSelf = hit ? this.zBreakMaxSelf.getValue() : this.zPlaceMaxSelf.getValue();
            if (!(self <= maxSelf)) return true;
        }
        return false;
    }

    private boolean wouldKillFriend(Vec3d vec, BlockPos pos) {
        MCFriend friends = Zenoware.getInstance().getModuleManager().get(MCFriend.class);
        if (friends == null) return false;
        for (PlayerEntity p : AutoCrystalV2.mc.world.getPlayers()) {
            if (p == AutoCrystalV2.mc.player || !friends.contains(p.getName().getString())) continue;
            if (ExplosionDamage.crystalDamageAtBlock(p, vec, pos, Vec3d.ZERO) >= AutoCrystalV2.totalHealth(p)) return true;
        }
        return false;
    }

    // ===== speed: instant break on spawn + sequential place (what makes the Zio cycle fast) =====
    private List<LivingEntity> collectTargets() {
        ArrayList<LivingEntity> list = new ArrayList<>();
        for (Entity entity : AutoCrystalV2.mc.world.getEntities()) {
            if (entity instanceof LivingEntity living && this.isValidTarget(living)) list.add(living);
        }
        list.sort(Comparator.comparingDouble(e -> AutoCrystalV2.mc.player.squaredDistanceTo(e)));
        return list.size() > 8 ? new ArrayList<>(list.subList(0, 8)) : list;
    }

    private boolean ready() {
        return this.isEnabled() && this.isRuntimeActive() && this.isInGame() && AutoCrystalV2.mc.player != null && AutoCrystalV2.mc.world != null
            && AutoCrystalV2.mc.interactionManager != null && InteractionCoordinator.mayAct(this) && this.canAct();
    }

    /** Right after an attack: put the next crystal on the same base without waiting for the old one to be removed. */
    private boolean sequentialPlace(BlockPos base) {
        if (base == null || !this.zSequential.getValue() || !this.zPlace.getValue() || !this.ready() || this.crystalSlot() == -1) return false;
        ClientWorld world = AutoCrystalV2.mc.world;
        BlockState state = world.getBlockState(base);
        if (!(state.isOf(Blocks.OBSIDIAN) || state.isOf(Blocks.BEDROCK)) || !world.isAir(base.up())) return false;
        for (Entity entity : world.getOtherEntities(null, new Box(base.up()).stretch(0.0, 1.0, 0.0))) {
            if (!(entity instanceof EndCrystalEntity)) return false;
        }
        double reach = this.reach();
        if (AutoCrystalV2.mc.player.getEyePos().squaredDistanceTo(Vec3d.ofCenter((Vec3i) base)) > (reach + 1.0) * (reach + 1.0)) return false;
        if (this.evaluateAt(Vec3d.ofBottomCenter((Vec3i) base.up()), this.collectTargets(), null, base, true, false) == null) return false;
        this.placeCrystal(base, true);
        return this.placedOk;
    }

    @Override
    public void onEntitySpawn(EntitySpawnS2CPacket packet) {
        if (packet.getEntityType() != EntityType.END_CRYSTAL || !this.zInstant.getValue() || !this.zBreak.getValue()) return;
        MinecraftClient client = AutoCrystalV2.mc;
        if (client.world == null || client.player == null) return;
        Entity entity = client.world.getEntityById(packet.getEntityId());
        if (entity instanceof EndCrystalEntity crystal && this.ready()) {
            this.instantBreak(crystal);
        }
    }

    /** Attacks a fresh crystal immediately if the damage rules still like it and we already look at it. */
    private void instantBreak(EndCrystalEntity crystal) {
        if (this.hasWeakness()) return;
        long time = AutoCrystalV2.mc.world.getTime();
        if (!this.crystalTimingTracker.canBreak(time, crystal.getId())) return;
        if (InteractionCoordinator.distanceTo(crystal) > this.breakReach() || !InteractionCoordinator.isTurnOf((Entity) crystal, this.breakReach())) return;
        if (this.evaluate(crystal.getEntityPos(), this.collectTargets()) == null) return;
        AutoCrystalV2.mc.interactionManager.attackEntity(AutoCrystalV2.mc.player, (Entity) crystal);
        AutoCrystalV2.mc.player.swingHand(Hand.MAIN_HAND);
        this.crystalTimingTracker.recordBreakWithDelay(time, crystal.getId(), ((Double) this.y.getValue()).intValue(), ((Double) this.responseTimeout.getValue()).intValue());
        this.text3 = "Instant break";
        BlockPos base = crystal.getBlockPos().down();
        this.commit(base);
        if (!this.sequentialPlace(base) && this.zSequential.getValue()) {
            this.clearCommit();
        }
    }

    // ===== swap: Normal = client swap and restore, Silent = server slot packets only =====
    private boolean silent() {
        return this.zAutoSwap.is("Silent");
    }

    private void swapTo(int slot) {
        AutoCrystalV2.mc.getNetworkHandler().sendPacket(new UpdateSelectedSlotC2SPacket(slot));
        if (this.silent()) {
            this.silentSwapped = true;
        } else {
            AutoCrystalV2.mc.player.getInventory().setSelectedSlot(slot);
        }
    }

    private void swapBackTo(int slot) {
        AutoCrystalV2.mc.getNetworkHandler().sendPacket(new UpdateSelectedSlotC2SPacket(slot));
        if (!this.silentSwapped) {
            AutoCrystalV2.mc.player.getInventory().setSelectedSlot(slot);
        }
        this.silentSwapped = false;
    }

    /**
     * Sends exactly what interactBlock would send, but without letting the client use the item it is holding first.
     * That local prediction is what created ghost blocks: with obsidian in hand and the crystal selected only on the
     * server, the client placed obsidian on top of the base and the module then thought the spot was taken.
     */
    private ActionResult interact(Hand hand, BlockHitResult hit) {
        ClientWorld world = AutoCrystalV2.mc.world;
        try (PendingUpdateManager manager = ((dev.horizon.mixin.ClientWorldAccessor) world).horizon$pendingUpdateManager().incrementSequence()) {
            AutoCrystalV2.mc.getNetworkHandler().sendPacket(new PlayerInteractBlockC2SPacket(hand, hit, manager.getSequence()));
        }
        return ActionResult.SUCCESS;
    }

    // ===== keep the aim on the crystal we are cycling on, and stay on its base =====
    private int holdTicks() {
        return ((Double) this.responseTimeout.getValue()).intValue() + 2;
    }

    private void commit(BlockPos base) {
        this.commit(base, null);
    }

    private void commit(BlockPos base, Vec3d aim) {
        boolean sameBase = this.commitBase != null && this.commitBase.equals(base);
        if (aim != null) {
            this.commitAim = aim;
        } else if (!sameBase || this.commitAim == null) {
            this.commitAim = Vec3d.ofBottomCenter((Vec3i) base.up());
        }
        this.commitBase = base.toImmutable();
        this.commitTick = AutoCrystalV2.mc.world.getTime();
    }

    private void clearCommit() {
        this.commitBase = null;
        this.commitAim = null;
    }

    /** The base is remembered for a while so the module does not hop between equal obsidian blocks. */
    private boolean commitSticky() {
        return this.commitBase != null && AutoCrystalV2.mc.world.getTime() - this.commitTick <= 40L;
    }

    private Vec3d holdPoint() {
        return this.commitAim != null ? this.commitAim : Vec3d.ofBottomCenter((Vec3i) this.commitBase.up());
    }

    /** Without this the head returned to the camera right after a placement, so the crystal was never aimed at when it spawned. */
    private void holdAim() {
        if (this.commitBase == null || !this.rotation.is("Visible")) return;
        if (AutoCrystalV2.mc.world.getTime() - this.commitTick > this.holdTicks()) return;
        if (!InteractionCoordinator.isTurnOf(this) || !ViewController.isOwner(ViewController.Owner.AUTOCRYSTAL)) return;
        ViewController.acquire(ViewController.Owner.AUTOCRYSTAL);
        this.lock = AutoCrystalV2.mc.player;
        this.lock2 = AutoCrystalV2.mc.world;
        this.intValue = AutoCrystalV2.mc.player.age;
        float[] angles = RotationArbiter.anglesBetween(AutoCrystalV2.mc.player.getEyePos(), this.holdPoint());
        float[] turned = ClickTiming.jitterAngles(AutoCrystalV2.mc.player.getYaw(), AutoCrystalV2.mc.player.getPitch(), angles[0], angles[1], (Double) this.turnSpeed.getValue());
        RotationArbiter.apply(RotationArbiter.Owner.AUTOCRYSTAL, turned[0], turned[1], 1.0);
        RotationArbiter.release();
    }

    /** With a silent swap the client still predicts with the old item, so any non-failing result counts as sent. */
    private boolean accepted(ActionResult result, boolean swapped) {
        // sequential place: the client still sees the old crystal and predicts FAIL, but the packet is always sent
        return result.isAccepted() || this.forceAccept || (swapped && this.silentSwapped && result != ActionResult.FAIL);
    }

    // ===== render =====
    private void markRender(BlockPos pos) {
        this.renderPos = pos.toImmutable();
        this.renderTime = System.currentTimeMillis();
        this.renderDamage = this.plannedDamage;
    }

    public void renderWorld(Camera camera) {
        if (!this.zRender.getValue() || this.renderPos == null) return;
        float age = (System.currentTimeMillis() - this.renderTime) / 1000.0f;
        float fadeTime = this.zFadeTime.getValue().floatValue();
        float alpha = this.zFade.getValue() ? 1.0f - age / fadeTime : (age < fadeTime ? 1.0f : 0.0f);
        if (alpha <= 0.01f) return;
        int accent = dev.horizon.Theme.accent() & 0xFFFFFF;
        int fill = Math.round(255.0f * this.zFillOpacity.getValue().floatValue() / 100.0f * alpha) << 24 | accent;
        int line = Math.round(230.0f * alpha) << 24 | accent;
        Box box = new Box(this.renderPos).expand(0.002);
        GizmoDrawing.box(box, DrawStyle.filled(fill));
        float w = this.zLineWidth.getValue().floatValue();
        double[] xs = {box.minX, box.maxX};
        double[] ys = {box.minY, box.maxY};
        double[] zs = {box.minZ, box.maxZ};
        for (int a = 0; a < 2; ++a) {
            for (int b = 0; b < 2; ++b) {
                GizmoDrawing.line(new Vec3d(xs[0], ys[a], zs[b]), new Vec3d(xs[1], ys[a], zs[b]), line, w);
                GizmoDrawing.line(new Vec3d(xs[a], ys[0], zs[b]), new Vec3d(xs[a], ys[1], zs[b]), line, w);
                GizmoDrawing.line(new Vec3d(xs[a], ys[b], zs[0]), new Vec3d(xs[a], ys[b], zs[1]), line, w);
            }
        }
        if (this.zRenderDamage.getValue() && this.renderDamage > 0.0) {
            GizmoDrawing.blockLabel(String.format(Locale.ROOT, "%.1f", this.renderDamage), this.renderPos.up(), 0, 0xFFFFFFFF, 0.5f);
        }
    }

    public static AutoCrystalV2 active() {
        AutoCrystalV2 module = autoCrystal;
        return module != null && module.isRuntimeActive() ? module : null;
    }

    private NumberSetting number(String text4, String text5, double d, double d2, double d3, double d4) {
        return new NumberSetting(text4, text5, d, d2, d3, d4);
    }

    private BooleanSetting bool(String text6, String text7, boolean flag) {
        return new BooleanSetting(text6, text7, flag);
    }

    private NumberSetting delaySetting(String text8, double d5) {
        return this.number(text8, "Random delay endpoint in milliseconds; reversed endpoints are ordered automatically", d5, 0.0, 500.0, 1.0);
    }

    public static long delayMs(double d6, double d7, double d8) {
        long l = Math.round(Math.min(d6, d7));
        long l2 = Math.round(Math.max(d6, d7));
        return l + Math.min(l2 - l, (long)(Math.clamp(d8, 0.0, 1.0) * (double)(l2 - l + 1L)));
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
        AutoCrystal base = AutoCrystal.getAutoCrystal();
        if (base != null && base.isEnabled()) base.disable();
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
        this.commitBase = null;
        this.crystalTimingTracker.reset();
        this.cancel();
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

    public boolean isRendering() {
        if (!this.isEnabled()) {
            return false;
        }
        if (this.isRuntimeActive() && this.rotation.is("Visible") && AutoCrystalV2.mc.player != null && this.lock == AutoCrystalV2.mc.player && this.lock2 == AutoCrystalV2.mc.world && AutoCrystalV2.mc.player.age >= this.intValue && (!((Boolean)this.pauseUsingItem.getValue()).booleanValue() || !AutoCrystalV2.mc.player.isUsingItem())) {
            int i = AutoCrystalV2.mc.player.age - this.intValue;
            return i <= 1 || (this.crystalTimingTracker.hasPendingPlace() || this.crystalTimingTracker.hasPendingBreak()) && (double)i <= (Double)this.responseTimeout.getValue();
        }
        return false;
    }

    public float headYaw(float f) {
        if (this.isEnabled()) {
            if (this.isRuntimeActive() && ViewController.getOwner() == ViewController.Owner.AUTOCRYSTAL) {
                AutoCrystalV2.mc.player.setHeadYaw(AutoCrystalV2.mc.player.getYaw());
                return AutoCrystalV2.mc.player.getYaw();
            }
            return f;
        }
        return f;
    }

    private boolean isValidTarget(LivingEntity living) {
        return living.isAlive() && !living.isRemoved() && this.isEligible(living);
    }

    private boolean isEligible(LivingEntity living2) {
        if (living2 == AutoCrystalV2.mc.player || living2.isSpectator() || living2.getEntityWorld() != AutoCrystalV2.mc.world || (double)AutoCrystalV2.mc.player.distanceTo((Entity)living2) > (Double)this.targetRange.getValue() || AutoCrystalV2.mc.player.isTeammate((Entity)living2)) {
            return false;
        }
        if (living2 instanceof PlayerEntity) {
            PlayerEntity player2 = (PlayerEntity)living2;
            if (((Boolean)this.players.getValue()).booleanValue() && !player2.getAbilities().invulnerable) {
                MCFriend mCFriend = Zenoware.getInstance().getModuleManager().get(MCFriend.class);
                return mCFriend == null || !mCFriend.contains(player2.getName().getString());
            }
            return false;
        }
        return (Boolean)this.mobs.getValue() != false && living2 instanceof Monster;
    }

    public static double cappedDamage(double d9, double d10, double d11) {
        double d12 = d11 > 0.0 && d9 <= d11 ? Math.min(d10, 1.5) : d10;
        return Math.min(d12, d9);
    }

    public static boolean isLethal(String text9, double d13, boolean flag2, double d14, boolean flag3, double d15) {
        if (Double.isNaN(d13)) {
            return true;
        }
        if (flag2) {
            return false;
        }
        return switch (text9) {
            case "Lethal" -> flag3;
            case "Damage" -> false;
            default -> flag3 || d14 >= d13 + d15;
        };
    }

    private Snapshot evaluate(Vec3d vec, List<LivingEntity> list) {
        return this.evaluateAt(vec, list, null, null, false, false);
    }

    private static double totalHealth(LivingEntity living3) {
        return living3.getHealth() + living3.getAbsorptionAmount();
    }

    private double effectiveHealth(LivingEntity living4) {
        return this.minDamageFor(living4, false);
    }

    private Vec3d velocityOf(LivingEntity living5) {
        int i2 = ((Double)this.predictTicks.getValue()).intValue();
        return i2 <= 0 ? Vec3d.ZERO : this.vec3dByLivingEntity.computeIfAbsent(living5, arg2 -> {
            Vec3d vec3 = new Vec3d(arg2.getX() - arg2.lastX, 0.0, arg2.getZ() - arg2.lastZ);
            if (!(vec3.lengthSquared() < 1.0E-6) && !(vec3.lengthSquared() > 1.0)) {
                Vec3d vec2 = vec3.multiply((double)i2);
                return AutoCrystalV2.mc.world.isSpaceEmpty((Entity)arg2, arg2.getBoundingBox().offset(vec2)) ? vec2 : Vec3d.ZERO;
            }
            return Vec3d.ZERO;
        });
    }

    private Snapshot evaluateAt(Vec3d vec4, List<LivingEntity> list2, State state, BlockPos pos2, boolean flag4, boolean flag5) {
        boolean hit = !flag4;
        double self = ExplosionDamage.crystalDamageAt((LivingEntity) AutoCrystalV2.mc.player, vec4, pos2);
        if (this.zAntiFriendKill.getValue() && this.wouldKillFriend(vec4, pos2)) {
            return null;
        }
        Snapshot best = null;
        for (LivingEntity target : list2) {
            if (!this.isValidTarget(target)) continue;
            if (this.zIgnoreNakeds.getValue() && target instanceof PlayerEntity p && !hasArmor(p) && !p.isHolding(Items.END_CRYSTAL)) continue;
            double damage = ExplosionDamage.crystalDamageAtBlock(target, vec4, pos2, flag4 ? this.velocityOf(target) : Vec3d.ZERO);
            boolean lethalDamage = damage >= AutoCrystalV2.totalHealth(target);
            if ((this.minDamageFor(target, hit) > damage || damage < 0.5) && !lethalDamage) {
                if (state != null) state.doubleValue2 = Math.max(state.doubleValue2, damage);
                continue;
            }
            if (best == null || damage > best.damage()) {
                best = new Snapshot(target, damage, self, lethalDamage);
            }
        }
        if (best == null) return null;
        if (this.rejectDamage(best, self, hit)) {
            if (state != null) {
                ++state.intValue2;
                state.doubleValue = Math.min(state.doubleValue, self);
            }
            return null;
        }
        return best;
    }

    private Optional<Vec3d> breakPoint(EndCrystalEntity endCrystalEntity, Vec3d vec5) {
        return InteractionCoordinator.aimPoint((Entity)endCrystalEntity, this.breakReach(), vec5 == null ? endCrystalEntity.getBoundingBox().getCenter() : vec5, vec5);
    }

    public static Box crystalBox(BlockPos pos3) {
        return EntityType.END_CRYSTAL.getDimensions().getBoxAt(Vec3d.ofBottomCenter((Vec3i)pos3.up()));
    }

    public static List<Vec3d> adjacentFaces(BlockPos pos4, Vec3d vec6) {
        ArrayList<Vec3d> list3 = new ArrayList<Vec3d>(15);
        Vec3d vec7 = Vec3d.ofCenter((Vec3i)pos4);
        for (Direction direction : DIRECTIONS) {
            int i5;
            int i4;
            int i3 = direction.getOffsetX();
            if ((vec6.x - vec7.x - (double)i3 * 0.5) * (double)i3 + (vec6.y - vec7.y - (double)(i4 = direction.getOffsetY()) * 0.5) * (double)i4 + (vec6.z - vec7.z - (double)(i5 = direction.getOffsetZ()) * 0.5) * (double)i5 <= 0.0) continue;
            for (double[] ds : DOUBLES) {
                double d18 = ds[0];
                double d19 = ds[1];
                list3.add(switch (direction.getAxis()) {
                    default -> throw new MatchException(null, null);
                    case Direction.Axis.Y -> new Vec3d((double)pos4.getX() + d18, (double)(pos4.getY() + (i4 > 0 ? 1 : 0)), (double)pos4.getZ() + d19);
                    case Direction.Axis.X -> new Vec3d((double)(pos4.getX() + (i3 > 0 ? 1 : 0)), (double)pos4.getY() + d18, (double)pos4.getZ() + d19);
                    case Direction.Axis.Z -> new Vec3d((double)pos4.getX() + d18, (double)pos4.getY() + d19, (double)(pos4.getZ() + (i5 > 0 ? 1 : 0)));
                });
            }
        }
        return list3;
    }

    @Override
    public void onTick() {
        this.syncLegacy();
        this.placementPreview.setTarget(null);
        if (!this.isInGame()) {
            this.reset();
        } else {
            String text10;
            if (this.clientPlayerEntity != AutoCrystalV2.mc.player || this.clientWorld != AutoCrystalV2.mc.world) {
                this.reset();
                this.clientPlayerEntity = AutoCrystalV2.mc.player;
                this.clientWorld = AutoCrystalV2.mc.world;
            }
            this.breakCrystal();
            String string = text10 = this.text3.contains(":") ? this.text3.substring(0, this.text3.indexOf(58)) : this.text3;
            if (!text10.equals(this.text2)) {
                this.text2 = text10;
                ClientLog.debug("AutoCrystal", "Status: {}", this.text3);
            }
        }
    }

    private void breakCrystal() {
        this.vec3dByLivingEntity.clear();
        if (!this.canAct()) {
            this.cancel();
            this.text3 = "Paused: held-use optimizer, screen, focus, camera, item use or weakness";
        } else {
            long l3 = AutoCrystalV2.mc.world.getTime();
            if (l3 < this.longValue3) {
                this.cancel();
                this.text3 = String.format(Locale.ROOT, "Paused after kill: %.1f s left", (double)(this.longValue3 - l3) / 20.0);
            } else {
                this.crystalTimingTracker.prune(l3, arg3 -> AutoCrystalV2.mc.world.getEntityById(arg3) != null, arg3 -> !AutoCrystalV2.mc.world.getOtherEntities((Entity)null, new Box(arg3.up()).stretch(0.0, 1.0, 0.0), arg4 -> arg4 instanceof EndCrystalEntity).isEmpty());
                if (!this.crystalTimingTracker.hasPendingPlace() && !this.crystalTimingTracker.hasPendingBreak()) {
                    this.blockPos = null;
                } else {
                    this.placementPreview.setTarget(this.blockPos);
                    if (this.livingEntity != null && this.isValidTarget(this.livingEntity)) {
                        SharedRenderEffects.setTarget(this.livingEntity);
                    }
                }
                if (this.snapshot2 != null && (double)(l3 - this.snapshot2.created()) < (Double)this.scanInterval.getValue() && this.isPlanValid(this.snapshot2)) {
                    this.executePlan(this.snapshot2, l3);
                } else {
                    this.snapshot2 = null;
                    ArrayList<LivingEntity> list4 = new ArrayList<LivingEntity>();
                    for (Entity entity2 : AutoCrystalV2.mc.world.getEntities()) {
                        LivingEntity living7;
                        if (!(entity2 instanceof LivingEntity) || !this.isValidTarget(living7 = (LivingEntity)entity2)) continue;
                        list4.add(living7);
                    }
                    list4.sort(Comparator.comparingDouble(entity -> AutoCrystalV2.mc.player.squaredDistanceTo(entity)));
                    if (list4.size() > 8) {
                        list4 = new ArrayList(list4.subList(0, 8));
                    }
                    if (list4.isEmpty()) {
                        this.text3 = "No target (enable Mobs to test on hostile mobs)";
                    } else {
                        if (((Boolean)this.breakValue.getValue()).booleanValue() && !this.hasWeakness()) {
                            EndCrystalEntity endCrystalEntity3 = null;
                            Snapshot snapshot6 = null;
                            Vec3d vec8 = null;
                            for (Entity entity3 : AutoCrystalV2.mc.world.getEntities()) {
                                Optional<Vec3d> optional;
                                Snapshot snapshot4;
                                if (!(entity3 instanceof EndCrystalEntity)) continue;
                                EndCrystalEntity endCrystalEntity2 = (EndCrystalEntity)entity3;
                                if (entity3.age < this.zTicksExisted.getValue().intValue() || !this.crystalTimingTracker.canBreak(l3, entity3.getId()) || InteractionCoordinator.distanceTo(entity3) > this.breakReach() || (snapshot4 = this.evaluate(entity3.getEntityPos(), list4)) == null || snapshot6 != null && snapshot4.value() <= snapshot6.value() || (optional = this.breakPoint(endCrystalEntity2, null)).isEmpty()) continue;
                                endCrystalEntity3 = endCrystalEntity2;
                                snapshot6 = snapshot4;
                                vec8 = optional.get();
                            }
                            if (this.commitBase != null) {
                                for (Entity pref : AutoCrystalV2.mc.world.getOtherEntities(null, AutoCrystalV2.crystalBox(this.commitBase))) {
                                    if (!(pref instanceof EndCrystalEntity preferred) || preferred == endCrystalEntity3) continue;
                                    Snapshot keep = null;
                                    Optional<Vec3d> keepPoint = Optional.empty();
                                    if (preferred.age >= this.zTicksExisted.getValue().intValue() && this.crystalTimingTracker.canBreak(l3, preferred.getId())
                                        && InteractionCoordinator.distanceTo((Entity)preferred) <= this.breakReach()
                                        && (keep = this.evaluate(preferred.getEntityPos(), list4)) != null && (keepPoint = this.breakPoint(preferred, null)).isPresent()) {
                                        endCrystalEntity3 = preferred;
                                        snapshot6 = keep;
                                        vec8 = keepPoint.get();
                                    }
                                }
                            }
                            if (endCrystalEntity3 != null && this.commitBase != null && this.commitAim != null
                                && endCrystalEntity3.getBlockPos().down().equals(this.commitBase)) {
                                Optional<Vec3d> shared = this.breakPoint(endCrystalEntity3, this.commitAim);
                                if (shared.isPresent()) {
                                    vec8 = shared.get();
                                }
                            }
                            if (endCrystalEntity3 != null) {
                                this.snapshot2 = new Snapshot2(null, endCrystalEntity3, snapshot6.target(), l3, vec8, null);
                                this.executePlan(this.snapshot2, l3);
                                return;
                            }
                        }
                        if (this.crystalTimingTracker.hasPendingBreak()) {
                            this.text3 = "Waiting for crystal removal";
                        } else if (!((Boolean)this.place.getValue()).booleanValue()) {
                            this.text3 = "No suitable crystal to break";
                        } else if (this.crystalTimingTracker.hasPendingPlace()) {
                            this.text3 = "Waiting for crystal spawn";
                        } else if (!this.crystalTimingTracker.canPlace(l3)) {
                            this.text3 = "Placement cooldown";
                        } else if (this.crystalSlot() == -1) {
                            this.text3 = "No crystals in hands or hotbar";
                        } else {
                            BlockHitResult blockHitResult2 = null;
                            Snapshot snapshot7 = null;
                            State state2 = new State();
                            int i6 = (int)Math.ceil(this.reach());
                            BlockPos pos5 = BlockPos.ofFloored((Position)AutoCrystalV2.mc.player.getEyePos());
                            for (BlockPos pos6 : BlockPos.iterate((BlockPos)pos5.add(-i6, -i6, -i6), (BlockPos)pos5.add(i6, i6, i6))) {
                                BlockPos pos7 = pos6.toImmutable();
                                BlockHitResult blockHitResult = this.baseHit(pos7, null);
                                if (blockHitResult == null) continue;
                                ++state2.intValue;
                                Snapshot snapshot5 = this.evaluateAt(Vec3d.ofBottomCenter((Vec3i)pos7.up()), list4, state2, null, true, false);
                                if (snapshot5 == null || snapshot7 != null && !(snapshot5.value() > snapshot7.value())) continue;
                                blockHitResult2 = blockHitResult;
                                snapshot7 = snapshot5;
                            }
                            if (this.commitSticky()) {
                                BlockHitResult keepHit = this.baseHit(this.commitBase, null);
                                Snapshot keep = keepHit == null ? null : this.evaluateAt(Vec3d.ofBottomCenter((Vec3i)this.commitBase.up()), list4, new State(), null, true, false);
                                if (keep != null) {
                                    double margin = this.zSwitchMargin.getValue();
                                    boolean clearlyBetter = snapshot7 != null && (snapshot7.damage() >= keep.damage() + margin || (snapshot7.lethal() && !keep.lethal()));
                                    if (!clearlyBetter) {
                                        blockHitResult2 = keepHit;
                                        snapshot7 = keep;
                                    }
                                }
                            }
                            if (((Boolean)this.placeObsidian.getValue()).booleanValue() && (snapshot7 == null || !snapshot7.lethal() && !this.obsidianMode.is("Damage"))) {
                                Snapshot2 snapshot22 = this.plan(list4, snapshot7, l3, state2);
                                if (snapshot22 != null) {
                                    this.snapshot2 = snapshot22;
                                    this.executePlan(this.snapshot2, l3);
                                    return;
                                }
                                if (blockHitResult2 == null) {
                                    this.text3 = this.text;
                                    return;
                                }
                            }
                            if (blockHitResult2 == null) {
                                this.text3 = this.noPlanReason(state2);
                            } else {
                                this.plannedDamage = snapshot7.damage();
                                this.snapshot2 = new Snapshot2(blockHitResult2.getBlockPos(), null, snapshot7.target(), l3, blockHitResult2.getPos(), null);
                                this.executePlan(this.snapshot2, l3);
                            }
                        }
                    }
                }
            }
        }
    }

    private Snapshot2 plan(List<LivingEntity> list5, Snapshot snapshot8, long l4, State state3) {
        double d20;
        boolean flag6 = this.obsidianMode.is("Lethal");
        double d = d20 = snapshot8 == null ? Double.NaN : snapshot8.damage();
        if (l4 < this.longValue) {
            this.text = "Waiting for a crystal on the new obsidian";
            return null;
        }
        if (BlockPlacementController.slotOf(Items.OBSIDIAN, (Boolean)this.autoSwitch.getValue()) == -1) {
            this.text = this.noPlanReason(state3) + "; no obsidian in hands or hotbar";
            return null;
        }
        Vec3d vec9 = AutoCrystalV2.mc.player.getEyePos();
        double d21 = this.reach();
        int i7 = (int)Math.ceil(d21);
        BlockPos pos8 = BlockPos.ofFloored((Position)vec9);
        ArrayList<PosDistance> list6 = new ArrayList<PosDistance>();
        for (BlockPos pos9 : BlockPos.iterate((BlockPos)pos8.add(-i7, -i7, -i7), (BlockPos)pos8.add(i7, i7, i7))) {
            if (!this.canPlaceCrystal(pos9, vec9, d21)) continue;
            Vec3d vec10 = Vec3d.ofBottomCenter((Vec3i)pos9.up());
            double d22 = Double.MAX_VALUE;
            for (LivingEntity living8 : list5) {
                double d24;
                double d23 = living8.getEntityPos().add(this.velocityOf(living8)).distanceTo(vec10);
                double d2 = d24 = flag6 ? AutoCrystalV2.totalHealth(living8) : this.effectiveHealth(living8);
                if (snapshot8 != null && this.obsidianMode.is("Best")) {
                    d24 = Math.max(d24, Math.min(AutoCrystalV2.totalHealth(living8), d20 + (Double)this.obsidianGain.getValue()));
                }
                if (!((double)ExplosionDamage.rawCrystalDamage(d23, 1.0) * 1.5 >= d24)) continue;
                d22 = Math.min(d22, d23);
            }
            if (!(d22 < Double.MAX_VALUE)) continue;
            list6.add(new PosDistance(pos9.toImmutable(), d22));
        }
        list6.sort(Comparator.comparingDouble(PosDistance::distance));
        State state4 = new State();
        Snapshot snapshot9 = null;
        BlockHitResult blockHitResult4 = null;
        BlockPos pos10 = null;
        int i8 = 0;
        for (PosDistance posDistance : list6.subList(0, Math.min(96, list6.size()))) {
            BlockHitResult blockHitResult3;
            if (i8 >= 24) break;
            BlockPos pos11 = posDistance.pos();
            if (!this.isBlocked(pos11) || !this.isVisible(pos11, vec9, d21) || (blockHitResult3 = BlockPlacementController.findHit(pos11, Items.OBSIDIAN, d21, true, (Boolean)this.autoSwitch.getValue())) == null) continue;
            ++state4.intValue;
            ++i8;
            Snapshot snapshot10 = this.evaluateAt(Vec3d.ofBottomCenter((Vec3i)pos11.up()), list5, state4, pos11, true, flag6);
            if (snapshot10 == null || !AutoCrystalV2.isLethal((String)this.obsidianMode.getValue(), d20, false, snapshot10.damage(), snapshot10.lethal(), (Double)this.obsidianGain.getValue()) || snapshot9 != null && snapshot10.value() <= snapshot9.value()) continue;
            snapshot9 = snapshot10;
            blockHitResult4 = blockHitResult3;
            pos10 = pos11;
        }
        if (snapshot9 == null) {
            this.text = this.statusText(state4, flag6);
            return null;
        }
        return new Snapshot2(pos10, null, snapshot9.target(), l4, blockHitResult4.getPos(), blockHitResult4);
    }

    private boolean canPlaceCrystal(BlockPos pos12, Vec3d vec11, double d25) {
        if (!(vec11.squaredDistanceTo(Vec3d.ofCenter((Vec3i)pos12)) > (d25 + 1.0) * (d25 + 1.0)) && BlockPlacementController.isPlaceable2(pos12) && AutoCrystalV2.mc.world.isAir(pos12.up())) {
            if (((Boolean)this.breakValue.getValue()).booleanValue() && RayBoxMath.distanceTo(vec11, AutoCrystalV2.crystalBox(pos12)) > this.breakReach()) {
                return false;
            }
            for (Direction direction2 : Direction.values()) {
                if (!BlockPlacementController.isPlaceable(pos12.offset(direction2))) continue;
                return true;
            }
            return false;
        }
        return false;
    }

    private boolean isBlocked(BlockPos pos13) {
        return AutoCrystalV2.mc.world.getOtherEntities((Entity)null, new Box(pos13).stretch(0.0, 2.0, 0.0)).isEmpty();
    }

    private boolean isVisible(BlockPos pos14, Vec3d vec12, double d26) {
        for (Vec3d vec13 : AutoCrystalV2.adjacentFaces(pos14, vec12)) {
            if (vec12.squaredDistanceTo(vec13) > d26 * d26 || AutoCrystalV2.mc.world.raycast(new RaycastContext(vec12, vec13, RaycastContext.ShapeType.OUTLINE, RaycastContext.FluidHandling.NONE, (Entity)AutoCrystalV2.mc.player)).getType() != HitResult.Type.MISS) continue;
            return true;
        }
        return false;
    }

    private BlockHitResult supportHit(BlockHitResult blockHitResult5, BlockPos pos15, Vec3d vec14) {
        BlockHitResult blockHitResult6 = BlockPlacementController.rayHit(blockHitResult5.getBlockPos(), vec14, this.reach());
        if (blockHitResult6 != null && blockHitResult6.getSide() == blockHitResult5.getSide() && BlockPlacementController.isPlaceable(blockHitResult6.getBlockPos())) {
            BlockPlacementController.TargetState targetState2 = BlockPlacementController.targetState(blockHitResult6, Items.OBSIDIAN, (Boolean)this.autoSwitch.getValue());
            return targetState2 != null && targetState2.target().equals((Object)pos15) ? blockHitResult6 : null;
        }
        return null;
    }

    private String statusText(State state5, boolean flag7) {
        if (state5.intValue == 0) {
            return "No reachable obsidian or bedrock base, or open spot to place one";
        }
        return flag7 && !Double.isNaN(state5.doubleValue4) && state5.intValue2 < state5.intValue ? String.format(Locale.ROOT, "No lethal obsidian spot: best %.1f HP against %.1f HP health", state5.doubleValue3, state5.doubleValue4) : this.noPlanReason(state5);
    }

    public void onEntityStatus(EntityStatusS2CPacket entityStatusS2CPacket) {
        LivingEntity living9;
        Entity class_12972;
        if (this.isEnabled() && entityStatusS2CPacket.getStatus() == 3 && ((Boolean)this.pauseOnKill.getValue()).booleanValue() && this.isRuntimeActive() && this.isInGame() && (class_12972 = entityStatusS2CPacket.getEntity((World)AutoCrystalV2.mc.world)) instanceof LivingEntity && this.isEligible(living9 = (LivingEntity)class_12972)) {
            this.longValue3 = AutoCrystalV2.mc.world.getTime() + Math.round((Double)this.killPause.getValue() * 20.0);
            this.crystalTimingTracker.reset();
            this.cancel();
            this.claimView();
            this.blockPos = null;
            this.livingEntity = null;
            this.text3 = String.format(Locale.ROOT, "Paused after kill: %.1f s left", this.killPause.getValue());
            ClientLog.info("AutoCrystal", "{} died nearby; placing and breaking paused for {} s to protect drops", living9.getName().getString(), ((Double)this.killPause.getValue()).intValue());
        }
    }

    private String noPlanReason(State state6) {
        if (state6.intValue == 0) {
            return "No reachable obsidian or bedrock base";
        }
        return state6.intValue2 == state6.intValue ? String.format(Locale.ROOT, "Self damage too high: lowest %.1f HP, Max Self Damage %.1f", state6.doubleValue, this.x.getValue()) : String.format(Locale.ROOT, "Target damage too low: best %.1f HP, Min Damage %.1f", state6.doubleValue2, this.minDamage.getValue());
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

    private boolean isPlanValid(Snapshot2 snapshot23) {
        if (this.canAct() && this.isValidTarget(snapshot23.victim())) {
            long l5 = AutoCrystalV2.mc.world.getTime();
            if (snapshot23.crystal() != null) {
                return (Boolean)this.breakValue.getValue() != false && !this.hasWeakness() && this.crystalTimingTracker.canBreak(l5, snapshot23.crystal().getId()) && this.breakPoint(snapshot23.crystal(), snapshot23.aim()).isPresent() && this.evaluate(snapshot23.crystal().getEntityPos(), List.of(snapshot23.victim())) != null;
            }
            if (snapshot23.support() != null) {
                Vec3d vec15 = AutoCrystalV2.mc.player.getEyePos();
                return (Boolean)this.place.getValue() != false && (Boolean)this.placeObsidian.getValue() != false && this.crystalTimingTracker.canPlace(l5) && l5 >= this.longValue && this.crystalSlot() != -1 && BlockPlacementController.slotOf(Items.OBSIDIAN, (Boolean)this.autoSwitch.getValue()) != -1 && this.canPlaceCrystal(snapshot23.base(), vec15, this.reach()) && this.isBlocked(snapshot23.base()) && this.isVisible(snapshot23.base(), vec15, this.reach()) && this.supportHit(snapshot23.support(), snapshot23.base(), snapshot23.aim().subtract(vec15)) != null && this.evaluateAt(Vec3d.ofBottomCenter((Vec3i)snapshot23.base().up()), List.of(snapshot23.victim()), null, snapshot23.base(), true, this.obsidianMode.is("Lethal")) != null;
            }
            return (Boolean)this.place.getValue() != false && this.crystalTimingTracker.canPlace(l5) && this.crystalSlot() != -1 && this.baseHit(snapshot23.base(), snapshot23.aim()) != null && this.evaluateAt(Vec3d.ofBottomCenter((Vec3i)snapshot23.base().up()), List.of(snapshot23.victim()), null, null, true, false) != null;
        }
        return false;
    }

    private boolean isAimed(Snapshot2 snapshot24) {
        if (snapshot24.support() != null) {
            return this.supportHit(snapshot24.support(), snapshot24.base(), AutoCrystalV2.mc.player.getRotationVector()) != null;
        }
        return snapshot24.crystal() != null ? InteractionCoordinator.isTurnOf((Entity)snapshot24.crystal(), this.breakReach()) : InteractionCoordinator.rayHitBlock(snapshot24.base(), this.reach()) != null;
    }

    public void tick() {
        if (!(this.isEnabled() && this.isRuntimeActive() && this.isInGame())) return;
        if (this.snapshot2 != null && this.longValue2 == AutoCrystalV2.mc.world.getTime()) {
            this.tickPlan();
        } else {
            this.holdAim();
        }
    }

    private void tickPlan() {
        if (this.isEnabled() && this.isRuntimeActive() && this.isInGame() && this.snapshot2 != null && this.longValue2 == AutoCrystalV2.mc.world.getTime()) {
            if (InteractionCoordinator.isTurnOf(this) && this.isPlanValid(this.snapshot2)) {
                if (this.rotation.is("Visible")) {
                    if (!ViewController.isOwner(ViewController.Owner.AUTOCRYSTAL)) {
                        this.clickTiming.reset();
                        return;
                    }
                    ViewController.acquire(ViewController.Owner.AUTOCRYSTAL);
                    this.lock = AutoCrystalV2.mc.player;
                    this.lock2 = AutoCrystalV2.mc.world;
                    this.intValue = AutoCrystalV2.mc.player.age;
                    float[] fs = RotationArbiter.anglesBetween(AutoCrystalV2.mc.player.getEyePos(), this.snapshot2.aim());
                    float[] fs2 = ClickTiming.jitterAngles(AutoCrystalV2.mc.player.getYaw(), AutoCrystalV2.mc.player.getPitch(), fs[0], fs[1], (Double)this.turnSpeed.getValue());
                    RotationArbiter.apply(RotationArbiter.Owner.AUTOCRYSTAL, fs2[0], fs2[1], 1.0);
                    RotationArbiter.release();
                }
                this.clickTiming.recordClick(AutoCrystalV2.mc.player.age, this.isAimed(this.snapshot2));
                this.text3 = this.clickTiming.isTickLimitReached(AutoCrystalV2.mc.player.age, ((Double)this.aimHold.getValue()).intValue()) ? "Aim ready" : (!this.rotation.is("Visible") ? "Waiting for your crosshair" : (this.snapshot2.support() != null ? "Aiming at obsidian spot" : "Aiming at crystal action"));
            } else {
                this.clickTiming.reset();
            }
        }
    }

    private boolean isReady(Snapshot2 snapshot25) {
        return this.snapshot2 == snapshot25 && this.longValue2 == AutoCrystalV2.mc.world.getTime() && this.isPlanValid(snapshot25) && this.clickTiming.isTickLimitReached(AutoCrystalV2.mc.player.age, ((Double)this.aimHold.getValue()).intValue()) && this.isAimed(snapshot25);
    }

    private void executePlan(Snapshot2 snapshot26, long l6) {
        BlockPos pos16 = snapshot26.base() != null ? snapshot26.base() : snapshot26.crystal().getBlockPos().down();
        this.placementPreview.setTarget(pos16);
        SharedRenderEffects.setTarget(snapshot26.victim());
        this.livingEntity = snapshot26.victim();
        this.longValue2 = l6;
        Object obj = snapshot26.support() != null ? (Object) new Pos(snapshot26.base()) : (snapshot26.crystal() == null ? (Object) snapshot26.base() : (Object) snapshot26.crystal());
        if (!Objects.equals(this.lock3, obj) || this.livingEntity2 != snapshot26.victim()) {
            this.clickTiming.reset();
        }
        this.lock3 = obj;
        this.livingEntity2 = snapshot26.victim();
        if (snapshot26.crystal() != null) {
            InteractionCoordinator.queueAttackFull(this, (Entity)snapshot26.crystal(), this.breakReach(), false, () -> this.isReady(snapshot26), 1, () -> {
                this.crystalTimingTracker.recordBreakWithDelay(AutoCrystalV2.mc.world.getTime(), snapshot26.crystal().getId(), ((Double)this.y.getValue()).intValue(), ((Double)this.responseTimeout.getValue()).intValue());
                this.blockPos = pos16;
                this.text3 = "Waiting for crystal removal";
                this.commit(pos16);
                if (!this.sequentialPlace(pos16) && this.zSequential.getValue()) {
                    this.clearCommit();
                }
                this.cancel();
            }, arg5 -> {
                if (this.isReady(snapshot26)) {
                    this.text3 = "Waiting: " + arg5;
                }
            });
        } else if (snapshot26.support() != null) {
            InteractionCoordinator.submit(this, () -> this.placeBase(snapshot26), () -> this.isReady(snapshot26));
        } else {
            InteractionCoordinator.submit(this, () -> this.placeCrystal(snapshot26.base()), () -> this.isReady(snapshot26));
        }
    }

    /*
     * WARNING - Removed try catching itself - possible behaviour change.
     */
    private void placeBase(Snapshot2 snapshot27) {
        BlockHitResult blockHitResult7 = this.supportHit(snapshot27.support(), snapshot27.base(), AutoCrystalV2.mc.player.getRotationVector());
        int i9 = BlockPlacementController.slotOf(Items.OBSIDIAN, (Boolean)this.autoSwitch.getValue());
        if (blockHitResult7 != null && i9 != -1) {
            int i10 = AutoCrystalV2.mc.player.getInventory().getSelectedSlot();
            boolean i11 = i9 >= 0 && i9 != i10;
            try {
                if (i11) {
                    this.swapTo(i9);
                }
                Hand hand2 = i9 == -2 ? Hand.OFF_HAND : Hand.MAIN_HAND;
                ActionResult actionResult = this.interact(hand2, blockHitResult7);
                long l7 = AutoCrystalV2.mc.world.getTime();
                if (this.accepted(actionResult, i11)) {
                    AutoCrystalV2.mc.player.swingHand(hand2);
                    this.crystalTimingTracker.delayPlace(l7, ((Double)this.obsidianDelay.getValue()).intValue());
                    this.longValue = l7 + (long)((Double)this.responseTimeout.getValue()).intValue();
                    this.text3 = "Placed obsidian; crystal next";
                    this.commit(snapshot27.base(), Vec3d.ofBottomCenter((Vec3i) snapshot27.base().up()));
                    ClientLog.debug("AutoCrystal", "Obsidian base at {} for {} ({} mode)", snapshot27.base().toShortString(), snapshot27.victim().getName().getString(), this.obsidianMode.getValue());
                } else {
                    this.crystalTimingTracker.delayPlace(l7, ((Double)this.placeDelay.getValue()).intValue());
                    this.text3 = "Obsidian placement rejected; retrying";
                }
                this.cancel();
            }
            finally {
                if (i11) {
                    this.swapBackTo(i10);
                }
            }
        }
    }

    private int crystalSlot() {
        if (AutoCrystalV2.mc.player.getOffHandStack().isOf(Items.END_CRYSTAL)) {
            return -2;
        }
        int i12 = AutoCrystalV2.mc.player.getInventory().getSelectedSlot();
        if (AutoCrystalV2.mc.player.getMainHandStack().isOf(Items.END_CRYSTAL)) {
            return i12;
        }
        if (((Boolean)this.autoSwitch.getValue()).booleanValue()) {
            for (int i13 = 0; i13 < 9; ++i13) {
                if (!AutoCrystalV2.mc.player.getInventory().getStack(i13).isOf(Items.END_CRYSTAL)) continue;
                return i13;
            }
        }
        return -1;
    }

    private BlockHitResult baseHit(BlockPos pos17, Vec3d vec16) {
        if (AutoCrystalV2.mc.world.isChunkLoaded(pos17) && AutoCrystalV2.mc.world.getWorldBorder().contains(pos17)) {
            BlockState state7 = AutoCrystalV2.mc.world.getBlockState(pos17);
            if ((state7.isOf(Blocks.OBSIDIAN) || state7.isOf(Blocks.BEDROCK)) && AutoCrystalV2.mc.world.isAir(pos17.up()) && AutoCrystalV2.mc.world.getOtherEntities(null, new Box(pos17.up()).stretch(0.0, 1.0, 0.0)).isEmpty()) {
                BlockHitResult blockHitResult8;
                Vec3d vec17 = AutoCrystalV2.mc.player.getEyePos();
                double d27 = this.reach();
                if (vec17.squaredDistanceTo(Vec3d.ofCenter((Vec3i)pos17)) > (d27 + 1.0) * (d27 + 1.0)) {
                    return null;
                }
                if (((Boolean)this.breakValue.getValue()).booleanValue() && RayBoxMath.distanceTo(vec17, AutoCrystalV2.crystalBox(pos17)) > this.breakReach()) {
                    return null;
                }
                if (vec16 != null && (blockHitResult8 = InteractionCoordinator.rayHitBlockFrom(pos17, d27, vec16.subtract(vec17))) != null) {
                    return blockHitResult8;
                }
                for (Vec3d vec18 : AutoCrystalV2.adjacentFaces(pos17, vec17)) {
                    BlockHitResult blockHitResult9 = InteractionCoordinator.rayHitBlockFrom(pos17, d27, vec18.subtract(vec17));
                    if (blockHitResult9 == null) continue;
                    return blockHitResult9;
                }
                return null;
            }
            return null;
        }
        return null;
    }

    /*
     * WARNING - Removed try catching itself - possible behaviour change.
     */
    private void placeCrystal(BlockPos pos18) {
        this.placeCrystal(pos18, false);
    }

    private void placeCrystal(BlockPos pos18, boolean sequential) {
        this.placedOk = false;
        BlockHitResult blockHitResult10 = InteractionCoordinator.rayHitBlock(pos18, this.reach());
        int i14 = this.crystalSlot();
        if (blockHitResult10 != null && i14 != -1 && (sequential || this.baseHit(pos18, blockHitResult10.getPos()) != null)) {
            this.forceAccept = sequential;
            int i15 = AutoCrystalV2.mc.player.getInventory().getSelectedSlot();
            boolean i16 = i14 >= 0 && i14 != i15;
            try {
                if (i16) {
                    this.swapTo(i14);
                }
                Hand hand3 = i14 == -2 ? Hand.OFF_HAND : Hand.MAIN_HAND;
                ActionResult actionResult2 = this.interact(hand3, blockHitResult10);
                this.crystalTimingTracker.recordPlaceWithTimeout(AutoCrystalV2.mc.world.getTime(), pos18, ((Double)this.placeDelay.getValue()).intValue(), this.accepted(actionResult2, i16), ((Double)this.responseTimeout.getValue()).intValue());
                if (this.accepted(actionResult2, i16)) {
                    AutoCrystalV2.mc.player.swingHand(hand3);
                    this.blockPos = pos18;
                    this.markRender(pos18);
                    this.commit(pos18, blockHitResult10.getPos());
                    this.placedOk = true;
                    this.longValue = 0L;
                    this.text3 = "Waiting for crystal spawn";
                } else {
                    this.text3 = "Placement rejected; retrying";
                }
                this.cancel();
            }
            finally {
                this.forceAccept = false;
                if (i16) {
                    this.swapBackTo(i15);
                }
            }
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

    private record Snapshot(LivingEntity target, double damage, double self, boolean lethal) {
        double value() {
            return this.lethal ? 1000.0 - this.self : this.damage - this.self * 0.25;
        }
    }

    private record Snapshot2(BlockPos base, EndCrystalEntity crystal, LivingEntity victim, long created, Vec3d aim, BlockHitResult support) {
    }

    private record PosDistance(BlockPos pos, double distance) {
    }

    private record Pos(BlockPos pos) {
    }
}

