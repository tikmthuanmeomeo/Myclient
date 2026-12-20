package dev.zenoware;

import dev.zenoware.AttackReadiness;
import dev.zenoware.BlockPlacementController;
import dev.zenoware.CombatState;
import dev.zenoware.CriticalHitState;
import dev.zenoware.HitboxAim;
import dev.zenoware.RayBoxMath;
import dev.zenoware.ViewController;
import dev.zenoware.module.AnchorTap;
import dev.zenoware.module.AutoCrystal;
import dev.zenoware.module.CrystalDriver;
import dev.zenoware.module.Criticals;
import dev.zenoware.module.Module;
import dev.zenoware.module.RodSwap;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.util.Hand;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.client.MinecraftClient;
import net.minecraft.world.RaycastContext;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.client.network.ClientPlayerEntity;
public final class InteractionCoordinator {
    private static final List<QueuedAction> QUEUED_ACTIONS = new ArrayList<QueuedAction>();
    private static boolean flag;
    private static boolean flag2;
    private static final List<PendingInteraction> PENDING_INTERACTIONS;
    private static PendingInteraction pendingInteraction;
    private static int intValue;
    private static long longValue;
    private static final Set<Integer> y;
    private static String text;
    private static boolean flag3;

    public static void submit(Module module2, Runnable task, BooleanSupplier condition) {
        QUEUED_ACTIONS.add(new QueuedAction(module2, task, condition));
    }

    public static boolean isTurnOf(Module module3) {
        InteractionCoordinator.syncTick();
        return InteractionCoordinator.mayAct(module3) && (text == null || text.equals(module3.getName()));
    }

    public static boolean runOwned(Module module4, Runnable task2, BooleanSupplier condition2) {
        InteractionCoordinator.syncTick();
        if (module4 != null && module4.isRuntimeActive() && InteractionCoordinator.canAct() && condition2.getAsBoolean() && pendingInteraction == null && !flag && y.isEmpty() && (text == null || text.equals(module4.getName()))) {
            text = module4.getName();
            flag = true;
            flag2 = true;
            try {
                task2.run();
            }
            finally {
                flag2 = false;
            }
            return true;
        }
        return false;
    }

    public static boolean canAttack(Module module5, Entity entity2, double d) {
        InteractionCoordinator.syncTick();
        if (module5 != null && entity2 != null && module5.isRuntimeActive() && pendingInteraction == null && !flag && InteractionCoordinator.isEligible(module5.getName(), entity2) && InteractionCoordinator.isTurnOf(entity2, d)) {
            MinecraftClient client2 = MinecraftClient.getInstance();
            PendingInteraction pendingInteraction2 = new PendingInteraction(module5, entity2, d, false, () -> true, 1);
            InteractionCoordinator.executePending(pendingInteraction2);
            return CombatState.isInWorld(client2.player);
        }
        return false;
    }

    public static boolean attackOwned(Module module6, Entity entity3, Runnable task3) {
        InteractionCoordinator.syncTick();
        if (module6 != null && entity3 != null && module6.isRuntimeActive() && InteractionCoordinator.mayAct(module6) && pendingInteraction == null && !flag && InteractionCoordinator.isEligibleFor(module6.getName(), entity3)) {
            flag3 = true;
            try {
                task3.run();
            }
            finally {
                flag3 = false;
            }
            return true;
        }
        return false;
    }

    public static boolean attackNow(Module module7, Entity entity4, Runnable task4) {
        InteractionCoordinator.syncTick();
        if (module7 != null && entity4 != null && module7.isRuntimeActive() && InteractionCoordinator.mayAct(module7) && y.contains(entity4.getId())) {
            flag3 = true;
            try {
                task4.run();
            }
            finally {
                flag3 = false;
            }
            return true;
        }
        return false;
    }

    public static boolean isBusy() {
        return flag3 || flag2;
    }

