package dev.horizon.modules;

import dev.zenoware.ViewController;
import dev.zenoware.module.BooleanSetting;
import dev.zenoware.module.Category;
import dev.zenoware.module.ModeSetting;
import dev.zenoware.module.Module;
import dev.zenoware.module.NumberSetting;
import dev.zenoware.module.Setting;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.ShapeContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.PlayerInteractEntityC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.network.packet.s2c.play.EntitySpawnS2CPacket;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/** Surrounds your feet with blocks, following Zio's FeetPlace (without its firework support). */
public final class FeetPlace extends Module {
    private static FeetPlace instance;

    private final NumberSetting delay = addSetting(new NumberSetting("Delay ms", "Time between placing rounds", 50.0, 0.0, 250.0, 5.0));
    private final NumberSetting bpt = addSetting(new NumberSetting("Blocks Per Tick", "Blocks in one round", 8.0, 1.0, 9.0, 1.0));
    private final BooleanSetting airPlace = addSetting(new BooleanSetting("AirPlace", "Place without a block to click on", false));
    private final BooleanSetting rotate = addSetting(new BooleanSetting("Rotate", "Turn your head to each block (seen in F5, the camera stays)", true));
    private final BooleanSetting attack = addSetting(new BooleanSetting("Attack", "Break end crystals that are in the way", true));
    private final ModeSetting sequential = addSetting(new ModeSetting("Sequential", "Place again the moment a block is broken. Strong: every time, Normal: once a tick", "None", "None", "Normal", "Strong"));
    private final BooleanSetting center = addSetting(new BooleanSetting("Center", "Step to the middle of the block first", true));
    private final BooleanSetting flatten = addSetting(new BooleanSetting("Flatten", "Also fill the block under your feet", true));
    private final BooleanSetting cover = addSetting(new BooleanSetting("Cover", "Also place above your head", false));
    private final BooleanSetting smartFace = addSetting(new BooleanSetting("SmartFace", "Build two high after several crystals next to you", false));
    private final ModeSetting blockIgnore = addSetting(new ModeSetting("BlockIgnore", "Leave your mining spot or enemies' surroundings open", "None", "None", "Mining", "Enemy", "Both"));
    private final BooleanSetting onlyObby = addSetting(new BooleanSetting("OnlyObby", "Use obsidian only", false));
    private final BooleanSetting instant = addSetting(new BooleanSetting("Instant", "Hit a blocking crystal and place as soon as it appears", false));
    private final BooleanSetting autoDisable = addSetting(new BooleanSetting("AutoDisable", "Turn off once everything is placed", false));
    private final BooleanSetting jumpDisable = addSetting(new BooleanSetting("JumpDisable", "Turn off when you jump or go up", true));
    private final BooleanSetting teleportDisable = addSetting(new BooleanSetting("TeleportDisable", "Turn off after a pearl or chorus fruit", true));
    private final BooleanSetting render = addSetting(new BooleanSetting("Render", "3D boxes where blocks go", true));
    private final Box3D boxes = new Box3D(new Box3D.Adder() {
        @Override public <T extends Setting<?>> T add(T setting) {
            T added = addSetting(setting);
            added.visibleWhen(render::getValue);
            return added;
        }
    }, 0x403C8CFF, 0xFF6FB4FF);

    private static final int SURROUND_REACH = 24;
    private long lastRound;
    private int holding, nearbyCrystals;
    private boolean centered, sequentialDone;
    private Vec3d lastPos;
    private double baseY;

    public FeetPlace() {
        super("FeetPlace", "Surrounds your feet with blocks", Category.COMBAT, -1);
        instance = this;
    }

    @Override
    public void onEnable() {
        ClientPlayerEntity p = MinecraftClient.getInstance().player;
        lastRound = 0;
        nearbyCrystals = 0;
        centered = false;
        lastPos = p == null ? null : p.getEntityPos();
        baseY = p == null ? 0 : p.getY();
    }

    @Override
    public void onDisable() {
        boxes.clear();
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
        if (p == null || mc.world == null || mc.interactionManager == null || p.isSpectator() || !p.isAlive()) return;
        sequentialDone = false;
        if (holding > 0 && --holding == 0) release();
        Vec3d now = p.getEntityPos();
        if (teleportDisable.getValue() && lastPos != null && now.squaredDistanceTo(lastPos) > 9.0) {
            toggle();
            return;
        }
        lastPos = now;
        if (jumpDisable.getValue() && now.y > baseY + 0.5) {
            toggle();
            return;
        }
        baseY = Math.min(baseY, now.y);
        if (mc.currentScreen != null) return;
        if (center.getValue() && !centered && p.isOnGround() && !p.hasVehicle()) centered = centerPlayer(p);
        round(false);
    }

