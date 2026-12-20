package dev.horizon.modules;

import dev.horizon.knife.KnifeMesh;
import dev.horizon.knife.KnifeStyle;
import dev.zenoware.module.BooleanSetting;
import dev.zenoware.module.Category;
import dev.zenoware.module.ModeSetting;
import dev.zenoware.module.Module;
import dev.zenoware.module.NumberSetting;
import java.awt.Color;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.util.math.MathHelper;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;

/** Simplified CS knife: replaces the item in your main hand with a voxel knife (no arm, no slash trail, flat colours). */
public final class CsKnife extends Module {
    public static volatile CsKnife active;
    private static boolean failed;
    private static final long INSPECT_MS = 2300L;

    private final ModeSetting knife = addSetting(new ModeSetting("Knife", "Which knife to hold", KnifeStyle.BUTTERFLY, KnifeStyle.BUTTERFLY, KnifeStyle.KARAMBIT, KnifeStyle.KATANA));
    private final ModeSetting applyTo = addSetting(new ModeSetting("Apply To", "Which held items become the knife", "Swords", "Swords", "Any Item"));
    private final NumberSetting size = addSetting(new NumberSetting("Size", "Scale of the knife", 1.0, 0.5, 2.0, 0.05));
    private final NumberSetting accentHue = addSetting(new NumberSetting("Accent Hue", "Colour of the inlay and details", 0, 0, 360, 1));
    private final BooleanSetting trail = addSetting(new BooleanSetting("Slash Trail", "Glowing trail along the blade while slashing", true));
    private final NumberSetting trailOpacity = addSetting(new NumberSetting("Trail Opacity", "How strong the trail is, in percent", 70, 10, 100, 5));
    private final NumberSetting inspectKey = addSetting(new NumberSetting("Inspect Key", "GLFW key code that plays the inspect animation (89 = Y, 85 = U, 73 = I)", 89, 32, 348, 1));

    private boolean wasDown;
    private long inspectStart = -1L;
    private int lastSlot = -1;
    private int[] palette = new int[8];

    public CsKnife() {
        super("CS Knife", "Holds a Counter-Strike style knife (simplified: no arm, no texture, flat colours)", Category.VISUAL, -1);
        this.trailOpacity.visibleWhen(() -> this.trail.getValue());
    }

    @Override
    public void onEnable() {
        active = this;
        failed = false;
        this.rebuildPalette();
    }

    @Override
    public void onDisable() {
        active = null;
        this.inspectStart = -1L;
        this.wasDown = false;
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
        this.rebuildPalette();
    }

    private void rebuildPalette() {
        this.palette = new int[]{
            0xFFB9C1CC, 0xFFD9DFE8, 0xFFF4F7FB, 0xFF2B2E35, 0xFF3D424C, 0xFFC9A24B,
            0xFF000000 | (Color.HSBtoRGB(this.accentHue.getValue().floatValue() / 360.0f, 0.8f, 0.95f) & 0xFFFFFF), 0xFF1C1E22
        };
    }

    public boolean accepts(AbstractClientPlayerEntity player, ItemStack stack) {
        if (failed || player != MinecraftClient.getInstance().player || stack.isEmpty() || player.isUsingItem()) return false;
        return this.applyTo.is("Any Item") || stack.isIn(ItemTags.SWORDS);
    }

    public static void fail(Throwable t) {
        failed = true;
        System.err.println("[Horizon] CS Knife disabled after an error: " + t);
    }

    // time, dx, dy, dz, roll, yaw, pitch (dx, roll and yaw are mirrored for the other slash direction)
    private static final float[][] SLASH = {
        {0.00f, 0.00f, 0.00f, 0.00f, 0.0f, 0.0f, 0.0f},
        {0.20f, 0.30f, 0.22f, 0.06f, 55.0f, 20.0f, -18.0f},
        {0.50f, -0.30f, -0.24f, -0.14f, -60.0f, -25.0f, 16.0f},
        {1.00f, 0.00f, 0.00f, 0.00f, 0.0f, 0.0f, 0.0f}
    };
    private float slashDir = 1.0f;
    private float lastSwing;

    private static float smooth(float x) {
        x = MathHelper.clamp(x, 0.0f, 1.0f);
        return x * x * (3.0f - 2.0f * x);
    }

    /** Hand-space transform of the knife during a slash at swing time t (0..1). */
    private Matrix4f slash(float t, float dir) {
        t = MathHelper.clamp(t, 0.0f, 1.0f);
        int i = 0;
        while (i < SLASH.length - 2 && t > SLASH[i + 1][0]) ++i;
        float[] k0 = SLASH[i];
        float[] k1 = SLASH[i + 1];
        float f = smooth((t - k0[0]) / (k1[0] - k0[0]));
        float[] v = new float[6];
        for (int c = 0; c < 6; ++c) v[c] = k0[c + 1] + (k1[c + 1] - k0[c + 1]) * f;
        return new Matrix4f().translate(v[0] * dir, v[1], v[2]).rotateZ((float) Math.toRadians(v[3] * dir)).rotateY((float) Math.toRadians(v[4] * dir)).rotateX((float) Math.toRadians(v[5]));
    }

    /** How visible the blade trail is at swing time t: only during the fast part of the slash. */
    private static float trailStrength(float t) {
        return smooth((t - 0.12f) / 0.10f) * (1.0f - smooth((t - 0.48f) / 0.12f));
    }