    public static boolean isManualTurn() {
        if (!InteractionCoordinator.canAct()) {
            return false;
        }
        InteractionCoordinator.syncTick();
        if (flag2) {
            return true;
        }
        if (AnchorTap.isHoldingUse()) {
            return false;
        }
        if (pendingInteraction != null || text != null && !text.equals("Manual")) {
            return false;
        }
        flag = true;
        text = "Manual";
        return true;
    }

    public static boolean canInteractNow() {
        return InteractionCoordinator.isPlayerAlive() && MinecraftClient.getInstance().currentScreen == null;
    }

    private static boolean isPlayerAlive() {
        MinecraftClient client3 = MinecraftClient.getInstance();
        return client3.player != null && client3.world != null && client3.interactionManager != null && client3.player.isAlive() && !client3.player.isSpectator();
    }

    /** True with no screen open, or with a screen open while some active module opted in to acting through screens. */
    public static boolean screenInteractionsAllowed() {
        if (MinecraftClient.getInstance().currentScreen == null) return true;
        for (Module m : Zenoware.getInstance().getModuleManager().all()) {
            if (m.isRuntimeActive() && m.allowsScreenInteractions()) return true;
        }
        return false;
    }

    public static boolean canAct() {
        return InteractionCoordinator.canInteractNow() && !ViewController.isFreecam();
    }

    public static boolean mayAct(Module module8) {
        return InteractionCoordinator.isInteractionAllowed(module8) && !ViewController.isFreecam();
    }

    public static boolean isInteractionAllowed(Module module9) {
        return InteractionCoordinator.isPlayerAlive() && InteractionCoordinator.isScreenAllowed(MinecraftClient.getInstance().currentScreen != null, module9);
    }

    public static boolean isScreenAllowed(boolean flag4, Module module10) {
        return !flag4 || module10 != null && module10.isRuntimeActive() && module10.allowsScreenInteractions();
    }

    public static boolean isAttacking() {
        return !PENDING_INTERACTIONS.isEmpty() || !QUEUED_ACTIONS.isEmpty() || pendingInteraction != null;
    }

    public static void cancel() {
        PENDING_INTERACTIONS.clear();
        QUEUED_ACTIONS.clear();
        InteractionCoordinator.syncTick();
    }

    private static void syncTick() {
        ClientWorld world2 = MinecraftClient.getInstance().world;
        if (world2 != null) {
            InteractionCoordinator.resetTick(world2.getTime());
        }
    }

    private static void resetTick(long l) {
        if (longValue != l) {
            longValue = l;
            y.clear();
            text = null;
            flag = false;
        }
    }

    public static void reset() {
        CriticalHitState.reset();
        BlockPlacementController.reset();
        PENDING_INTERACTIONS.clear();
        QUEUED_ACTIONS.clear();
        flag = false;
        flag2 = false;
        pendingInteraction = null;
        y.clear();
        text = null;
        longValue = Long.MIN_VALUE;
        flag3 = false;
    }

    public static void cancel(Module module11) {
        PENDING_INTERACTIONS.removeIf(arg -> arg.source == module11);
        QUEUED_ACTIONS.removeIf(arg -> arg.source == module11);
        if (pendingInteraction != null && InteractionCoordinator.pendingInteraction.source == module11) {
            pendingInteraction = null;
        }
    }

    public static void queueAttackOnce(Module module12, Entity entity5, double d2, boolean flag5, BooleanSupplier condition3) {
        InteractionCoordinator.queueAttack(module12, entity5, d2, flag5, condition3, 1);
    }

    public static void queueAttack(Module module13, Entity entity6, double d3, boolean flag6, BooleanSupplier condition4, int i) {
        PENDING_INTERACTIONS.add(new PendingInteraction(module13, entity6, d3, flag6, condition4, i));
    }

    public static void queueAimedAttack(Module module14, Entity entity7, double d4, BooleanSupplier condition5, Supplier<float[]> supplier, Runnable task5) {
        PENDING_INTERACTIONS.add(new PendingInteraction(module14, entity7, d4, false, condition5, 1, supplier, task5, arg2 -> {}));
    }

    public static double distanceTo(Entity entity8) {
        return RayBoxMath.distanceTo(MinecraftClient.getInstance().player.getEyePos(), entity8.getBoundingBox());
    }

