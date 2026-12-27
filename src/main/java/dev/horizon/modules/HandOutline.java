package dev.horizon.modules;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.horizon.Theme;
import dev.zenoware.module.BooleanSetting;
import dev.zenoware.module.Category;
import dev.zenoware.module.Module;
import dev.zenoware.module.NumberSetting;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.OptionalInt;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.UniformType;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;

/**
 * Outlines the first-person hand and whatever it holds. Right after the hand is drawn the depth buffer contains
 * nothing but the hand, so one full-screen pass can trace its edge.
 */
public final class HandOutline extends Module {
    private static HandOutline instance;

    private final NumberSetting width = addSetting(new NumberSetting("Width", "Thickness of the line in pixels", 2.0, 1.0, 6.0, 1.0));
    private final NumberSetting fill = addSetting(new NumberSetting("Fill", "Tint over the hand, %", 0.0, 0.0, 60.0, 5.0));
    private final BooleanSetting white = addSetting(new BooleanSetting("White", "White line instead of the client colour", false));

    private RenderPipeline pipeline;
    private GpuBuffer uniforms;
    private boolean broken;

    public HandOutline() {
        super("Hand Outline", "Glowing edge around your hand", Category.VISUAL, -1);
        instance = this;
    }

    /** Called on the render thread straight after the hand has been drawn. */
    public static void afterHand() {
        HandOutline m = instance;
        if (m == null || m.broken || !m.isRuntimeActive()) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (!mc.options.getPerspective().isFirstPerson() || mc.options.hudHidden) return;
        try {
            m.draw(mc);
        } catch (Exception e) {
            // never crash the game over a decoration
            m.broken = true;
            org.slf4j.LoggerFactory.getLogger("Horizon").error("Hand Outline disabled", e);
        }
    }

    private void draw(MinecraftClient mc) {
        if (pipeline == null) {
            pipeline = RenderPipeline.builder()
                .withLocation(Identifier.of("horizon", "pipeline/hand_outline"))
                .withVertexShader("core/screenquad")
                .withFragmentShader(Identifier.of("horizon", "core/hand_outline"))
                .withSampler("DepthSampler")
                .withUniform("HandOutline", UniformType.UNIFORM_BUFFER)
                .withBlend(BlendFunction.TRANSLUCENT)
                .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                .withDepthWrite(false)
                .withVertexFormat(VertexFormats.EMPTY, VertexFormat.DrawMode.TRIANGLES)
                .build();
            uniforms = RenderSystem.getDevice().createBuffer(() -> "horizon hand outline",
                GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, 32);
        }
        int color = white.getValue() ? 0xFFFFFFFF : Theme.accent();
        ByteBuffer data = ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder());
        data.putFloat(((color >> 16) & 255) / 255f).putFloat(((color >> 8) & 255) / 255f).putFloat((color & 255) / 255f).putFloat(1f);
        data.putFloat(width.getValue().floatValue()).putFloat(fill.getValue().floatValue() / 100f).putFloat(0f).putFloat(0f);
        data.flip();
        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        encoder.writeToBuffer(uniforms.slice(), data);
        Framebuffer target = mc.getFramebuffer();
        try (RenderPass pass = encoder.createRenderPass(() -> "horizon hand outline", target.getColorAttachmentView(), OptionalInt.empty())) {
            pass.setPipeline(pipeline);
            pass.bindTexture("DepthSampler", target.getDepthAttachmentView(), RenderSystem.getSamplerCache().get(FilterMode.NEAREST));
            pass.setUniform("HandOutline", uniforms);
            pass.draw(0, 3);
        }
    }
}
