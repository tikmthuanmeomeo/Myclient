package dev.horizon.modules;

import dev.zenoware.module.BooleanSetting;
import dev.zenoware.module.Category;
import dev.zenoware.module.Module;
import dev.zenoware.module.NumberSetting;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.block.entity.BarrelBlockEntity;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.block.entity.EnderChestBlockEntity;
import net.minecraft.block.entity.MobSpawnerBlockEntity;
import net.minecraft.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.chunk.WorldChunk;

/** Scans loaded chunks for storage and spawners and reports likely bases in chat. */
public final class BaseFinder extends Module {
    private final NumberSetting radius = addSetting(new NumberSetting("Chunk Radius", "How many chunks around you to scan", 8, 2, 16, 1));
    private final NumberSetting minContainers = addSetting(new NumberSetting("Min Containers", "Containers in one chunk before it counts as a base", 4, 1, 30, 1));
    private final NumberSetting interval = addSetting(new NumberSetting("Interval", "Seconds between scans", 3, 1, 30, 1));
    private final BooleanSetting spawners = addSetting(new BooleanSetting("Spawners", "Report mob spawners", true));
    private final BooleanSetting shulkers = addSetting(new BooleanSetting("Shulkers", "Count shulker boxes as containers", true));
    private final BooleanSetting enderChests = addSetting(new BooleanSetting("Ender Chests", "Count ender chests as containers", false));

    private final Set<Long> reportedChunks = new HashSet<>();
    private final Set<Long> reportedSpawners = new HashSet<>();
    private int ticks;

    public BaseFinder() {
        super("Base Finder", "Finds chunks with lots of chests/barrels and spawners", Category.BASEFINDER, -1);
    }

    @Override
    public void onEnable() {
        reportedChunks.clear();
        reportedSpawners.clear();
        ticks = 0;
        say("Scanning loaded chunks...");
    }

    @Override
    public void onTick() {
        if (mc.world == null || mc.player == null) return;
        if (++ticks < interval.getValue() * 20) return;
        ticks = 0;
        int pcx = ((int) Math.floor(mc.player.getX())) >> 4;
        int pcz = ((int) Math.floor(mc.player.getZ())) >> 4;
        int r = (int) Math.round(radius.getValue());
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                int cx = pcx + dx, cz = pcz + dz;
                WorldChunk chunk = mc.world.getChunkManager().getWorldChunk(cx, cz);
                if (chunk == null) continue;
                int containers = 0;
                BlockPos sample = null;
                for (BlockEntity be : chunk.getBlockEntities().values()) {
                    if (be instanceof MobSpawnerBlockEntity && spawners.getValue()) {
                        long key = be.getPos().asLong();
                        if (reportedSpawners.add(key)) {
                            say("Spawner at " + be.getPos().getX() + " " + be.getPos().getY() + " " + be.getPos().getZ());
                        }
                    } else if (be instanceof ChestBlockEntity || be instanceof BarrelBlockEntity
                        || (shulkers.getValue() && be instanceof ShulkerBoxBlockEntity)
                        || (enderChests.getValue() && be instanceof EnderChestBlockEntity)) {
                        containers++;
                        if (sample == null) sample = be.getPos();
                    }
                }
                if (containers >= minContainers.getValue() && sample != null) {
                    long ck = (((long) cx) << 32) ^ (cz & 0xFFFFFFFFL);
                    if (reportedChunks.add(ck)) {
                        say("Possible base: " + containers + " containers near " + sample.getX() + " " + sample.getY() + " " + sample.getZ());
                    }
                }
            }
        }
    }

    private void say(String msg) {
        if (mc.player != null) mc.player.sendMessage(Text.literal("[Horizon] " + msg), false);
    }
}