    public static boolean isTurnOf(Entity entity9, double d5) {
        ClientPlayerEntity player2 = MinecraftClient.getInstance().player;
        return player2 != null && InteractionCoordinator.canReach(entity9, d5, player2.getRotationVector());
    }

    public static void queueAttackFull(Module module15, Entity entity10, double d6, boolean flag7, BooleanSupplier condition6, int i2, Runnable task6, Consumer<String> consumer) {
        PENDING_INTERACTIONS.add(new PendingInteraction(module15, entity10, d6, flag7, condition6, i2, null, task6, consumer));
    }

    public static boolean isCooldownReady() {
        return MinecraftClient.getInstance().player != null && MinecraftClient.getInstance().player.getAttackCooldownProgress(0.0f) >= 1.0f;
    }

    public static double effectiveRange(double d7) {
        ClientPlayerEntity player3 = MinecraftClient.getInstance().player;
        return player3 == null ? 0.0 : Math.max(0.0, Math.min(d7, player3.getEntityInteractionRange()));
    }

    public static boolean canReach(Entity entity11, double d8, Vec3d vec) {
        return InteractionCoordinator.blockReason(entity11, d8, vec) == null;
    }

    public static String blockReason(Entity entity12, double d9, Vec3d vec2) {
        if (!InteractionCoordinator.canAct() || entity12 == null) {
            return "interaction ownership";
        }
        if (RodSwap.isActive()) {
            return "temporary rod selection";
        }
        MinecraftClient client4 = MinecraftClient.getInstance();
        if (entity12 != client4.player && entity12.getEntityWorld() == client4.world && entity12.isAlive() && !entity12.isRemoved() && !entity12.isSpectator() && entity12.canHit()) {
            double d10 = InteractionCoordinator.effectiveRange(d9);
            Vec3d vec3 = client4.player.getEyePos();
            if (InteractionCoordinator.distanceTo(entity12) > d10 + 1.0E-7) {
                return "range";
            }
            Optional<Vec3d> optional = RayBoxMath.hitPoint(vec3, vec2, entity12.getBoundingBox(), d10);
            if (optional.isEmpty()) {
                return "alignment";
            }
            return InteractionCoordinator.isObstructed(entity12, vec3, optional.get(), InteractionCoordinator.obstacles(entity12, vec3)) ? null : "obstruction";
        }
        return "target invalid";
    }

    private static List<Entity> obstacles(Entity entity13, Vec3d vec4) {
        MinecraftClient client5 = MinecraftClient.getInstance();
        return client5.world.getOtherEntities((Entity)client5.player, entity13.getBoundingBox().union(new Box(vec4, vec4)).expand(1.0));
    }

    private static boolean isObstructed(Entity entity14, Vec3d vec5, Vec3d vec6, List<Entity> list) {
        MinecraftClient client6 = MinecraftClient.getInstance();
        BlockHitResult blockHitResult = client6.world.raycast(new RaycastContext(vec5, vec6, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, (Entity)client6.player));
        if (blockHitResult.getType() != HitResult.Type.MISS && vec5.squaredDistanceTo(blockHitResult.getPos()) + 1.0E-7 < vec5.squaredDistanceTo(vec6)) {
            return false;
        }
        for (Entity entity15 : list) {
            if (entity15 == entity14 || !entity15.canHit() || entity15.isSpectator() || !RayBoxMath.intersects(vec5, vec6, entity15.getBoundingBox())) continue;
            return false;
        }
        return true;
    }

    public static BlockHitResult rayHitBlock(BlockPos pos, double d11) {
        return !InteractionCoordinator.canAct() ? null : InteractionCoordinator.rayHitBlockFrom(pos, d11, MinecraftClient.getInstance().player.getRotationVector());
    }

