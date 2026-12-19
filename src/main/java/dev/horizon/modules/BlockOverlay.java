package dev.horizon.modules;

import dev.horizon.Theme;
import dev.horizon.mixin.InteractionManagerAccessor;
import dev.zenoware.module.BooleanSetting;
import dev.zenoware.module.Category;
import dev.zenoware.module.ModeSetting;
import dev.zenoware.module.Module;
import dev.zenoware.module.NumberSetting;
import java.awt.Color;
import net.minecraft.client.render.Camera;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.debug.gizmo.VisibilityConfigurable;
import net.minecraft.client.render.DrawStyle;
import net.minecraft.world.debug.gizmo.GizmoDrawing;
import net.minecraft.entity.Entity;
import net.minecraft.world.BlockView;
import net.minecraft.block.BedBlock;
import net.minecraft.block.ChestBlock;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3i;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.block.BlockState;
import net.minecraft.state.property.Properties;
import net.minecraft.block.enums.ChestType;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.state.property.Property;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.MathHelper;
import net.minecraft.block.ShapeContext;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.ColorHelper;

/** Port of Anubis Block Overlay: smooth animated outline and fill on the targeted block, drawn with gizmos. */
public final class BlockOverlay extends Module {
    private static final String BOTH = "Both";
    private static final String OUTLINE = "Outline";
    private static final String FILL = "Fill";
    private static final String THEME = "Theme";
    private static final String GRADIENT = "Gradient";
    private static final String SOLID = "Solid";
    private static final String RAINBOW = "Rainbow";
    private static final float THEME_LIGHTEN = 0.55f;
    private static final float FADE_IN = 0.12f;
    private static final float FADE_OUT = 0.2f;
    private static final double SNAP_DISTANCE = 6.0;
    private static final float FLOW_SPEED = 0.35f;
    private static final double SEGMENT = 0.125;
    private final ModeSetting style = addSetting(new ModeSetting("Style", "Outline, fill or both", "Both", "Both", "Outline", "Fill"));
    private final ModeSetting colorMode = addSetting(new ModeSetting("Color Mode", "Where the colour comes from", "Theme", "Theme", "Gradient", "Solid", "Rainbow"));
    private final NumberSetting color = addSetting(new NumberSetting("Color Hue", "Main colour (hue)", 39, 0, 360, 1));
    private final NumberSetting secondColor = addSetting(new NumberSetting("Second Hue", "Second colour of the gradient (hue)", 41, 0, 360, 1));
    private final BooleanSetting flow = addSetting(new BooleanSetting("Flow", "Animate the colour along the outline", true));
    private final NumberSetting fillOpacity = addSetting(new NumberSetting("Fill Opacity", "Opacity of the fill in percent", 20, 2, 60, 1));
    private final NumberSetting width = addSetting(new NumberSetting("Width", "Line width", 2, 1, 5, 0.5));
    private final BooleanSetting glow = addSetting(new BooleanSetting("Glow", "Soft glow around the lines", true));
    private final BooleanSetting smooth = addSetting(new BooleanSetting("Smooth", "Glide between blocks", true));
    private final NumberSetting smoothSpeed = addSetting(new NumberSetting("Smooth Speed", "How fast the box glides", 16, 4, 40, 1));
    private final BooleanSetting miningProgress = addSetting(new BooleanSetting("Mining Progress", "Fill the block while you mine it", true));
    private final BooleanSetting faceOnly = addSetting(new BooleanSetting("Face Only", "Only mark the face you look at", false));
    private final BooleanSetting seeThrough = addSetting(new BooleanSetting("See Through", "Draw through walls", false));
    private ClientWorld level;
    private BlockPos pos;
    private BlockState state;
    private BlockPos partner;
    private BlockState partnerState;
    private final List<double[]> edges = new ArrayList<double[]>();
    private List<Box> boxes = List.of();
    private Box localBounds;
    private Box goal;
    private Box box;
    private Direction face;
    private Box faceBox;
    private float presence;
    private float progress;
    private long lastFrame;
    private Vec3d eye;
    private double time;
    private float fade;
    private double ax;
    private double bx;
    private double ay;
    private double by;
    private double az;
    private double bz;

