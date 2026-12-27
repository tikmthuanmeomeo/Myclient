package dev.horizon;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.OptionalInt;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.UniformType;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;

/** One full-screen fragment shader that reads the depth buffer and draws into a texture. Render thread only. */
public final class ScreenPass {
    private final String name;
    private final int floats;
    private final boolean blend, mask;
    private RenderPipeline pipeline;
    private GpuBuffer uniforms;
    private boolean broken;

    /**
     * @param name shader assets/horizon/shaders/core/name.fsh with a uniform block called Data of 4-float rows
     * @param blend mix with what is already there instead of overwriting
     * @param mask the shader also reads a MaskSampler made by an earlier pass
     */
    public ScreenPass(String name, int rows, boolean blend, boolean mask) {
        this.name = name;
        this.floats = rows * 4;
        this.blend = blend;
        this.mask = mask;
    }

    public ScreenPass(String name, int rows) {
        this(name, rows, true, false);
    }

    /** Draws over the game picture. */
    public void draw(float... data) {
        draw(MinecraftClient.getInstance().getFramebuffer().getColorAttachmentView(), null, data);
    }

    public void draw(GpuTextureView output, GpuTextureView maskView, float... data) {
        if (broken) return;
        try {
            if (pipeline == null) build();
            ByteBuffer bytes = ByteBuffer.allocateDirect(floats * 4).order(ByteOrder.nativeOrder());
            for (int i = 0; i < floats; i++) bytes.putFloat(i < data.length ? data[i] : 0f);
            bytes.flip();
            CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
            encoder.writeToBuffer(uniforms.slice(), bytes);
            Framebuffer game = MinecraftClient.getInstance().getFramebuffer();
            try (RenderPass pass = encoder.createRenderPass(() -> "horizon " + name, output, OptionalInt.empty())) {
                pass.setPipeline(pipeline);
                pass.bindTexture("DepthSampler", game.getDepthAttachmentView(), RenderSystem.getSamplerCache().get(FilterMode.NEAREST));
                if (mask) pass.bindTexture("MaskSampler", maskView, RenderSystem.getSamplerCache().get(FilterMode.NEAREST));
                pass.setUniform("Data", uniforms);
                pass.draw(0, 3);
            }
        } catch (Exception e) {
            // never crash the game over a decoration
            broken = true;
            org.slf4j.LoggerFactory.getLogger("Horizon").error("Shader pass {} disabled", name, e);
        }
    }

    private void build() {
        RenderPipeline.Builder builder = RenderPipeline.builder()
            .withLocation(Identifier.of("horizon", "pipeline/" + name))
            .withVertexShader("core/screenquad")
            .withFragmentShader(Identifier.of("horizon", "core/" + name))
            .withSampler("DepthSampler")
            .withUniform("Data", UniformType.UNIFORM_BUFFER)
            .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
            .withDepthWrite(false)
            .withVertexFormat(VertexFormats.EMPTY, VertexFormat.DrawMode.TRIANGLES);
        if (mask) builder.withSampler("MaskSampler");
        if (blend) builder.withBlend(BlendFunction.TRANSLUCENT);
        else builder.withoutBlend();
        pipeline = builder.build();
        uniforms = RenderSystem.getDevice().createBuffer(() -> "horizon " + name, GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, floats * 4);
    }
}