    /** Moves at most a walking step towards the middle of the block when the feet touch more than one. */
    private static boolean centerPlayer(ClientPlayerEntity p) {
        if (ownCells(p).size() <= 1) return true;
        Vec3d at = p.getEntityPos();
        Vec3d middle = new Vec3d(Math.floor(at.x) + 0.5, at.y, Math.floor(at.z) + 0.5);
        Vec3d step = middle.subtract(at);
        double max = 0.25;
        if (step.length() > max) step = step.multiply(max / step.length());
        p.setPosition(at.add(step));
        return step.length() <= 0.01;
    }

    private static Set<BlockPos> ownCells(LivingEntity e) {
        Box box = e.getBoundingBox();
        int y = MathHelper.floor(box.minY + 0.2);
        Set<BlockPos> own = new LinkedHashSet<>();
        for (int x = MathHelper.floor(box.minX + 1.0e-4); x <= MathHelper.floor(box.maxX - 1.0e-4); x++) {
            for (int z = MathHelper.floor(box.minZ + 1.0e-4); z <= MathHelper.floor(box.maxZ - 1.0e-4); z++) own.add(new BlockPos(x, y, z));
        }
        return own;
    }

    /** Every cell that should hold a block, in placing order. */
    private List<BlockPos> targets(MinecraftClient mc, ClientPlayerEntity p) {
        Set<BlockPos> out = new LinkedHashSet<>();
        int y = MathHelper.floor(p.getY() + 0.2);
        collect(mc, p, new BlockPos(MathHelper.floor(p.getX()), y, MathHelper.floor(p.getZ())), y, new HashSet<>(), out);
        String ignore = blockIgnore.getValue();
        if (ignore.equals("Mining") || ignore.equals("Both")) out.remove(SpeedMine.miningPos());
        if (ignore.equals("Enemy") || ignore.equals("Both")) {
            for (PlayerEntity other : mc.world.getPlayers()) {
                if (other == p || !other.isAlive() || other.distanceTo(p) > 4f) continue;
                for (BlockPos c : ownCells(other)) for (Direction d : Direction.Type.HORIZONTAL) out.remove(c.offset(d));
            }
        }
        List<BlockPos> list = new ArrayList<>(out);
        float yaw = p.getYaw();
        list.sort((a, b) -> Float.compare(cost(p, a, yaw), cost(p, b, yaw)));
        return list;
    }

    private static float cost(ClientPlayerEntity p, BlockPos pos, float yaw) {
        Vec3d d = Vec3d.ofCenter(pos).subtract(p.getEyePos());
        float to = (float) Math.toDegrees(Math.atan2(d.z, d.x)) - 90f;
        return Math.abs(MathHelper.wrapDegrees(to - yaw)) + pos.getY() * 0.001f;
    }

    private void collect(MinecraftClient mc, ClientPlayerEntity p, BlockPos anchor, int feetY, Set<BlockPos> visited, Set<BlockPos> out) {
        if (!visited.add(anchor) || visited.size() > SURROUND_REACH) return;
        List<BlockPos> around = new ArrayList<>();
        for (Direction d : Direction.Type.HORIZONTAL) around.add(anchor.offset(d));
        if (smartFace.getValue() && nearbyCrystals > 3) for (Direction d : Direction.Type.HORIZONTAL) around.add(anchor.offset(d).up());
        if (flatten.getValue() && p.isOnGround()) around.add(anchor.down());
        if (cover.getValue()) around.add(anchor.up((int) Math.ceil(p.getHeight())));
        for (BlockPos pos : around) {
            BlockState state = mc.world.getBlockState(pos);
            boolean occupied = !state.isReplaceable();
            Box cell = new Box(pos);
            if (occupied && !p.getBoundingBox().intersects(cell)) continue;
            // something stands there (you, or someone next to you): wall in that cell too
            boolean blocked = !mc.world.getEntitiesByClass(LivingEntity.class, cell, e -> e.isAlive()).isEmpty();
            if (blocked && pos.getY() == feetY && !visited.contains(pos)) {
                collect(mc, p, pos, feetY, visited, out);
                continue;
            }
            if (occupied) continue;
            if (!airPlace.getValue() && support(mc, pos) == null) {
                BlockPos under = pos.down();
                if (mc.world.getBlockState(under).isReplaceable() && support(mc, under) != null) out.add(under);
            }
            out.add(pos);
        }
    }

    /** A click on a solid neighbour that puts a block into pos, or null. */
    private static BlockHitResult support(MinecraftClient mc, BlockPos pos) {
        BlockState here = mc.world.getBlockState(pos);
        if (!here.isAir() && here.isReplaceable() && here.getFluidState().isEmpty()) return new BlockHitResult(Vec3d.ofCenter(pos), Direction.UP, pos, false);
        for (Direction d : Direction.values()) {
            BlockPos n = pos.offset(d);
            BlockState s = mc.world.getBlockState(n);
            if (s.isReplaceable() || !s.getFluidState().isEmpty()) continue;
            Direction side = d.getOpposite();
            Vec3d at = Vec3d.ofCenter(n).add(side.getOffsetX() * 0.5, side.getOffsetY() * 0.5, side.getOffsetZ() * 0.5);
            return new BlockHitResult(at, side, n, false);
        }
        return null;
    }

