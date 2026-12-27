package dev.horizon.modules;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.textures.TextureFormat;
import dev.horizon.ScreenPass;
import dev.horizon.Theme;
import dev.zenoware.module.Category;
import dev.zenoware.module.ModeSetting;
import dev.zenoware.module.Module;
import dev.zenoware.module.NumberSetting;
import net.minecraft.client.MinecraftClient;

/**
 * Animated glow around the first-person hand and whatever it holds. Right after the hand is drawn the depth buffer
 * contains nothing but the hand, so one full-screen pass can trace its edge.
 */
public final class HandOutline extends Module {
    private static HandOutline instance;

    private final ModeSetting style = addSetting(new ModeSetting("Style", "How the glow moves", "Flow", "Flow", "Rainbow", "Pulse", "Fire", "Solid"));
    private final NumberSetting width = addSetting(new NumberSetting("Glow Size", "Width of the glow in pixels", 14.0, 2.0, 32.0, 1.0));
    private final NumberSetting speed = addSetting(new NumberSetting("Speed", "Animation speed", 1.0, 0.1, 4.0, 0.1));
    private final NumberSetting fill = addSetting(new NumberSetting("Fill", "Tint over the hand, %", 0.0, 0.0, 60.0, 5.0));

    // first pass: nearest hand pixel along each row, at half resolution; second pass: combine the rows
    private final ScreenPass rows = new ScreenPass("hand_rows", 1, false, false);
    private final ScreenPass pass = new ScreenPass("hand_outline", 2, true, true);
    private GpuTexture maskTexture;
    private GpuTextureView maskView;

    public HandOutline() {
        super("Hand Outline", "Animated glow around your hand", Category.VISUAL, -1);
        instance = this;
    }

    /** Called on the render thread straight after the hand has been drawn. */
    public static void afterHand() {
        HandOutline m = instance;
        if (m == null || !m.isRuntimeActive()) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (!mc.options.getPerspective().isFirstPerson() || mc.options.hudHidden) return;
        int color = Theme.accent();
        float time = (System.nanoTime() % 3_600_000_000_000L) / 1.0e9f * m.speed.getValue().floatValue();
        int mode = m.style.is("Flow") ? 0 : m.style.is("Rainbow") ? 1 : m.style.is("Pulse") ? 2 : m.style.is("Fire") ? 3 : 4;
        float glow = m.width.getValue().floatValue();
        int w = Math.max(1, mc.getWindow().getFramebufferWidth() / 2), h = Math.max(1, mc.getWindow().getFramebufferHeight() / 2);
        m.ensureMask(w, h);
        // the fire style flickers past the set width
        float radius = (float) Math.ceil(glow * (mode == 3 ? 1.2f : 1.0f) / 2.0f);
        m.rows.draw(m.maskView, null, radius, 0f, 0f, 0f);
        m.pass.draw(mc.getFramebuffer().getColorAttachmentView(), m.maskView,
            ((color >> 16) & 255) / 255f, ((color >> 8) & 255) / 255f, (color & 255) / 255f, 1f,
            glow, m.fill.getValue().floatValue() / 100f, time, mode);
    }

    private void ensureMask(int w, int h) {
        if (maskTexture != null && maskTexture.getWidth(0) == w && maskTexture.getHeight(0) == h) return;
        if (maskTexture != null) {
            maskView.close();
            maskTexture.close();
        }
        maskTexture = RenderSystem.getDevice().createTexture(() -> "horizon hand mask",
            GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_RENDER_ATTACHMENT, TextureFormat.RGBA8, w, h, 1, 1);
        maskView = RenderSystem.getDevice().createTextureView(maskTexture);
    }
}
