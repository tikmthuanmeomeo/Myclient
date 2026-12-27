package dev.horizon;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.OptionalInt;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.UniformType;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;

/** One full-screen fragment shader that reads the depth buffer and draws over the picture. Render thread only. */
public final class ScreenPass {
    private final String name;
    private final int floats;
    private RenderPipeline pipeline;
    private GpuBuffer uniforms;
    private boolean broken;

    /** @param name shader assets/horizon/shaders/core/name.fsh with a uniform block called Data of 4-float rows */
    public ScreenPass(String name, int rows) {
        this.name = name;
        this.floats = rows * 4;
    }

    public void draw(float... data) {
        if (broken) return;
        try {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (pipeline == null) {
                pipeline = RenderPipeline.builder()
                    .withLocation(Identifier.of("horizon", "pipeline/" + name))
                    .withVertexShader("core/screenquad")
                    .withFragmentShader(Identifier.of("horizon", "core/" + name))
                    .withSampler("DepthSampler")
                    .withUniform("Data", UniformType.UNIFORM_BUFFER)
                    .withBlend(BlendFunction.TRANSLUCENT)
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                    .withDepthWrite(false)
                    .withVertexFormat(VertexFormats.EMPTY, VertexFormat.DrawMode.TRIANGLES)
                    .build();
                uniforms = RenderSystem.getDevice().createBuffer(() -> "horizon " + name,
                    GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, floats * 4);
            }
            ByteBuffer bytes = ByteBuffer.allocateDirect(floats * 4).order(ByteOrder.nativeOrder());
            for (int i = 0; i < floats; i++) bytes.putFloat(i < data.length ? data[i] : 0f);
            bytes.flip();
            CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
            encoder.writeToBuffer(uniforms.slice(), bytes);
            Framebuffer target = mc.getFramebuffer();
            try (RenderPass pass = encoder.createRenderPass(() -> "horizon " + name, target.getColorAttachmentView(), OptionalInt.empty())) {
                pass.setPipeline(pipeline);
                pass.bindTexture("DepthSampler", target.getDepthAttachmentView(), RenderSystem.getSamplerCache().get(FilterMode.NEAREST));
                pass.setUniform("Data", uniforms);
                pass.draw(0, 3);
            }
        } catch (Exception e) {
            // never crash the game over a decoration
            broken = true;
            org.slf4j.LoggerFactory.getLogger("Horizon").error("Shader pass {} disabled", name, e);
        }
    }
}