    public BlockOverlay() {
        super("Block Overlay", "A smooth, animated outline and fill on the block you look at", Category.VISUAL, -1);
        this.color.visibleWhen(() -> !this.colorMode.is(THEME));
        this.secondColor.visibleWhen(() -> this.colorMode.is(GRADIENT));
        this.flow.visibleWhen(() -> !this.colorMode.is(SOLID));
        this.fillOpacity.visibleWhen(() -> !this.style.is(OUTLINE));
        this.width.visibleWhen(() -> !this.style.is(FILL));
        this.glow.visibleWhen(() -> !this.style.is(FILL));
        this.smoothSpeed.visibleWhen(() -> this.smooth.getValue());
    }

    private static float fv(NumberSetting s) {
        return s.getValue().floatValue();
    }

    private static int hueRgb(NumberSetting s) {
        return 0xFF000000 | (Color.HSBtoRGB(fv(s) / 360.0f, 0.75f, 1.0f) & 0xFFFFFF);
    }

    private static int tint(int argb) {
        return argb;
    }

    /** Called by WorldRendererMixin inside the frame's gizmo scope. */
    public void renderWorld(Camera camera) {
        this.camera = camera;
        this.renderFrame();
    }

    private Camera camera;

    @Override
    public void onDisable() {
        this.reset();
    }

