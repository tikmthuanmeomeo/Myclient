package com.elysiaaddon.addon.render;

import com.elysiaaddon.addon.core.renderer.ExtendedRenderPipelineBuilder;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.UniformType;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.resource.Resource;
import net.minecraft.resource.ResourceManager;
import net.minecraft.util.Identifier;
import org.apache.commons.io.IOUtils;

public final class ElysiaPipelines {
    public static final String NAMESPACE = "elysia-addon";

    private static final RenderPipeline.Snippet MESH_UNIFORMS = RenderPipeline.builder(new RenderPipeline.Snippet[0])
        .withUniform("MeshData", UniformType.UNIFORM_BUFFER)
        .buildSnippet();

    public static final RenderPipeline CUSTOM_SKY = new ExtendedRenderPipelineBuilder(new RenderPipeline.Snippet[]{MESH_UNIFORMS})
        .withLocation(id("pipeline/custom_sky"))
        .withVertexFormat(VertexFormats.POSITION_TEXTURE_COLOR, VertexFormat.DrawMode.TRIANGLES)
        .withVertexShader(id("shader/core/custom_sky.vsh"))
        .withFragmentShader(id("shader/core/custom_sky.fsh"))
        .withUniform("CustomSkyConfig", UniformType.UNIFORM_BUFFER)
        .withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
        .withDepthWrite(false)
        .withBlend(BlendFunction.TRANSLUCENT)
        .withCull(false)
        .build();

    private static final List<RenderPipeline> ALL_PIPELINES = List.of(CUSTOM_SKY);
    private static volatile boolean compiled = false;

    public static synchronized void ensureCompiled() {
        if (compiled) {
            return;
        }
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null) {
            return;
        }
        ResourceManager resources = mc.getResourceManager();
        if (resources == null) {
            return;
        }
        GpuDevice device = RenderSystem.getDevice();
        if (device == null) {
            return;
        }
        for (RenderPipeline pipeline : ALL_PIPELINES) {
            try {
                device.precompilePipeline(pipeline, (identifier, shaderType) -> readShaderSource(resources, identifier));
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
        compiled = true;
    }

    private static String readShaderSource(ResourceManager resources, Identifier identifier) {
        Optional<Resource> resourceOpt = resources.getResource(identifier);
        if (resourceOpt.isEmpty() && identifier.getPath().startsWith("shaders/")) {
            Identifier alt = Identifier.of(identifier.getNamespace(), "shader/" + identifier.getPath().substring("shaders/".length()));
            resourceOpt = resources.getResource(alt);
        } else if (resourceOpt.isEmpty() && identifier.getPath().startsWith("shader/")) {
            Identifier alt = Identifier.of(identifier.getNamespace(), "shaders/" + identifier.getPath().substring("shader/".length()));
            resourceOpt = resources.getResource(alt);
        }
        if (resourceOpt.isPresent()) {
            try (InputStream in = resourceOpt.get().getInputStream()) {
                return IOUtils.toString(in, StandardCharsets.UTF_8);
            } catch (IOException e) {
                throw new RuntimeException("Failed to read shader " + identifier, e);
            }
        }
        String cpPath = "/assets/" + identifier.getNamespace() + "/" + identifier.getPath();
        try (InputStream in = ElysiaPipelines.class.getResourceAsStream(cpPath)) {
            if (in != null) {
                return IOUtils.toString(in, StandardCharsets.UTF_8);
            }
        } catch (IOException ignored) {
            // fallthrough
        }
        throw new RuntimeException("Shader resource not found: " + identifier);
    }

    public static Identifier id(String path) {
        return Identifier.of(NAMESPACE, path);
    }

    private ElysiaPipelines() {
    }
}
