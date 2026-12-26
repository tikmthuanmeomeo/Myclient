package dev.zenoware.module;

import net.minecraft.network.packet.s2c.play.EntitySpawnS2CPacket;
import net.minecraft.network.packet.s2c.play.EntityStatusS2CPacket;

/** What the framework needs from whichever Auto Crystal is running. */
public interface CrystalDriver {
    void tick();

    boolean isRendering();

    float headYaw(float yaw);

    void onEntityStatus(EntityStatusS2CPacket packet);

    default void onEntitySpawn(EntitySpawnS2CPacket packet) {
    }
}
