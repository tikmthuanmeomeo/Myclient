package dev.zenoware.module;

import dev.zenoware.ClientLog;
import dev.zenoware.CombatState;
import dev.zenoware.CriticalHitState;
import dev.zenoware.HotbarSwapSession;
import dev.zenoware.InteractionCoordinator;
import dev.zenoware.module.Aura;
import dev.zenoware.module.Module;
import dev.zenoware.module.PlayerRaycast;
import dev.zenoware.module.TickRateMonitor;
import net.minecraft.util.Hand;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Items;
import net.minecraft.util.math.Box;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.MathHelper;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.client.network.ClientPlayerEntity;

public final class AttackController {
    private static final int SMART_JUMP_LEAD_TICKS = 6;
    private static final int SMART_MAX_WAIT_TICKS = 20;
    private static final int SMART_JUMP_COOLDOWN_TICKS = 8;
    private final Module module;
    private final HotbarSwapSession hotbarSwapSession;
    private int intValue;
    private boolean x;
    private long longValue;
    private long longValue2;
    private long longValue3;
    private long longValue4;
    private boolean flag = true;
    private int smartWaitTicks;
    private int smartJumpAge = Integer.MIN_VALUE;
    private String smartStatus = "";

    public AttackController(Module module2) {
        this.module = module2;
        this.hotbarSwapSession = new HotbarSwapSession(module2);
    }

    public void tickSwap(MinecraftClient client2) {
        this.hotbarSwapSession.tick(client2, true);
    }

    public void restoreSlot(MinecraftClient client3) {
        if (this.hotbarSwapSession.isActive()) {
            this.hotbarSwapSession.restore(client3, true);
        }
    }

    public void clearSprintReset(ClientPlayerEntity player2) {
        this.longValue2 = 0L;
        this.smartStatus = "";
        Aura.flag = false;
    }

    public boolean isSprintResetDone(ClientPlayerEntity player3) {
        if (!Aura.flag) {
            return false;
        }
        if (player3 != null && !player3.isOnGround()) {
            if (System.currentTimeMillis() <= this.longValue2) {
                return true;
            }
            this.clearSprintReset(player3);
            return false;
        }
        this.clearSprintReset(player3);
        return false;
    }

    public boolean isSprintReady() {
        return this.isSprintResetDone(MinecraftClient.getInstance().player);
    }

    public boolean attack(ClientPlayerEntity player4, Decision decision) {
        LivingEntity living = decision.target();
        if (player4 != null && living != null && living.isAlive()) {
            Box box2;
            this.prepare(player4, decision.crit(), decision.sprint());
            if (decision.pauseWhileEating() && PlayerRaycast.isBlocking()) {
                this.clearSprintReset(player4);
                return false;
            }
            Box HorizontalFacingBlock = box2 = decision.box() != null ? decision.box().expand((double)living.getTargetingMargin()) : living.getBoundingBox().expand((double)living.getTargetingMargin());
            if (PlayerRaycast.distanceToBox(player4, box2) > decision.range()) {
                this.clearSprintReset(player4);
                return false;
            }
            boolean flag2 = this.canCrit(player4, decision.crit(), decision.predictCrits(), decision.blatant());
            SmartAction smartAction = this.planSmartCrit(player4, decision);
            if (smartAction == SmartAction.WAIT) {
                return false;
            }
            if (smartAction == SmartAction.JUMP) {
                this.smartJumpAge = player4.age;
                if (decision.sprint() != SprintReset.NONE) {
                    this.resetSprint(player4);
                }
                player4.jump();
                return false;
            }
            if (decision.sprint() != SprintReset.NONE && flag2 && !this.isSprintResetDone(player4)) {
                boolean i = player4.isSprinting() || AttackController.isAttackHeld();
                this.resetSprint(player4);
                if (i && decision.sprint() == SprintReset.LEGIT) {
                    return false;
                }
            }
            if (this.isReady(player4, decision.legacy(), decision.tpsSync(), decision.randomize(), decision.blatant(), decision.crit() == CritMode.SMART) && decision.entityHit()) {
                if (!decision.legacy() && living.hurtTime > 3) {
                    return false;
                }
                boolean i2 = decision.ignoreWalls() && !decision.raycastWalls();
                if (!PlayerRaycast.canHit(player4, box2, decision.yaw(), decision.pitch(), decision.range(), i2)) {
                    if (!flag2 && !this.isSprintResetDone(player4)) {
                        this.clearSprintReset(player4);
                    }
                    return false;
                }
                if (decision.autoJump() && decision.crit() != CritMode.NONE && decision.crit() != CritMode.SMART && AttackController.isGrounded(player4)) {
                    player4.jump();
                    return false;
                }
                if (!AttackController.shouldWaitForCrit(player4, decision.crit())) {
                    if (!flag2 && !this.isSprintResetDone(player4)) {
                        this.clearSprintReset(player4);
                    }
                    return false;
                }
                if (!player4.isGliding() && !CriticalHitState.isGroundStateSynced(player4.isSprinting())) {
                    if (!this.x) {
                        ClientLog.debug("Aura", "Attack deferred: waiting for vanilla sprint report; localSprint=" + player4.isSprinting(), new Object[0]);
                    }
                    this.x = true;
                    return false;
                }
                this.x = false;
                boolean flag3 = InteractionCoordinator.attackOwned(this.module, (Entity)living, () -> {
                    if (decision.beforeAttack() != null) {
                        decision.beforeAttack().run();
                    }
                    this.shieldBreak(player4, living, decision.shieldBreaker());
                });
                if (!flag3) {
                    return false;
                }
                this.longValue3 = 0L;
                if (decision.legacy()) {
                    this.scheduleNext(decision.minCps(), decision.maxCps(), decision.tpsSync(), decision.blatant());
                }
                Aura.flag = false;
                this.longValue2 = 0L;
                return true;
            }
            if (!flag2 && !this.isSprintResetDone(player4)) {
                this.clearSprintReset(player4);
            }
            return false;
        }
        this.clearSprintReset(player4);
        return false;
    }

