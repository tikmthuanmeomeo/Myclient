package dev.horizon.modules;

import dev.zenoware.module.BooleanSetting;
import dev.zenoware.module.Category;
import dev.zenoware.module.Module;
import java.util.ArrayList;
import java.util.List;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import net.minecraft.block.BlockState;
import net.minecraft.block.ChestBlock;
import net.minecraft.block.enums.ChestType;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.block.Blocks;
import net.minecraft.block.ShulkerBoxBlock;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.chunk.WorldChunk;
import net.minecraft.world.debug.gizmo.GizmoDrawing;
import net.minecraft.client.render.DrawStyle;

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
    // the matrices the world was drawn with in the current frame
    private static final Matrix4f VIEW = new Matrix4f(), PROJECTION = new Matrix4f();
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
        // one entry per block position, a double chest counting once
        java.util.Set<BlockPos> seen = new java.util.HashSet<>();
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
                    if (!seen.add(pos)) continue;
                    Box box = boxOf(mc, state, pos);
                    BlockPos other = otherHalf(mc, state, pos);
                    if (other != null) {
                        seen.add(other);
                        box = box.union(boxOf(mc, mc.world.getBlockState(other), other));
                    }
                    next.add(new Found(box, KINDS[kind].color()));
                }
            }
        }
        found = next;
    }

    private static Box boxOf(MinecraftClient mc, BlockState state, BlockPos pos) {
        VoxelShape shape = state.getOutlineShape(mc.world, pos);
        return shape.isEmpty() ? new Box(pos) : shape.getBoundingBox().offset(pos);
    }

    /** The second block of a double chest, or null. */
    private static BlockPos otherHalf(MinecraftClient mc, BlockState state, BlockPos pos) {
        if (!(state.getBlock() instanceof ChestBlock) || state.get(ChestBlock.CHEST_TYPE) == ChestType.SINGLE) return null;
        BlockPos other = pos.offset(ChestBlock.getFacing(state));
        BlockState partner = mc.world.getBlockState(other);
        return partner.isOf(state.getBlock()) && partner.get(ChestBlock.CHEST_TYPE) != ChestType.SINGLE ? other : null;
    }

    private static int kindOf(BlockState state) {
        if (state.isOf(Blocks.TRAPPED_CHEST)) return 1;
        if (state.isOf(Blocks.ENDER_CHEST)) return 4;
        // every other chest, copper ones included
        if (state.getBlock() instanceof ChestBlock) return 0;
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
        for (Found f : m.found) {
            GizmoDrawing.box(f.box(), DrawStyle.filled(f.color() & 0x00FFFFFF | 0x30000000)).ignoreOcclusion();
            GizmoDrawing.box(f.box(), DrawStyle.stroked(f.color(), 2.0f)).ignoreOcclusion();
        }
    }

    /** Keeps the matrices of the frame being drawn, so the tracers match it exactly. */
    public static void capture(Matrix4f view, Matrix4f projection) {
        VIEW.set(view);
        PROJECTION.set(projection);
    }

    /** Screen position (real pixels) of a world point in this frame, or null when it is behind the camera. */
    static float[] project(Vec3d point) {
        MinecraftClient mc = MinecraftClient.getInstance();
        Vec3d to = point.subtract(mc.gameRenderer.getCamera().getCameraPos());
        Vector4f clip = new Matrix4f(PROJECTION).mul(VIEW).transform(new Vector4f((float) to.x, (float) to.y, (float) to.z, 1f));
        if (clip.w <= 0.05f) return null;
        float cx = mc.getWindow().getFramebufferWidth() / 2f, cy = mc.getWindow().getFramebufferHeight() / 2f;
        return new float[]{cx + clip.x / clip.w * cx, cy - clip.y / clip.w * cy, clip.w};
    }

    /** Draws the tracers on the HUD: it is drawn after the world, from this frame's camera, so it cannot lag. */
    public static void renderTracers(DrawContext ctx) {
        StorageEsp m = instance;
        if (m == null || !m.isRuntimeActive() || !m.tracers.getValue() || m.found.isEmpty()) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        Vec3d camera = mc.gameRenderer.getCamera().getCameraPos();
        Matrix4f transform = new Matrix4f(PROJECTION).mul(VIEW);
        // work in real screen pixels
        float scale = (float) mc.getWindow().getScaleFactor();
        float centerX = mc.getWindow().getFramebufferWidth() / 2f, centerY = mc.getWindow().getFramebufferHeight() / 2f;
        float longest = (float) Math.hypot(centerX, centerY);
        Vector4f clip = new Vector4f();
        for (Found f : m.found) {
            Vec3d to = f.box().getCenter().subtract(camera);
            transform.transform(clip.set((float) to.x, (float) to.y, (float) to.z, 1f));
            float dx, dy;
            if (clip.w > 0.05f) {
                dx = clip.x / clip.w * centerX;
                dy = -clip.y / clip.w * centerY;
            } else {
                // behind the camera: run off the screen towards the side it is on
                dx = clip.x;
                dy = -clip.y;
                if (Math.abs(dx) + Math.abs(dy) < 1.0e-4f) dy = 1f;
                float far = longest / (float) Math.hypot(dx, dy);
                dx *= far;
                dy *= far;
            }
            int length = (int) Math.min(longest * 1.5f, (float) Math.hypot(dx, dy));
            ctx.getMatrices().pushMatrix();
            ctx.getMatrices().scale(1f / scale, 1f / scale);
            ctx.getMatrices().translate(centerX, centerY);
            ctx.getMatrices().rotate((float) Math.atan2(dy, dx));
            ctx.fill(0, -1, length, 1, f.color());
            ctx.getMatrices().popMatrix();
        }
    }
}
