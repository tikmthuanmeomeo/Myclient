package dev.horizon.modules;

import dev.horizon.knife.KnifeMesh;
import dev.horizon.knife.KnifeStyle;
import dev.horizon.knife.SlashFx;
import dev.horizon.knife.SlashMotion;
import dev.zenoware.module.BooleanSetting;
import dev.zenoware.module.Category;
import dev.zenoware.module.ModeSetting;
import dev.zenoware.module.Module;
import dev.zenoware.module.NumberSetting;
import java.awt.Color;
import java.util.Random;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.util.math.MathHelper;
import net.minecraft.entity.player.PlayerModelPart;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;

/** Simplified CS knife: voxel knife in the main hand with a flowing combo slash and a glowing cyan trail. */
public final class CsKnife extends Module {
    public static volatile CsKnife active;
    private static boolean failed;
    private static final long INSPECT_MS = 2300L;
    private static final long RECORD_GAP_NANOS = 7_000_000L;
    private static final int CYAN = 0x5CF2FF;
    private static final net.minecraft.util.Identifier WHITE = net.minecraft.util.Identifier.of("horizon", "textures/white.png");

    private final ModeSetting knife = addSetting(new ModeSetting("Knife", "Which knife to hold", KnifeStyle.BUTTERFLY, KnifeStyle.BUTTERFLY, KnifeStyle.KARAMBIT, KnifeStyle.KATANA));
    private final ModeSetting applyTo = addSetting(new ModeSetting("Apply To", "Which held items become the knife", "Swords", "Swords", "Any Item"));
    private final NumberSetting size = addSetting(new NumberSetting("Size", "Scale of the knife", 1.0, 0.5, 2.0, 0.05));
    private final NumberSetting accentHue = addSetting(new NumberSetting("Accent Hue", "Colour of the inlay and details", 0, 0, 360, 1));
    private final BooleanSetting trail = addSetting(new BooleanSetting("Slash Trail", "Glowing cyan trail along the blade while slashing", true));
    private final NumberSetting trailOpacity = addSetting(new NumberSetting("Trail Opacity", "How strong the glow is, in percent", 70, 10, 100, 5));
    private final BooleanSetting particles = addSetting(new BooleanSetting("Slash Particles", "Cyan sparks that fly off the blade", true));
    private final BooleanSetting showArm = addSetting(new BooleanSetting("Show Arm", "Draw your arm holding the knife", true));
    private final NumberSetting inspectKey = addSetting(new NumberSetting("Inspect Key", "GLFW key code that plays the inspect animation (89 = Y, 85 = U, 73 = I)", 89, 32, 348, 1));

    private boolean wasDown;
    private long inspectStart = -1L;
    private int lastSlot = -1;
    private int[] palette = new int[8];
    private int lastHue = -1;

    private final SlashFx fx = new SlashFx();
    private final float[] pose = new float[6];
    private final Matrix4f animM = new Matrix4f();
    private final Matrix4f modelM = new Matrix4f();
    private final Vector3f edgeA = new Vector3f();
    private final Vector3f edgeB = new Vector3f();
    private final Vector3f prevB = new Vector3f();
    private final Vector3f tmp = new Vector3f();
    private SlashMotion.Variant variant = SlashMotion.DIAGONAL;
    private float slashDir = 1.0f;
    private float slashAmp = 1.0f;
    private float lastSwing;
    // the slash runs on its own clock: vanilla's 0.3 s swing is too short to read
    private static final long SLASH_NANOS = 460_000_000L;
    private long slashStart;
    private float sparkAccum;
    private int combo = -1;
    private boolean burstDone = true;
    private boolean firstSample;
    private boolean havePrev;
    private long lastNanos;
    private long lastRecord;
    private String styleName;
    private KnifeStyle style;

    public CsKnife() {
        super("CS Knife", "Holds a Counter-Strike style knife with a slash combo", Category.VISUAL, -1);
        this.trailOpacity.visibleWhen(() -> this.trail.getValue());
    }

    @Override
    public void onEnable() {
        active = this;
        failed = false;
        this.lastHue = -1;
        this.fx.clear();
    }

