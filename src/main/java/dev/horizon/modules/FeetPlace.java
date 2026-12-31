package dev.horizon.modules;

import dev.zenoware.module.BooleanSetting;
import dev.zenoware.module.Category;
import dev.zenoware.module.Module;
import dev.zenoware.module.NumberSetting;
import net.minecraft.block.BlockState;
import net.minecraft.block.ShapeContext;
import dev.zenoware.ViewController;
import net.minecraft.client.render.DrawStyle;
import net.minecraft.world.debug.gizmo.GizmoDrawing;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Places blocks around your feet, replacing grass and other replaceable blocks. */
public final class FeetPlace extends Module {
    private static final Item[] PREFERRED = {Items.OBSIDIAN, Items.CRYING_OBSIDIAN, Items.NETHERITE_BLOCK, Items.ENDER_CHEST, Items.RESPAWN_ANCHOR};

    private final BooleanSetting air = addSetting(new BooleanSetting("Air", "Place in mid-air, without a block to click on", false));
    private final NumberSetting bpt = addSetting(new NumberSetting("BPT", "Blocks per tick", 2.0, 1.0, 8.0, 1.0));
    private final NumberSetting delay = addSetting(new NumberSetting("Delay", "Ticks to wait between placing rounds", 0.0, 0.0, 20.0, 1.0));
    private final BooleanSetting rotate = addSetting(new BooleanSetting("Rotate", "Turn your head to each block (seen in F5, the camera stays)", true));
    private final BooleanSetting render = addSetting(new BooleanSetting("Render", "Show where blocks go", true));
    private final NumberSetting hue = addSetting(new NumberSetting("Color", "Colour of the boxes (position on the colour wheel)", 270.0, 0.0, 360.0, 5.0));
    private final NumberSetting opacity = addSetting(new NumberSetting("Fill", "How solid the boxes are, %", 25.0, 0.0, 80.0, 5.0));
    private static FeetPlace instance;
    private List<BlockPos> shown = new ArrayList<>();
    private int wait, holding;

    public FeetPlace() {
        super("FeetPlace", "Puts blocks around your feet", Category.COMBAT, -1);
        instance = this;
        hue.visibleWhen(render::getValue);
        opacity.visibleWhen(render::getValue);
    }

    @Override
    public void onEnable() {
        wait = 0;
    }

    @Override
    public void onDisable() {
        shown = new ArrayList<>();
        release();
    }

    private void release() {
        holding = 0;
        if (ViewController.getOwner() == ViewController.Owner.AUTOTRAP) ViewController.tick(ViewController.Owner.AUTOTRAP);
    }

    @Override
    public void onTick() {
        MinecraftClient mc = MinecraftClient.getInstance();
        ClientPlayerEntity p = mc.player;
        if (p == null || mc.world == null || mc.interactionManager == null || mc.currentScreen != null || p.isSpectator()) return;
        shown = targets(mc, p);
        if (holding > 0 && --holding == 0) release();
        if (wait > 0) {
            wait--;
            return;
        }
        PlayerInventory inv = p.getInventory();
        int slot = blockSlot(inv);
        if (slot < 0) return;
        int old = inv.getSelectedSlot();
        BlockState state = ((BlockItem) inv.getStack(slot).getItem()).getBlock().getDefaultState();
        int left = bpt.getValue().intValue();
        boolean placed = false;
        for (BlockPos pos : shown) {
            if (left <= 0) break;
            if (!free(mc, pos, state)) continue;
            BlockHitResult hit = support(mc, pos);
            if (hit == null) {
                if (air.getValue()) {
                    hit = new BlockHitResult(Vec3d.ofCenter(pos), Direction.UP, pos, false);
                } else {
                    // nothing to click on: build the block underneath first
                    BlockPos under = pos.down();
                    if (!free(mc, under, state) || (hit = support(mc, under)) == null) continue;
                }
            }
            inv.setSelectedSlot(slot);
            if (rotate.getValue()) look(p, hit.getPos());
            if (mc.interactionManager.interactBlock(p, Hand.MAIN_HAND, hit).isAccepted()) {
                p.swingHand(Hand.MAIN_HAND);
                placed = true;
            }
            left--;
        }
        inv.setSelectedSlot(old);
        if (placed) wait = delay.getValue().intValue();
    }