    public static BlockHitResult rayHitBlockFrom(BlockPos pos2, double d12, Vec3d vec7) {
        Vec3d vec9;
        if (!InteractionCoordinator.canAct()) {
            return null;
        }
        MinecraftClient client7 = MinecraftClient.getInstance();
        double d13 = Math.max(0.0, Math.min(d12, client7.player.getBlockInteractionRange()));
        Vec3d vec8 = client7.player.getEyePos();
        BlockHitResult blockHitResult2 = client7.world.raycast(new RaycastContext(vec8, vec9 = vec8.add(vec7.normalize().multiply(d13)), RaycastContext.ShapeType.OUTLINE, RaycastContext.FluidHandling.NONE, (Entity)client7.player));
        if (blockHitResult2.getType() == HitResult.Type.BLOCK && blockHitResult2.getBlockPos().equals((Object)pos2)) {
            for (Entity entity16 : client7.world.getOtherEntities((Entity)client7.player, new Box(vec8, vec9).expand(1.0))) {
                if (!entity16.canHit() || entity16.isSpectator() || !RayBoxMath.intersects(vec8, blockHitResult2.getPos(), entity16.getBoundingBox())) continue;
                return null;
            }
            return blockHitResult2;
        }
        return null;
    }

    public static Optional<Vec3d> aimPoint(Entity entity17, double d14, Vec3d vec10, Vec3d vec11) {
        if (InteractionCoordinator.canAct() && entity17 != null && !(InteractionCoordinator.distanceTo(entity17) > d14 + 1.0E-7)) {
            Vec3d vec12 = MinecraftClient.getInstance().player.getEyePos();
            List<Entity> list2 = InteractionCoordinator.obstacles(entity17, vec12);
            return HitboxAim.visiblePoint(entity17.getBoundingBox(), vec12, vec10, vec11, arg3 -> {
                Optional<Vec3d> optional2 = RayBoxMath.hitPoint(vec12, arg3.subtract(vec12), entity17.getBoundingBox(), d14);
                return optional2.isPresent() && InteractionCoordinator.isObstructed(entity17, vec12, optional2.get(), list2);
            });
        }
        return Optional.empty();
    }

    public static int priorityOf(String text2) {
        return switch (text2) {
            case "Aura" -> 4;
            case "AutoCart" -> 5;
            case "AutoCrystal", "AutoCrystal V2" -> 6;
            case "Auto MLG" -> 7;
            case "Auto Pearl Catch" -> 8;
            case "Wind Charge Hop" -> 8;
            case "TriggerBot" -> 2;
            case "AutoClicker" -> 1;
            case "Scaffold" -> 1;
            case "Auto Drain" -> 1;
            case "Rod Swap" -> 0;
            default -> 5;
        };
    }

    private static Vec3d lookVector(PendingInteraction pendingInteraction3) {
        if (pendingInteraction3.aim != null) {
            float[] fs = pendingInteraction3.aim.get();
            return Vec3d.fromPolar((float)fs[1], (float)fs[0]);
        }
        return MinecraftClient.getInstance().player.getRotationVector();
    }

    public static void tick() {
        InteractionCoordinator.syncTick();
        if (InteractionCoordinator.canAct()) {
            CrystalDriver crystalDriver = AutoCrystal.driver();
            if (crystalDriver != null) {
                crystalDriver.tick();
            }
            BlockPlacementController.tick();
        }
    }

    private static boolean validatePending(PendingInteraction pendingInteraction4) {
        String obj = null;
        obj = (pendingInteraction4.source == null || pendingInteraction4.source.isRuntimeActive()) && pendingInteraction4.valid.getAsBoolean() ? (pendingInteraction4.cooldown && !InteractionCoordinator.isCooldownReady() ? "cooldown" : InteractionCoordinator.blockReason(pendingInteraction4.target, pendingInteraction4.range, InteractionCoordinator.lookVector(pendingInteraction4))) : "intent expired / item use";
        if (obj != null) {
            pendingInteraction4.rejected.accept(obj);
        }
        return obj == null;
    }