    private void shieldBreak(ClientPlayerEntity player5, LivingEntity living2, boolean flag4) {
        int i3;
        PlayerEntity player6;
        MinecraftClient client4 = MinecraftClient.getInstance();
        if (flag4 && !this.hotbarSwapSession.isActive() && living2 instanceof PlayerEntity && CombatState.isShielding((LivingEntity)(player6 = (PlayerEntity)living2), player5) && !CombatState.isRecentTarget((LivingEntity)player6) && (i3 = CombatState.shieldBreakSlot(player5)) >= 0 && this.hotbarSwapSession.swapTo(player5, i3)) {
            CombatState.onHit((LivingEntity)player6);
            ClientLog.debug("Aura", "Shield Breaker: hit " + player6.getId() + " with hotbar slot " + (i3 + 1), new Object[0]);
        }
        Aura.applyMovementFix(player5, "attack-before");
        client4.interactionManager.attackEntity((PlayerEntity)player5, (Entity)living2);
        Aura.applyMovementFix(player5, "attack-after");
        player5.swingHand(Hand.MAIN_HAND);
        this.flag = false;
        ++this.intValue;
    }

    public void reset() {
        this.flag = true;
        this.longValue3 = 0L;
        this.smartWaitTicks = 0;
        this.smartJumpAge = Integer.MIN_VALUE;
    }

    public boolean isReady(ClientPlayerEntity player7, boolean flag5, boolean flag6, boolean flag7, boolean flag8, boolean smart) {
        float f;
        if (player7 == null) {
            return false;
        }
        if (flag5) {
            return System.nanoTime() >= this.longValue;
        }
        if (smart && !flag8) {
            if (AttackController.ticksUntilFullyCharged(player7) > 0) {
                this.longValue3 = 0L;
                return false;
            }
            this.longValue3 = 0L;
            return true;
        }
        boolean flag9 = PlayerRaycast.isUnderCobweb();
        boolean i4 = PlayerRaycast.canCrit(player7) || flag9 && !player7.isOnGround();
        float f2 = f = !flag8 && !i4 ? AttackController.jitter(flag6, flag7, flag8) : 0.96f;
        if (player7.getAttackCooldownProgress(0.5f) < f) {
            this.longValue3 = 0L;
            return false;
        }
        if (!(flag8 || this.flag || i4)) {
            if (this.longValue3 == 0L) {
                this.longValue3 = System.nanoTime();
                this.longValue4 = (long)((5.0 + Math.random() * 15.0) * 1000000.0);
            }
            return System.nanoTime() - this.longValue3 >= this.longValue4;
        }
        this.longValue3 = 0L;
        return true;
    }

    public float chargeProgress(ClientPlayerEntity player8, boolean flag10, boolean flag11, boolean flag12, boolean flag13) {
        if (flag10) {
            return Math.max(0.0f, (float)(this.longValue - System.nanoTime()) / 5.0E7f);
        }
        if (player8 == null) {
            return Float.POSITIVE_INFINITY;
        }
        double d = player8.getAttributeValue(EntityAttributes.ATTACK_SPEED);
        if (d <= 0.0) {
            return Float.POSITIVE_INFINITY;
        }
        float f2 = (float)(20.0 / d);
        return Math.max(0.0f, (AttackController.jitter(flag11, flag12, flag13) - player8.getAttackCooldownProgress(0.5f)) * f2);
    }

