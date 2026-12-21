package dev.zenoware.module;

import net.minecraft.network.packet.s2c.play.EntitySpawnS2CPacket;
import net.minecraft.network.packet.s2c.play.EntityStatusS2CPacket;

/** What the shared rotation / interaction code needs from whichever crystal module is running. */
public interface CrystalDriver {
    void tick();

    boolean isRendering();

    float headYaw(float yaw);

    void onEntityStatus(EntityStatusS2CPacket packet);

    /** Called right after the client has added a spawned entity to the world. */
    default void onEntitySpawn(EntitySpawnS2CPacket packet) {
    }
}