    /** The cells next to every block the player's feet touch. */
    private static List<BlockPos> targets(MinecraftClient mc, ClientPlayerEntity p) {
        Box box = p.getBoundingBox();
        int y = MathHelper.floor(box.minY + 0.2);
        Set<BlockPos> own = new LinkedHashSet<>();
        for (int x = MathHelper.floor(box.minX + 1.0e-4); x <= MathHelper.floor(box.maxX - 1.0e-4); x++) {
            for (int z = MathHelper.floor(box.minZ + 1.0e-4); z <= MathHelper.floor(box.maxZ - 1.0e-4); z++) own.add(new BlockPos(x, y, z));
        }
        Set<BlockPos> out = new LinkedHashSet<>();
        for (BlockPos c : own) {
            for (Direction d : Direction.Type.HORIZONTAL) {
                BlockPos n = c.offset(d);
                if (!own.contains(n)) out.add(n);
            }
        }
        return new ArrayList<>(out);
    }

    private static boolean free(MinecraftClient mc, BlockPos pos, BlockState state) {
        return mc.world.getBlockState(pos).isReplaceable() && mc.world.canPlace(state, pos, ShapeContext.absent());
    }

    /** A click on a solid neighbour that puts a block into pos, or null. */
    private static BlockHitResult support(MinecraftClient mc, BlockPos pos) {
        // grass and similar are replaced by clicking them directly
        BlockState here = mc.world.getBlockState(pos);
        if (!here.isAir() && here.isReplaceable() && here.getFluidState().isEmpty()) {
            return new BlockHitResult(Vec3d.ofCenter(pos), Direction.UP, pos, false);
        }
        for (Direction d : Direction.values()) {
            BlockPos n = pos.offset(d);
            BlockState s = mc.world.getBlockState(n);
            if (s.isReplaceable() || s.isOf(Blocks.WATER) || s.isOf(Blocks.LAVA)) continue;
            Direction side = d.getOpposite();
            Vec3d at = Vec3d.ofCenter(n).add(side.getOffsetX() * 0.5, side.getOffsetY() * 0.5, side.getOffsetZ() * 0.5);
            return new BlockHitResult(at, side, n, false);
        }
        return null;
    }

    private static int blockSlot(PlayerInventory inv) {
        for (Item item : PREFERRED) {
            for (int i = 0; i < 9; i++) if (inv.getStack(i).isOf(item)) return i;
        }
        for (int i = 0; i < 9; i++) {
            ItemStack s = inv.getStack(i);
            if (s.getItem() instanceof BlockItem b && b.getBlock().getDefaultState().isOpaqueFullCube()) return i;
        }
        return -1;
    }

    /** Turns the head only: the camera stays where the mouse left it. */
    private void look(ClientPlayerEntity p, Vec3d at) {
        Vec3d d = at.subtract(p.getEyePos());
        float yaw = (float) Math.toDegrees(Math.atan2(d.z, d.x)) - 90.0f;
        float pitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z)));
        ViewController.acquire(ViewController.Owner.AUTOTRAP);
        if (ViewController.getOwner() == ViewController.Owner.AUTOTRAP) {
            p.setYaw(yaw);
            p.setPitch(pitch);
            p.setHeadYaw(yaw);
            holding = 6;
        }
        p.networkHandler.sendPacket(new PlayerMoveC2SPacket.LookAndOnGround(yaw, pitch, p.isOnGround(), p.horizontalCollision));
    }

    /** Called inside the frame's gizmo scope. */
    public static void renderWorld() {
        FeetPlace m = instance;
        if (m == null || !m.isRuntimeActive() || !m.render.getValue()) return;
        int rgb = java.awt.Color.HSBtoRGB(m.hue.getValue().floatValue() / 360f, 0.75f, 1f) & 0xFFFFFF;
        int fill = Math.round(m.opacity.getValue().floatValue() * 2.55f);
        for (BlockPos pos : m.shown) {
            if (fill > 0) GizmoDrawing.box(new Box(pos), DrawStyle.filled(fill << 24 | rgb)).ignoreOcclusion();
            GizmoDrawing.box(new Box(pos), DrawStyle.stroked(0xFF000000 | rgb, 2.0f)).ignoreOcclusion();
        }
    }
}