    private void resetSprint(ClientPlayerEntity player9) {
        this.longValue2 = System.currentTimeMillis() + 1200L;
        Aura.flag = true;
        AttackController.stopSprinting(player9);
    }

    private void prepare(ClientPlayerEntity player10, CritMode critMode, SprintReset sprintReset) {
        if (sprintReset == SprintReset.NONE || critMode == CritMode.NONE || player10.getMainHandStack().isOf(Items.MACE)) {
            this.clearSprintReset(player10);
        } else if (this.isSprintResetDone(player10)) {
            AttackController.stopSprinting(player10);
        }
    }

    private static void stopSprinting(ClientPlayerEntity player11) {
        if (player11 != null) {
            player11.setSprinting(false);
        }
    }

    private static boolean isAttackHeld() {
        MinecraftClient client5 = MinecraftClient.getInstance();
        return client5.options != null && client5.options.sprintKey.isPressed();
    }

    private static float tickScale() {
        return MathHelper.clamp((float)(20.0f / TickRateMonitor.tps()), (float)1.0f, (float)3.0f);
    }

    private static float jitter(boolean flag14, boolean flag15, boolean flag16) {
        if (flag16) {
            return 1.0f;
        }
        float f3 = 1.0f;
        if (flag15) {
            f3 = 0.97f + (float)(Math.random() * (double)0.03f);
        }
        return Math.min(f3, 1.0f);
    }

    private void scheduleNext(float f4, float f5, boolean flag17, boolean flag18) {
        float f6 = Math.max(1.0f, Math.min(f4, f5));
        float f7 = Math.max(f6, Math.max(f4, f5));
        float f8 = flag18 ? f7 : f6 + (float)(Math.random() * (double)(f7 - f6));
        long l = (long)(1.0E9f / f8);
        if (flag17) {
            l = Math.max(50000000L, (long)((float)l * AttackController.tickScale()));
        }
        this.longValue = System.nanoTime() + l;
    }

    private static boolean shouldWaitForCrit(ClientPlayerEntity player12, CritMode critMode2) {
        if (!player12.getMainHandStack().isOf(Items.MACE) && critMode2 == CritMode.SMART) {
            return true;
        }
        if (!player12.getMainHandStack().isOf(Items.MACE) && critMode2 != CritMode.NONE && PlayerRaycast.isMovementRestricted(player12)) {
            boolean flag19 = PlayerRaycast.canCrit(player12);
            if (critMode2 == CritMode.ALWAYS) {
                return flag19;
            }
            if (flag19) {
                return true;
            }
            if (!player12.isOnGround()) {
                return false;
            }
            MinecraftClient client6 = MinecraftClient.getInstance();
            return client6.options == null || !client6.options.jumpKey.isPressed();
        }
        return true;
    }

    private SmartAction planSmartCrit(ClientPlayerEntity player, Decision decision) {
        if (decision.crit() != CritMode.SMART || player.getMainHandStack().isOf(Items.MACE) || !PlayerRaycast.isMovementRestricted(player)) {
            this.smartWaitTicks = 0;
            this.smartStatus = "";
            return SmartAction.CONTINUE;
        }
        if (PlayerRaycast.canCrit(player)) {
            this.smartWaitTicks = 0;
            this.smartStatus = "Smart Crit: falling";
            return SmartAction.CONTINUE;
        }
        if (player.isOnGround()) {
            int i;
            this.smartWaitTicks = 0;
            if (player.isSprinting() && decision.sprint() == SprintReset.NONE) {
                this.smartStatus = "";
                return SmartAction.CONTINUE;
            }
            if (this.smartJumpAge != Integer.MIN_VALUE && player.age - this.smartJumpAge < 8) {
                this.smartStatus = "";
                return SmartAction.CONTINUE;
            }
            if (!AttackController.canJumpForCrit(player)) {
                this.smartStatus = "";
                return SmartAction.CONTINUE;
            }
            int n = i = decision.legacy() ? 0 : AttackController.ticksUntilFullyCharged(player);
            if (i >= 0 && i <= 6) {
                this.smartStatus = i > 0 ? "Smart Crit: jump (" + i + "t charge)" : "Smart Crit: jump";
                return SmartAction.JUMP;
            }
            this.smartStatus = "";
            return SmartAction.CONTINUE;
        }
        if (player.isSprinting() && decision.sprint() == SprintReset.NONE) {
            this.smartWaitTicks = 0;
            this.smartStatus = "";
            return SmartAction.CONTINUE;
        }
        if (++this.smartWaitTicks > 20) {
            this.smartWaitTicks = 0;
            this.smartStatus = "";
            return SmartAction.CONTINUE;
        }
        this.smartStatus = "Smart Crit: falling window";
        return SmartAction.WAIT;
    }