    public static void process() {
        InteractionCoordinator.syncTick();
        if (InteractionCoordinator.isPlayerAlive() && !ViewController.isFreecam()) {
            if (!InteractionCoordinator.screenInteractionsAllowed()) {
                PENDING_INTERACTIONS.clear();
                pendingInteraction = null;
                BlockPlacementController.reset();
            }
            MinecraftClient client8 = MinecraftClient.getInstance();
            PENDING_INTERACTIONS.sort(Comparator.comparingInt((PendingInteraction arg4) -> InteractionCoordinator.priorityOf(arg4.source.getName())).reversed());
            if (pendingInteraction != null) {
                boolean i3 = !QUEUED_ACTIONS.stream().anyMatch(arg4 -> arg4.source.isRuntimeActive() && arg4.valid.getAsBoolean() && InteractionCoordinator.priorityOf(arg4.source.getName()) > InteractionCoordinator.priorityOf(InteractionCoordinator.ownerName(pendingInteraction))) && InteractionCoordinator.validatePending(pendingInteraction) && Criticals.isActive() && (client8.player.age == intValue || !client8.player.isOnGround()) && PENDING_INTERACTIONS.stream().noneMatch(arg4 -> InteractionCoordinator.validatePending(arg4) && InteractionCoordinator.priorityOf(InteractionCoordinator.ownerName(arg4)) > InteractionCoordinator.priorityOf(InteractionCoordinator.ownerName(pendingInteraction)));
                switch (AttackReadiness.evaluate(client8.player.age - intValue, i3, Criticals.isAirborne())) {
                    case CANCEL: {
                        InteractionCoordinator.pendingInteraction.rejected.accept("critical delay cancelled");
                        pendingInteraction = null;
                        break;
                    }
                    case READY: {
                        InteractionCoordinator.executePending(pendingInteraction);
                        pendingInteraction = null;
                        break;
                    }
                    case WAIT: {
                        PENDING_INTERACTIONS.clear();
                        QUEUED_ACTIONS.clear();
                        return;
                    }
                }
            }
            QUEUED_ACTIONS.sort(Comparator.comparingInt((QueuedAction arg4) -> InteractionCoordinator.priorityOf(arg4.source.getName())).reversed());
            for (PendingInteraction pendingInteraction5 : List.copyOf(PENDING_INTERACTIONS)) {
                if (QUEUED_ACTIONS.stream().anyMatch(arg5 -> arg5.source.isRuntimeActive() && arg5.valid.getAsBoolean() && InteractionCoordinator.priorityOf(arg5.source.getName()) > InteractionCoordinator.priorityOf(InteractionCoordinator.ownerName(pendingInteraction5)))) {
                    pendingInteraction5.rejected.accept("interaction ownership");
                    continue;
                }
                if (!InteractionCoordinator.isEligible(InteractionCoordinator.ownerName(pendingInteraction5), pendingInteraction5.target) || y.size() >= pendingInteraction5.limit) {
                    pendingInteraction5.rejected.accept("interaction ownership");
                    continue;
                }
                if (!InteractionCoordinator.validatePending(pendingInteraction5)) continue;
                if (InteractionCoordinator.checkCritical(pendingInteraction5)) break;
                InteractionCoordinator.executePending(pendingInteraction5);
            }
            PENDING_INTERACTIONS.clear();
            if (pendingInteraction == null && !flag) {
                for (QueuedAction queuedAction : List.copyOf(QUEUED_ACTIONS)) {
                    if (!InteractionCoordinator.mayAct(queuedAction.source) || !queuedAction.source.isRuntimeActive() || !queuedAction.valid.getAsBoolean() || text != null && !text.equals(queuedAction.source.getName())) continue;
                    text = queuedAction.source.getName();
                    flag = true;
                    flag2 = true;
                    try {
                        queuedAction.action.run();
                        break;
                    }
                    finally {
                        flag2 = false;
                    }
                }
            }
            QUEUED_ACTIONS.clear();
        } else {
            InteractionCoordinator.reset();
        }
    }

    private static String ownerName(PendingInteraction pendingInteraction6) {
        return pendingInteraction6.source == null ? "Manual" : pendingInteraction6.source.getName();
    }

