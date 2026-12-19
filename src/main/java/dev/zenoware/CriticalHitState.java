package dev.zenoware;

import dev.zenoware.InputUtil;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Vec3d;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.network.packet.c2s.play.ClientCommandC2SPacket;
import net.minecraft.client.MinecraftClient;

public final class CriticalHitState {
    private static double doubleValue;
    private static double x;
    private static boolean flag;
    private static boolean flag2;
    private static boolean flag3;
    private static float floatValue;
    private static float floatValue2;
    private static boolean z;

    public static synchronized void onPacket(Packet<?> packet2) {
        if (packet2 instanceof PlayerMoveC2SPacket) {
            PlayerMoveC2SPacket playerMoveC2SPacket = (PlayerMoveC2SPacket)packet2;
            if (playerMoveC2SPacket.changesLook()) {
                floatValue = playerMoveC2SPacket.getYaw(floatValue);
                floatValue2 = playerMoveC2SPacket.getPitch(floatValue2);
                z = true;
            }
            double d = playerMoveC2SPacket.getY(doubleValue);
            if (playerMoveC2SPacket.isOnGround()) {
                x = 0.0;
            } else if (playerMoveC2SPacket.changesPosition() && flag) {
                double d2 = doubleValue - d;
                double d3 = x = d2 < 0.0 ? 0.0 : x + d2;
            }
            if (playerMoveC2SPacket.changesPosition()) {
                doubleValue = d;
                flag = true;
            }
            flag2 = playerMoveC2SPacket.isOnGround();
        } else if (packet2 instanceof ClientCommandC2SPacket) {
            ClientCommandC2SPacket clientCommandC2SPacket = (ClientCommandC2SPacket)packet2;
            if (clientCommandC2SPacket.getMode() == ClientCommandC2SPacket.Mode.START_SPRINTING) {
                flag3 = true;
            } else if (clientCommandC2SPacket.getMode() == ClientCommandC2SPacket.Mode.STOP_SPRINTING) {
                flag3 = false;
            }
        }
    }

    public static synchronized void reset() {
        flag = false;
        x = 0.0;
        doubleValue = 0.0;
        flag2 = true;
        flag3 = false;
        z = false;
    }

    public static synchronized boolean isGroundStateSynced(boolean flag4) {
        return flag3 == flag4;
    }

    public static synchronized Vec3d lookVector(Vec3d vec) {
        return z ? Vec3d.fromPolar((float)floatValue2, (float)floatValue) : vec;
    }

    public static boolean shouldSpoof(PlayerEntity player2, Entity entity2) {
        if (!CriticalHitState.isStrictCritReady(player2, entity2)) {
            return false;
        }
        MinecraftClient client2 = MinecraftClient.getInstance();
        return client2.getServer() != null && InputUtil.isModuleActive("NoFall") ? false : CriticalHitState.isCriticalNow(player2.getY(), player2.getVelocity().y, player2.getAttackCooldownProgress(0.0f));
    }

    public static boolean isCritReady(PlayerEntity player3, Entity entity3) {
        return player3 != null && CriticalHitState.canCritLenient(player3.getVelocity().y, player3.getAttackCooldownProgress(1.0f), player3.isOnGround(), player3.isClimbing(), player3.isTouchingWater() || player3.isInLava(), player3.hasBlindnessEffect(), player3.hasVehicle(), player3.getAbilities().flying || player3.isGliding(), entity3 instanceof LivingEntity);
    }

    public static boolean canCritLenient(double d3, float f, boolean flag5, boolean flag6, boolean flag7, boolean flag8, boolean flag9, boolean flag10, boolean flag11) {
        return d3 < 0.0 && f >= 1.0f && !flag5 && !flag6 && !flag7 && !flag8 && !flag9 && !flag10 && flag11;
    }

    public static synchronized boolean isCriticalNow(double d4, double d5, float f2) {
        return CriticalHitState.isCritical(flag, doubleValue, x, flag2, flag3, d4, d5, f2);
    }

    public static boolean isCritical(boolean flag12, double d6, double d7, boolean flag13, boolean flag14, double d8, double d9, float f3) {
        return flag12 && !flag13 && !flag14 && d7 > 0.0 && Math.abs(d8 - d6) <= 2.0E-4 && d9 < 0.0 && f3 >= 1.0f;
    }

    public static boolean isStrictCritReady(PlayerEntity player4, Entity entity4) {
        return player4 != null && CriticalHitState.canCritStrict(player4.fallDistance, player4.getAttackCooldownProgress(0.5f), player4.isOnGround(), player4.isClimbing(), player4.isTouchingWater(), player4.hasBlindnessEffect(), player4.hasVehicle(), player4.isSprinting(), entity4 instanceof LivingEntity);
    }

    public static boolean canCritStrict(double d10, float f4, boolean flag15, boolean flag16, boolean flag17, boolean flag18, boolean flag19, boolean flag20, boolean flag21) {
        return f4 > 0.9f && d10 > 0.0 && !flag15 && !flag16 && !flag17 && !flag18 && !flag19 && !flag20 && flag21;
    }

    private CriticalHitState() {
    }

    static {
        flag2 = true;
    }
}

