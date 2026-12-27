package dev.horizon.modules;

import dev.zenoware.module.BooleanSetting;
import dev.zenoware.module.Category;
import dev.zenoware.module.Module;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.ShulkerBoxBlock;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.chunk.WorldChunk;
import net.minecraft.world.debug.gizmo.GizmoDrawing;
import net.minecraft.world.debug.gizmo.DrawStyle;

/** A coloured box around each chosen storage block, visible through walls, with a tracer from the crosshair. */
public final class StorageEsp extends Module {
    private static StorageEsp instance;

    private record Kind(String name, int color, boolean on) { }

    private static final Kind[] KINDS = {
        new Kind("Chest", 0xFFFFA000, true),
        new Kind("Trapped Chest", 0xFFFF2020, true),
        new Kind("Barrel", 0xFFC8813C, true),
        new Kind("Shulker", 0xFFFF55D0, true),
        new Kind("Ender Chest", 0xFF8A2BFF, true),
        new Kind("Hopper", 0xFF4FE0E0, false),
        new Kind("Dispenser", 0xFF55DD55, false),
        new Kind("Dropper", 0xFFD8E84A, false),
        new Kind("Furnace", 0xFFB0B0B0, false),
        new Kind("Spawner", 0xFF3A7BFF, false)
    };

    private final BooleanSetting[] show = new BooleanSetting[KINDS.length];
    private final BooleanSetting tracers;

    private record Found(Box box, int color) { }

    private List<Found> found = new ArrayList<>();
    private int wait;

    public StorageEsp() {
        super("Storage ESP", "Boxes and tracers for the storage blocks you pick", Category.BASEFINDER, -1);
        instance = this;
        for (int i = 0; i < KINDS.length; i++) {
            show[i] = addSetting(new BooleanSetting(KINDS[i].name(), "Show " + KINDS[i].name(), KINDS[i].on()));
        }
        tracers = addSetting(new BooleanSetting("Tracers", "A line from the crosshair to each block", true));
    }

    @Override
    public void onEnable() {
        wait = 0;
    }

    @Override
    public void onDisable() {
        found = new ArrayList<>();
    }

    /** Looks through the loaded chunks twice a second. */
    @Override
    public void onTick() {
        if (wait-- > 0) return;
        wait = 9;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.world == null) return;
        List<Found> next = new ArrayList<>();
        int radius = mc.options.getClampedViewDistance();
        int centerX = mc.player.getChunkPos().x, centerZ = mc.player.getChunkPos().z;
        for (int cx = centerX - radius; cx <= centerX + radius; cx++) {
            for (int cz = centerZ - radius; cz <= centerZ + radius; cz++) {
                WorldChunk chunk = mc.world.getChunkManager().getWorldChunk(cx, cz);
                if (chunk == null) continue;
                for (BlockEntity be : chunk.getBlockEntities().values()) {
                    BlockState state = be.getCachedState();
                    int kind = kindOf(state);
                    if (kind < 0 || !show[kind].getValue()) continue;
                    BlockPos pos = be.getPos();
                    VoxelShape shape = state.getOutlineShape(mc.world, pos);
                    Box box = shape.isEmpty() ? new Box(pos) : shape.getBoundingBox().offset(pos);
                    next.add(new Found(box, KINDS[kind].color()));
                }
            }
        }
        found = next;
    }

    private static int kindOf(BlockState state) {
        if (state.isOf(Blocks.TRAPPED_CHEST)) return 1;
        if (state.isOf(Blocks.ENDER_CHEST)) return 4;
        // every other chest, copper ones included
        if (state.getBlock() instanceof net.minecraft.block.ChestBlock) return 0;
        if (state.isOf(Blocks.BARREL)) return 2;
        if (state.getBlock() instanceof ShulkerBoxBlock) return 3;
        if (state.isOf(Blocks.HOPPER)) return 5;
        if (state.isOf(Blocks.DISPENSER)) return 6;
        if (state.isOf(Blocks.DROPPER)) return 7;
        if (state.isOf(Blocks.FURNACE) || state.isOf(Blocks.BLAST_FURNACE) || state.isOf(Blocks.SMOKER)) return 8;
        if (state.isOf(Blocks.SPAWNER) || state.isOf(Blocks.TRIAL_SPAWNER)) return 9;
        return -1;
    }

    /** Called inside the frame's gizmo scope. */
    public static void renderWorld() {
        StorageEsp m = instance;
        if (m == null || !m.isRuntimeActive() || m.found.isEmpty()) return;
        Camera camera = MinecraftClient.getInstance().gameRenderer.getCamera();
        // a point just in front of the camera sits under the crosshair
        Vec3d from = camera.getCameraPos().add(Vec3d.fromPolar(camera.getPitch(), camera.getYaw()).multiply(0.3));
        boolean lines = m.tracers.getValue();
        for (Found f : m.found) {
            GizmoDrawing.box(f.box(), DrawStyle.filled(f.color() & 0x00FFFFFF | 0x30000000)).ignoreOcclusion();
            GizmoDrawing.box(f.box(), DrawStyle.stroked(f.color(), 2.0f)).ignoreOcclusion();
            if (lines) GizmoDrawing.line(from, f.box().getCenter(), f.color(), 1.5f).ignoreOcclusion();
        }
    }
}
