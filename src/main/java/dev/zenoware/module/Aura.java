package dev.zenoware.module;

import net.minecraft.util.hit.EntityHitResult;
import dev.zenoware.BlockPlacementController;
import dev.zenoware.ClientLog;
import dev.zenoware.CombatState;
import dev.zenoware.CriticalHitState;
import dev.zenoware.InputUtil;
import dev.zenoware.InteractionCoordinator;
import dev.zenoware.KeybindNames;
import dev.zenoware.RotationArbiter;
import dev.zenoware.ViewController;
import dev.zenoware.Zenoware;
import dev.horizon.mixin.ClientPlayerEntityAccessor;
import dev.zenoware.module.AimPointTracker;
import dev.zenoware.module.AimPoints;
import dev.zenoware.module.AttackController;
import dev.zenoware.module.AutoAnchor;
import dev.zenoware.module.AutoTrap;
import dev.zenoware.module.AutoWeb;
import dev.zenoware.module.BooleanSetting;
import dev.zenoware.module.Category;
import dev.zenoware.module.ElytraTarget;
import dev.zenoware.module.FunTimeRotation;
import dev.zenoware.module.HvHRotation;
import dev.zenoware.module.LegitRotation;
import dev.zenoware.module.MatrixRotation;
import dev.zenoware.module.ModeSetting;
import dev.zenoware.module.Module;
import dev.zenoware.module.NetworkImpact;
import dev.zenoware.module.NumberSetting;
import dev.zenoware.module.PerlinNoise;
import dev.zenoware.module.PlayerRaycast;
import dev.zenoware.module.PolarRotation;
import dev.zenoware.module.RotationAngles;
import dev.zenoware.module.RotationEngine;
import dev.zenoware.module.RotationMath;
import dev.zenoware.module.Setting;
import dev.zenoware.module.SlothRotation;
import dev.zenoware.module.TargetSelector;
import dev.zenoware.module.TargetStrafe;
import dev.zenoware.module.TickRateMonitor;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.util.PlayerInput;
import net.minecraft.client.gui.Click;
import net.minecraft.client.input.MouseInput;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.ShieldItem;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Box;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec2f;
import net.minecraft.util.math.Vec3d;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.GameOptions;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.util.math.MathHelper;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.input.Input;
import net.minecraft.client.network.ClientPlayerEntity;
import org.lwjgl.glfw.GLFW;

