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
    private final NumberSetting inspectKey = addSetting(new NumberSetting("Inspect Key", "GLFW key code that plays the inspect animation (89 = Y, 85 = U, 73 = I)", 89, 32, 348, 1));

    private boolean wasDown;
    private long inspectStart = -1L;
    private int lastSlot = -1;
    private int[] palette = new int[8];

    public CsKnife() {
        super("CS Knife", "Holds a Counter-Strike style knife (simplified: no arm, no slash trail, flat colours)", Category.VISUAL, -1);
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

    /** Draws the knife in the main-hand slot. Same hand motion as vanilla, plus a deploy flip and an inspect. */
    public void render(float swing, float equip, MatrixStack matrices, OrderedRenderCommandQueue queue) {
        KnifeStyle style = KnifeStyle.of(this.knife.getValue());
        if (style == null) return;
        matrices.push();
        try {
            float sqrtSwing = MathHelper.sqrt(swing);
            matrices.translate(-0.4f * MathHelper.sin(sqrtSwing * (float) Math.PI), 0.2f * MathHelper.sin(sqrtSwing * (float) Math.PI * 2.0f), -0.2f * MathHelper.sin(swing * (float) Math.PI));
            matrices.translate(0.56f, -0.52f + equip * -0.6f, -0.72f);
            float sw = MathHelper.sin(swing * swing * (float) Math.PI);
            matrices.multiply(net.minecraft.util.math.RotationAxis.POSITIVE_Y.rotationDegrees(45.0f + sw * -20.0f));
            float h = MathHelper.sin(sqrtSwing * (float) Math.PI);
            matrices.multiply(net.minecraft.util.math.RotationAxis.POSITIVE_Z.rotationDegrees(h * -20.0f));
            matrices.multiply(net.minecraft.util.math.RotationAxis.POSITIVE_X.rotationDegrees(h * -80.0f));
            matrices.multiply(net.minecraft.util.math.RotationAxis.POSITIVE_Y.rotationDegrees(-45.0f));

            Matrix4f anim = new Matrix4f();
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
            float scale = style.voxel * this.size.getValue().floatValue();
            Matrix4f model = new Matrix4f().translate(style.fist).mul(anim).rotate(style.rest).scale(scale).translate(-style.gripX, -style.gripY, -0.5f);
            matrices.multiplyPositionMatrix(model);
            int[] colors = this.palette;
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
    }
}