    private int blockSlot(PlayerInventory inv) {
        for (int i = 0; i < 9; i++) if (inv.getStack(i).isOf(Items.OBSIDIAN)) return i;
        if (onlyObby.getValue()) return -1;
        for (int i = 0; i < 9; i++) {
            ItemStack s = inv.getStack(i);
            if (s.isOf(Items.CRYING_OBSIDIAN) || s.isOf(Items.ENDER_CHEST) || s.isOf(Items.NETHERITE_BLOCK)) return i;
        }
        for (int i = 0; i < 9; i++) {
            if (inv.getStack(i).getItem() instanceof BlockItem b && b.getBlock().getDefaultState().isOpaqueFullCube()) return i;
        }
        return -1;
    }

    private void round(boolean now) {
        MinecraftClient mc = MinecraftClient.getInstance();
        ClientPlayerEntity p = mc.player;
        List<BlockPos> targets = targets(mc, p);
        boxes.show(targets);
        if (autoDisable.getValue() && targets.isEmpty()) {
            toggle();
            return;
        }
        long time = System.currentTimeMillis();
        if (!now && time - lastRound < delay.getValue()) return;
        PlayerInventory inv = p.getInventory();
        int slot = blockSlot(inv);
        if (slot < 0 || targets.isEmpty()) return;
        int old = inv.getSelectedSlot();
        BlockState state = ((BlockItem) inv.getStack(slot).getItem()).getBlock().getDefaultState();
        int left = bpt.getValue().intValue();
        boolean acted = false;
        for (BlockPos pos : targets) {
            if (left <= 0) break;
            Box cell = new Box(pos);
            List<EndCrystalEntity> crystals = mc.world.getEntitiesByClass(EndCrystalEntity.class, cell, Entity::isAlive);
            if (!crystals.isEmpty()) {
                if (!attack.getValue()) continue;
                hit(mc, p, crystals.get(0));
            }
            BlockState current = mc.world.getBlockState(pos);
            // tall grass and the like: break it first
            if (current.isReplaceable() && !current.isAir() && current.getHardness(mc.world, pos) == 0f && current.getFluidState().isEmpty()) {
                mc.interactionManager.attackBlock(pos, Direction.UP);
            }
            if (!crystals.isEmpty() ? false : !mc.world.canPlace(state, pos, ShapeContext.absent())) continue;
            BlockHitResult click = support(mc, pos);
            if (click == null) {
                if (!airPlace.getValue()) continue;
                click = new BlockHitResult(Vec3d.ofCenter(pos), Direction.UP, pos, false);
            }
            inv.setSelectedSlot(slot);
            if (rotate.getValue()) look(p, click.getPos());
            if (mc.interactionManager.interactBlock(p, Hand.MAIN_HAND, click).isAccepted()) {
                p.swingHand(Hand.MAIN_HAND);
                acted = true;
            }
            left--;
        }
        inv.setSelectedSlot(old);
        if (acted) {
            lastRound = time;
            sequentialDone = true;
        }
    }

    private void hit(MinecraftClient mc, ClientPlayerEntity p, Entity crystal) {
        if (p.getEyePos().squaredDistanceTo(crystal.getEntityPos()) > 36.0) return;
        if (rotate.getValue()) look(p, crystal.getBoundingBox().getCenter());
        p.networkHandler.sendPacket(PlayerInteractEntityC2SPacket.attack(crystal, p.isSneaking()));
        p.swingHand(Hand.MAIN_HAND);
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

    private static boolean ready() {
        MinecraftClient mc = MinecraftClient.getInstance();
        return instance != null && instance.isRuntimeActive() && mc.player != null && mc.world != null
            && mc.interactionManager != null && mc.currentScreen == null && mc.isOnThread();
    }

    /** A block changed on the server. */
    public static void onBlockChanged(BlockPos pos) {
        if (!ready() || instance.sequential.is("None") || instance.sequential.is("Normal") && instance.sequentialDone) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (pos.getSquaredDistance(mc.player.getBlockPos()) <= 9 && mc.world.getBlockState(pos).isReplaceable()) instance.round(true);
    }

    /** Something spawned: used for Instant and SmartFace. */
    public static void onSpawn(EntitySpawnS2CPacket packet) {
        if (!ready() || packet.getEntityType() != EntityType.END_CRYSTAL) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        BlockPos at = BlockPos.ofFloored(packet.getX(), packet.getY(), packet.getZ());
        if (at.getSquaredDistance(mc.player.getBlockPos()) > 9) return;
        instance.nearbyCrystals++;
        if (instance.instant.getValue()) instance.round(true);
    }

    /** Called inside the frame's gizmo scope. */
    public static void renderWorld() {
        if (instance != null && instance.isRuntimeActive() && instance.render.getValue()) instance.boxes.render();
    }
}