    @Override
    public void onDisable() {
        active = null;
        this.inspectStart = -1L;
        this.wasDown = false;
        this.fx.clear();
    }

    @Override
    public void onTick() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) return;
        int slot = mc.player.getInventory().getSelectedSlot();
        if (slot != this.lastSlot) {
            this.lastSlot = slot;
            this.inspectStart = -1L;
        }
        boolean down = mc.currentScreen == null && GLFW.glfwGetKey(mc.getWindow().getHandle(), (int) Math.round(this.inspectKey.getValue())) == GLFW.GLFW_PRESS;
        if (down && !this.wasDown && this.inspectStart < 0L) {
            this.inspectStart = System.currentTimeMillis();
        }
        this.wasDown = down;
        if (this.inspectStart >= 0L && System.currentTimeMillis() - this.inspectStart > INSPECT_MS) {
            this.inspectStart = -1L;
        }
        int hue = (int) Math.round(this.accentHue.getValue());
        if (hue != this.lastHue) {
            this.lastHue = hue;
            this.rebuildPalette(hue);
        }
    }

    private void rebuildPalette(int hue) {
        this.palette = new int[]{
            0xFFB9C1CC, 0xFFD9DFE8, 0xFFF4F7FB, 0xFF2B2E35, 0xFF3D424C, 0xFFC9A24B,
            0xFF000000 | (Color.HSBtoRGB(hue / 360.0f, 0.8f, 0.95f) & 0xFFFFFF), 0xFF1C1E22
        };
    }

    public boolean accepts(AbstractClientPlayerEntity player, ItemStack stack) {
        if (failed || player != MinecraftClient.getInstance().player || stack.isEmpty()) return false;
        if (player.isUsingItem() && player.getActiveHand() == net.minecraft.util.Hand.MAIN_HAND) return false;
        return this.applyTo.is("Any Item") || stack.isIn(ItemTags.SWORDS);
    }

    public static void fail(Throwable t) {
        failed = true;
        System.err.println("[Horizon] CS Knife disabled after an error: " + t);
    }

    private KnifeStyle style() {
        String name = this.knife.getValue();
        if (!name.equals(this.styleName)) {
            this.styleName = name;
            this.style = KnifeStyle.of(name);
        }
        return this.style;
    }

    /** Picks the next slash of the combo: diagonal, mirrored diagonal, horizontal, then a heavy overhead finisher. */
    private void beginSlash() {
        ++this.combo;
        Random r = this.fx.random();
        this.slashDir = 1.0f;
        switch (this.combo % 5) {
            case 0 -> this.variant = SlashMotion.DIAGONAL;
            case 1 -> {
                this.variant = SlashMotion.DIAGONAL;
                this.slashDir = -1.0f;
            }
            case 2 -> this.variant = SlashMotion.UPPERCUT;
            case 3 -> this.variant = r.nextBoolean() ? SlashMotion.HORIZONTAL : SlashMotion.STAB;
            default -> {
                this.variant = SlashMotion.FINISHER;
                this.slashDir = r.nextBoolean() ? 1.0f : -1.0f;
            }
        }
        this.slashAmp = 0.94f + r.nextFloat() * 0.12f;
        this.burstDone = false;
        this.firstSample = true;
        this.havePrev = false;
        this.sparkAccum = 0.0f;
    }

    private static float rad(float degrees) {
        return (float) Math.toRadians(degrees);
    }

    /** Draws the knife in the main-hand slot: deploy flip, combo slashes with glow, trail and sparks, inspect. */
    public void render(float swing, float equip, MatrixStack matrices, OrderedRenderCommandQueue queue, int light) {
        KnifeStyle style = this.style();
        if (style == null) return;
        long now = System.nanoTime();
        float dt = this.lastNanos == 0L ? 0.016f : Math.min(0.05f, (now - this.lastNanos) * 1.0e-9f);
        this.lastNanos = now;
        if (swing > 0.0f && (this.lastSwing <= 0.0f || swing < this.lastSwing - 0.3f)) {
            this.beginSlash();
            this.slashStart = now;
        }
        this.lastSwing = swing;
        float progress = (now - this.slashStart) / (SLASH_NANOS / CustomFov.swingSpeed());
        boolean swinging = this.slashStart != 0L && progress < 1.0f;
        float slash = swinging ? progress : 0.0f;

        float env = 0.0f;
        this.animM.identity();
        if (swinging) {
            SlashMotion.sample(this.variant, slash, this.slashDir, this.slashAmp, this.pose);
            env = SlashMotion.envelope(this.variant, slash);
            this.animM.translate(this.pose[0], this.pose[1], this.pose[2]).rotateZ(rad(this.pose[3])).rotateY(rad(this.pose[4])).rotateX(rad(this.pose[5]));
        }
        if (!swinging && this.inspectStart < 0L) {
            // slow breathing so the knife is never frozen
            float t = (now % 6_000_000_000L) / 6.0e9f * (float) (Math.PI * 2.0);
            this.animM.translate(0.0f, MathHelper.sin(t) * 0.006f, 0.0f).rotateZ(rad(MathHelper.sin(t) * 1.6f)).rotateY(rad(MathHelper.cos(t) * 2.2f));
        }
        if (equip > 0.0f) {
            this.animM.rotateZ(rad(equip * style.flip));
        }
        if (this.inspectStart >= 0L && !swinging) {
            float t = MathHelper.clamp((System.currentTimeMillis() - this.inspectStart) / (float) INSPECT_MS, 0.0f, 1.0f);
            float ease = t * t * (3.0f - 2.0f * t);
            float sweep = MathHelper.sin((float) Math.PI * t);
            this.animM.translate(-0.10f * sweep, 0.04f * sweep, 0.12f * sweep);
            this.animM.rotateY(rad(ease * 360.0f));
            this.animM.rotateX(rad(20.0f * sweep));
            this.animM.rotateZ(rad(-15.0f * sweep));
        }
        float scale = style.voxel * this.size.getValue().floatValue();
        this.modelM.identity().translate(style.fist).mul(this.animM).rotate(style.rest).scale(scale).translate(-style.gripX, -style.gripY, -0.5f);

        boolean wantTrail = this.trail.getValue();
        boolean wantParticles = this.particles.getValue();
        if (swinging) {
            this.recordEffects(style, now, dt, slash, env, wantTrail, wantParticles);
        } else {
            this.havePrev = false;
        }
        this.fx.update(dt);

        matrices.push();
        try {
            matrices.translate(0.56f, -0.52f + equip * -0.6f, -0.72f);
            final int[] colors = this.palette;
            final float tintK = 0.45f * env;
            final int lit = light;
            matrices.push();
            try {
                matrices.multiplyPositionMatrix(this.modelM);
                // an entity layer writes depth, so the knife sorts correctly and Hand Outline can trace it
                queue.submitCustom(matrices, RenderLayers.entityCutoutNoCull(WHITE), (entry, consumer) -> {
                    try {
                        for (KnifeMesh part : style.parts) {
                            part.emit(consumer, entry, colors, CYAN, tintK, lit);
                        }
                    } catch (Throwable t) {
                        fail(t);
                    }
                });
            } finally {
                matrices.pop();
            }
            if (this.showArm.getValue()) {
                this.renderArm(style, swinging, matrices, queue, light);
            }
            if ((wantTrail || wantParticles) && this.fx.active(now)) {
                final float opacity = this.trailOpacity.getValue().floatValue() / 100.0f;
                final SlashFx effects = this.fx;
                final long at = now;
                queue.submitCustom(matrices, RenderLayers.debugQuads(), (entry, consumer) -> {
                    try {
                        effects.render(consumer, entry.getPositionMatrix(), at, wantTrail ? opacity : 0.0f, wantTrail, wantParticles);
                    } catch (Throwable t) {
                        fail(t);
                    }
                });
            }
        } finally {
            matrices.pop();
        }
    }

    /** The player's own arm (skin and sleeve), placed so that the fist sits on the grip of the knife. */
    private void renderArm(KnifeStyle style, boolean swinging, MatrixStack matrices, OrderedRenderCommandQueue queue, int light) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.player.isInvisible()) return;
        Vector3f hand = this.modelM.transformPosition(style.gripX, style.gripY, 0.5f, new Vector3f());
        // elbow to fist: up, to the left and away from the camera, like the vanilla first person arm
        Vector3f direction = new Vector3f(-0.38f, 0.52f, -0.76f).normalize();
        if (swinging) {
            // the arm follows part of the knife's rotation so the wrist, not the whole arm, does the flourish
            Quaternionf follow = new Quaternionf().slerp(this.animM.getNormalizedRotation(new Quaternionf()), 0.35f);
            follow.transform(direction);
        }
        matrices.push();
        try {
            matrices.translate(hand.x, hand.y, hand.z);
            matrices.multiply(new Quaternionf().rotationTo(0.0f, 1.0f, 0.0f, direction.x, direction.y, direction.z));
            matrices.scale(0.85f, 0.85f, 0.85f);
            // the right arm model ends (the fist) at about (-0.43, 0.68, 0) from the model origin
            matrices.translate(0.43f, -0.68f, 0.0f);
            mc.getEntityRenderDispatcher().getPlayerRenderer(mc.player).renderRightArm(matrices, queue, light,
                mc.player.getSkin().body().texturePath(), mc.player.isModelPartVisible(PlayerModelPart.RIGHT_SLEEVE));
        } finally {
            matrices.pop();
        }
    }

    /** Feeds the trail history and spawns sparks from the current blade position. */
    private void recordEffects(KnifeStyle style, long now, float dt, float swing, float env, boolean wantTrail, boolean wantParticles) {
        this.modelM.transformPosition(style.edge[0], style.edge[1], 0.5f, this.edgeA);
        this.modelM.transformPosition(style.edge[2], style.edge[3], 0.5f, this.edgeB);
        if (wantTrail && (this.firstSample || now - this.lastRecord >= RECORD_GAP_NANOS)) {
            this.fx.record(now, this.edgeA, this.edgeB, env, this.firstSample);
            this.firstSample = false;
            this.lastRecord = now;
        }
        if (wantParticles) {
            Random r = this.fx.random();
            if (env > 0.08f && this.havePrev && dt > 1.0e-4f) {
                float tvx = (this.edgeB.x - this.prevB.x) / dt;
                float tvy = (this.edgeB.y - this.prevB.y) / dt;
                float len = (float) Math.sqrt(tvx * tvx + tvy * tvy);
                if (len > 8.0f) {
                    tvx *= 8.0f / len;
                    tvy *= 8.0f / len;
                }
                this.sparkAccum += 110.0f * env * this.variant.power * dt;
                int guard = 0;
                while (this.sparkAccum >= 1.0f && guard++ < 6) {
                    this.sparkAccum -= 1.0f;
                    float s = 0.35f + 0.65f * r.nextFloat();
                    this.fx.spawn(
                        this.edgeA.x + (this.edgeB.x - this.edgeA.x) * s,
                        this.edgeA.y + (this.edgeB.y - this.edgeA.y) * s,
                        this.edgeA.z + (this.edgeB.z - this.edgeA.z) * s,
                        tvx * 0.10f + (r.nextFloat() - 0.5f) * 0.5f,
                        tvy * 0.10f + (r.nextFloat() - 0.3f) * 0.5f,
                        (r.nextFloat() - 0.5f) * 0.2f,
                        0.28f + r.nextFloat() * 0.27f,
                        (0.008f + r.nextFloat() * 0.008f) * (0.8f + 0.4f * this.variant.power));
                }
            }
            if (!this.burstDone && swing >= this.variant.strikeEnd) {
                this.burstDone = true;
                int n = Math.round(12.0f * this.variant.power);
                for (int i = 0; i < n; ++i) {
                    float angle = r.nextFloat() * (float) (Math.PI * 2.0);
                    float speed = 0.35f + r.nextFloat() * 0.75f;
                    this.fx.spawn(this.edgeB.x, this.edgeB.y, this.edgeB.z,
                        (float) Math.cos(angle) * speed, (float) Math.sin(angle) * speed + 0.15f, (r.nextFloat() - 0.5f) * 0.2f,
                        0.4f + r.nextFloat() * 0.35f, 0.012f + r.nextFloat() * 0.012f);
                }
            }
        }
        this.prevB.set(this.edgeB);
        this.havePrev = true;
    }
}