public final class Aura
extends Module {
    private static Aura aura;
    public static volatile boolean flag;
    private final ModeSetting activation = (ModeSetting)this.addSetting(new ModeSetting("Activation", "Toggle acts until you switch it off; Hold only acts while the module shortcut is held", "Toggle", "Toggle", "Hold")).displayName("Keybind Mode");
    private final ModeSetting rotation = this.addSetting(new ModeSetting("Rotation", "Rotation engine that turns the player toward the aim point", "Sloth", new String[]{"Sloth", "FunTime", "Polar", "HvH", "Matrix", "Legit"}){

        @Override
        public void setValue(String text2) {
            super.setValue(Aura.normalizeRotationMode(text2));
        }

        @Override
        public boolean acceptsValue(String text2) {
            return super.acceptsValue(Aura.normalizeRotationMode(text2));
        }
    });
    private final ModeSetting view = this.addSetting(new ModeSetting("View", "Visible turns your head toward the target but keeps the camera where you are looking (like Auto Crystal); Camera turns the camera with you", "Visible", "Visible", "Camera"));
    private final ModeSetting auraMode = this.addSetting(new ModeSetting("Aura Mode", "Blatant aims and swings on every chance; Normal waits until the attack is about to land", "Normal", new String[]{"Blatant", "Normal"}){

        @Override
        public void setValue(String text3) {
            super.setValue(Aura.normalizeAuraMode(text3));
        }

        @Override
        public boolean acceptsValue(String text3) {
            return super.acceptsValue(Aura.normalizeAuraMode(text3));
        }
    });
    private final ModeSetting combatVersion = this.addSetting(new ModeSetting("Combat Version", "1.9+ waits for the attack charge; 1.8 clicks at the CPS range", "1.9", new String[]{"1.9", "1.8"}){

        @Override
        public void setValue(String text4) {
            super.setValue("1.9+".equals(text4) ? "1.9" : text4);
        }

        @Override
        public boolean acceptsValue(String text4) {
            return "1.9+".equals(text4) || super.acceptsValue(text4);
        }

        @Override
        public String getModeLabel(String text4) {
            return "1.9".equals(text4) ? "1.9+" : text4;
        }

        @Override
        public String getValueAsString() {
            return this.getModeLabel((String)this.getValue());
        }
    });
    private final NumberSetting attackRange = this.addSetting(new NumberSetting("Attack Range", "Maximum distance to the target box for an attack", 3.0, 2.0, 6.0, 0.1));
    private final NumberSetting distance = this.addSetting(new NumberSetting("Distance", "Hard cap on how far a target can be for tracking and attacking", 4.5, 1.0, 100.0, 0.1));
    private final NumberSetting fov = this.addSetting(new NumberSetting("FOV", "Field of view around your camera for new targets", 360.0, 30.0, 360.0, 5.0));
    private final BooleanSetting x = this.addSetting(new BooleanSetting("Players", "Target players", true));
    private final BooleanSetting mobs = this.addSetting(new BooleanSetting("Mobs", "Target hostile and neutral mobs", true));
    private final BooleanSetting animals = this.addSetting(new BooleanSetting("Animals", "Target animals", false));
    private final BooleanSetting invisibles = this.addSetting(new BooleanSetting("Invisibles", "Target invisible players", true));
    private final BooleanSetting nakedPlayers = this.addSetting(new BooleanSetting("Naked Players", "Target players without armor", true));
    private final BooleanSetting onlyWeapon = this.addSetting(new BooleanSetting("Only Weapon", "Only attack while holding a sword, axe, spear, trident or mace", false));
    private final ModeSetting criticals = this.addSetting(new ModeSetting("Smart Crit", "Smart times the jump so the swing is fully charged exactly when the fall starts (full crit damage, no charge lost); Adaptive lands criticals when available; Always waits for a falling hit; None ignores them", "Smart", "Smart", "Adaptive", "Always", "None"));
    private final ModeSetting aimPoint = this.addSetting(new ModeSetting("Aim Point", "Where on the target box to aim", "Nearest", "Nearest", "Center", "Multipoint", "Head", "Body"));
    private final BooleanSetting predict = this.addSetting(new BooleanSetting("Predict", "Lead moving targets", false));
    private final NumberSetting predictValue = this.addSetting(new NumberSetting("Predict Value", "Ticks of target motion to lead", 1.0, 0.0, 6.0, 0.1));
    private final NumberSetting reachBuffer = this.addSetting(new NumberSetting("Reach Buffer", "Distance subtracted from Attack Range as a safety margin", 0.2, 0.0, 1.0, 0.05));
    private final BooleanSetting entityRaycast = this.addSetting(new BooleanSetting("Entity Raycast", "Attack whichever valid entity the final aim ray actually hits", true));
    private final BooleanSetting dynamicSafeReach = this.addSetting(new BooleanSetting("Dynamic Safe Reach", "Shorten reach while the gap to the target is changing quickly, scaled by ping", true));
    private final BooleanSetting predictCriticals = this.addSetting(new BooleanSetting("Predict Criticals", "Start the sprint reset a tick or two before the jump arc falls", true));
    private final BooleanSetting randomizeTiming = this.addSetting(new BooleanSetting("Randomize Timing", "Attack at a randomized charge between 97 and 100 percent", true));
    private final ModeSetting sprintMode = this.addSetting(new ModeSetting("Sprint Mode", "Legit drops sprint a tick before criticals; Keep Sprint keeps it held; None leaves sprint alone", "Legit", "Legit", "Keep Sprint", "None"));
    private final BooleanSetting throughWalls = this.addSetting(new BooleanSetting("Through Walls", "Select and attack targets behind blocks", false));
    private final BooleanSetting wallBypass = this.addSetting(new BooleanSetting("Wall Bypass", "Through-wall attacks that first send break start/abort actions for blocks along the line of sight", false));
    private final BooleanSetting shieldBreaker = this.addSetting(new BooleanSetting("Shield Breaker", "Swap to your best hotbar axe for hits on a raised shield, then back next tick", true));
    private final BooleanSetting shieldUnpress = this.addSetting(new BooleanSetting("Shield Unpress", "Lower your own shield right before attacking", false));
    private final BooleanSetting raycast = this.addSetting(new BooleanSetting("Raycast", "Require a block-free line to the target for each attack", true));
    private final BooleanSetting tpsSync = this.addSetting(new BooleanSetting("TPS Sync", "Scale timing and prediction to the measured server TPS", true));
    private final BooleanSetting eating = this.addSetting(new BooleanSetting("Eating", "Do not attack while eating or drinking", true));
    private final BooleanSetting breaking = this.addSetting(new BooleanSetting("Breaking", "Do not attack while mining", false));
    private final BooleanSetting placing = this.addSetting(new BooleanSetting("Placing", "Do not attack while placing blocks", false));
    private final BooleanSetting inInventory = this.addSetting(new BooleanSetting("In Inventory", "Do not attack with a screen open", false));
    private final BooleanSetting inLava = this.addSetting(new BooleanSetting("In Lava", "Do not attack while in lava", false));
    private final BooleanSetting inWeb = this.addSetting(new BooleanSetting("In Web", "Do not attack while in cobweb", false));
    private final BooleanSetting inWater = this.addSetting(new BooleanSetting("In Water", "Do not attack while in water", false));
    private final ModeSetting movementReference = this.addSetting(new ModeSetting("Movement Reference", "Target follows combat facing; Camera uses Move Fix to follow your view", "Target", "Target", "Camera"));
    private final ModeSetting moveFix = this.addSetting(new ModeSetting("Move Fix", "Silent and Free steer your keys toward the camera direction; Targeted walks at the target on W; None moves exactly with the camera", "Silent", "Silent", "Targeted", "Free", "None"));
    private final NumberSetting minCps = this.addSetting(new NumberSetting("Min CPS", "Lowest 1.8 clicks per second", 8.0, 4.0, 16.0, 0.5));
    private final NumberSetting maxCps = this.addSetting(new NumberSetting("Max CPS", "Highest 1.8 clicks per second", 11.0, 4.0, 16.0, 0.5));
    private final BooleanSetting autoJump = this.addSetting(new BooleanSetting("Auto Jump", "Jump to set up criticals", false));
    private final BooleanSetting smartAimVisibility = this.addSetting(new BooleanSetting("Smart Aim Visibility", "Move the aim point to the nearest visible part of the target", true){

        @Override
        public String getDisplayName() {
            return "Smart Aim (Visibility)";
        }
    });
    private final BooleanSetting focusTarget = this.addSetting(new BooleanSetting("Focus Target", "Keep the current target while it stays valid", true));
    private final ModeSetting sortMode = this.addSetting(new ModeSetting("Sort Mode", "Order for choosing a new target", "Distance", "Distance", "Health", "FOV", "Armor"));
    private final TargetSelector targetSelector = new TargetSelector();
    private final AttackController attackController = new AttackController(this);
    private final PerlinNoise perlinNoise = new PerlinNoise();
    private final SlothRotation slothRotation = new SlothRotation();
    private final FunTimeRotation funTimeRotation = new FunTimeRotation();
    private final PolarRotation polarRotation = new PolarRotation();
    private final HvHRotation hvhRotation = new HvHRotation();
    private final MatrixRotation matrixRotation = new MatrixRotation();
    private final LegitRotation z = new LegitRotation();
    private RotationEngine rotationEngine;
    private LivingEntity livingEntity;
    private LivingEntity livingEntity2;
    private float floatValue;
    private float floatValue2;
    private long longValue;
    private int intValue = Integer.MIN_VALUE;
    private double doubleValue = 1.0;
    private boolean flag2;
    private int intValue2;
    private boolean flag3;
    private String text = "Idle";
    private int intValue3;
    private int y = Integer.MIN_VALUE;

    public Aura() {
        super("Aura", "Automatically attacks nearby entities", Category.COMBAT, -1);
        aura = this;
        this.predictValue.visibleWhen(this.predict::getValue);
        this.moveFix.visibleWhen(() -> this.movementReference.is("Camera"));
        this.predictCriticals.visibleWhen(() -> !this.criticals.is("None"));
        this.randomizeTiming.visibleWhen(() -> !this.isCombatVersion());
        this.minCps.visibleWhen(this::isCombatVersion);
        this.maxCps.visibleWhen(this::isCombatVersion);
        this.rotation.onChanged(arg -> this.debug("Rotation engine: " + arg));
    }

    public static Aura getAura() {
        return aura;
    }

    @Override
    public String getDisplayName() {
        return "Kill Aura";
    }

    public boolean isActivation() {
        return this.activation.is("Hold");
    }

    @Override
    public ModeSetting keybindMode() {
        return this.activation;
    }

    @Override
    public void toggle() {
        if (this.isActivation() && mc != null && Aura.mc.inGameHud != null && Aura.mc.currentScreen == null) {
            this.setEnabled(true);
        } else {
            super.toggle();
        }
    }

    private boolean isKeyHeld() {
        if (!this.isActivation()) {
            return true;
        }
        int i = this.getKeyBind();
        if (KeybindNames.isBound(i) && mc.getWindow() != null) {
            return Aura.mc.currentScreen == null && mc.isWindowFocused() ? KeybindNames.isPressed(mc.getWindow().getHandle(), i) : false;
        }
        return false;
    }

    private static String normalizeAuraMode(String text5) {
        if (!"Balanced".equalsIgnoreCase(text5) && !"Balant".equalsIgnoreCase(text5)) {
            return "Legit".equalsIgnoreCase(text5) ? "Normal" : text5;
        }
        return "Blatant";
    }

    private static String normalizeRotationMode(String text6) {
        if ("TEST".equalsIgnoreCase(text6)) {
            return "Legit";
        }
        if ("HvH".equalsIgnoreCase(text6)) {
            return "HvH";
        }
        return !"HolyWorld".equals(text6) && !"Neuro".equals(text6) && !"Smooth".equals(text6) ? text6 : "Sloth";
    }

    @Override
    public boolean allowsScreenInteractions() {
        return (Boolean)this.inInventory.getValue() == false;
    }

    @Override
    public Module.TickPhase getTickPhase() {
        return Module.TickPhase.INTENT;
    }

    @Override
    public Set<NetworkImpact> getNetworkImpacts() {
        return Set.of(NetworkImpact.VANILLA_INPUT, NetworkImpact.SERVER_STATE_MODIFYING);
    }

    public List<Setting<?>> visualSettings() {
        return List.of(this.rotation, this.auraMode, this.movementReference, this.moveFix, this.aimPoint, this.predict, this.predictValue, this.smartAimVisibility);
    }

    public List<Setting<?>> rangeSettings() {
        return List.of(this.distance, this.attackRange, this.fov, this.sortMode, this.focusTarget, this.reachBuffer, this.dynamicSafeReach);
    }

    public List<Setting<?>> critSettings() {
        return List.of(this.criticals, this.predictCriticals, this.sprintMode, this.autoJump);
    }

    public List<Setting<?>> attackSettings() {
        return List.of(this.combatVersion, this.randomizeTiming, this.minCps, this.maxCps, this.entityRaycast);
    }

    public List<Setting<?>> targetSettings() {
        return List.of(this.x, this.mobs, this.animals, this.invisibles, this.nakedPlayers, this.onlyWeapon);
    }

    public List<Setting<?>> rotationSettings() {
        return List.of(this.throughWalls, this.wallBypass, this.shieldBreaker, this.shieldUnpress, this.raycast, this.tpsSync);
    }

    public List<Setting<?>> extraSettings() {
        return List.of(this.eating, this.breaking, this.placing, this.inInventory, this.inLava, this.inWeb, this.inWater);
    }

    @Override
    public void onEnable() {
        this.intValue3 = 3;
        this.y = Integer.MIN_VALUE;
        this.attackController.tick();
        this.targetSelector.reset();
        AimPointTracker.reset();
        this.livingEntity2 = null;
        this.livingEntity = null;
        flag = false;
        this.floatValue2 = 0.0f;
        this.floatValue = 0.0f;
        this.longValue = 0L;
        this.intValue = Integer.MIN_VALUE;
        this.doubleValue = 1.0;
        this.resetClicks();
        this.text = "Idle";
        ClientLog.info("Aura", "Movement: Reference=" + (String)this.movementReference.getValue() + "; Move Fix=" + (String)this.moveFix.getValue() + "; vanilla sprint eligibility; attacks wait for matching sprint reports", new Object[0]);
    }

    @Override
    public void onDisable() {
        this.livingEntity2 = null;
        this.livingEntity = null;
        flag = false;
        this.floatValue2 = 0.0f;
        this.floatValue = 0.0f;
        this.longValue = 0L;
        this.intValue = Integer.MIN_VALUE;
        this.doubleValue = 1.0;
        this.resetClicks();
        this.claimView();
        if (this.rotationEngine != null) {
            this.rotationEngine.reset();
        }
        this.rotationEngine = null;
        this.attackController.clearSprintReset(this.getPlayer());
        this.attackController.restoreSlot(mc);
        this.attackController.tick();
        this.targetSelector.reset();
        AimPointTracker.reset();
        this.text = "Idle";
    }

    /*
     * Unable to fully structure code
     */
    @Override
    public void onTick() {
        ClientPlayerEntity player2;
        boolean flag4, flag5, i2, i3, elytraActiveEarly, elytraChasing, i4, i9, i5, i6, i10, i7, i8, flag6, canElytraStrike, flag7, attackedNow, flag8, b, flag9;
        boolean v0, v1, v3, v4, v5;
        float f, f2, f3, f4, v2;
        double d2, boxDist, d7, preAimDist, d3, d4, d5, d6;
        long l, l2;
        ElytraTarget elytraTargetEarly, elytraTarget;
        TargetSelector.Filter filter2;
        LivingEntity etTarget, living, living2, living3;
        RotationAngles rotationAngles, rotationAngles2, rotationAngles3, rotationAngles4, rotationAngles5, rotationAngles6;
        RotationEngine rotationEngine2;
        Box box2, box3, box4;
        Vec3d vec;
        EntityHitResult entityHitResult;
        Entity var48_50;
        Runnable task;
        String smartStatus;
        block25: {
            block28: {
                block29: {
                    block27: {
                        block26: {
                            this.attackController.tickSwap(Aura.mc);
                            if (!this.isInGame()) break block25;
                            player2 = Aura.mc.player;
                            if (this.isKeyHeld()) break block26;
                            this.pause("Hold released");
                            break block25;
                        }
                        if (!((Boolean)this.onlyWeapon.getValue()).booleanValue() || Aura.isHoldingWeapon(player2)) break block27;
                        this.pause("Waiting for a weapon");
                        break block25;
                    }
                    if (!InteractionCoordinator.mayAct(this) || player2.isSpectator() || !player2.isAlive()) break block28;
                    if (this.intValue2 > 0) {
                        --this.intValue2;
                    }
                    flag4 = this.auraMode.is("Blatant");
                    flag5 = this.isPlacementBusy();
                    i2 = flag5 == false && this.attackController.isReady(player2, this.isCombatVersion(), (Boolean)this.tpsSync.getValue(), (Boolean)this.randomizeTiming.getValue(), flag4, this.getCritMode() == AttackController.CritMode.SMART) != false;
                    f = this.attackController.chargeProgress(player2, this.isCombatVersion(), (Boolean)this.tpsSync.getValue(), (Boolean)this.randomizeTiming.getValue(), flag4);
                    i3 = (Boolean)this.throughWalls.getValue() != false || (Boolean)this.wallBypass.getValue() != false;
                    elytraTargetEarly = ElytraTarget.getElytraTarget();
                    elytraActiveEarly = player2.isGliding() != false && elytraTargetEarly != null && elytraTargetEarly.isRuntimeActive() != false;
                    filter2 = new TargetSelector.Filter(this.trackRange(), (Boolean)this.x.getValue(), (Boolean)this.mobs.getValue(), (Boolean)this.animals.getValue(), (Boolean)this.invisibles.getValue(), (Boolean)this.nakedPlayers.getValue(), (Boolean)this.focusTarget.getValue(), elytraActiveEarly != false || i3 != false, (String)this.sortMode.getValue(), elytraActiveEarly != false ? 360.0 : (Double)this.fov.getValue());
                    this.livingEntity = this.targetSelector.select(filter2);
                    if (this.livingEntity == null && elytraActiveEarly && (etTarget = elytraTargetEarly.getTarget()) != null && etTarget.isAlive() && etTarget.getEntityWorld() == Aura.mc.world && (double)player2.distanceTo((Entity)etTarget) <= this.trackRange()) {
                        this.livingEntity = etTarget;
                    }
                    rotationAngles = new RotationAngles(player2.getYaw(), player2.getPitch());
                    if (this.livingEntity != this.livingEntity2) {
                        if (this.rotationEngine != null) {
                            this.rotationEngine.targetChanged(this.livingEntity);
                        }
                        AimPointTracker.reset();
                        if (this.livingEntity != null) {
                            this.longValue = System.currentTimeMillis();
                            this.attackController.reset();
                            this.debug("Target acquired: entity=" + this.livingEntity.getId());
                        } else {
                            this.claimView();
                            this.debug("Target lost");
                        }
                        this.livingEntity2 = this.livingEntity;
                    }
                    if (this.livingEntity != null) break block29;
                    this.resetClicks();
                    Aura.flag = false;
                    this.attackController.clearSprintReset(player2);
                    this.longValue = 0L;
                    this.claimView();
                    this.text = "No target";
                    break block25;
                }
                rotationEngine2 = this.getRotationEngine();
                if (rotationEngine2 != this.rotationEngine) {
                    if (this.rotationEngine != null) {
                        this.rotationEngine.reset();
                    }
                    this.rotationEngine = rotationEngine2;
                }
                box2 = this.livingEntity.getBoundingBox();
                elytraTarget = ElytraTarget.getElytraTarget();
                elytraChasing = player2.isGliding() != false && elytraTarget != null && elytraTarget.isRuntimeActive() != false && elytraTarget.getTarget() != null;
                d2 = elytraChasing != false ? Math.max(this.targetSpeed(this.livingEntity), 3.15) : this.targetSpeed(this.livingEntity);
                boxDist = PlayerRaycast.distanceToBox(player2, box2);
                d7 = boxDist - d2;
                i4 = (d7 == 0.0 ? 0 : (d7 < 0.0 ? -1 : 1)) <= 0;
                f2 = 1.25f;
                if (i4) {
                    rotationAngles2 = RotationMath.anglesTo(AimPointTracker.nearestPoint(box2));
                    f2 = Math.max(f2, (float)this.rotationEngine.ticksToReach(rotationAngles, rotationAngles2) + 0.35f);
                    f2 = Math.max(f2, flag4 != false ? 1.0f : 4.5f);
                }
                v0 = i9 = flag5 == false && i4 != false && (i2 != false || f <= f2);
                i5 = i4 != false && this.longValue > 0L && System.currentTimeMillis() - this.longValue < (flag4 != false ? 150L : 500L);
                i6 = i4 != false && (flag4 != false || i9 != false || i5 != false);
                vec = this.aimPointFor(this.livingEntity, i6 != false);
                rotationAngles3 = RotationMath.anglesTo(vec);
                v1 = i10 = PlayerRaycast.distanceToBox(player2, box2) <= d2 && (flag4 != false || i9 != false);
                v2 = flag4 != false ? 0.5f : 1.15f;
                v3 = i10 && (i2 != false || f <= v2);
                i7 = v3;
                flag6 = this.stopUsingItem(i7 != false);
                v4 = i8 = this.rotationEngine == this.z;
                if (this.longValue > 0L && !i10 && !i8 && (f3 = MathHelper.clamp((float)((float)(l = System.currentTimeMillis() - this.longValue) / (float)(l2 = flag4 != false ? 0L : 120L)), (float)0.0f, (float)1.0f)) < 1.0f) {
                    rotationAngles3 = new RotationAngles(rotationAngles.yaw + RotationMath.quantize(rotationAngles.yaw, rotationAngles3.yaw) * f3, rotationAngles.pitch + (rotationAngles3.pitch - rotationAngles.pitch) * f3);
                }
                preAimDist = d2 + Math.max(2.4, player2.getVelocity().length() * 2.2);
                v5 = canElytraStrike = elytraChasing == false || elytraTarget.isFiringTick() == false && elytraTarget.isSwitchingFirework() == false && player2.getMainHandStack().isOf(Items.FIREWORK_ROCKET) == false && boxDist <= preAimDist && (i2 != false || f <= 2.5f) && (this.isCombatVersion() != false || this.livingEntity.hurtTime <= 4);
                if (!canElytraStrike) {
                    this.resetClicks();
                    this.claimView();
                    this.text = i4 != false ? "Charging" : "Tracking";
                } else {
                    rotationAngles4 = Aura.serverRotation(player2);
                    flag7 = PlayerRaycast.canHit(player2, box2.expand((double)this.livingEntity.getTargetingMargin()), rotationAngles4.yaw, rotationAngles4.pitch, Math.max(d2, (Double)this.attackRange.getValue()) + 1.0, i3 != false);
                    if (elytraChasing) {
                        rotationAngles6 = RotationMath.snapToGrid(rotationAngles, rotationAngles3);
                    } else {
                        rotationAngles6 = this.rotationEngine.rotate(rotationAngles, rotationAngles3, this.livingEntity, i10, flag7);
                        if (flag4 && !i8) {
                            this.floatValue += 0.015f;
                            d3 = this.perlinNoise.sample(this.floatValue, 0.0, 0.0);
                            d4 = this.perlinNoise.sample(0.0, this.floatValue, 0.0);
                            f4 = i10 != false ? 0.15f : 1.0f;
                            rotationAngles6.yaw += (float)(d3 * 0.11999999731779099 * (double)f4);
                            rotationAngles6.pitch = MathHelper.clamp((float)(rotationAngles6.pitch + (float)(d4 * 0.07999999821186066 * (double)f4)), (float)-90.0f, (float)90.0f);
                        }
                        rotationAngles6 = this.rotationEngine == this.z ? this.z.filter(rotationAngles, rotationAngles6) : RotationMath.snapToGrid(rotationAngles, rotationAngles6);
                    }
                    this.applyRotation(rotationAngles6);
                    if (elytraChasing && (ViewController.isIndependentView() || InputUtil.isModuleActive("Freelook"))) {
                        player2.setYaw(rotationAngles6.yaw);
                        player2.setPitch(rotationAngles6.pitch);
                    }
                    attackedNow = false;
                    if (!flag6 && !flag5) {
                        flag8 = PlayerRaycast.canHit(player2, box2.expand((double)this.livingEntity.getTargetingMargin()), rotationAngles6.yaw, rotationAngles6.pitch, d2, i3 != false);
                        rotationAngles5 = elytraChasing == false && flag4 == false && flag8 == false ? rotationAngles4 : rotationAngles6;
                        living2 = this.livingEntity;
                        box3 = box2;
                        d5 = d2;
                        b = true;
                        if (((Boolean)this.entityRaycast.getValue()).booleanValue() && !elytraChasing) {
                            entityHitResult = PlayerRaycast.raycastEntity(player2, rotationAngles5.yaw, rotationAngles5.pitch, d2, i3 != false);
                            b = false;
                            if (entityHitResult != null && (var48_50 = entityHitResult.getEntity()) instanceof LivingEntity && this.targetSelector.isValid(living = (LivingEntity)var48_50, filter2)) {
                                d6 = this.targetSpeed(living);
                                box4 = living.getBoundingBox();
                                if (PlayerRaycast.distanceToBox(player2, box4) <= d6) {
                                    living2 = living;
                                    box3 = box4;
                                    d5 = d6;
                                    b = true;
                                }
                            }
                        }
                        living3 = living2;
                        task = (Boolean)this.wallBypass.getValue() != false ? Aura.wallBypassTask((LivingEntity)living3) : null;
                        attackedNow = flag9 = this.attackController.attack(player2, new AttackController.Decision(living2, box3, rotationAngles5.yaw, rotationAngles5.pitch, d5, i3 != false, elytraChasing != false ? AttackController.CritMode.NONE : this.getCritMode(), elytraChasing != false ? AttackController.SprintReset.NONE : this.getSprintReset(), (Boolean)this.shieldBreaker.getValue(), (Boolean)this.eating.getValue(), (Boolean)this.raycast.getValue() != false && i3 == false && elytraChasing == false, b != false, (Boolean)this.autoJump.getValue() != false && elytraChasing == false, (Boolean)this.predictCriticals.getValue() != false && elytraChasing == false, task, this.isCombatVersion(), (Boolean)this.tpsSync.getValue(), (Boolean)this.randomizeTiming.getValue(), flag4 != false || elytraChasing != false, ((Double)this.minCps.getValue()).floatValue(), ((Double)this.maxCps.getValue()).floatValue()));
                        this.releaseClicks();
                        if (flag9) {
                            this.debug("Attack executed: entity=" + living2.getId());
                        }
                    } else if (flag5) {
                        this.attackController.clearSprintReset(player2);
                    }
                    smartStatus = this.attackController.getSmartStatus();
                    this.text = attackedNow ? "Attacking" : (!smartStatus.isEmpty() ? smartStatus : (i4 ? (i2 ? "Attacking" : "Charging") : "Tracking"));
                }
                break block25;
            }
            this.pause("Interaction unavailable");
        }
    }

    private void pause(String text7) {
        if (this.livingEntity != null || this.livingEntity2 != null) {
            this.debug("Paused: " + text7);
        }
        this.livingEntity2 = null;
        this.livingEntity = null;
        flag = false;
        this.attackController.clearSprintReset(this.getPlayer());
        this.resetClicks();
        this.claimView();
        this.text = text7;
    }

    private double trackRange() {
        return (Double)this.distance.getValue();
    }

    private double attackDistance() {
        return Math.min((Double)this.attackRange.getValue(), (Double)this.distance.getValue());
    }

    private double targetSpeed(LivingEntity living4) {
        double d8 = Math.max(0.0, this.attackDistance() - (Double)this.reachBuffer.getValue());
        if (((Boolean)this.dynamicSafeReach.getValue()).booleanValue() && Aura.mc.player != null && !Aura.mc.player.isGliding() && living4 != null) {
            double d10;
            Box box5 = living4.getBoundingBox();
            double d9 = (box5.minX + box5.maxX) * 0.5 - Aura.mc.player.getX();
            double d11 = d9 * d9 + (d10 = (box5.minZ + box5.maxZ) * 0.5 - Aura.mc.player.getZ()) * d10;
            if (d11 <= 1.0E-6) {
                return d8;
            }
            double d12 = 1.0 / Math.sqrt(d11);
            Vec3d vec2 = Aura.mc.player.getVelocity();
            Vec3d vec3 = living4.getVelocity();
            double d13 = Math.abs((vec3.x - vec2.x) * (d9 *= d12) + (vec3.z - vec2.z) * (d10 *= d12));
            boolean flag10 = this.auraMode.is("Blatant");
            double d14 = d13 * this.latencyMs() * (flag10 ? 0.15 : 0.4);
            double d15 = MathHelper.clamp((double)d14, (double)0.0, (double)(flag10 ? 0.08 : 0.25));
            return Math.max(0.0, d8 - d15);
        }
        return d8;
    }

    private double latencyMs() {
        int i11 = Aura.mc.player.age;
        if (this.intValue == Integer.MIN_VALUE || i11 < this.intValue || i11 - this.intValue >= 20) {
            PlayerListEntry playerListEntry;
            double d16 = 1.0;
            if (mc.getNetworkHandler() != null && (playerListEntry = mc.getNetworkHandler().getPlayerListEntry(Aura.mc.player.getUuid())) != null) {
                d16 = (float)playerListEntry.getLatency() / 50.0f;
            }
            this.doubleValue = MathHelper.clamp((double)d16, (double)0.5, (double)3.0);
            this.intValue = i11;
        }
        return this.doubleValue;
    }

    private Vec3d aimPointFor(LivingEntity living5, boolean flag11) {
        boolean i14;
        boolean i13;
        double d17 = this.trackRange();
        boolean i12 = this.rotationEngine == this.z;
        boolean bl = i13 = this.rotationEngine == this.z && (Boolean)this.predict.getValue() != false && !flag11;
        Vec3d vec4 = i13 ? AimPoints.predict(living5, this.tickScale()) : ((Boolean)this.predict.getValue() != false && !flag11 && !i12 ? AimPoints.predict(living5, this.serverTickScale()) : living5.getEntityPos());
        Box box6 = living5.getBoundingBox().offset(vec4.x - living5.getX(), vec4.y - living5.getY(), vec4.z - living5.getZ());
        Vec3d vec5 = !i12 && !this.aimPoint.is("Center") && (!this.auraMode.is("Normal") || this.aimPoint.is("Head") || this.aimPoint.is("Body") || this.aimPoint.is("Multipoint")) ? (this.aimPoint.is("Multipoint") ? AimPointTracker.aimPoint((Entity)living5, box6, d17) : (this.aimPoint.is("Head") ? new Vec3d(box6.getCenter().x, box6.minY + box6.getLengthY() * (double)0.78f, box6.getCenter().z) : (this.aimPoint.is("Body") ? new Vec3d(box6.getCenter().x, box6.minY + box6.getLengthY() * (double)0.55f, box6.getCenter().z) : AimPointTracker.nearestPoint(box6)))) : new Vec3d(box6.getCenter().x, box6.minY + box6.getLengthY() * (double)0.6f, box6.getCenter().z);
        if (flag11 && i12) {
            vec5 = Aura.predictedPoint(living5, box6, vec5);
        }
        boolean bl2 = i14 = !(flag11 || !this.auraMode.is("Normal") && !i12 || i12 && !i12 || i12 && Aura.isMoving(living5));
        if (i14) {
            float f5 = i12 ? 0.032f : 0.012f;
            double d18 = living5.getWidth() * (i12 ? 0.24f : 0.15f);
            double d19 = living5.getHeight() * (i12 ? 0.16f : 0.12f);
            this.floatValue2 += f5;
            double d20 = this.perlinNoise.sample(this.floatValue2, 120.0, 0.0) * d18;
            double d21 = this.perlinNoise.sample(0.0, this.floatValue2, 240.0) * d19;
            double d22 = this.perlinNoise.sample(0.0, 120.0, this.floatValue2) * d18;
            vec5 = Aura.clampToBox(vec5.add(d20, d21, d22), box6);
        }
        if (((Boolean)this.smartAimVisibility.getValue()).booleanValue() && !((Boolean)this.throughWalls.getValue()).booleanValue() && !((Boolean)this.wallBypass.getValue()).booleanValue()) {
            vec5 = AimPointTracker.pointFor(box6, vec5, d17);
        }
        return vec5;
    }

    private double serverTickScale() {
        float f6;
        double d23 = 1.0;
        if (((Boolean)this.tpsSync.getValue()).booleanValue() && Float.isFinite(f6 = TickRateMonitor.averageTps()) && f6 > 0.0f) {
            d23 = 20.0f / MathHelper.clamp((float)f6, (float)10.0f, (float)20.0f);
        }
        return MathHelper.clamp((double)((Double)this.predictValue.getValue() * d23), (double)0.0, (double)6.0);
    }

    private double tickScale() {
        return MathHelper.clamp((double)(Math.max(1.0, this.serverTickScale()) + 1.0), (double)1.0, (double)3.0);
    }

    private static Vec3d predictedPoint(LivingEntity living6, Box box7, Vec3d vec6) {
        ClientPlayerEntity player3 = MinecraftClient.getInstance().player;
        if (player3 != null && living6 != null && box7 != null) {
            Vec3d vec7 = living6.getVelocity();
            Vec3d vec8 = player3.getVelocity();
            double d24 = (living6.getX() - living6.lastX) * (double)0.7f + vec7.x * (double)0.3f - vec8.x;
            double d25 = (living6.getY() - living6.lastY) * (double)0.7f + vec7.y * (double)0.3f - vec8.y;
            double d26 = (living6.getZ() - living6.lastZ) * (double)0.7f + vec7.z * (double)0.3f - vec8.z;
            double d27 = Math.min((double)0.08f, box7.getLengthX() * 0.25);
            double d28 = Math.min((double)0.08f, box7.getLengthZ() * 0.25);
            double d29 = Math.min((double)0.12f, box7.getLengthY() * (double)0.12f);
            double d30 = box7.getLengthX() * (double)0.22f;
            double d31 = box7.getLengthZ() * (double)0.22f;
            double d32 = box7.getLengthY() * (double)0.1f;
            Vec3d vec9 = box7.getCenter();
            return new Vec3d(MathHelper.clamp((double)(vec9.x + MathHelper.clamp((double)(d24 * (double)0.65f), (double)(-d30), (double)d30)), (double)(box7.minX + d27), (double)(box7.maxX - d27)), MathHelper.clamp((double)(vec9.y + MathHelper.clamp((double)(d25 * (double)0.45f), (double)(-d32), (double)d32)), (double)(box7.minY + d29), (double)(box7.maxY - d29)), MathHelper.clamp((double)(vec9.z + MathHelper.clamp((double)(d26 * (double)0.65f), (double)(-d31), (double)d31)), (double)(box7.minZ + d28), (double)(box7.maxZ - d28)));
        }
        return vec6;
    }

    private static boolean isMoving(LivingEntity living7) {
        ClientPlayerEntity player4 = MinecraftClient.getInstance().player;
        if (living7 != null && player4 != null) {
            double d34;
            Vec3d vec10 = living7.getVelocity();
            Vec3d vec11 = player4.getVelocity();
            double d33 = (living7.getX() - living7.lastX) * (double)0.7f + vec10.x * (double)0.3f - vec11.x;
            return d33 * d33 + (d34 = (living7.getZ() - living7.lastZ) * (double)0.7f + vec10.z * (double)0.3f - vec11.z) * d34 >= (double)0.0025f;
        }
        return false;
    }

    private static Vec3d clampToBox(Vec3d vec12, Box box8) {
        double d35 = 0.001f;
        return new Vec3d(MathHelper.clamp((double)vec12.x, (double)(box8.minX + d35), (double)(box8.maxX - d35)), MathHelper.clamp((double)vec12.y, (double)(box8.minY + d35), (double)(box8.maxY - d35)), MathHelper.clamp((double)vec12.z, (double)(box8.minZ + d35), (double)(box8.maxZ - d35)));
    }

    private RotationEngine getRotationEngine() {
        String text8;
        return switch (text8 = (String)this.rotation.getValue()) {
            case "FunTime" -> this.funTimeRotation;
            case "Polar" -> this.polarRotation;
            case "HvH" -> this.hvhRotation;
            case "Matrix" -> this.matrixRotation;
            case "Legit" -> this.z;
            default -> this.slothRotation;
        };
    }

    private AttackController.CritMode getCritMode() {
        String text9;
        return switch (text9 = (String)this.criticals.getValue()) {
            case "Always" -> AttackController.CritMode.ALWAYS;
            case "None" -> AttackController.CritMode.NONE;
            case "Smart" -> AttackController.CritMode.SMART;
            default -> AttackController.CritMode.ADAPTIVE;
        };
    }

    private AttackController.SprintReset getSprintReset() {
        String text10;
        return switch (text10 = (String)this.sprintMode.getValue()) {
            case "Keep Sprint" -> AttackController.SprintReset.KEEP;
            case "None" -> AttackController.SprintReset.NONE;
            default -> AttackController.SprintReset.LEGIT;
        };
    }

    private boolean isCombatVersion() {
        return this.combatVersion.is("1.8");
    }

    private boolean isPlacementBusy() {
        if (Aura.mc.player != null && Aura.mc.world != null) {
            AutoTrap autoTrap = AutoTrap.getAutoTrap();
            AutoWeb autoWeb = Zenoware.getInstance().getModuleManager().get(AutoWeb.class);
            if (autoTrap != null && autoTrap.isRuntimeActive() && BlockPlacementController.isContextValid(autoTrap)) {
                return true;
            }
            if (autoWeb != null && autoWeb.isRuntimeActive() && BlockPlacementController.isContextValid(autoWeb)) {
                return true;
            }
            AutoAnchor autoAnchor = AutoAnchor.getAutoAnchor();
            if (autoAnchor != null && autoAnchor.isRuntimeActive() && BlockPlacementController.isContextValid(autoAnchor)) {
                return true;
            }
            if (((Boolean)this.eating.getValue()).booleanValue() && PlayerRaycast.isBlocking()) {
                return true;
            }
            if (((Boolean)this.breaking.getValue()).booleanValue() && this.isMining()) {
                return true;
            }
            if (((Boolean)this.placing.getValue()).booleanValue() && this.isUsingItem()) {
                return true;
            }
            if (((Boolean)this.inInventory.getValue()).booleanValue() && Aura.mc.currentScreen != null) {
                return true;
            }
            if (((Boolean)this.inLava.getValue()).booleanValue() && Aura.mc.player.isInLava()) {
                return true;
            }
            return (Boolean)this.inWeb.getValue() != false && PlayerRaycast.isUnderCobweb() ? true : (Boolean)this.inWater.getValue() != false && (Aura.mc.player.isTouchingWater() || Aura.mc.player.isSubmergedInWater());
        }
        return true;
    }

    private boolean isMining() {
        return Aura.mc.interactionManager != null && Aura.mc.interactionManager.isBreakingBlock() ? true : Aura.mc.options != null && Aura.mc.options.attackKey.isPressed() && Aura.mc.crosshairTarget != null && Aura.mc.crosshairTarget.getType() == HitResult.Type.BLOCK;
    }

    private boolean isUsingItem() {
        return Aura.mc.options != null && Aura.mc.options.useKey.isPressed() ? Aura.mc.player.getMainHandStack().getItem() instanceof BlockItem || Aura.mc.player.getOffHandStack().getItem() instanceof BlockItem : false;
    }

    public static boolean isHoldingWeapon(ClientPlayerEntity player) {
        if (player == null) {
            return false;
        }
        ItemStack stack = player.getMainHandStack();
        return !stack.isEmpty() && (stack.isIn(ItemTags.SWORDS) || stack.isIn(ItemTags.AXES) || stack.isIn(ItemTags.SPEARS) || stack.isOf(Items.TRIDENT) || stack.isOf(Items.MACE));
    }

    private boolean stopUsingItem(boolean flag12) {
        if (!((Boolean)this.shieldUnpress.getValue()).booleanValue() || !flag12) {
            this.resetClicks();
            return false;
        }
        if (this.flag2) {
            return false;
        }
        if (!Aura.mc.player.isUsingItem() || !(Aura.mc.player.getActiveItem().getItem() instanceof ShieldItem)) {
            return false;
        }
        if (Aura.mc.interactionManager == null) {
            return false;
        }
        if (Aura.mc.options != null) {
            Aura.mc.options.useKey.setPressed(false);
            this.flag3 = true;
        }
        Aura.mc.interactionManager.stopUsingItem((PlayerEntity)Aura.mc.player);
        this.flag2 = true;
        return true;
    }

    private void releaseClicks() {
        if (this.flag2) {
            this.intValue2 = 1;
        }
        this.flag2 = false;
        this.syncAttackKey();
    }

    private void resetClicks() {
        this.flag2 = false;
        this.intValue2 = 0;
        this.syncAttackKey();
    }

    private void syncAttackKey() {
        if (this.flag3 && Aura.mc.options != null) {
            int i15 = this.attackButton();
            boolean i16 = i15 >= 0 && mc.getWindow() != null ? GLFW.glfwGetMouseButton((long)mc.getWindow().getHandle(), (int)i15) == 1 : Aura.mc.options.useKey.isPressed();
            Aura.mc.options.useKey.setPressed(i16);
            this.flag3 = false;
        } else {
            this.flag3 = false;
        }
    }

    private int attackButton() {
        if (Aura.mc.options == null) {
            return -1;
        }
        for (int i17 = 0; i17 <= 7; ++i17) {
            if (!Aura.mc.options.useKey.matchesMouse(new Click(0.0, 0.0, new MouseInput(i17, 0)))) continue;
            return i17;
        }
        return -1;
    }

    private static void lookAtTarget(LivingEntity living8) {
        MinecraftClient client2 = MinecraftClient.getInstance();
        if (client2.player != null && client2.world != null && living8 != null) {
            Vec3d vec13 = client2.player.getEyePos();
            Vec3d vec14 = living8.getEyePos().subtract(vec13);
            double d36 = vec14.length();
            if (!(d36 < 0.01)) {
                Vec3d vec15 = vec14.normalize();
                for (double d37 = 0.5; d37 < d36; d37 += 0.5) {
                    Vec3d vec16 = vec13.add(vec15.multiply(d37));
                    BlockPos pos2 = new BlockPos((int)Math.floor(vec16.x), (int)Math.floor(vec16.y), (int)Math.floor(vec16.z));
                    if (client2.world.isAir(pos2)) continue;
                    client2.player.networkHandler.sendPacket((Packet)new PlayerActionC2SPacket(PlayerActionC2SPacket.Action.START_DESTROY_BLOCK, pos2, Direction.UP));
                    client2.player.networkHandler.sendPacket((Packet)new PlayerActionC2SPacket(PlayerActionC2SPacket.Action.ABORT_DESTROY_BLOCK, pos2, Direction.UP));
                }
            }
        }
    }

    private void applyRotation(RotationAngles rotationAngles7) {
        if (this.view.is("Visible") && Aura.mc.currentScreen == null && !InputUtil.isModuleActive("Freelook") && !InputUtil.isModuleActive("Freecam")) {
            ViewController.acquire(ViewController.Owner.AURA);
        }
        RotationArbiter.request(this, RotationArbiter.Owner.AURA, rotationAngles7.yaw, rotationAngles7.pitch, 1.0);
    }

    private void claimView() {
        if (!this.view.is("Visible")) return;
        ViewController.tick(ViewController.Owner.AURA);
    }

    private static RotationAngles serverRotation(ClientPlayerEntity player5) {
        ClientPlayerEntityAccessor clientPlayerEntityAccessor = (ClientPlayerEntityAccessor)player5;
        return new RotationAngles(clientPlayerEntityAccessor.larpYRotLast(), clientPlayerEntityAccessor.larpXRotLast());
    }

    public boolean isActive() {
        return this.isEnabled() ? this.isRuntimeActive() && this.livingEntity != null && InteractionCoordinator.isInteractionAllowed(this) : false;
    }

    public boolean usesMoveFix() {
        return this.isEnabled() ? this.isActive() && this.movementReference.is("Camera") && this.moveFix.is("None") && ViewController.getOwner() == ViewController.Owner.AURA : false;
    }

    public static PlayerInput applySprint(ClientPlayerEntity player6, PlayerInput playerInput2) {
        if (aura != null && aura.isEnabled()) {
            Aura aura2 = aura;
            if (aura2 != null && aura2.isRuntimeActive() && aura2.livingEntity != null && player6 != null) {
                float f7 = playerInput2.forward() == playerInput2.backward() ? 0.0f : (playerInput2.forward() ? 1.0f : -1.0f);
                byte b2 = (byte)(playerInput2.sprint() ? 1 : 0);
                if (aura2.attackController.isSprintResetDone(player6)) {
                    b2 = 0;
                } else if (aura2.sprintMode.is("Keep Sprint") && f7 > 0.0f && !playerInput2.sneak() && !player6.horizontalCollision && !player6.isTouchingWater() && !player6.isSubmergedInWater()) {
                    b2 = 1;
                } else if (aura2.sprintMode.is("Legit") && (playerInput2.sprint() || Aura.getMc().options != null && Aura.getMc().options.sprintKey.isPressed()) && f7 > 0.0f && !playerInput2.sneak() && !player6.horizontalCollision) {
                    b2 = 1;
                }
                PlayerInput playerInput3 = new PlayerInput(playerInput2.forward(), playerInput2.backward(), playerInput2.left(), playerInput2.right(), playerInput2.jump(), playerInput2.sneak(), b2 != 0);
                if (ViewController.getOwner() == ViewController.Owner.AURA && !player6.isGliding()) {
                    double d38 = aura2.livingEntity.getX() - player6.getX();
                    double d39 = aura2.livingEntity.getZ() - player6.getZ();
                    double d40 = MathHelper.wrapDegrees((double)(Math.toDegrees(Math.atan2(d39, d38)) - 90.0));
                    playerInput3 = aura2.fixMovement(player6.input, playerInput3, player6.getYaw(), aura2.movementReference.is("Camera") ? Aura.cameraYaw() : player6.getYaw(), d40);
                }
                return playerInput3;
            }
            return playerInput2;
        }
        return playerInput2;
    }

    public PlayerInput fixMovement(Input input2, PlayerInput playerInput4, float f8, float f9, double d41) {
        if (!this.isEnabled()) {
            return playerInput4;
        }
        if (!this.movementReference.is("Target") && !this.moveFix.is("None")) {
            float f11;
            float f10;
            float f = playerInput4.forward() == playerInput4.backward() ? 0.0f : (f10 = playerInput4.forward() ? 1.0f : -1.0f);
            float f2 = playerInput4.left() == playerInput4.right() ? 0.0f : (f11 = playerInput4.left() ? 1.0f : -1.0f);
            if (f10 == 0.0f && f11 == 0.0f) {
                return playerInput4;
            }
            double d42 = this.moveFix.is("Targeted") && f10 > 0.0f && f11 == 0.0f ? d41 : MathHelper.wrapDegrees((double)Math.toDegrees(Aura.yawDifference(f9, f10, f11)));
            float[] fs = Aura.sinCos(d42, f8);
            dev.horizon.MovementFix.setMove(input2, new Vec2f(fs[1], fs[0]).normalize());
            return new PlayerInput(fs[0] > 0.0f, fs[0] < 0.0f, fs[1] > 0.0f, fs[1] < 0.0f, playerInput4.jump(), playerInput4.sneak(), playerInput4.sprint());
        }
        return playerInput4;
    }

    public static double yawDifference(float f12, float f13, float f14) {
        if (f13 < 0.0f) {
            f12 += 180.0f;
        }
        float f15 = 1.0f;
        if (f13 < 0.0f) {
            f15 = -0.5f;
        }
        if (f13 > 0.0f) {
            f15 = 0.5f;
        }
        if (f14 > 0.0f) {
            f12 -= 90.0f * f15;
        }
        if (f14 < 0.0f) {
            f12 += 90.0f * f15;
        }
        return Math.toRadians(f12);
    }

    public static float[] sinCos(double d43, float f16) {
        float[] fArray;
        double d44 = MathHelper.wrapDegrees((double)(d43 - (double)f16));
        if (d44 >= -22.5 && d44 <= 22.5) {
            return new float[]{1.0f, 0.0f};
        }
        if (d44 > 22.5 && d44 <= 67.5) {
            return new float[]{1.0f, -1.0f};
        }
        if (d44 > 67.5 && d44 <= 112.5) {
            return new float[]{0.0f, -1.0f};
        }
        if (d44 > 112.5 && d44 <= 157.5) {
            return new float[]{-1.0f, -1.0f};
        }
        if (d44 > 157.5 || d44 <= -157.5) {
            return new float[]{-1.0f, 0.0f};
        }
        if (d44 < -22.5 && d44 >= -67.5) {
            return new float[]{1.0f, 1.0f};
        }
        if (d44 < -67.5 && d44 >= -112.5) {
            float[] fArray2 = new float[2];
            fArray2[0] = 0.0f;
            fArray = fArray2;
            fArray2[1] = 1.0f;
        } else {
            float[] fArray3 = new float[2];
            fArray3[0] = -1.0f;
            fArray = fArray3;
            fArray3[1] = 1.0f;
        }
        return fArray;
    }

    public static boolean isActiveStatic() {
        if (aura != null && aura.isEnabled()) {
            Aura aura3 = aura;
            return aura3 != null && aura3.isRuntimeActive() && (Boolean)aura3.shieldUnpress.getValue() != false && Aura.player() != null && (aura3.flag2 || aura3.intValue2 > 0);
        }
        return false;
    }

    public float strafeYaw(float f17, float f18) {
        if (this.isEnabled()) {
            if (!this.isActive()) {
                return f17;
            }
            if (this.isMovingAway()) {
                float f19 = MathHelper.wrapDegrees((float)(Aura.cameraYaw() - f17));
                return Math.abs(f19) > 0.5f ? f17 + f19 * 0.45f : Aura.cameraYaw();
            }
            boolean flag13 = this.auraMode.is("Normal");
            return Aura.angleLerp(f17, f18, flag13 ? 35.0f : 50.0f, flag13 ? 0.25f : 0.3f);
        }
        return f17;
    }

    public static float angleLerp(float f20, float f21, float f22, float f23) {
        float f24 = MathHelper.wrapDegrees((float)(f21 - f20));
        if (Math.abs(f24) <= f22) {
            return f20;
        }
        float f25 = f24 < 0.0f ? f21 + f22 : f21 - f22;
        return f20 + MathHelper.wrapDegrees((float)(f25 - f20)) * f23;
    }

    private boolean isMovingAway() {
        ClientPlayerEntity player7 = Aura.player();
        if (this.movementReference.is("Camera") && this.moveFix.is("Targeted") && player7 != null && player7.input != null && this.livingEntity != null) {
            Vec2f vec2f = player7.input.getMovementInput();
            if (!(vec2f.y <= 0.0f) && !(Math.abs(vec2f.x) > 0.05f)) {
                float f26 = MathHelper.wrapDegrees((float)((float)Math.toDegrees(Math.atan2(this.livingEntity.getZ() - player7.getZ(), this.livingEntity.getX() - player7.getX())) - 90.0f));
                return Math.abs(MathHelper.wrapDegrees((float)(f26 - Aura.cameraYaw()))) <= 15.0f;
            }
            return false;
        }
        return false;
    }

    private static ClientPlayerEntity player() {
        return Aura.getMc().player;
    }

    public static boolean isRunning() {
        if (aura != null && aura.isEnabled()) {
            Aura aura4 = aura;
            return aura4 != null && aura4.isRuntimeActive() && flag;
        }
        return false;
    }

    public static float cameraYaw() {
        MinecraftClient client3 = MinecraftClient.getInstance();
        return Aura.isAuraOwner() ? ViewController.mirrored(ViewController.getYawOffset(), ViewController.getY(), client3.options.getPerspective().isFrontView())[0] : client3.player.getYaw();
    }

    private static boolean isAuraOwner() {
        ViewController.Owner owner = ViewController.getOwner();
        return owner == ViewController.Owner.AURA || owner == ViewController.Owner.MACE || owner == ViewController.Owner.ELYTRA;
    }

    public static float cameraPitch() {
        MinecraftClient client4 = MinecraftClient.getInstance();
        return Aura.isAuraOwner() ? ViewController.mirrored(ViewController.getYawOffset(), ViewController.getY(), client4.options.getPerspective().isFrontView())[1] : client4.player.getPitch();
    }

    public static Vec3d cameraDirection() {
        return RotationMath.directionOf(Aura.cameraYaw(), Aura.cameraPitch());
    }

    public LivingEntity getLivingEntity() {
        if (this.isEnabled()) {
            return this.isRuntimeActive() ? this.livingEntity : null;
        }
        return null;
    }

    public double getFov() {
        return (Double)this.fov.getValue();
    }

    public double effectiveReach() {
        return InteractionCoordinator.effectiveRange(this.attackReach());
    }

    private double attackReach() {
        return Math.max(0.0, this.attackDistance() - (Double)this.reachBuffer.getValue());
    }

    @Override
    public String getStatus() {
        return this.text;
    }

    private void debug(String text12) {
        ClientLog.debug("Aura", text12, new Object[0]);
    }

    public static void applyMovementFix(ClientPlayerEntity player8, String text13) {
        Aura aura5 = aura;
        if (aura5 != null && aura5.isRuntimeActive() && aura5.livingEntity != null && player8 != null) {
            if (text13.equals("jump-before")) {
                if (aura5.intValue3 <= 0) {
                    return;
                }
                --aura5.intValue3;
                aura5.y = player8.age + 16;
            }
            if (player8.age <= aura5.y) {
                PlayerInput playerInput5 = player8.input.playerInput;
                Vec2f vec2f2 = player8.input.getMovementInput();
                Vec3d vec17 = player8.getVelocity();
                RotationAngles rotationAngles8 = Aura.serverRotation(player8);
                GameOptions gameOptions = Aura.getMc().options;
                PlayerInput playerInput6 = new PlayerInput(gameOptions.forwardKey.isPressed(), gameOptions.backKey.isPressed(), gameOptions.leftKey.isPressed(), gameOptions.rightKey.isPressed(), gameOptions.jumpKey.isPressed(), gameOptions.sneakKey.isPressed(), gameOptions.sprintKey.isPressed());
                ClientLog.info("AuraMovement", String.format(Locale.ROOT, "%s tick=%d mode=%s/%s/%s reference=%s target=%d ground=%s sprint=%s sprintReportMatches=%s reset=%s yaw=%.4f sentYaw=%.4f keys=%s physical=%s input=(%.5f,%.5f) pos=(%.6f,%.6f,%.6f) velocity=(%.6f,%.6f,%.6f) fall=%.5f orbit=%s", text13, player8.age, aura5.rotation.getValue(), aura5.moveFix.getValue(), aura5.sprintMode.getValue(), aura5.movementReference.getValue(), aura5.livingEntity.getId(), player8.isOnGround(), player8.isSprinting(), CriticalHitState.isGroundStateSynced(player8.isSprinting()), flag, Float.valueOf(player8.getYaw()), Float.valueOf(rotationAngles8.yaw), playerInput5, playerInput6, Float.valueOf(vec2f2.x), Float.valueOf(vec2f2.y), player8.getX(), player8.getY(), player8.getZ(), vec17.x, vec17.y, vec17.z, player8.fallDistance, TargetStrafe.isOrbiting()), new Object[0]);
            }
        }
    }

    public static PlayerInput stripSprint(PlayerInput playerInput7) {
        return CombatState.withoutMovement(playerInput7);
    }

    private static Runnable wallBypassTask(LivingEntity target) {
        return () -> Aura.lambda$onTick$4(target);
    }

    private static /* synthetic */ void lambda$onTick$4(LivingEntity living3) {
        Aura.lookAtTarget(living3);
    }
}