    public String getSmartStatus() {
        return this.smartStatus;
    }

    public static int ticksUntilFullyCharged(ClientPlayerEntity player) {
        if (player == null) {
            return -1;
        }
        double d = player.getAttributeValue(EntityAttributes.ATTACK_SPEED);
        if (d <= 0.0) {
            return -1;
        }
        float f = player.getAttackCooldownProgress(0.0f);
        return f >= 1.0f ? 0 : Math.max(0, (int)Math.ceil((1.0 - (double)f) / (d / 20.0) - 0.5 - 1.0E-6));
    }

    private static boolean canJumpForCrit(ClientPlayerEntity player) {
        if (player.isSneaking() || player.isClimbing() || player.isTouchingWater() || player.isInLava() || player.getAbilities().flying || player.isGliding() || player.hasVehicle() || player.isUsingItem()) {
            return false;
        }
        Box box = player.getBoundingBox().offset(0.0, 0.08, 0.0).contract(0.001);
        return !player.getEntityWorld().getBlockCollisions((Entity)player, box).iterator().hasNext();
    }

    private boolean canCrit(ClientPlayerEntity player13, CritMode critMode3, boolean flag20, boolean flag21) {
        if (critMode3 == CritMode.NONE || player13.getMainHandStack().isOf(Items.MACE)) {
            return false;
        }
        if (AttackController.isMovementRestricted(player13)) {
            return false;
        }
        if (Aura.flag && !player13.isOnGround()) {
            return true;
        }
        if (!player13.isOnGround() && player13.fallDistance > 0.0) {
            return true;
        }
        if (!flag20) {
            return !player13.isOnGround() && player13.getVelocity().y < 0.0;
        }
        int i5 = AttackController.airTicks(player13);
        return i5 >= 0 && i5 <= (flag21 ? 1 : 2);
    }

    private static int airTicks(ClientPlayerEntity player14) {
        if (PlayerRaycast.canCrit(player14)) {
            return 0;
        }
        double d2 = player14.getVelocity().y;
        if (player14.isOnGround()) {
            MinecraftClient client7 = MinecraftClient.getInstance();
            if (client7.options == null || !client7.options.jumpKey.isPressed()) {
                return -1;
            }
            d2 = 0.42;
        }
        double d3 = player14.fallDistance;
        for (int i6 = 1; i6 <= 8; ++i6) {
            if (!((d2 = (d2 - 0.08) * 0.98) < 0.0) || !((d3 += -d2) > 0.0)) continue;
            return i6;
        }
        return -1;
    }

    private static boolean isMovementRestricted(ClientPlayerEntity player15) {
        return player15.isClimbing() || player15.isTouchingWater() || player15.isInLava() || player15.hasVehicle() || player15.getAbilities().flying || player15.isGliding() || player15.hasStatusEffect(StatusEffects.BLINDNESS) || player15.hasStatusEffect(StatusEffects.LEVITATION) || player15.hasStatusEffect(StatusEffects.SLOW_FALLING);
    }

    private static boolean isGrounded(ClientPlayerEntity player16) {
        return player16.isOnGround() && !player16.isClimbing() && !player16.isTouchingWater() && !player16.isInLava() && !player16.hasVehicle() && !player16.getAbilities().flying;
    }

    public int getHitCount() {
        return this.intValue;
    }

    public void tick() {
        this.intValue = 0;
        this.flag = true;
        this.longValue = 0L;
        this.x = false;
        this.longValue2 = 0L;
        this.smartWaitTicks = 0;
        this.smartJumpAge = Integer.MIN_VALUE;
        this.smartStatus = "";
        Aura.flag = false;
    }

    public record Decision(LivingEntity target, Box box, float yaw, float pitch, double range, boolean ignoreWalls, CritMode crit, SprintReset sprint, boolean shieldBreaker, boolean pauseWhileEating, boolean raycastWalls, boolean entityHit, boolean autoJump, boolean predictCrits, Runnable beforeAttack, boolean legacy, boolean tpsSync, boolean randomize, boolean blatant, float minCps, float maxCps) {
    }

    public static enum CritMode {
        NONE,
        SMART,
        ADAPTIVE,
        ALWAYS;

    }

    public static enum SprintReset {
        LEGIT,
        KEEP,
        NONE;

    }

    public static enum SmartAction {
        CONTINUE,
        WAIT,
        JUMP;

    }
}