    private Matrix4f anim(KnifeStyle style, float swing, float equip) {
        Matrix4f anim = swing > 0.0f ? this.slash(swing, this.slashDir) : new Matrix4f();
        if (equip > 0.0f) {
            anim.rotateZ((float) Math.toRadians(equip * style.flip));
        }
        if (this.inspectStart >= 0L && swing <= 0.0f) {
            float t = MathHelper.clamp((System.currentTimeMillis() - this.inspectStart) / (float) INSPECT_MS, 0.0f, 1.0f);
            float ease = t * t * (3.0f - 2.0f * t);
            float sweep = MathHelper.sin((float) Math.PI * t);
            anim.translate(-0.10f * sweep, 0.04f * sweep, 0.12f * sweep);
            anim.rotateY((float) Math.toRadians(ease * 360.0));
            anim.rotateX((float) Math.toRadians(20.0f * sweep));
            anim.rotateZ((float) Math.toRadians(-15.0f * sweep));
        }
        return anim;
    }

    private static Matrix4f model(KnifeStyle style, Matrix4f anim, float scale) {
        return new Matrix4f().translate(style.fist).mul(anim).rotate(style.rest).scale(scale).translate(-style.gripX, -style.gripY, -0.5f);
    }

    /** Draws the knife in the main-hand slot: deploy flip, CS style slash with a blade trail, inspect. */
    public void render(float swing, float equip, MatrixStack matrices, OrderedRenderCommandQueue queue) {
        KnifeStyle style = KnifeStyle.of(this.knife.getValue());
        if (style == null) return;
        if (swing > 0.0f && this.lastSwing <= 0.0f) {
            this.slashDir = -this.slashDir;
        }
        this.lastSwing = swing;
        matrices.push();
        try {
            matrices.translate(0.56f, -0.52f + equip * -0.6f, -0.72f);
            float scale = style.voxel * this.size.getValue().floatValue();
            int[] colors = this.palette;
            matrices.push();
            try {
                matrices.multiplyPositionMatrix(model(style, this.anim(style, swing, equip), scale));
                queue.submitCustom(matrices, RenderLayers.debugQuads(), (entry, consumer) -> {
                    try {
                        Matrix4f position = entry.getPositionMatrix();
                        for (KnifeMesh part : style.parts) {
                            part.emit(consumer, position, colors);
                        }
                    } catch (Throwable t) {
                        fail(t);
                    }
                });
            } finally {
                matrices.pop();
            }
            if (swing > 0.0f && this.trail.getValue()) {
                this.submitTrail(style, swing, scale, matrices, queue);
            }
        } finally {
            matrices.pop();
        }
    }

    /** A fading ribbon along the blade edge through the last few frames of the slash. */
    private void submitTrail(KnifeStyle style, float swing, float scale, MatrixStack matrices, OrderedRenderCommandQueue queue) {
        final int samples = 9;
        final float span = 0.22f;
        Vector3f[] edgeA = new Vector3f[samples];
        Vector3f[] edgeB = new Vector3f[samples];
        float[] strength = new float[samples];
        for (int k = 0; k < samples; ++k) {
            float t = swing - span * k / (samples - 1);
            if (t < 0.0f) break;
            Matrix4f model = model(style, this.slash(t, this.slashDir), scale);
            edgeA[k] = model.transformPosition(style.edge[0], style.edge[1], 0.5f, new Vector3f());
            edgeB[k] = model.transformPosition(style.edge[2], style.edge[3], 0.5f, new Vector3f());
            strength[k] = trailStrength(t) * (1.0f - (float) k / (samples - 1));
        }
        int accent = this.palette[6];
        int tint = 0xFF000000 | mix(0xFFFFFF, accent & 0xFFFFFF, 0.35f);
        float opacity = this.trailOpacity.getValue().floatValue() / 100.0f;
        queue.submitCustom(matrices, RenderLayers.debugQuads(), (entry, consumer) -> {
            try {
                Matrix4f position = entry.getPositionMatrix();
                for (int k = 0; k + 1 < samples; ++k) {
                    if (edgeA[k + 1] == null) break;
                    int c0 = withAlpha(tint, strength[k] * opacity);
                    int c1 = withAlpha(tint, strength[k + 1] * opacity);
                    vertex(consumer, position, edgeA[k], c0);
                    vertex(consumer, position, edgeB[k], c0);
                    vertex(consumer, position, edgeB[k + 1], c1);
                    vertex(consumer, position, edgeA[k + 1], c1);
                }
            } catch (Throwable t) {
                fail(t);
            }
        });
    }

    private static void vertex(net.minecraft.client.render.VertexConsumer consumer, Matrix4f position, Vector3f p, int color) {
        consumer.vertex(position, p.x, p.y, p.z).color(color);
    }

    private static int withAlpha(int rgb, float alpha) {
        int a = Math.round(MathHelper.clamp(alpha, 0.0f, 1.0f) * 255.0f);
        return a << 24 | rgb & 0xFFFFFF;
    }

    private static int mix(int a, int b, float f) {
        int r = Math.round(((a >> 16) & 0xFF) * (1.0f - f) + ((b >> 16) & 0xFF) * f);
        int g = Math.round(((a >> 8) & 0xFF) * (1.0f - f) + ((b >> 8) & 0xFF) * f);
        int bl = Math.round((a & 0xFF) * (1.0f - f) + (b & 0xFF) * f);
        return r << 16 | g << 8 | bl;
    }
}