    private static boolean checkCritical(PendingInteraction pendingInteraction7) {
        if (pendingInteraction7.target instanceof LivingEntity && Criticals.isCritReady()) {
            pendingInteraction7.rejected.accept("critical delay");
            pendingInteraction = pendingInteraction7;
            intValue = MinecraftClient.getInstance().player.age;
            return true;
        }
        return false;
    }

    /*
     * WARNING - Removed try catching itself - possible behaviour change.
     */
    private static void executePending(PendingInteraction pendingInteraction8) {
        if (InteractionCoordinator.validatePending(pendingInteraction8) && y.size() < pendingInteraction8.limit && InteractionCoordinator.isEligibleFor(InteractionCoordinator.ownerName(pendingInteraction8), pendingInteraction8.target)) {
            MinecraftClient client9 = MinecraftClient.getInstance();
            boolean i4 = pendingInteraction8.aim != null;
            flag3 = true;
            try {
                if (i4) {
                    float[] fs2 = pendingInteraction8.aim.get();
                    client9.player.networkHandler.sendPacket((Packet)new PlayerMoveC2SPacket.LookAndOnGround(fs2[0], fs2[1], client9.player.isOnGround(), client9.player.horizontalCollision));
                }
                client9.interactionManager.attackEntity((PlayerEntity)client9.player, pendingInteraction8.target);
                client9.player.swingHand(Hand.MAIN_HAND);
                pendingInteraction8.completed.run();
            }
            finally {
                flag3 = false;
                if (i4) {
                    client9.player.networkHandler.sendPacket((Packet)new PlayerMoveC2SPacket.LookAndOnGround(client9.player.getYaw(), client9.player.getPitch(), client9.player.isOnGround(), client9.player.horizontalCollision));
                }
            }
        }
    }

    private static boolean isEligible(String text3, Entity entity18) {
        return (text == null || text.equals(text3)) && !y.contains(entity18.getId());
    }

    private static boolean isEligibleFor(String text4, Entity entity19) {
        if (!InteractionCoordinator.isEligible(text4, entity19)) {
            return false;
        }
        text = text4;
        y.add(entity19.getId());
        return true;
    }

    public static boolean manualAttack(Entity entity20) {
        if (!flag3) {
            RodSwap.onSwordInput();
        }
        if (flag3) {
            return true;
        }
        if (!InteractionCoordinator.isTurnOf(entity20, Double.MAX_VALUE)) {
            return false;
        }
        InteractionCoordinator.syncTick();
        if (pendingInteraction != null) {
            return false;
        }
        MinecraftClient client10 = MinecraftClient.getInstance();
        PendingInteraction pendingInteraction9 = new PendingInteraction(null, entity20, client10.player.getEntityInteractionRange(), true, () -> {
            EntityHitResult entityHitResult;
            HitResult patt0$temp;
            return client10.options.attackKey.isPressed() && (patt0$temp = client10.crosshairTarget) instanceof EntityHitResult && (entityHitResult = (EntityHitResult)patt0$temp).getEntity() == entity20;
        }, 1);
        return InteractionCoordinator.isEligible("Manual", entity20) && !InteractionCoordinator.checkCritical(pendingInteraction9) ? InteractionCoordinator.isEligibleFor("Manual", entity20) : false;
    }

    public static boolean hasPending() {
        return pendingInteraction != null;
    }

    public static boolean isAttackingNow() {
        return flag3;
    }

    private InteractionCoordinator() {
    }

    static {
        PENDING_INTERACTIONS = new ArrayList<PendingInteraction>();
        longValue = Long.MIN_VALUE;
        y = new HashSet<Integer>();
    }

    private record QueuedAction(Module source, Runnable action, BooleanSupplier valid) {
    }

    private record PendingInteraction(Module source, Entity target, double range, boolean cooldown, BooleanSupplier valid, int limit, Supplier<float[]> aim, Runnable completed, Consumer<String> rejected) {
        PendingInteraction(Module module16, Entity entity21, double d15, boolean flag8, BooleanSupplier condition7, int i5) {
            this(module16, entity21, d15, flag8, condition7, i5, null, () -> {}, arg6 -> {});
        }
    }
}