    private void renderFrame() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null || mc.player == null) {
            this.reset();
            return;
        }
        if (mc.world != this.level) {
            this.reset();
            this.level = mc.world;
        }
        long now = System.nanoTime();
        float dt = this.lastFrame == 0L ? 0.0f : Math.min((float)(now - this.lastFrame) / 1.0E9f, 0.1f);
        this.lastFrame = now;
        BlockHitResult hit = BlockOverlayModule.target(mc);
        if (hit != null && this.adopt(mc, hit)) {
            this.box = this.box == null || this.presence < 0.02f || !this.smooth.getValue() || this.box.getCenter().distanceTo(this.goal.getCenter()) > 6.0 ? this.goal : BlockOverlayModule.lerp(this.box, this.goal, 1.0f - (float)Math.exp(-fv(this.smoothSpeed) * dt));
            this.presence = Math.min(1.0f, this.presence + dt / 0.12f);
        } else {
            hit = null;
            this.presence = Math.max(0.0f, this.presence - dt / 0.2f);
            if (this.presence == 0.0f) {
                this.reset();
                this.level = mc.world;
                return;
            }
        }
        if (this.box == null) {
            return;
        }
        this.updateProgress(mc, dt, hit != null);
        this.eye = this.camera.getCameraPos();
        this.time = (double)(now % 3600000000000L) / 1.0E9;
        this.draw();
    }

    private static BlockHitResult target(MinecraftClient mc) {
        BlockHitResult hit;
        HitResult ItemStackParticleEffect = mc.crosshairTarget;
        if (!(ItemStackParticleEffect instanceof BlockHitResult) || (hit = (BlockHitResult)ItemStackParticleEffect).getType() != HitResult.Type.BLOCK || hit.isInsideBlock()) {
            return null;
        }
        if (!mc.gameRenderer.shouldRenderBlockOutline()) {
            return null;
        }
        BlockPos at = hit.getBlockPos();
        if (mc.world.getBlockState(at).isAir() || !mc.world.getWorldBorder().contains(at)) {
            return null;
        }
        return hit;
    }

    private boolean adopt(MinecraftClient mc, BlockHitResult hit) {
        BlockState secondState;
        BlockPos ref;
        ClientWorld world = mc.world;
        BlockPos at = hit.getBlockPos();
        BlockPos other = BlockOverlayModule.partner(world, at, world.getBlockState(at));
        BlockPos class_23382 = ref = other != null && other.compareTo((Vec3i)at) < 0 ? other : at;
        BlockPos second = other == null ? null : (ref.equals((Object)at) ? other : at);
        BlockState refState = world.getBlockState(ref);
        BlockState class_26802 = secondState = second == null ? null : world.getBlockState(second);
        if (!ref.equals((Object)this.pos) || refState != this.state || secondState != this.partnerState) {
            Entity viewer = mc.getCameraEntity();
            ShapeContext context = viewer == null ? ShapeContext.absent() : ShapeContext.of((Entity)viewer);
            VoxelShape shape = refState.getOutlineShape((BlockView)world, ref, context);
            if (second != null) {
                shape = VoxelShapes.union((VoxelShape)shape, (VoxelShape)secondState.getOutlineShape((BlockView)world, second, context).offset((Vec3i)second.subtract((Vec3i)ref)));
            }
            if ((shape = shape.simplify()).isEmpty()) {
                return false;
            }
            if (!ref.equals((Object)this.pos)) {
                this.progress = 0.0f;
            }
            this.pos = ref;
            this.state = refState;
            this.partner = second;
            this.partnerState = secondState;
            this.edges.clear();
            shape.forEachEdge((x0, y0, z0, x1, y1, z1) -> this.edges.add(new double[]{x0, y0, z0, x1, y1, z1}));
            this.boxes = shape.getBoundingBoxes();
            this.localBounds = shape.getBoundingBox();
            this.goal = this.localBounds.offset(ref);
        }
        this.face = hit.getSide();
        this.faceBox = this.boxOnFace(hit.getPos().subtract((double)this.pos.getX(), (double)this.pos.getY(), (double)this.pos.getZ()));
        return true;
    }

    private static BlockPos partner(ClientWorld world, BlockPos at, BlockState state) {
        BlockPos other = null;
        if (state.contains((Property)Properties.DOUBLE_BLOCK_HALF)) {
            other = state.get((Property)Properties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER ? at.up() : at.down();
        } else if (state.getBlock() instanceof BedBlock) {
            other = at.offset(BedBlock.getOppositePartDirection((BlockState)state));
        } else if (state.getBlock() instanceof ChestBlock && state.get((Property)ChestBlock.CHEST_TYPE) != ChestType.SINGLE) {
            other = ChestBlock.getPosInFrontOf((BlockPos)at, (BlockState)state);
        }
        return other != null && world.getBlockState(other).isOf(state.getBlock()) ? other : null;
    }

    private Box boxOnFace(Vec3d local) {
        double e = 0.001;
        for (Box b : this.boxes) {
            boolean onPlane;
            if (!(onPlane = (switch (this.face) {
                default -> throw new MatchException(null, null);
                case Direction.EAST -> {
                    if (Math.abs(local.x - b.maxX) < e) {
                        yield true;
                    }
                    yield false;
                }
                case Direction.WEST -> {
                    if (Math.abs(local.x - b.minX) < e) {
                        yield true;
                    }
                    yield false;
                }
                case Direction.UP -> {
                    if (Math.abs(local.y - b.maxY) < e) {
                        yield true;
                    }
                    yield false;
                }
                case Direction.DOWN -> {
                    if (Math.abs(local.y - b.minY) < e) {
                        yield true;
                    }
                    yield false;
                }
                case Direction.SOUTH -> {
                    if (Math.abs(local.z - b.maxZ) < e) {
                        yield true;
                    }
                    yield false;
                }
                case Direction.NORTH -> Math.abs(local.z - b.minZ) < e;
            })) || !b.expand(e).contains(local)) continue;
            return b;
        }
        return this.localBounds;
    }

    private void updateProgress(MinecraftClient mc, float dt, boolean targeted) {
        InteractionManagerAccessor mining;
        BlockPos breaking;
        float want = 0.0f;
        ClientPlayerInteractionManager gameMode = mc.interactionManager;
        if (targeted && this.miningProgress.getValue() && gameMode != null && gameMode.isBreakingBlock() && (breaking = (mining = (InteractionManagerAccessor)gameMode).horizon$breakingPos()) != null && (breaking.equals((Object)this.pos) || breaking.equals((Object)this.partner))) {
            want = MathHelper.clamp((float)mining.horizon$breakingProgress(), (float)0.0f, (float)1.0f);
        }
        this.progress += (want - this.progress) * (1.0f - (float)Math.exp(-18.0f * dt));
    }

    private void reset() {
        this.level = null;
        this.pos = null;
        this.state = null;
        this.partner = null;
        this.partnerState = null;
        this.edges.clear();
        this.boxes = List.of();
        this.localBounds = null;
        this.goal = null;
        this.box = null;
        this.face = null;
        this.faceBox = null;
        this.presence = 0.0f;
        this.progress = 0.0f;
        this.lastFrame = 0L;
    }

    private void draw() {
        this.fade = this.presence * this.presence * (3.0f - 2.0f * this.presence);
        double pop = 0.94 + 0.06 * (double)this.fade;
        double[] x = BlockOverlayModule.axis(this.box.minX, this.box.maxX, this.goal.minX, this.goal.maxX, (double)this.pos.getX() - this.goal.minX, pop);
        double[] y = BlockOverlayModule.axis(this.box.minY, this.box.maxY, this.goal.minY, this.goal.maxY, (double)this.pos.getY() - this.goal.minY, pop);
        double[] z = BlockOverlayModule.axis(this.box.minZ, this.box.maxZ, this.goal.minZ, this.goal.maxZ, (double)this.pos.getZ() - this.goal.minZ, pop);
        this.ax = x[0];
        this.bx = x[1];
        this.ay = y[0];
        this.by = y[1];
        this.az = z[0];
        this.bz = z[1];
        boolean lines = !this.style.is(FILL);
        boolean fill = !this.style.is(OUTLINE);
        float fillAlpha = fv(this.fillOpacity) / 100.0f;
        if (fill) {
            if (this.faceOnly.getValue()) {
                this.faceFill(this.faceBox, this.face, fillAlpha, 0.002);
            } else {
                for (Box b : this.boxes) {
                    this.boxFill(b, fillAlpha, 0.002);
                }
            }
        }
        if (this.progress > 0.01f) {
            this.progressFill(Math.min(0.45f, fillAlpha * 1.4f + 0.16f));
        }
        if (lines) {
            List<double[]> outlineEdges = this.edges;
            if (this.faceOnly.getValue()) {
                outlineEdges = BlockOverlayModule.faceEdges(this.faceBox, this.face);
            }
            this.outline(outlineEdges);
        }
    }

    private static double[] axis(double boxMin, double boxMax, double goalMin, double goalMax, double offset, double pop) {
        double goalSize = goalMax - goalMin;
        double scale = goalSize > 1.0E-6 ? (boxMax - boxMin) / goalSize : 1.0;
        double centre = (boxMin + boxMax) * 0.5;
        double a = centre * (1.0 - pop) + (boxMin + offset * scale) * pop;
        return new double[]{a, scale * pop};
    }

    private Vec3d world(double lx, double ly, double lz) {
        return new Vec3d(this.ax + this.bx * lx, this.ay + this.by * ly, this.az + this.bz * lz);
    }

    private void outline(List<double[]> list) {
        boolean varies = !this.colorMode.is(SOLID);
        ArrayList<double[]> pieces = new ArrayList<double[]>(list.size() * 4);
        ArrayList<Integer> colors = new ArrayList<Integer>(list.size() * 4);
        for (double[] e : list) {
            double length = Math.sqrt(BlockOverlayModule.sq(e[3] - e[0]) + BlockOverlayModule.sq(e[4] - e[1]) + BlockOverlayModule.sq(e[5] - e[2]));
            int n = varies ? MathHelper.clamp((int)((int)Math.ceil(length / 0.125)), (int)1, (int)16) : 1;
            for (int i = 0; i < n; ++i) {
                double t0 = (double)i / (double)n;
                double t1 = (double)(i + 1) / (double)n;
                double tm = (t0 + t1) * 0.5;
                pieces.add(new double[]{MathHelper.lerp((double)t0, (double)e[0], (double)e[3]), MathHelper.lerp((double)t0, (double)e[1], (double)e[4]), MathHelper.lerp((double)t0, (double)e[2], (double)e[5]), MathHelper.lerp((double)t1, (double)e[0], (double)e[3]), MathHelper.lerp((double)t1, (double)e[1], (double)e[4]), MathHelper.lerp((double)t1, (double)e[2], (double)e[5])});
                colors.add(this.colorAt(MathHelper.lerp((double)tm, (double)e[0], (double)e[3]), MathHelper.lerp((double)tm, (double)e[1], (double)e[4]), MathHelper.lerp((double)tm, (double)e[2], (double)e[5])));
            }
        }
        float w = fv(this.width);
        if (this.glow.getValue()) {
            for (int i = 0; i < pieces.size(); ++i) {
                double[] p = (double[])pieces.get(i);
                int c = (Integer)colors.get(i);
                this.line(p, ColorHelper.scaleAlpha((int)c, (float)(0.34f * this.fade)), w + 3.0f, 0.002);
                this.line(p, ColorHelper.scaleAlpha((int)c, (float)(0.13f * this.fade)), w + 8.0f, 0.002);
            }
        }
        for (int i = 0; i < pieces.size(); ++i) {
            this.line((double[])pieces.get(i), ColorHelper.scaleAlpha((int)((Integer)colors.get(i)), (float)this.fade), w, 0.004);
        }
    }

    private void line(double[] p, int argb, float w, double lift) {
        VisibilityConfigurable drawn = GizmoDrawing.line((Vec3d)this.lift(this.world(p[0], p[1], p[2]), lift), (Vec3d)this.lift(this.world(p[3], p[4], p[5]), lift), (int)argb, (float)w);
        if (this.seeThrough.getValue()) {
            drawn.ignoreOcclusion();
        }
    }

    private Vec3d lift(Vec3d point, double by) {
        Vec3d toEye = this.eye.subtract(point);
        double length = toEye.length();
        return length < 1.0E-6 ? point : point.add(toEye.multiply(by / length));
    }

    private void boxFill(Box b, float alpha, double inflate) {
        for (Direction d : Direction.values()) {
            this.faceFill(b, d, alpha, inflate);
        }
    }

    private void faceFill(Box b, Direction d, float alpha, double inflate) {
        Vec3d min = this.world(b.minX, b.minY, b.minZ).subtract(inflate, inflate, inflate);
        Vec3d max = this.world(b.maxX, b.maxY, b.maxZ).add(inflate, inflate, inflate);
        Vec3d centre = BlockOverlayModule.faceCentre(b, d);
        int c = this.colorAt(centre.x, centre.y, centre.z);
        int argb = MathHelper.clamp((int)Math.round(alpha * this.fade * 255.0f), (int)0, (int)255) << 24 | c & 0xFFFFFF;
        VisibilityConfigurable drawn = GizmoDrawing.face((Vec3d)min, (Vec3d)max, (Direction)d, (DrawStyle)DrawStyle.filled((int)argb));
        if (this.seeThrough.getValue()) {
            drawn.ignoreOcclusion();
        }
    }

    private void progressFill(float alpha) {
        double inflate = 0.004;
        if (this.faceOnly.getValue()) {
            Box b = this.faceBox;
            Box part = this.face.getAxis() == Direction.Axis.Y ? b.contract(b.getLengthX() * (double)(1.0f - this.progress) * 0.5, 0.0, b.getLengthZ() * (double)(1.0f - this.progress) * 0.5) : new Box(b.minX, b.minY, b.minZ, b.maxX, b.minY + b.getLengthY() * (double)this.progress, b.maxZ);
            this.faceFill(part, this.face, alpha, inflate);
            return;
        }
        double top = this.localBounds.minY + this.localBounds.getLengthY() * (double)this.progress;
        for (Box b : this.boxes) {
            if (b.minY >= top) continue;
            this.boxFill(new Box(b.minX, b.minY, b.minZ, b.maxX, Math.min(b.maxY, top), b.maxZ), alpha, inflate);
        }
    }

    private int colorAt(double lx, double ly, double lz) {
        double shift;
        int base;
        boolean themed = this.colorMode.is(THEME);
        int n = base = themed ? (Theme.accent() | 0xFF000000) : tint((int)hueRgb(this.color));
        if (this.colorMode.is(SOLID)) {
            return base;
        }
        double u = (BlockOverlayModule.norm(lx, this.localBounds.minX, this.localBounds.maxX) + BlockOverlayModule.norm(ly, this.localBounds.minY, this.localBounds.maxY) + BlockOverlayModule.norm(lz, this.localBounds.minZ, this.localBounds.maxZ)) / 3.0;
        double d = shift = this.flow.getValue() ? this.time * (double)0.35f : 0.0;
        if (this.colorMode.is(RAINBOW)) {
            double hue = u * 0.5 - shift;
            return tint((int)(base & 0xFF000000 | MathHelper.hsvToRgb((float)((float)(hue - Math.floor(hue))), (float)0.65f, (float)1.0f) & 0xFFFFFF));
        }
        double k = this.flow.getValue() ? 0.5 - 0.5 * Math.cos(Math.PI * 2 * (u - shift)) : u;
        int second = themed ? ColorHelper.lerp((float)0.55f, (int)base, (int)-1) : tint((int)hueRgb(this.secondColor));
        return ColorHelper.lerp((float)((float)k), (int)base, (int)second);
    }

    private static double norm(double v, double min, double max) {
        return max - min < 1.0E-6 ? 0.5 : (v - min) / (max - min);
    }

    private static Vec3d faceCentre(Box b, Direction d) {
        Vec3d c = b.getCenter();
        return switch (d) {
            default -> throw new MatchException(null, null);
            case Direction.EAST -> new Vec3d(b.maxX, c.y, c.z);
            case Direction.WEST -> new Vec3d(b.minX, c.y, c.z);
            case Direction.UP -> new Vec3d(c.x, b.maxY, c.z);
            case Direction.DOWN -> new Vec3d(c.x, b.minY, c.z);
            case Direction.SOUTH -> new Vec3d(c.x, c.y, b.maxZ);
            case Direction.NORTH -> new Vec3d(c.x, c.y, b.minZ);
        };
    }

    private static List<double[]> faceEdges(Box b, Direction d) {
        double[][] dArrayArray;
        switch (d.getAxis()) {
            default: {
                throw new MatchException(null, null);
            }
            case X: {
                double x = d == Direction.EAST ? b.maxX : b.minX;
                double[][] dArrayArray2 = new double[4][];
                dArrayArray2[0] = new double[]{x, b.minY, b.minZ};
                dArrayArray2[1] = new double[]{x, b.maxY, b.minZ};
                dArrayArray2[2] = new double[]{x, b.maxY, b.maxZ};
                dArrayArray = dArrayArray2;
                dArrayArray2[3] = new double[]{x, b.minY, b.maxZ};
                break;
            }
            case Y: {
                double y = d == Direction.UP ? b.maxY : b.minY;
                double[][] dArrayArray3 = new double[4][];
                dArrayArray3[0] = new double[]{b.minX, y, b.minZ};
                dArrayArray3[1] = new double[]{b.maxX, y, b.minZ};
                dArrayArray3[2] = new double[]{b.maxX, y, b.maxZ};
                dArrayArray = dArrayArray3;
                dArrayArray3[3] = new double[]{b.minX, y, b.maxZ};
                break;
            }
            case Z: {
                double z = d == Direction.SOUTH ? b.maxZ : b.minZ;
                double[][] dArrayArray4 = new double[4][];
                dArrayArray4[0] = new double[]{b.minX, b.minY, z};
                dArrayArray4[1] = new double[]{b.maxX, b.minY, z};
                dArrayArray4[2] = new double[]{b.maxX, b.maxY, z};
                dArrayArray = dArrayArray4;
                dArrayArray4[3] = new double[]{b.minX, b.maxY, z};
                break;
            }
        }
        double[][] c = dArrayArray;
        ArrayList<double[]> edges = new ArrayList<double[]>(4);
        for (int i = 0; i < 4; ++i) {
            double[] p = c[i];
            double[] q = c[(i + 1) % 4];
            edges.add(new double[]{p[0], p[1], p[2], q[0], q[1], q[2]});
        }
        return edges;
    }

    private static Box lerp(Box from, Box to, float k) {
        return new Box(MathHelper.lerp((double)k, (double)from.minX, (double)to.minX), MathHelper.lerp((double)k, (double)from.minY, (double)to.minY), MathHelper.lerp((double)k, (double)from.minZ, (double)to.minZ), MathHelper.lerp((double)k, (double)from.maxX, (double)to.maxX), MathHelper.lerp((double)k, (double)from.maxY, (double)to.maxY), MathHelper.lerp((double)k, (double)from.maxZ, (double)to.maxZ));
    }

    private static double sq(double v) {
        return v * v;
    }
}
