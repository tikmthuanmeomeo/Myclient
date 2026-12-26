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
import dev.zenoware.BlockPlacementController.TargetState;
import dev.zenoware.PlacementPreview.Callback;
import dev.zenoware.ViewController.Owner;
import dev.zenoware.module.Module.TickPhase;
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
import net.minecraft.block.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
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
import net.minecraft.util.hit.HitResult.Type;
import net.minecraft.world.RaycastContext.FluidHandling;
import net.minecraft.world.RaycastContext.ShapeType;

public final class AutoCrystalV2 extends Module implements Callback, CrystalDriver {
   private final PlacementPreview placementPreview;
   private ClientPlayerEntity clientPlayerEntity;
   private ClientWorld clientWorld;
   private final NumberSetting range = this.number("Range", "Maximum crystal interaction distance", 4.5, 2.0, 6.0, 0.5);
   private final NumberSetting targetRange = this.number("Target Range", "Search distance for opponents", 10.0, 2.0, 16.0, 1.0);
   private final NumberSetting y = this.number("Break Delay", "Ticks between executed attacks", 0.0, 0.0, 10.0, 1.0);
   private final NumberSetting placeDelay = this.number("Place Delay", "Ticks between placement attempts", 0.0, 0.0, 10.0, 1.0);
   private final NumberSetting minDamage = this.number(
      "Min Damage", "Minimum estimated target damage in HP; a hit that kills or pops always qualifies", 4.0, 0.0, 20.0, 0.5
   );
   private final NumberSetting facePlaceHealth = this.number(
      "Face Place Health", "Once a target's health and absorption fall to this, crystals down to 1.5 HP qualify; 0 turns it off", 8.0, 0.0, 36.0, 0.5
   );
   private final NumberSetting predictTicks = this.number(
      "Predict Ticks", "Score new crystals and obsidian against where a moving target will be after this many ticks", 2.0, 0.0, 10.0, 1.0
   );
   private final NumberSetting x = this.number("Max Self Damage", "Maximum estimated self damage in HP", 6.0, 0.0, 36.0, 0.5);
   private final BooleanSetting antiSelf = this.bool("Anti Self", "Reject excessive or lethal estimated self damage", true);
   private final BooleanSetting players = this.bool("Players", "Target other survival players", true);
   private final BooleanSetting mobs = this.bool("Mobs", "Also target hostile mobs for combat or testing", false);
   private final BooleanSetting autoSwitch = this.bool("Auto Switch", "Use hotbar crystals and restore the selected slot", true);
   private final BooleanSetting pauseUsingItem = this.bool("Pause Using Item", "Pause while eating, drinking or using an item", true);
   private final BooleanSetting place = this.bool("Place", "Place crystals on existing obsidian or bedrock", true);
   private final BooleanSetting placeObsidian = this.bool("Place Obsidian", "Place an obsidian base first when no existing base is good enough", true);
   private final ModeSetting obsidianMode = this.hidden(
      new ModeSetting(
         "Obsidian Mode",
         "Best places obsidian when no base qualifies, or when a new one kills or adds Obsidian Gain; Lethal only where its crystal kills or pops; Damage only when no existing base qualifies",
         "Best",
         "Best",
         "Lethal",
         "Damage"
      )
   );
   private final NumberSetting obsidianGain = this.number(
      "Obsidian Gain", "Extra target damage in HP a new obsidian base must add over the best existing base", 3.0, 0.0, 20.0, 0.5
   );
   private final NumberSetting obsidianDelay = this.number("Obsidian Delay", "Ticks after placing obsidian before the crystal goes on it", 0.0, 0.0, 10.0, 1.0);
   private final BooleanSetting breakValue = this.bool("Break", "Attack crystals that can damage a target", true);
   private final ModeSetting rotation = this.hidden(
      new ModeSetting("Rotation", "Visible turns the player while your camera stays free; Crosshair waits for your aim", "Visible", "Visible", "Crosshair")
   );
   private final NumberSetting turnSpeed = this.number("Turn Speed", "Maximum visible turn in degrees per tick", 45.0, 5.0, 180.0, 5.0);
   private final NumberSetting aimHold = this.number("Aim Hold", "Consecutive aligned ticks before acting", 1.0, 1.0, 5.0, 1.0);
   private final NumberSetting placeRange = this.number("Place Range", "Placement reach, capped by Range and native block reach", 4.5, 2.0, 6.0, 0.5);
   private final NumberSetting breakRange = this.number("Break Range", "Attack reach, capped by Range and native entity reach", 3.0, 2.0, 6.0, 0.5);
   private final NumberSetting scanInterval = this.number("Scan Interval", "Ticks to retain a valid selected action before rescoring", 2.0, 1.0, 10.0, 1.0);
   private final NumberSetting responseTimeout = this.number(
      "Response Timeout", "Ticks to wait for server crystal spawn or removal before retrying", 10.0, 2.0, 40.0, 1.0
   );
   private final BooleanSetting pauseWeakness = this.bool("Pause Weakness", "Pause placement too when weakness prevents crystal attacks", true);
   private final BooleanSetting pauseOnKill = this.bool(
      "Pause On Kill", "Stop placing and breaking after a nearby opponent dies, so explosions spare their drops", false
   );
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
   private static final Direction[] DIRECTIONS = new Direction[]{
      Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST, Direction.DOWN
   };
   private static final int INT_VALUE = 24;
   private static final int INT_VALUE2 = 96;
   private static final double STICKY_SWITCH_GAIN = 2.0;
   private static final int ZERO_DELAY_PENDING_TIMEOUT_CAP = 6;
   public static final double DOUBLE_VALUE = 1.5;
   private AutoCrystalV2.Snapshot2 snapshot2;
   private long longValue;
   private String text = "";
   private final Map<LivingEntity, Vec3d> vec3dByLivingEntity = new IdentityHashMap<>();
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
   private final NumberSetting zPlaceMin = this.hidden(
      new NumberSetting("Place Min Damage", "Minimum damage to the target for a placement", 6.0, 0.1, 20.1, 0.1)
   );
   private final NumberSetting zPlaceMaxSelf = this.hidden(
      new NumberSetting("Place Max Self Damage", "Maximum damage to you for a placement", 12.0, 0.0, 20.0, 0.5)
   );
   private final NumberSetting zDamageRatio = this.hidden(new NumberSetting("Damage Ratio", "Minimum target damage divided by self damage", 1.0, 0.5, 2.0, 0.1));
   private final BooleanSetting zSequential = this.hidden(
      new BooleanSetting("Sequential", "Place the next crystal in the same tick as the attack instead of waiting for the old one to disappear", true)
   );
   private final BooleanSetting zBreak = this.hidden(new BooleanSetting("Break", "Attack crystals that damage a target", true));
   private final NumberSetting zBreakDelay = this.hidden(new NumberSetting("Break Delay", "Milliseconds between attacks", 0.0, 0.0, 1000.0, 5.0));
   private final NumberSetting zBreakRange = this.hidden(new NumberSetting("Break Range", "Attack reach, capped by native entity reach", 6.0, 0.0, 6.0, 0.5));
   private final NumberSetting zBreakMin = this.hidden(new NumberSetting("Break Min Damage", "Minimum damage to the target for an attack", 3.0, 0.1, 20.0, 0.1));
   private final NumberSetting zBreakMaxSelf = this.hidden(
      new NumberSetting("Break Max Self Damage", "Maximum damage to you for an attack", 8.0, 0.0, 20.0, 0.5)
   );
   private final BooleanSetting zAntiSuicide = this.hidden(
      new BooleanSetting("Anti Suicide", "Never act when the crystal would kill you (unless a totem saves you and it kills the target)", true)
   );
   private final NumberSetting zTicksExisted = this.hidden(
      new NumberSetting("Ticks Existed", "Only attack crystals at least this many ticks old", 0.0, 0.0, 40.0, 1.0)
   );
   private final BooleanSetting zInstant = this.hidden(
      new BooleanSetting("Instant", "Attack a crystal the moment the server spawns it, without waiting for the next tick", true)
   );
   private final BooleanSetting zBasePlace = this.hidden(new BooleanSetting("Base Place", "Place an obsidian base first when no base qualifies", false));
   private final NumberSetting zBasePlaceDelay = this.hidden(
      new NumberSetting("Base Place Delay", "Milliseconds before the crystal goes on the new base", 500.0, 0.0, 1000.0, 10.0)
   );
   private final BooleanSetting zFacePlace = this.hidden(new BooleanSetting("Face Place", "Lower the damage needed when the target is weak", false));
   private final NumberSetting zFacePlaceHealth = this.hidden(
      new NumberSetting("Face Place Health", "Target health (with absorption) that enables face place", 4.0, 0.0, 36.0, 0.5)
   );
   private final NumberSetting zFacePlaceArmor = this.hidden(
      new NumberSetting("Face Place Armor", "Lowest armor durability percent that enables face place", 10.0, 0.0, 100.0, 1.0)
   );
   private final BooleanSetting zShieldBreaker = this.hidden(new BooleanSetting("Shield Breaker", "Face place while the target blocks with a shield", false));
   private final BooleanSetting zPauseMining = this.hidden(new BooleanSetting("Pause Mining", "Pause while you break a block", false));
   private final BooleanSetting zPauseEating = this.hidden(new BooleanSetting("Pause Eating", "Pause while you eat or use an item", false));
   private final BooleanSetting zPauseMending = this.hidden(new BooleanSetting("Pause Mending", "Pause while you throw experience bottles", false));
   private final NumberSetting zTargetRange = this.hidden(new NumberSetting("Target Range", "Search distance for opponents", 12.0, 1.0, 16.0, 1.0));
   private final BooleanSetting zIgnoreNakeds = this.hidden(new BooleanSetting("Ignore Nakeds", "Skip targets without armor", false));
   private final BooleanSetting zAntiFriendKill = this.hidden(new BooleanSetting("Anti Friend Kill", "Never act when a crystal would kill a friend", false));
   private final ModeSetting zAutoSwap = this.hidden(
      new ModeSetting("Auto Swap", "None keeps your slot, Normal swaps and restores it, Silent only tells the server", "None", "None", "Normal", "Silent")
   );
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
      try (PendingUpdateManager pending = ((dev.horizon.mixin.PendingSequenceInvoker) world).horizon$pending().incrementSequence()) {
         return pending.getSequence();
      }
   }

   private static void syncInteractionManagerSlot() {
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
      return List.of(
         this.place,
         this.breakValue,
         this.range,
         this.placeRange,
         this.breakRange,
         this.placeDelay,
         this.y,
         this.responseTimeout,
         this.scanInterval,
         this.autoSwitch
      );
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
      this.obsidianMode.visibleWhen(() -> this.place.getValue() && this.placeObsidian.getValue());
      this.obsidianGain.visibleWhen(() -> this.place.getValue() && this.placeObsidian.getValue() && this.obsidianMode.is("Best"));
      this.obsidianDelay.visibleWhen(() -> this.place.getValue() && this.placeObsidian.getValue());
      this.breakRange.visibleWhen(this.breakValue::getValue);
      this.y.visibleWhen(this.breakValue::getValue);
      this.x.visibleWhen(this.antiSelf::getValue);
      this.killPause.visibleWhen(this.pauseOnKill::getValue);
      this.pauseOnKill.onChanged(var1 -> {
         if (!var1) {
            this.longValue3 = 0L;
         }
      });
      this.rotation.onChanged(var1 -> {
         this.cancel();
         this.clearLockedPlace();
         this.claimView();
      });

      for (Setting var2 : List.of(
         this.workWithCrystal,
         this.workWithSword,
         this.workWithTotem,
         this.workWithFist,
         this.switchDelayMin,
         this.switchDelayMax,
         this.placeDelayMin,
         this.placeDelayMax,
         this.breakDelayMin,
         this.breakDelayMax,
         this.swapBack,
         this.swapBackDelayMin,
         this.z
      )) {
         var2.visibleWhen(() -> false);
      }

      this.registerSettings();
      this.placementPreview = new PlacementPreview(this, var1 -> this.addSetting(var1), 0.5, 0.3);
   }

   private <T extends Setting<?>> T hidden(T var1) {
      return (T)var1;
   }

   private void registerSettings() {
      for (Setting var2 : List.of(
         this.rotation,
         this.turnSpeed,
         this.aimHold,
         this.zPlace,
         this.zSequential,
         this.zPlaceDelay,
         this.zPlaceRange,
         this.zPlaceMin,
         this.zPlaceMaxSelf,
         this.zDamageRatio,
         this.zBreak,
         this.zInstant,
         this.zBreakDelay,
         this.zBreakRange,
         this.zBreakMin,
         this.zBreakMaxSelf,
         this.zAntiSuicide,
         this.zTicksExisted,
         this.zBasePlace,
         this.zBasePlaceDelay,
         this.zFacePlace,
         this.zFacePlaceHealth,
         this.zFacePlaceArmor,
         this.zShieldBreaker,
         this.zPauseMining,
         this.zPauseEating,
         this.zPauseMending,
         this.zTargetRange,
         this.zIgnoreNakeds,
         this.zAntiFriendKill,
         this.predictTicks,
         this.zAutoSwap,
         this.zSwapBack,
         this.zSwapDelay,
         this.zRender,
         this.zFillOpacity,
         this.zLineWidth,
         this.zRenderDamage,
         this.zFade,
         this.zFadeTime
      )) {
         this.addSetting(var2);
      }

      this.zSequential.visibleWhen(() -> this.zPlace.getValue() && this.zBreak.getValue());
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

   private static <T> void put(Setting<T> var0, T var1) {
      if (!Objects.equals(var0.getValue(), var1)) {
         var0.setValue(var1);
      }
   }

   private void syncLegacy() {
      put(this.place, this.zPlace.getValue());
      put(this.breakValue, this.zBreak.getValue());
      put(this.range, 6.0);
      put(this.placeRange, this.zPlaceRange.getValue());
      put(this.breakRange, this.zBreakRange.getValue());
      double var1 = this.zPlaceDelay.getValue();
      double var3 = this.zBreakDelay.getValue();
      double var5 = this.zBasePlaceDelay.getValue();
      put(this.placeDelayMin, var1);
      put(this.placeDelayMax, var1);
      put(this.breakDelayMin, var3);
      put(this.breakDelayMax, var3);
      put(this.placeDelay, var1 <= 0.0 ? 0.0 : Math.floor(var1 / 50.0));
      put(this.y, var3 <= 0.0 ? 0.0 : Math.floor(var3 / 50.0));
      put(this.placeObsidian, this.zBasePlace.getValue());
      put(this.obsidianDelay, var5 <= 0.0 ? 0.0 : Math.floor(var5 / 50.0));
      put(this.autoSwitch, !this.zAutoSwap.is("None"));
      put(this.swapBack, this.zAutoSwap.is("Silent") || this.zSwapBack.getValue());
      put(this.switchDelayMin, this.zSwapDelay.getValue() * 50.0);
      put(this.switchDelayMax, this.zSwapDelay.getValue() * 50.0);
      put(this.pauseUsingItem, this.zPauseEating.getValue());
      put(this.targetRange, this.zTargetRange.getValue());
      put(this.players, true);
      put(this.mobs, false);
      if (!this.obsidianMode.is("Best")) {
         this.obsidianMode.setValue("Best");
      }
   }

   private boolean placeDelayReady() {
      double var1 = this.zPlaceDelay.getValue();
      return var1 <= 0.0 || System.currentTimeMillis() - this.lastPlaceMs >= var1;
   }

   private boolean breakDelayReady() {
      double var1 = this.zBreakDelay.getValue();
      return var1 <= 0.0 || System.currentTimeMillis() - this.lastBreakMs >= var1;
   }

   private boolean basePlaceDelayReady() {
      double var1 = this.zBasePlaceDelay.getValue();
      return var1 <= 0.0 || System.currentTimeMillis() - this.lastBasePlaceMs >= var1;
   }

   private int pendingPlaceTimeoutTicks() {
      int var1 = this.responseTimeout.getValue().intValue();
      return this.zPlaceDelay.getValue() <= 0.0 ? Math.max(2, Math.min(var1, 6)) : Math.clamp((long)var1, 2, 40);
   }

   private int breakDelayTicks() {
      double var1 = this.zBreakDelay.getValue();
      return var1 <= 0.0 ? 0 : (int)Math.floor(var1 / 50.0);
   }

   private int placeDelayTicks() {
      double var1 = this.zPlaceDelay.getValue();
      return var1 <= 0.0 ? 0 : (int)Math.floor(var1 / 50.0);
   }

   private int obsidianDelayTicks() {
      double var1 = this.zBasePlaceDelay.getValue();
      return var1 <= 0.0 ? 0 : (int)Math.floor(var1 / 50.0);
   }

   private boolean canPlaceNow(long var1) {
      if (!this.placeDelayReady()) {
         return false;
      } else {
         return this.zSequential.getValue() ? this.crystalTimingTracker.canPlaceSequential(var1) : this.crystalTimingTracker.canPlace(var1);
      }
   }

   private boolean canAct() {
      if (!this.baseCanAct()) {
         return false;
      } else {
         return this.zPauseMining.getValue() && mc.interactionManager != null && mc.interactionManager.isBreakingBlock()
            ? false
            : !this.zPauseMending.getValue()
               || !mc.options.useKey.isPressed()
               || !mc.player.getMainHandStack().isOf(Items.EXPERIENCE_BOTTLE) && !mc.player.getOffHandStack().isOf(Items.EXPERIENCE_BOTTLE);
      }
   }

   private static boolean hasArmor(PlayerEntity var0) {
      for (EquipmentSlot var4 : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
         if (!var0.getEquippedStack(var4).isEmpty()) {
            return true;
         }
      }

      return false;
   }

   private static float lowestArmorPercent(PlayerEntity var0) {
      float var1 = 100.0F;

      for (EquipmentSlot var5 : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
         ItemStack var6 = var0.getEquippedStack(var5);
         if (!var6.isEmpty() && var6.isDamageable() && var6.getMaxDamage() > 0) {
            var1 = Math.min(var1, (var6.getMaxDamage() - var6.getDamage()) * 100.0F / var6.getMaxDamage());
         }
      }

      return var1;
   }

   private boolean facePlaceActive(LivingEntity var1) {
      if (!this.zFacePlace.getValue()) {
         return false;
      } else if (totalHealth(var1) <= this.zFacePlaceHealth.getValue()) {
         return true;
      } else {
         return var1 instanceof PlayerEntity var2 && lowestArmorPercent(var2) <= this.zFacePlaceArmor.getValue()
            ? true
            : this.zShieldBreaker.getValue() && var1.isUsingItem() && var1.getActiveItem().isOf(Items.SHIELD);
      }
   }

   private double minDamageFor(LivingEntity var1, boolean var2) {
      if (this.facePlaceActive(var1)) {
         return 0.6;
      } else if (mc.world.getBlockState(var1.getBlockPos()).isOf(Blocks.NETHER_PORTAL)) {
         return 0.6;
      } else {
         double var3 = var2 ? this.zBreakMin.getValue() : this.zPlaceMin.getValue();
         return Math.min(var3, totalHealth(var1));
      }
   }

   private boolean rejectDamage(AutoCrystalV2.Snapshot var1, double var2, boolean var4) {
      LivingEntity var5 = var1.target();
      double var6 = var1.damage();
      boolean var8 = var5.getOffHandStack().isOf(Items.TOTEM_OF_UNDYING) || var5.getMainHandStack().isOf(Items.TOTEM_OF_UNDYING);
      boolean var9 = var1.lethal() && !var8;
      boolean var10 = mc.player.isHolding(Items.TOTEM_OF_UNDYING);
      double var11 = mc.player.getHealth() + mc.player.getAbsorptionAmount();
      if (!(var2 >= var11) || !this.zAntiSuicide.getValue() || var9 && var10) {
         if (var9) {
            return false;
         } else if (!var4 && var2 > 0.0 && var6 / var2 < this.zDamageRatio.getValue()) {
            return true;
         } else {
            if (!(var6 >= totalHealth(var5))) {
               if (!(var6 >= this.minDamageFor(var5, var4))) {
                  return true;
               }

               double var13 = var4 ? this.zBreakMaxSelf.getValue() : this.zPlaceMaxSelf.getValue();
               if (!(var2 <= var13)) {
                  return true;
               }
            }

            return false;
         }
      } else {
         return true;
      }
   }

   private boolean wouldKillFriend(Vec3d var1, BlockPos var2) {
      MCFriend var3 = Zenoware.getInstance().getModuleManager().get(MCFriend.class);
      if (var3 == null) {
         return false;
      } else {
         for (PlayerEntity var5 : mc.world.getPlayers()) {
            if (var5 != mc.player
               && var3.contains(var5.getName().getString())
               && ExplosionDamage.crystalDamageAtBlock(var5, var1, var2, Vec3d.ZERO) >= totalHealth(var5)) {
               return true;
            }
         }

         return false;
      }
   }

   private List<LivingEntity> collectTargets() {
      ArrayList var1 = new ArrayList();

      for (Entity var3 : mc.world.getEntities()) {
         if (var3 instanceof LivingEntity var4 && this.isValidTarget(var4)) {
            var1.add(var4);
         }
      }

      var1.sort(Comparator.comparingDouble(var0 -> mc.player.squaredDistanceTo((net.minecraft.entity.Entity) var0)));
      return var1.size() > 8 ? new ArrayList<>(var1.subList(0, 8)) : var1;
   }

   private boolean ready() {
      return this.isEnabled()
         && this.isRuntimeActive()
         && this.isInGame()
         && mc.player != null
         && mc.world != null
         && mc.interactionManager != null
         && InteractionCoordinator.mayAct(this)
         && this.canAct();
   }

   private boolean isCrystalOnBase(EndCrystalEntity var1, BlockPos var2) {
      if (var1 != null && var2 != null) {
         BlockPos var3 = var2.up();
         return var1.getBlockPos().equals(var3) ? true : var1.getEntityPos().squaredDistanceTo(Vec3d.ofBottomCenter(var3)) <= 0.36;
      } else {
         return false;
      }
   }

   private EndCrystalEntity findCrystalOnBase(BlockPos var1) {
      if (var1 != null && mc.world != null) {
         Box var2 = new Box(var1.up()).stretch(0.0, 1.0, 0.0);

         for (Entity var4 : mc.world
            .getOtherEntities((Entity)null, var2, var0 -> var0 instanceof EndCrystalEntity && var0.isAlive() && !var0.isRemoved())) {
            EndCrystalEntity var5 = (EndCrystalEntity)var4;
            if (this.isCrystalOnBase(var5, var1)) {
               return var5;
            }
         }

         return null;
      } else {
         return null;
      }
   }

   private boolean isLockedBaseValid(BlockPos var1) {
      if (var1 != null && mc.world != null && mc.player != null) {
         BlockState var2 = mc.world.getBlockState(var1);
         if (!var2.isOf(Blocks.OBSIDIAN) && !var2.isOf(Blocks.BEDROCK)) {
            return false;
         } else {
            Vec3d var3 = mc.player.getEyePos();
            double var4 = Math.max(this.reach(), this.breakReach()) + 1.0;
            return var3.squaredDistanceTo(Vec3d.ofCenter(var1)) > var4 * var4
               ? false
               : !this.breakValue.getValue() || !(RayBoxMath.distanceTo(var3, crystalBox(var1)) > this.breakReach() + 1.0E-6);
         }
      } else {
         return false;
      }
   }

   private Vec3d lockedCrystalAimPoint(BlockPos var1) {
      EndCrystalEntity var2 = this.findCrystalOnBase(var1);
      if (var2 != null) {
         Optional var3 = this.breakPoint(var2, null);
         return var3.isPresent() ? (Vec3d)var3.get() : var2.getBoundingBox().getCenter();
      } else {
         return crystalBox(var1).getCenter();
      }
   }

   private void lockOntoPlacedCrystal(BlockPos var1, long var2) {
      this.lockedPlaceBase = var1.toImmutable();
      this.lockedPlaceExpireTick = var2 + this.pendingPlaceTimeoutTicks();
      this.stickyBase = var1.toImmutable();
      this.blockPos = var1.toImmutable();
      this.lastAimedBase = var1.toImmutable();
      if (mc.player != null && mc.world != null) {
         this.lock = mc.player;
         this.lock2 = mc.world;
         this.intValue = mc.player.age;
      }
   }

   private void clearLockedPlace() {
      this.lockedPlaceBase = null;
      this.lockedPlaceExpireTick = 0L;
   }

   private void aimZenowareAt(Vec3d var1) {
      if (this.rotation.is("Visible") && var1 != null && mc.player != null && mc.world != null) {
         if (!ViewController.isOwner(Owner.AUTOCRYSTAL)) {
            this.clickTiming.reset();
         } else {
            ViewController.acquire(Owner.AUTOCRYSTAL);
            this.lock = mc.player;
            this.lock2 = mc.world;
            this.intValue = mc.player.age;
            float[] var2 = RotationArbiter.anglesBetween(mc.player.getEyePos(), var1);
            float[] var3 = ClickTiming.jitterAngles(mc.player.getYaw(), mc.player.getPitch(), var2[0], var2[1], this.turnSpeed.getValue());
            RotationArbiter.apply(dev.zenoware.RotationArbiter.Owner.AUTOCRYSTAL, var3[0], var3[1], 1.0);
            RotationArbiter.release();
         }
      }
   }

   private BlockHitResult rayHitBlockIgnoringCrystals(BlockPos var1, double var2, Vec3d var4) {
      if (InteractionCoordinator.canAct() && mc.player != null && mc.world != null) {
         double var5 = Math.max(0.0, Math.min(var2, mc.player.getBlockInteractionRange()));
         Vec3d var7 = mc.player.getEyePos();
         Vec3d var8 = var7.add(var4.normalize().multiply(var5));
         BlockHitResult var9 = mc.world.raycast(new RaycastContext(var7, var8, ShapeType.OUTLINE, FluidHandling.NONE, mc.player));
         if (var9.getType() == Type.BLOCK && var9.getBlockPos().equals(var1)) {
            for (Entity var11 : mc.world.getOtherEntities(mc.player, new Box(var7, var8).expand(1.0))) {
               if (!(var11 instanceof EndCrystalEntity)
                  && var11.canHit()
                  && !var11.isSpectator()
                  && RayBoxMath.intersects(var7, var9.getPos(), var11.getBoundingBox())) {
                  return null;
               }
            }

            return var9;
         } else {
            return null;
         }
      } else {
         return null;
      }
   }

   private BlockHitResult findSequentialPlaceHit(BlockPos var1) {
      double var2 = this.reach();
      Vec3d var4 = mc.player.getEyePos();
      BlockHitResult var5 = this.rayHitBlockIgnoringCrystals(var1, var2, mc.player.getRotationVector());
      if (var5 != null) {
         return var5;
      } else {
         BlockHitResult var6 = null;
         double var7 = Double.MAX_VALUE;

         for (Vec3d var10 : adjacentFaces(var1, var4)) {
            BlockHitResult var11 = this.rayHitBlockIgnoringCrystals(var1, var2, var10.subtract(var4));
            if (var11 != null) {
               double var12 = var4.squaredDistanceTo(var11.getPos());
               if (var12 < var7) {
                  var7 = var12;
                  var6 = var11;
               }
            }
         }

         return var6;
      }
   }

   private void sequentialPlace(BlockPos var1) {
      if (var1 != null && this.zSequential.getValue() && this.zPlace.getValue() && this.ready() && this.crystalSlot() != -1) {
         long var2 = mc.world.getTime();
         if (this.canPlaceNow(var2)) {
            ClientWorld var4 = mc.world;
            BlockState var5 = var4.getBlockState(var1);
            if ((var5.isOf(Blocks.OBSIDIAN) || var5.isOf(Blocks.BEDROCK)) && var4.isAir(var1.up())) {
               for (Entity var7 : var4.getOtherEntities(null, new Box(var1.up()).stretch(0.0, 1.0, 0.0))) {
                  if (!(var7 instanceof EndCrystalEntity)) {
                     return;
                  }
               }

               double var9 = this.reach();
               if (!(mc.player.getEyePos().squaredDistanceTo(Vec3d.ofCenter(var1)) > (var9 + 1.0) * (var9 + 1.0))) {
                  AutoCrystalV2.Snapshot var8 = this.evaluateAt(Vec3d.ofBottomCenter(var1.up()), this.collectTargets(), null, var1, true, false);
                  if (var8 != null) {
                     this.plannedDamage = var8.damage();
                     this.placeCrystal(var1, true);
                  }
               }
            }
         }
      }
   }

   @Override
   public void onEntitySpawn(EntitySpawnS2CPacket var1) {
      if (var1.getEntityType() == EntityType.END_CRYSTAL && this.zInstant.getValue() && this.zBreak.getValue()) {
         MinecraftClient var2 = mc;
         if (var2.world != null && var2.player != null) {
            if (var2.world.getEntityById(var1.getEntityId()) instanceof EndCrystalEntity var4 && this.ready()) {
               this.instantBreak(var4);
            }
         }
      }
   }

   private void instantBreak(EndCrystalEntity var1) {
      if (!this.hasWeakness() && this.breakDelayReady()) {
         if (this.lockedPlaceBase == null || this.isCrystalOnBase(var1, this.lockedPlaceBase)) {
            long var2 = mc.world.getTime();
            if (this.crystalTimingTracker.canBreak(var2, var1.getId())) {
               if (!(InteractionCoordinator.distanceTo(var1) > this.breakReach()) && InteractionCoordinator.isTurnOf(var1, this.breakReach())) {
                  if (this.evaluate(var1.getEntityPos(), this.collectTargets()) != null) {
                     BlockPos var4 = var1.getBlockPos().down();
                     mc.interactionManager.attackEntity(mc.player, var1);
                     mc.player.swingHand(Hand.MAIN_HAND);
                     this.lastBreakMs = System.currentTimeMillis();
                     this.crystalTimingTracker.recordBreakExact(var2, var1.getId(), this.breakDelayTicks(), this.responseTimeout.getValue().intValue());
                     this.crystalTimingTracker.clearPendingPlace();
                     if (this.lockedPlaceBase != null && this.isCrystalOnBase(var1, this.lockedPlaceBase)) {
                        this.clearLockedPlace();
                     }

                     this.text3 = "Instant break";
                     this.sequentialPlace(var4);
                  }
               }
            }
         }
      }
   }

   private boolean silent() {
      return this.zAutoSwap.is("Silent");
   }

   private void swapTo(int var1) {
      if (this.silent()) {
         mc.getNetworkHandler().sendPacket(new UpdateSelectedSlotC2SPacket(var1));
         this.silentSwapped = true;
      } else {
         mc.player.getInventory().setSelectedSlot(var1);
         syncInteractionManagerSlot();
      }
   }

   private void swapBackTo(int var1) {
      if (this.silentSwapped) {
         mc.getNetworkHandler().sendPacket(new UpdateSelectedSlotC2SPacket(var1));
         setLastSelectedSlot(var1);
         this.silentSwapped = false;
      } else {
         mc.player.getInventory().setSelectedSlot(var1);
         syncInteractionManagerSlot();
      }
   }

   private ActionResult sendSilentInteractBlock(Hand var1, BlockHitResult var2) {
      int var3 = nextPredictionSequence(mc.world);
      mc.getNetworkHandler().sendPacket(new PlayerInteractBlockC2SPacket(var1, var2, var3));
      return ActionResult.SUCCESS;
   }

   private ActionResult swapAndPlace(int var1, Hand var2, BlockHitResult var3) {
      int var4 = mc.player.getInventory().getSelectedSlot();
      boolean var5 = var1 >= 0 && var1 != var4;
      boolean var6 = var5 && this.silent();
      if (var6) {
         ActionResult var16;
         try {
            this.swapTo(var1);
            var16 = this.sendSilentInteractBlock(var2, var3);
         } finally {
            this.swapBackTo(var4);
         }

         return var16;
      } else {
         ActionResult var7;
         try {
            if (var5) {
               this.swapTo(var1);
            } else {
               syncInteractionManagerSlot();
            }

            var7 = mc.interactionManager.interactBlock(mc.player, var2, var3);
         } finally {
            if (var5 && this.zSwapBack.getValue()) {
               this.swapBackTo(var4);
            }
         }

         return var7;
      }
   }

   private boolean accepted(ActionResult var1, boolean var2) {
      return var1.isAccepted() || this.forceAccept || var2 && this.silentSwapped && var1 != ActionResult.FAIL;
   }

   private void markRender(BlockPos var1) {
      this.renderPos = var1.toImmutable();
      this.renderTime = System.currentTimeMillis();
      this.renderDamage = this.plannedDamage;
   }

   public void renderWorld(Camera var1) {
      if (this.zRender.getValue() && this.renderPos != null) {
         float var2 = (float)(System.currentTimeMillis() - this.renderTime) / 1000.0F;
         float var3 = this.zFadeTime.getValue().floatValue();
         float var4 = this.zFade.getValue() ? 1.0F - var2 / var3 : (var2 < var3 ? 1.0F : 0.0F);
         if (!(var4 <= 0.01F)) {
            int var5 = Theme.accent() & 16777215;
            int var6 = Math.round(255.0F * this.zFillOpacity.getValue().floatValue() / 100.0F * var4) << 24 | var5;
            int var7 = Math.round(230.0F * var4) << 24 | var5;
            Box var8 = new Box(this.renderPos).expand(0.002);
            GizmoDrawing.box(var8, DrawStyle.filled(var6));
            float var9 = this.zLineWidth.getValue().floatValue();
            double[] var10 = new double[]{var8.minX, var8.maxX};
            double[] var11 = new double[]{var8.minY, var8.maxY};
            double[] var12 = new double[]{var8.minZ, var8.maxZ};

            for (int var13 = 0; var13 < 2; var13++) {
               for (int var14 = 0; var14 < 2; var14++) {
                  GizmoDrawing.line(new Vec3d(var10[0], var11[var13], var12[var14]), new Vec3d(var10[1], var11[var13], var12[var14]), var7, var9);
                  GizmoDrawing.line(new Vec3d(var10[var13], var11[0], var12[var14]), new Vec3d(var10[var13], var11[1], var12[var14]), var7, var9);
                  GizmoDrawing.line(new Vec3d(var10[var13], var11[var14], var12[0]), new Vec3d(var10[var13], var11[var14], var12[1]), var7, var9);
               }
            }

            if (this.zRenderDamage.getValue() && this.renderDamage > 0.0) {
               GizmoDrawing.blockLabel(String.format(Locale.ROOT, "%.1f", this.renderDamage), this.renderPos.up(), 0, -1, 0.5F);
            }
         }
      }
   }

   public static AutoCrystalV2 active() {
      AutoCrystalV2 var0 = autoCrystal;
      return var0 != null && var0.isRuntimeActive() ? var0 : null;
   }

   private NumberSetting number(String var1, String var2, double var3, double var5, double var7, double var9) {
      return new NumberSetting(var1, var2, var3, var5, var7, var9);
   }

   private BooleanSetting bool(String var1, String var2, boolean var3) {
      return new BooleanSetting(var1, var2, var3);
   }

   private NumberSetting delaySetting(String var1, double var2) {
      return this.number(var1, "Random delay endpoint in milliseconds; reversed endpoints are ordered automatically", var2, 0.0, 500.0, 1.0);
   }

   public static long delayMs(double var0, double var2, double var4) {
      long var6 = Math.round(Math.min(var0, var2));
      long var8 = Math.round(Math.max(var0, var2));
      return var6 + Math.min(var8 - var6, (long)(Math.clamp(var4, 0.0, 1.0) * (var8 - var6 + 1L)));
   }

   @Override
   public TickPhase getTickPhase() {
      return TickPhase.INTENT;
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
      AutoCrystal var1 = AutoCrystal.getAutoCrystal();
      if (var1 != null && var1.isEnabled()) {
         var1.disable();
      }

      this.reset();
      this.placementPreview.onToggle();
      ClientLog.info(
         "AutoCrystal",
         "Autonomous target selection enabled; native reach, damage limits and final look-ray validation; obsidian bases {}",
         this.placeObsidian.getValue() ? this.obsidianMode.getValue() : "off"
      );
   }

   @Override
   public void onDisable() {
      this.reset();
      ClientLog.info("AutoCrystal", "Autonomous actions cancelled; target and server-response waits cleared");
   }

   private void reset() {
      if (this.silentSwapped && mc.player != null && mc.getNetworkHandler() != null) {
         this.swapBackTo(mc.player.getInventory().getSelectedSlot());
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
      return this.isRuntimeActive()
         && this.isInGame()
         && InteractionCoordinator.mayAct(this)
         && mc.isWindowFocused()
         && this.isVisibleMode()
         && (!this.pauseUsingItem.getValue() || !mc.player.isUsingItem())
         && (!this.pauseWeakness.getValue() || !this.hasWeakness());
   }

   private boolean isVisibleMode() {
      Owner var1 = ViewController.getOwner();
      return this.rotation.is("Visible") ? ViewController.isOwner(Owner.AUTOCRYSTAL) : var1 == Owner.NONE;
   }

   private void claimView() {
      this.lock2 = null;
      this.lock = null;
      ViewController.tick(Owner.AUTOCRYSTAL);
   }

   @Override
   public boolean isRendering() {
      if (!this.isEnabled()) {
         return false;
      } else if (this.isRuntimeActive()
         && this.rotation.is("Visible")
         && mc.player != null
         && mc.world != null
         && this.lock == mc.player
         && this.lock2 == mc.world
         && mc.player.age >= this.intValue
         && (!this.pauseUsingItem.getValue() || !mc.player.isUsingItem())) {
         int var1 = mc.player.age - this.intValue;
         long var2 = mc.world.getTime();
         boolean var4 = this.lockedPlaceBase != null && var2 <= this.lockedPlaceExpireTick;
         return var4
            || var1 <= 1
            || (this.crystalTimingTracker.hasPendingPlace() || this.crystalTimingTracker.hasPendingBreak()) && var1 <= this.responseTimeout.getValue();
      } else {
         return false;
      }
   }

   @Override
   public float headYaw(float var1) {
      if (this.isEnabled() && this.isRuntimeActive() && ViewController.getOwner() == Owner.AUTOCRYSTAL) {
         mc.player.setHeadYaw(mc.player.getYaw());
         return mc.player.getYaw();
      } else {
         return var1;
      }
   }

   private boolean isValidTarget(LivingEntity var1) {
      return var1.isAlive() && !var1.isRemoved() && this.isEligible(var1);
   }

   private boolean isEligible(LivingEntity var1) {
      if (var1 == mc.player
         || var1.isSpectator()
         || var1.getEntityWorld() != mc.world
         || mc.player.distanceTo(var1) > this.targetRange.getValue()
         || mc.player.isTeammate(var1)) {
         return false;
      } else if (var1 instanceof PlayerEntity var2) {
         if (this.players.getValue() && !var2.getAbilities().invulnerable) {
            MCFriend var3 = Zenoware.getInstance().getModuleManager().get(MCFriend.class);
            return var3 == null || !var3.contains(var2.getName().getString());
         } else {
            return false;
         }
      } else {
         return this.mobs.getValue() && var1 instanceof Monster;
      }
   }

   public static double cappedDamage(double var0, double var2, double var4) {
      double var6 = var4 > 0.0 && var0 <= var4 ? Math.min(var2, 1.5) : var2;
      return Math.min(var6, var0);
   }

   public static boolean isLethal(String var0, double var1, boolean var3, double var4, boolean var6, double var7) {
      if (Double.isNaN(var1)) {
         return true;
      } else if (var3) {
         return false;
      } else {
         return switch (var0) {
            case "Lethal" -> var6;
            case "Damage" -> false;
            default -> var6 || var4 >= var1 + var7;
         };
      }
   }

   private AutoCrystalV2.Snapshot evaluate(Vec3d var1, List<LivingEntity> var2) {
      return this.evaluateAt(var1, var2, null, null, false, false);
   }

   private static double totalHealth(LivingEntity var0) {
      return var0.getHealth() + var0.getAbsorptionAmount();
   }

   private double effectiveHealth(LivingEntity var1) {
      return this.minDamageFor(var1, false);
   }

   private Vec3d velocityOf(LivingEntity var1) {
      int var2 = this.predictTicks.getValue().intValue();
      return var2 <= 0 ? Vec3d.ZERO : this.vec3dByLivingEntity.computeIfAbsent(var1, var1x -> {
         Vec3d var2x = new Vec3d(var1x.getX() - var1x.lastX, 0.0, var1x.getZ() - var1x.lastZ);
         if (!(var2x.lengthSquared() < 1.0E-6) && !(var2x.lengthSquared() > 1.0)) {
            Vec3d var3 = var2x.multiply(var2);
            return mc.world.isSpaceEmpty(var1x, var1x.getBoundingBox().offset(var3)) ? var3 : Vec3d.ZERO;
         } else {
            return Vec3d.ZERO;
         }
      });
   }

   private AutoCrystalV2.Snapshot evaluateAt(Vec3d var1, List<LivingEntity> var2, AutoCrystalV2.State var3, BlockPos var4, boolean var5, boolean var6) {
      boolean var7 = !var5;
      double var8 = ExplosionDamage.crystalDamageAt(mc.player, var1, var4);
      if (this.zAntiFriendKill.getValue() && this.wouldKillFriend(var1, var4)) {
         return null;
      } else {
         AutoCrystalV2.Snapshot var10 = null;

         for (LivingEntity var12 : var2) {
            if (this.isValidTarget(var12)
               && (!(this.zIgnoreNakeds.getValue() && var12 instanceof PlayerEntity var13) || hasArmor(var13) || var13.isHolding(Items.END_CRYSTAL))) {
               double var16 = ExplosionDamage.crystalDamageAtBlock(var12, var1, var4, var5 ? this.velocityOf(var12) : Vec3d.ZERO);
               boolean var15 = var16 >= totalHealth(var12);
               if ((this.minDamageFor(var12, var7) > var16 || var16 < 0.5) && !var15) {
                  if (var3 != null) {
                     var3.doubleValue2 = Math.max(var3.doubleValue2, var16);
                  }
               } else if (var10 == null || var16 > var10.damage()) {
                  var10 = new AutoCrystalV2.Snapshot(var12, var16, var8, var15);
               }
            }
         }

         if (var10 == null) {
            return null;
         } else if (this.rejectDamage(var10, var8, var7)) {
            if (var3 != null) {
               var3.intValue2++;
               var3.doubleValue = Math.min(var3.doubleValue, var8);
            }

            return null;
         } else {
            return var10;
         }
      }
   }

   private Optional<Vec3d> breakPoint(EndCrystalEntity var1, Vec3d var2) {
      return InteractionCoordinator.aimPoint(var1, this.breakReach(), var2 == null ? var1.getBoundingBox().getCenter() : var2, var2);
   }

   public static Box crystalBox(BlockPos var0) {
      return EntityType.END_CRYSTAL.getDimensions().getBoxAt(Vec3d.ofBottomCenter(var0.up()));
   }

   public static List<Vec3d> adjacentFaces(BlockPos var0, Vec3d var1) {
      ArrayList var2 = new ArrayList(15);
      Vec3d var3 = Vec3d.ofCenter(var0);

      for (Direction var7 : DIRECTIONS) {
         int var8 = var7.getOffsetX();
         int var9 = var7.getOffsetY();
         int var10 = var7.getOffsetZ();
         if (!(
            (var1.x - var3.x - var8 * 0.5) * var8
                  + (var1.y - var3.y - var9 * 0.5) * var9
                  + (var1.z - var3.z - var10 * 0.5) * var10
               <= 0.0
         )) {
            for (double[] var14 : DOUBLES) {
               double var15 = var14[0];
               double var17 = var14[1];

               var2.add(switch (var7.getAxis()) {
                  case Y -> new Vec3d(var0.getX() + var15, var0.getY() + (var9 > 0 ? 1 : 0), var0.getZ() + var17);
                  case X -> new Vec3d(var0.getX() + (var8 > 0 ? 1 : 0), var0.getY() + var15, var0.getZ() + var17);
                  case Z -> new Vec3d(var0.getX() + var15, var0.getY() + var17, var0.getZ() + (var10 > 0 ? 1 : 0));
                  default -> throw new MatchException(null, null);
               });
            }
         }
      }

      return var2;
   }

   @Override
   public void onTick() {
      this.syncLegacy();
      this.placementPreview.setTarget(null);
      if (!this.isInGame()) {
         this.reset();
      } else {
         if (this.clientPlayerEntity != mc.player || this.clientWorld != mc.world) {
            this.reset();
            this.clientPlayerEntity = mc.player;
            this.clientWorld = mc.world;
         }

         this.breakCrystal();
         String var1 = this.text3.contains(":") ? this.text3.substring(0, this.text3.indexOf(58)) : this.text3;
         if (!var1.equals(this.text2)) {
            this.text2 = var1;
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
         long var1 = mc.world.getTime();
         if (var1 < this.longValue3) {
            this.cancel();
            this.clearLockedPlace();
            this.text3 = String.format(Locale.ROOT, "Paused after kill: %.1f s left", (this.longValue3 - var1) / 20.0);
         } else {
            if (this.pendingObsidianPos != null) {
               BlockState var3 = mc.world.getBlockState(this.pendingObsidianPos);
               if (var3.isOf(Blocks.OBSIDIAN) || var3.isOf(Blocks.BEDROCK) || var1 >= this.longValue) {
                  this.pendingObsidianPos = null;
                  this.longValue = 0L;
               }
            }

            this.crystalTimingTracker
               .prune(
                  var1,
                  var0 -> mc.world.getEntityById(var0) != null,
                  var0 -> !mc.world
                     .getOtherEntities((Entity)null, new Box(var0.up()).stretch(0.0, 1.0, 0.0), var0x -> var0x instanceof EndCrystalEntity)
                     .isEmpty()
               );
            if (!this.crystalTimingTracker.hasPendingPlace() && !this.crystalTimingTracker.hasPendingBreak() && this.lockedPlaceBase == null) {
               this.blockPos = null;
            } else {
               this.placementPreview.setTarget(this.lockedPlaceBase != null ? this.lockedPlaceBase : this.blockPos);
               if (this.livingEntity != null && this.isValidTarget(this.livingEntity)) {
                  SharedRenderEffects.setTarget(this.livingEntity);
               }
            }

            if (this.lockedPlaceBase != null
               && (!this.breakValue.getValue() || this.hasWeakness() || var1 > this.lockedPlaceExpireTick || !this.isLockedBaseValid(this.lockedPlaceBase))) {
               this.clearLockedPlace();
            }

            if (this.snapshot2 == null
               || !(var1 - this.snapshot2.created() < this.scanInterval.getValue())
               || !this.isPlanValid(this.snapshot2)
               || this.lockedPlaceBase != null && (this.snapshot2.crystal() == null || !this.isCrystalOnBase(this.snapshot2.crystal(), this.lockedPlaceBase))) {
               this.snapshot2 = null;
               ArrayList var17 = new ArrayList();

               for (Entity var5 : mc.world.getEntities()) {
                  if (var5 instanceof LivingEntity var6 && this.isValidTarget(var6)) {
                     var17.add(var6);
                  }
               }

               var17.sort(Comparator.comparingDouble(var0 -> mc.player.squaredDistanceTo((net.minecraft.entity.Entity) var0)));
               if (var17.size() > 8) {
                  var17 = new ArrayList(var17.subList(0, 8));
               }

               if (var17.isEmpty()) {
                  this.clearLockedPlace();
                  this.stickyBase = null;
                  this.text3 = "No target (enable Mobs to test on hostile mobs)";
               } else {
                  if (this.lockedPlaceBase != null && this.breakValue.getValue() && !this.hasWeakness()) {
                     EndCrystalEntity var18 = this.findCrystalOnBase(this.lockedPlaceBase);
                     if (var18 == null) {
                        this.placementPreview.setTarget(this.lockedPlaceBase);
                        this.longValue2 = var1;
                        this.text3 = "Waiting for crystal spawn";
                        return;
                     }

                     AutoCrystalV2.Snapshot var21 = this.evaluate(var18.getEntityPos(), var17);
                     if (var21 == null) {
                        this.clearLockedPlace();
                     } else {
                        Optional var24 = this.breakPoint(var18, null);
                        if (!var24.isEmpty() && !(InteractionCoordinator.distanceTo(var18) > this.breakReach())) {
                           if (var18.age >= this.zTicksExisted.getValue().intValue()
                              && this.breakDelayReady()
                              && this.crystalTimingTracker.canBreak(var1, var18.getId())) {
                              this.snapshot2 = new AutoCrystalV2.Snapshot2(null, var18, var21.target(), var1, (Vec3d)var24.get(), null);
                              this.executePlan(this.snapshot2, var1);
                              return;
                           }

                           this.placementPreview.setTarget(this.lockedPlaceBase);
                           this.longValue2 = var1;
                           this.text3 = "Holding aim on placed crystal";
                           return;
                        }

                        this.clearLockedPlace();
                     }
                  }

                  if (this.breakValue.getValue() && !this.hasWeakness() && this.breakDelayReady()) {
                     EndCrystalEntity var19 = null;
                     AutoCrystalV2.Snapshot var22 = null;
                     Vec3d var25 = null;

                     for (Entity var8 : mc.world.getEntities()) {
                        if (var8 instanceof EndCrystalEntity var9
                           && var9.age >= this.zTicksExisted.getValue().intValue()
                           && this.crystalTimingTracker.canBreak(var1, var9.getId())
                           && !(InteractionCoordinator.distanceTo(var9) > this.breakReach())) {
                           AutoCrystalV2.Snapshot var10 = this.evaluate(var9.getEntityPos(), var17);
                           if (var10 != null && (var22 == null || !(var10.value() <= var22.value()))) {
                              Optional var11 = this.breakPoint(var9, null);
                              if (!var11.isEmpty()) {
                                 var19 = var9;
                                 var22 = var10;
                                 var25 = (Vec3d)var11.get();
                              }
                           }
                        }
                     }

                     if (var19 != null) {
                        this.snapshot2 = new AutoCrystalV2.Snapshot2(null, var19, var22.target(), var1, var25, null);
                        this.executePlan(this.snapshot2, var1);
                        return;
                     }
                  }

                  if (!this.zSequential.getValue() && this.crystalTimingTracker.hasPendingBreak()) {
                     this.text3 = "Waiting for crystal removal";
                  } else if (!this.place.getValue()) {
                     this.text3 = "No suitable crystal to break";
                  } else if (!this.zSequential.getValue() && this.crystalTimingTracker.hasPendingPlace()) {
                     this.text3 = "Waiting for crystal spawn";
                  } else if (!this.canPlaceNow(var1)) {
                     this.text3 = "Placement cooldown";
                  } else if (this.crystalSlot() == -1) {
                     this.text3 = "No crystals in hands or hotbar";
                  } else {
                     BlockHitResult var20 = null;
                     AutoCrystalV2.Snapshot var23 = null;
                     BlockPos var26 = null;
                     AutoCrystalV2.State var27 = new AutoCrystalV2.State();
                     if (this.stickyBase != null) {
                        BlockHitResult var28 = this.baseHit(this.stickyBase, null);
                        if (var28 != null) {
                           var27.intValue++;
                           AutoCrystalV2.Snapshot var30 = this.evaluateAt(
                              Vec3d.ofBottomCenter(this.stickyBase.up()), var17, var27, null, true, false
                           );
                           if (var30 != null) {
                              var20 = var28;
                              var23 = var30;
                              var26 = this.stickyBase;
                           } else {
                              this.stickyBase = null;
                           }
                        } else {
                           this.stickyBase = null;
                        }
                     }

                     int var29 = (int)Math.ceil(this.reach());
                     BlockPos var31 = BlockPos.ofFloored(mc.player.getEyePos());

                     for (BlockPos var34 : BlockPos.iterate(var31.add(-var29, -var29, -var29), var31.add(var29, var29, var29))) {
                        if (this.stickyBase == null || !var34.equals(this.stickyBase)) {
                           BlockPos var12 = var34.toImmutable();
                           BlockHitResult var13 = this.baseHit(var12, null);
                           if (var13 != null) {
                              var27.intValue++;
                              AutoCrystalV2.Snapshot var14 = this.evaluateAt(Vec3d.ofBottomCenter(var12.up()), var17, var27, null, true, false);
                              if (var14 != null) {
                                 if (var23 == null) {
                                    var20 = var13;
                                    var23 = var14;
                                    var26 = var12;
                                 } else if (this.stickyBase != null && var26.equals(this.stickyBase)) {
                                    boolean var15 = var14.lethal() && !var23.lethal();
                                    boolean var16 = var14.lethal() == var23.lethal() && var14.damage() >= var23.damage() + 2.0;
                                    if (var15 || var16) {
                                       var20 = var13;
                                       var23 = var14;
                                       var26 = var12;
                                    }
                                 } else if (var14.value() > var23.value()) {
                                    var20 = var13;
                                    var23 = var14;
                                    var26 = var12;
                                 }
                              }
                           }
                        }
                     }

                     if (this.placeObsidian.getValue() && (var23 == null || !var23.lethal() && !this.obsidianMode.is("Damage"))) {
                        AutoCrystalV2.Snapshot2 var33 = this.plan(var17, var23, var1, var27);
                        if (var33 != null) {
                           this.snapshot2 = var33;
                           this.executePlan(this.snapshot2, var1);
                           return;
                        }

                        if (var20 == null) {
                           this.text3 = this.text;
                           return;
                        }
                     }

                     if (var20 == null) {
                        this.stickyBase = null;
                        this.text3 = this.noPlanReason(var27);
                     } else {
                        this.stickyBase = var26;
                        this.plannedDamage = var23.damage();
                        this.snapshot2 = new AutoCrystalV2.Snapshot2(var20.getBlockPos(), null, var23.target(), var1, var20.getPos(), null);
                        this.executePlan(this.snapshot2, var1);
                     }
                  }
               }
            } else {
               this.executePlan(this.snapshot2, var1);
            }
         }
      }
   }

   private AutoCrystalV2.Snapshot2 plan(List<LivingEntity> var1, AutoCrystalV2.Snapshot var2, long var3, AutoCrystalV2.State var5) {
      boolean var6 = this.obsidianMode.is("Lethal");
      double var7 = var2 == null ? Double.NaN : var2.damage();
      if (var3 >= this.longValue && this.basePlaceDelayReady()) {
         if (BlockPlacementController.slotOf(Items.OBSIDIAN, this.autoSwitch.getValue()) == -1) {
            this.text = this.noPlanReason(var5) + "; no obsidian in hands or hotbar";
            return null;
         } else {
            Vec3d var9 = mc.player.getEyePos();
            double var10 = this.reach();
            int var12 = (int)Math.ceil(var10);
            BlockPos var13 = BlockPos.ofFloored(var9);
            List<AutoCrystalV2.PosDistance> var14 = new ArrayList<>();

            for (BlockPos var16 : BlockPos.iterate(var13.add(-var12, -var12, -var12), var13.add(var12, var12, var12))) {
               if ((this.pendingObsidianPos == null || !var16.equals(this.pendingObsidianPos)) && this.canPlaceCrystal(var16, var9, var10)) {
                  Vec3d var17 = Vec3d.ofBottomCenter(var16.up());
                  double var18 = Double.MAX_VALUE;

                  for (LivingEntity var21 : var1) {
                     double var22 = var21.getEntityPos().add(this.velocityOf(var21)).distanceTo(var17);
                     double var24 = var6 ? totalHealth(var21) : this.effectiveHealth(var21);
                     if (var2 != null && this.obsidianMode.is("Best")) {
                        var24 = Math.max(var24, Math.min(totalHealth(var21), var7 + this.obsidianGain.getValue()));
                     }

                     if (ExplosionDamage.rawCrystalDamage(var22, 1.0) * 1.5 >= var24) {
                        var18 = Math.min(var18, var22);
                     }
                  }

                  if (var18 < Double.MAX_VALUE) {
                     var14.add(new AutoCrystalV2.PosDistance(var16.toImmutable(), var18));
                  }
               }
            }

            var14.sort(Comparator.comparingDouble(AutoCrystalV2.PosDistance::distance));
            AutoCrystalV2.State var26 = new AutoCrystalV2.State();
            AutoCrystalV2.Snapshot var27 = null;
            BlockHitResult var28 = null;
            BlockPos var29 = null;
            int var19 = 0;

            for (AutoCrystalV2.PosDistance var31 : var14.subList(0, Math.min(96, var14.size()))) {
               if (var19 >= 24) {
                  break;
               }

               BlockPos var23 = var31.pos();
               BlockHitResult var32;
               if (this.isBlocked(var23)
                  && this.isVisible(var23, var9, var10)
                  && (var32 = BlockPlacementController.findHit(var23, Items.OBSIDIAN, var10, true, this.autoSwitch.getValue())) != null) {
                  var26.intValue++;
                  var19++;
                  AutoCrystalV2.Snapshot var33 = this.evaluateAt(Vec3d.ofBottomCenter(var23.up()), var1, var26, var23, true, var6);
                  if (var33 != null
                     && isLethal(this.obsidianMode.getValue(), var7, false, var33.damage(), var33.lethal(), this.obsidianGain.getValue())
                     && (var27 == null || !(var33.value() <= var27.value()))) {
                     var27 = var33;
                     var28 = var32;
                     var29 = var23;
                  }
               }
            }

            if (var27 == null) {
               this.text = this.statusText(var26, var6);
               return null;
            } else {
               return new AutoCrystalV2.Snapshot2(var29, null, var27.target(), var3, var28.getPos(), var28);
            }
         }
      } else {
         this.text = "Waiting for a crystal on the new obsidian";
         return null;
      }
   }

   private boolean canPlaceCrystal(BlockPos var1, Vec3d var2, double var3) {
      if (!(var2.squaredDistanceTo(Vec3d.ofCenter(var1)) > (var3 + 1.0) * (var3 + 1.0))
         && BlockPlacementController.isPlaceable2(var1)
         && mc.world.isAir(var1.up())) {
         if (this.breakValue.getValue() && RayBoxMath.distanceTo(var2, crystalBox(var1)) > this.breakReach()) {
            return false;
         } else {
            for (Direction var8 : Direction.values()) {
               if (BlockPlacementController.isPlaceable(var1.offset(var8))) {
                  return true;
               }
            }

            return false;
         }
      } else {
         return false;
      }
   }

   private boolean isBlocked(BlockPos var1) {
      return mc.world.getOtherEntities((Entity)null, new Box(var1).stretch(0.0, 2.0, 0.0)).isEmpty();
   }

   private boolean isVisible(BlockPos var1, Vec3d var2, double var3) {
      for (Vec3d var6 : adjacentFaces(var1, var2)) {
         if (!(var2.squaredDistanceTo(var6) > var3 * var3)
            && mc.world.raycast(new RaycastContext(var2, var6, ShapeType.OUTLINE, FluidHandling.NONE, mc.player)).getType()
               == Type.MISS) {
            return true;
         }
      }

      return false;
   }

   private BlockHitResult supportHit(BlockHitResult var1, BlockPos var2, Vec3d var3) {
      BlockHitResult var4 = BlockPlacementController.rayHit(var1.getBlockPos(), var3, this.reach());
      if (var4 != null && var4.getSide() == var1.getSide() && BlockPlacementController.isPlaceable(var4.getBlockPos())) {
         TargetState var5 = BlockPlacementController.targetState(var4, Items.OBSIDIAN, this.autoSwitch.getValue());
         return var5 != null && var5.target().equals(var2) ? var4 : null;
      } else {
         return null;
      }
   }

   private String statusText(AutoCrystalV2.State var1, boolean var2) {
      if (var1.intValue == 0) {
         return "No reachable obsidian or bedrock base, or open spot to place one";
      } else {
         return var2 && !Double.isNaN(var1.doubleValue4) && var1.intValue2 < var1.intValue
            ? String.format(Locale.ROOT, "No lethal obsidian spot: best %.1f HP against %.1f HP health", var1.doubleValue3, var1.doubleValue4)
            : this.noPlanReason(var1);
      }
   }

   @Override
   public void onEntityStatus(EntityStatusS2CPacket var1) {
      if (this.isEnabled()
         && var1.getStatus() == 3
         && this.pauseOnKill.getValue()
         && this.isRuntimeActive()
         && this.isInGame()
         && var1.getEntity(mc.world) instanceof LivingEntity var3
         && this.isEligible(var3)) {
         this.longValue3 = mc.world.getTime() + Math.round(this.killPause.getValue() * 20.0);
         this.crystalTimingTracker.reset();
         this.cancel();
         this.clearLockedPlace();
         this.stickyBase = null;
         this.claimView();
         this.blockPos = null;
         this.livingEntity = null;
         this.text3 = String.format(Locale.ROOT, "Paused after kill: %.1f s left", this.killPause.getValue());
         ClientLog.info(
            "AutoCrystal",
            "{} died nearby; placing and breaking paused for {} s to protect drops",
            var3.getName().getString(),
            this.killPause.getValue().intValue()
         );
      }
   }

   private String noPlanReason(AutoCrystalV2.State var1) {
      if (var1.intValue == 0) {
         return "No reachable obsidian or bedrock base";
      } else {
         return var1.intValue2 == var1.intValue
            ? String.format(Locale.ROOT, "Self damage too high: lowest %.1f HP, Max Self Damage %.1f", var1.doubleValue, this.x.getValue())
            : String.format(Locale.ROOT, "Target damage too low: best %.1f HP, Min Damage %.1f", var1.doubleValue2, this.minDamage.getValue());
      }
   }

   private void cancel() {
      this.snapshot2 = null;
      this.lock3 = null;
      this.livingEntity2 = null;
      this.clickTiming.reset();
      InteractionCoordinator.cancel(this);
   }

   private double reach() {
      return Math.min(this.range.getValue(), Math.min(this.placeRange.getValue(), mc.player.getBlockInteractionRange()));
   }

   private double breakReach() {
      return Math.min(this.range.getValue(), Math.min(this.breakRange.getValue(), mc.player.getEntityInteractionRange()));
   }

   private boolean hasWeakness() {
      return mc.player.hasStatusEffect(StatusEffects.WEAKNESS) && mc.player.getAttributeValue(EntityAttributes.ATTACK_DAMAGE) <= 0.0;
   }

   private boolean isPlanValid(AutoCrystalV2.Snapshot2 var1) {
      if (this.canAct() && this.isValidTarget(var1.victim())) {
         long var2 = mc.world.getTime();
         if (var1.crystal() != null) {
            return this.breakValue.getValue()
               && !this.hasWeakness()
               && this.breakDelayReady()
               && this.crystalTimingTracker.canBreak(var2, var1.crystal().getId())
               && this.breakPoint(var1.crystal(), var1.aim()).isPresent()
               && this.evaluate(var1.crystal().getEntityPos(), List.of(var1.victim())) != null;
         } else if (var1.support() != null) {
            Vec3d var4 = mc.player.getEyePos();
            return this.place.getValue()
               && this.placeObsidian.getValue()
               && this.canPlaceNow(var2)
               && var2 >= this.longValue
               && this.basePlaceDelayReady()
               && this.crystalSlot() != -1
               && BlockPlacementController.slotOf(Items.OBSIDIAN, this.autoSwitch.getValue()) != -1
               && this.canPlaceCrystal(var1.base(), var4, this.reach())
               && this.isBlocked(var1.base())
               && this.isVisible(var1.base(), var4, this.reach())
               && this.supportHit(var1.support(), var1.base(), var1.aim().subtract(var4)) != null
               && this.evaluateAt(
                     Vec3d.ofBottomCenter(var1.base().up()), List.of(var1.victim()), null, var1.base(), true, this.obsidianMode.is("Lethal")
                  )
                  != null;
         } else {
            return this.place.getValue()
               && this.canPlaceNow(var2)
               && this.crystalSlot() != -1
               && this.baseHit(var1.base(), null) != null
               && this.evaluateAt(Vec3d.ofBottomCenter(var1.base().up()), List.of(var1.victim()), null, null, true, false) != null;
         }
      } else {
         return false;
      }
   }

   private boolean isAimed(AutoCrystalV2.Snapshot2 var1) {
      if (var1.support() != null) {
         return this.supportHit(var1.support(), var1.base(), mc.player.getRotationVector()) != null;
      } else {
         return var1.crystal() != null
            ? InteractionCoordinator.isTurnOf(var1.crystal(), this.breakReach())
            : InteractionCoordinator.rayHitBlock(var1.base(), this.reach()) != null;
      }
   }

   @Override
   public void tick() {
      if (this.isEnabled() && this.isRuntimeActive() && this.isInGame()) {
         long var1 = mc.world.getTime();
         if (this.snapshot2 != null && this.longValue2 == var1) {
            if (InteractionCoordinator.isTurnOf(this) && this.isPlanValid(this.snapshot2)) {
               this.aimZenowareAt(this.snapshot2.aim());
               this.clickTiming.recordClick(mc.player.age, this.isAimed(this.snapshot2));
               this.text3 = this.clickTiming.isTickLimitReached(mc.player.age, this.aimHold.getValue().intValue())
                  ? "Aim ready"
                  : (
                     !this.rotation.is("Visible")
                        ? "Waiting for your crosshair"
                        : (this.snapshot2.support() != null ? "Aiming at obsidian spot" : "Aiming at crystal action")
                  );
            } else {
               this.clickTiming.reset();
            }
         } else if (this.lockedPlaceBase != null
            && var1 <= this.lockedPlaceExpireTick
            && this.rotation.is("Visible")
            && InteractionCoordinator.isTurnOf(this)
            && this.canAct()) {
            Vec3d var3 = this.lockedCrystalAimPoint(this.lockedPlaceBase);
            this.aimZenowareAt(var3);
            EndCrystalEntity var4 = this.findCrystalOnBase(this.lockedPlaceBase);
            boolean var5 = var4 != null && InteractionCoordinator.isTurnOf(var4, this.breakReach());
            this.clickTiming.recordClick(mc.player.age, var5);
         }
      }
   }

   private boolean isReady(AutoCrystalV2.Snapshot2 var1) {
      return this.snapshot2 == var1
         && this.longValue2 == mc.world.getTime()
         && this.isPlanValid(var1)
         && this.clickTiming.isTickLimitReached(mc.player.age, this.aimHold.getValue().intValue())
         && this.isAimed(var1);
   }

   private void executePlan(AutoCrystalV2.Snapshot2 var1, long var2) {
      BlockPos var4 = var1.base() != null ? var1.base() : var1.crystal().getBlockPos().down();
      this.placementPreview.setTarget(var4);
      SharedRenderEffects.setTarget(var1.victim());
      this.livingEntity = var1.victim();
      this.longValue2 = var2;
      Object var5 = var1.support() != null ? new AutoCrystalV2.Pos(var1.base()) : (var1.crystal() == null ? var1.base() : var1.crystal());
      boolean var6 = Objects.equals(this.lastAimedBase, var4) && var1.support() == null;
      if (!var6 && (!Objects.equals(this.lock3, var5) || this.livingEntity2 != var1.victim())) {
         this.clickTiming.reset();
      }

      this.lock3 = var5;
      this.lastAimedBase = var4.toImmutable();
      this.livingEntity2 = var1.victim();
      if (var1.crystal() != null) {
         InteractionCoordinator.queueAttackFull(this, var1.crystal(), this.breakReach(), false, () -> this.isReady(var1), 1, () -> {
            long var3 = mc.world.getTime();
            this.lastBreakMs = System.currentTimeMillis();
            this.crystalTimingTracker.recordBreakExact(var3, var1.crystal().getId(), this.breakDelayTicks(), this.responseTimeout.getValue().intValue());
            this.crystalTimingTracker.clearPendingPlace();
            if (this.lockedPlaceBase != null && this.isCrystalOnBase(var1.crystal(), this.lockedPlaceBase)) {
               this.clearLockedPlace();
            }

            this.blockPos = var4;
            this.text3 = "Waiting for crystal removal";
            this.sequentialPlace(var4);
            if (this.lockedPlaceBase != null && this.lockedPlaceBase.equals(var4)) {
               this.snapshot2 = null;
               this.lock3 = null;
               this.livingEntity2 = null;
               InteractionCoordinator.cancel(this);
            } else {
               this.cancel();
            }
         }, var2x -> {
            if (this.isReady(var1)) {
               this.text3 = "Waiting: " + var2x;
            }
         });
      } else if (var1.support() != null) {
         InteractionCoordinator.submit(this, () -> this.placeBase(var1), () -> this.isReady(var1));
      } else {
         InteractionCoordinator.submit(this, () -> this.placeCrystal(var1.base()), () -> this.isReady(var1));
      }
   }

   private void placeBase(AutoCrystalV2.Snapshot2 var1) {
      BlockHitResult var2 = this.supportHit(var1.support(), var1.base(), mc.player.getRotationVector());
      int var3 = BlockPlacementController.slotOf(Items.OBSIDIAN, this.autoSwitch.getValue());
      if (var2 != null && var3 != -1) {
         int var4 = mc.player.getInventory().getSelectedSlot();
         boolean var5 = var3 >= 0 && var3 != var4;
         Hand var6 = var3 == -2 ? Hand.OFF_HAND : Hand.MAIN_HAND;
         ActionResult var7 = this.swapAndPlace(var3, var6, var2);
         long var8 = mc.world.getTime();
         if (var7.isAccepted() || var5 && this.silent() && var7 != ActionResult.FAIL) {
            mc.player.swingHand(var6);
            this.lastBasePlaceMs = System.currentTimeMillis();
            this.pendingObsidianPos = var1.base().toImmutable();
            this.crystalTimingTracker.delayPlaceExact(var8, this.obsidianDelayTicks());
            int var10 = this.zBasePlaceDelay.getValue() <= 0.0
               ? Math.max(2, Math.min(this.responseTimeout.getValue().intValue(), 6))
               : this.responseTimeout.getValue().intValue();
            this.longValue = var8 + var10;
            this.stickyBase = var1.base().toImmutable();
            this.text3 = "Placed obsidian; crystal next";
            ClientLog.debug(
               "AutoCrystal",
               "Obsidian base at {} for {} ({} mode)",
               var1.base().toShortString(),
               var1.victim().getName().getString(),
               this.obsidianMode.getValue()
            );
         } else {
            this.crystalTimingTracker.delayPlaceExact(var8, this.placeDelayTicks());
            this.text3 = "Obsidian placement rejected; retrying";
         }

         this.cancel();
      }
   }

   private int crystalSlot() {
      if (mc.player.getOffHandStack().isOf(Items.END_CRYSTAL)) {
         return -2;
      } else {
         int var1 = mc.player.getInventory().getSelectedSlot();
         if (mc.player.getMainHandStack().isOf(Items.END_CRYSTAL)) {
            return var1;
         } else {
            if (this.autoSwitch.getValue()) {
               for (int var2 = 0; var2 < 9; var2++) {
                  if (mc.player.getInventory().getStack(var2).isOf(Items.END_CRYSTAL)) {
                     return var2;
                  }
               }
            }

            return -1;
         }
      }
   }

   private BlockHitResult baseHit(BlockPos var1, Vec3d var2) {
      if (mc.world.isChunkLoaded(var1) && mc.world.getWorldBorder().contains(var1)) {
         BlockState var3 = mc.world.getBlockState(var1);
         if ((var3.isOf(Blocks.OBSIDIAN) || var3.isOf(Blocks.BEDROCK))
            && mc.world.isAir(var1.up())
            && mc.world.getOtherEntities(null, new Box(var1.up()).stretch(0.0, 1.0, 0.0)).isEmpty()) {
            Vec3d var5 = mc.player.getEyePos();
            double var6 = this.reach();
            if (var5.squaredDistanceTo(Vec3d.ofCenter(var1)) > (var6 + 1.0) * (var6 + 1.0)) {
               return null;
            } else if (this.breakValue.getValue() && RayBoxMath.distanceTo(var5, crystalBox(var1)) > this.breakReach()) {
               return null;
            } else {
               BlockHitResult var4;
               if (var2 != null && (var4 = InteractionCoordinator.rayHitBlockFrom(var1, var6, var2.subtract(var5))) != null) {
                  return var4;
               } else {
                  for (Vec3d var9 : adjacentFaces(var1, var5)) {
                     BlockHitResult var10 = InteractionCoordinator.rayHitBlockFrom(var1, var6, var9.subtract(var5));
                     if (var10 != null) {
                        return var10;
                     }
                  }

                  return null;
               }
            }
         } else {
            return null;
         }
      } else {
         return null;
      }
   }

   private void placeCrystal(BlockPos var1) {
      this.placeCrystal(var1, false);
   }

   private void placeCrystal(BlockPos var1, boolean var2) {
      BlockHitResult var3 = var2 ? this.findSequentialPlaceHit(var1) : InteractionCoordinator.rayHitBlock(var1, this.reach());
      int var4 = this.crystalSlot();
      if (var3 != null && var4 != -1 && (var2 || this.baseHit(var1, var3.getPos()) != null)) {
         this.forceAccept = var2;
         int var5 = mc.player.getInventory().getSelectedSlot();
         boolean var6 = var4 >= 0 && var4 != var5;

         try {
            Hand var7 = var4 == -2 ? Hand.OFF_HAND : Hand.MAIN_HAND;
            ActionResult var8 = this.swapAndPlace(var4, var7, var3);
            boolean var9 = this.accepted(var8, var6);
            long var10 = mc.world.getTime();
            this.crystalTimingTracker.recordPlaceExact(var10, var1, this.placeDelayTicks(), var9, this.pendingPlaceTimeoutTicks());
            if (var9) {
               mc.player.swingHand(var7);
               this.lastPlaceMs = System.currentTimeMillis();
               this.lockOntoPlacedCrystal(var1, var10);
               this.markRender(var1);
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
         } finally {
            this.forceAccept = false;
         }
      }
   }

   private record Pos(BlockPos pos) {
   }

   private record PosDistance(BlockPos pos, double distance) {
   }

   private record Snapshot(LivingEntity target, double damage, double self, boolean lethal) {
      double value() {
         return this.lethal ? 1000.0 - this.self : this.damage - this.self * 0.25;
      }
   }

   private record Snapshot2(BlockPos base, EndCrystalEntity crystal, LivingEntity victim, long created, Vec3d aim, BlockHitResult support) {
   }

   private static final class State {
      int intValue;
      int intValue2;
      double doubleValue = Double.MAX_VALUE;
      double doubleValue2;
      double doubleValue3;
      double doubleValue4 = Double.NaN;
   }
}
