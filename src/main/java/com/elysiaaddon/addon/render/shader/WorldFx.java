package com.elysiaaddon.addon.render.shader;

import com.elysiaaddon.addon.render.shader.RawFramebufferUtil;
import com.elysiaaddon.addon.render.shader.RawGlStateCapture;
import com.elysiaaddon.addon.render.shader.Shader;
import com.elysiaaddon.addon.render.shader.SkyShaderRenderer;
import com.elysiaaddon.addon.utils.cosmetic.TmdlModel;
import com.mojang.blaze3d.opengl.GlStateManager;
import java.nio.FloatBuffer;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.MinecraftClient;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL31;
import org.lwjgl.opengl.GL33;
import org.lwjgl.system.MemoryUtil;

public final class WorldFx {
    public static final String TRAIL = "trail";
    public static final String RING = "jumpring";
    public static final String WEATHER = "weather";
    public static final String BURST = "burst";
    public static final String AURA_PARTICLES = "aurap";
    public static final String TARGET = "target";
    public static final String AURA = "aura";
    public static final String KILL = "killfx";
    public static final String BEATS = "beats";
    public static final String CORPSE = "corpse";
    public static final String CRYSTAL = "crystal";
    public static final String CRYSTAL_POP = "crystalpop";
    public static final String CRYSTAL_SKIN = "crystalskin";
    public static final String HOLOPET = "holopet";
    public static final String MODEL_TEX = "model_tex";
    private static final int FLOATS = 11;
    private static FloatBuffer buf = MemoryUtil.memAllocFloat((int)67584);
    private static int verts = 0;
    private static final Map<String, Shader> shaders = new HashMap<String, Shader>();
    private static final Set<String> failed = new HashSet<String>();
    private static int vao = 0;
    private static int vbo = 0;
    private static final Matrix4f viewProj = new Matrix4f();
    private static final float[] mat = new float[16];
    private static final float[] axR = new float[3];
    private static final float[] axU = new float[3];
    private static final float[] axF = new float[3];
    private static int emptyVao = 0;
    private static int linearSampler = 0;
    private static int nearestSampler = 0;
    private static int modelLinearSampler = 0;

    private WorldFx() {
    }

    public static void begin() {
        buf.clear();
        verts = 0;
    }

    public static boolean isEmpty() {
        return verts == 0;
    }

    public static void vertex(float x, float y, float z, float u, float v, float r, float g, float b, float a, float aux0, float aux1) {
        if (buf.remaining() < 11) {
            buf = MemoryUtil.memRealloc((FloatBuffer)buf, (int)(buf.capacity() * 2));
        }
        buf.put(x).put(y).put(z).put(u).put(v).put(r).put(g).put(b).put(a).put(aux0).put(aux1);
        ++verts;
    }

    /*
     * WARNING - Removed try catching itself - possible behaviour change.
     */
    public static void flushTextured(String name, boolean isThroughWalls, int tex, Consumer<Shader> consumer) {
        if (tex == 0) {
            WorldFx.begin();
        } else {
            int prevSampler = 0;
            try {
                GlStateManager._activeTexture((int)33984);
                prevSampler = GL11.glGetInteger((int)35097);
                int prevTex = GL11.glGetInteger((int)32873);
                if (linearSampler == 0) {
                    linearSampler = GL33.glGenSamplers();
                    GL33.glSamplerParameteri((int)linearSampler, (int)10241, (int)9729);
                    GL33.glSamplerParameteri((int)linearSampler, (int)10240, (int)9729);
                    GL33.glSamplerParameteri((int)linearSampler, (int)10242, (int)33071);
                    GL33.glSamplerParameteri((int)linearSampler, (int)10243, (int)33071);
                }
                GlStateManager._bindTexture((int)tex);
                GL33.glBindSampler((int)0, (int)linearSampler);
                WorldFx.flush(name, isThroughWalls, consumer);
                GlStateManager._activeTexture((int)33984);
                GlStateManager._bindTexture((int)prevTex);
            }
            finally {
                GL33.glBindSampler((int)0, (int)prevSampler);
            }
        }
    }

    public static void flush(String name, boolean isThroughWalls, Consumer<Shader> consumer) {
        WorldFx.flushMesh(name, isThroughWalls, false, consumer);
    }

    public static void flushTexturedMesh(String name, boolean isThroughWalls, boolean depthWrite, int tex, boolean nearestFilter, Consumer<Shader> consumer) {
        int sampler;
        if (tex == 0) {
            WorldFx.flushMeshInternal(name, isThroughWalls, depthWrite, 0, 0, consumer);
            return;
        }
        if (nearestFilter) {
            if (nearestSampler == 0) {
                nearestSampler = GL33.glGenSamplers();
                GL33.glSamplerParameteri((int)nearestSampler, (int)10241, (int)9728);
                GL33.glSamplerParameteri((int)nearestSampler, (int)10240, (int)9728);
                GL33.glSamplerParameteri((int)nearestSampler, (int)10242, (int)10497);
                GL33.glSamplerParameteri((int)nearestSampler, (int)10243, (int)10497);
            }
            sampler = nearestSampler;
        } else {
            if (modelLinearSampler == 0) {
                modelLinearSampler = GL33.glGenSamplers();
                GL33.glSamplerParameteri((int)modelLinearSampler, (int)10241, (int)9729);
                GL33.glSamplerParameteri((int)modelLinearSampler, (int)10240, (int)9729);
                GL33.glSamplerParameteri((int)modelLinearSampler, (int)10242, (int)10497);
                GL33.glSamplerParameteri((int)modelLinearSampler, (int)10243, (int)10497);
            }
            sampler = modelLinearSampler;
        }
        WorldFx.flushMeshInternal(name, isThroughWalls, depthWrite, tex, sampler, consumer);
    }

    public static void emitModel(TmdlModel model, Matrix4f[] partTransforms) {
        if (model == null || partTransforms == null || partTransforms.length == 0) {
            return;
        }
        WorldFx.emitModelGroup(model, 0, model.indices.length, partTransforms);
    }

    public static void emitModelGroup(TmdlModel model, int indexStart, int indexCount, Matrix4f[] partTransforms) {
        if (model == null || partTransforms == null || partTransforms.length == 0) {
            return;
        }
        if (indexStart < 0 || indexCount <= 0) {
            return;
        }
        float[] pos = model.positions;
        float[] nrm = model.normals;
        float[] uvs = model.uvs;
        byte[] cols = model.colors;
        int[] idx = model.indices;
        float minY = model.minY;
        float invSizeY = 1.0f / Math.max(1.0E-4f, model.sizeY);
        int numParts = model.parts != null ? model.parts.size() : 0;
        Vector3f vp = new Vector3f();
        Vector3f vp2 = new Vector3f();
        Vector3f vn = new Vector3f();
        int end = Math.min(idx.length, indexStart + indexCount);
        int i = indexStart;
        while (i + 2 < end) {
            WorldFx.emitModelVertex(pos, nrm, uvs, cols, idx[i], minY, invSizeY, numParts, partTransforms, vp, vp2, vn);
            WorldFx.emitModelVertex(pos, nrm, uvs, cols, idx[i + 1], minY, invSizeY, numParts, partTransforms, vp, vp2, vn);
            WorldFx.emitModelVertex(pos, nrm, uvs, cols, idx[i + 2], minY, invSizeY, numParts, partTransforms, vp, vp2, vn);
            i += 3;
        }
    }

    private static void emitModelVertex(float[] pos, float[] nrm, float[] uvs, byte[] cols, int vi, float minY, float invSizeY, int numParts, Matrix4f[] partTransforms, Vector3f vp, Vector3f vp2, Vector3f vn) {
        float lx = pos[vi * 3];
        float ly = pos[vi * 3 + 1];
        float lz = pos[vi * 3 + 2];
        float nx = nrm[vi * 3];
        float ny = nrm[vi * 3 + 1];
        float nz = nrm[vi * 3 + 2];
        float normY = Math.max(0.0f, Math.min(1.0f, (ly - minY) * invSizeY));
        float u = uvs[vi * 2];
        float v = uvs[vi * 2 + 1];
        float b0Norm = (float)(cols[vi * 4] & 0xFF) / 255.0f;
        float ao = Math.max(0.3f, (float)(cols[vi * 4 + 2] & 0xFF) / 255.0f);
        int b3 = cols[vi * 4 + 3] & 0xFF;
        if (numParts == 2 && partTransforms.length >= 2 && b3 > 0) {
            float w = (float)b3 / 255.0f;
            vp.set(lx, ly, lz);
            partTransforms[0].transformPosition(vp);
            vp2.set(lx, ly, lz);
            partTransforms[1].transformPosition(vp2);
            vp.lerp((Vector3fc)vp2, w);
            vn.set(nx, ny, nz);
            partTransforms[w > 0.5f ? 1 : 0].transformDirection(vn);
        } else {
            int pIdx = numParts >= 3 ? Math.min(b3, partTransforms.length - 1) : 0;
            Matrix4f transform = partTransforms[pIdx];
            vp.set(lx, ly, lz);
            transform.transformPosition(vp);
            vn.set(nx, ny, nz);
            transform.transformDirection(vn);
        }
        float nLen = (float)Math.sqrt(vn.x * vn.x + vn.y * vn.y + vn.z * vn.z);
        if (nLen > 1.0E-5f) {
            vn.x /= nLen;
            vn.y /= nLen;
            vn.z /= nLen;
        } else {
            vn.set(0.0f, 1.0f, 0.0f);
        }
        WorldFx.vertex(vp.x, vp.y, vp.z, u, v, vn.x, vn.y, vn.z, ao, b0Norm, normY);
    }

    public static void flushMesh(String name, boolean isThroughWalls, boolean depthWrite, Consumer<Shader> consumer) {
        WorldFx.flushMeshInternal(name, isThroughWalls, depthWrite, 0, 0, consumer);
    }

    /*
     * WARNING - Removed try catching itself - possible behaviour change.
     */
    private static void flushMeshInternal(String name, boolean isThroughWalls, boolean depthWrite, int tex, int sampler, Consumer<Shader> consumer) {
        if (verts == 0) {
            buf.clear();
            verts = 0;
            return;
        }
        try {
            Shader shader = WorldFx.shader(name);
            if (shader == null) {
                return;
            }
            if (!SkyShaderRenderer.levelViewProjection(viewProj)) {
                return;
            }
            Framebuffer mainRenderTarget = MinecraftClient.getInstance().getFramebuffer();
            if (mainRenderTarget == null) {
                return;
            }
            int prevSampler = 0;
            try (RawGlStateCapture capture = RawGlStateCapture.capture();){
                if (RawFramebufferUtil.bindDirect(mainRenderTarget)) {
                    GlStateManager._disableScissorTest();
                    GlStateManager._disableCull();
                    GlStateManager._depthMask((!isThroughWalls && depthWrite ? 1 : 0) != 0);
                    if (isThroughWalls) {
                        GlStateManager._disableDepthTest();
                    } else {
                        GlStateManager._enableDepthTest();
                        GlStateManager._depthFunc((int)515);
                    }
                    GlStateManager._enableBlend();
                    GlStateManager._blendFuncSeparate((int)1, (int)771, (int)1, (int)771);
                    GL14.glBlendEquation((int)32774);
                    if (tex != 0) {
                        GlStateManager._activeTexture((int)33984);
                        prevSampler = GL11.glGetInteger((int)35097);
                        GlStateManager._bindTexture((int)tex);
                        GL11.glBindTexture((int)3553, (int)tex);
                        GL33.glBindSampler((int)0, (int)sampler);
                    }
                    if (vao == 0) {
                        WorldFx.createVao();
                    }
                    buf.flip();
                    GL30.glBindVertexArray((int)vao);
                    GL15.glBindBuffer((int)34962, (int)vbo);
                    GL15.glBufferData((int)34962, (FloatBuffer)buf, (int)35040);
                    shader.bind();
                    shader.setUniformMatrix4f("uViewProj", viewProj.get(mat));
                    WorldFx.setAxes(shader);
                    if (consumer != null) {
                        consumer.accept(shader);
                    }
                    GL11.glDrawArrays((int)4, (int)0, (int)verts);
                    shader.unbind();
                    GL30.glBindVertexArray((int)0);
                }
            }
            finally {
                if (tex != 0) {
                    GL33.glBindSampler((int)0, (int)prevSampler);
                }
            }
        }
        catch (Throwable throwable) {
        }
        finally {
            buf.clear();
            verts = 0;
        }
    }

    public static void emitTmdl(TmdlModel model, Matrix4f[] partTransforms, Matrix3f[] partNormals) {
        if (model == null || partTransforms == null || partTransforms.length == 0) {
            return;
        }
        float[] pos = model.positions;
        float[] nrm = model.normals;
        byte[] cols = model.colors;
        int[] idx = model.indices;
        float minY = model.minY;
        float invSizeY = 1.0f / Math.max(1.0E-4f, model.sizeY);
        Vector3f vp = new Vector3f();
        Vector3f vn = new Vector3f();
        int triCount = idx.length / 3;
        for (int t = 0; t < triCount; ++t) {
            int i0 = idx[t * 3];
            int i1 = idx[t * 3 + 1];
            int i2 = idx[t * 3 + 2];
            WorldFx.emitTmdlVertex(pos, nrm, cols, i0, minY, invSizeY, partTransforms, partNormals, vp, vn);
            WorldFx.emitTmdlVertex(pos, nrm, cols, i1, minY, invSizeY, partTransforms, partNormals, vp, vn);
            WorldFx.emitTmdlVertex(pos, nrm, cols, i2, minY, invSizeY, partTransforms, partNormals, vp, vn);
        }
    }

    private static void emitTmdlVertex(float[] pos, float[] nrm, byte[] cols, int vi, float minY, float invSizeY, Matrix4f[] partTransforms, Matrix3f[] partNormals, Vector3f vp, Vector3f vn) {
        float lx = pos[vi * 3];
        float ly = pos[vi * 3 + 1];
        float lz = pos[vi * 3 + 2];
        float normY = Math.max(0.0f, Math.min(1.0f, (ly - minY) * invSizeY));
        int aoByte = cols[vi * 4] & 0xFF;
        int matId = cols[vi * 4 + 1] & 0xFF;
        int partId = cols[vi * 4 + 2] & 0xFF;
        float ao = aoByte > 0 ? (float)aoByte / 255.0f : 1.0f;
        int pIdx = Math.min(partId, partTransforms.length - 1);
        Matrix4f transform = partTransforms[pIdx];
        Matrix3f normalMat = partNormals[pIdx];
        vp.set(lx, ly, lz);
        transform.transformPosition(vp);
        vn.set(nrm[vi * 3], nrm[vi * 3 + 1], nrm[vi * 3 + 2]);
        normalMat.transform(vn);
        if (vn.lengthSquared() > 1.0E-6f) {
            vn.normalize();
        } else {
            vn.set(0.0f, 1.0f, 0.0f);
        }
        WorldFx.vertex(vp.x, vp.y, vp.z, ao, 0.0f, vn.x, vn.y, vn.z, 1.0f, matId, normY);
    }

    public static void drawInstanced(String name, int instances, boolean isThroughWalls, int tex, Consumer<Shader> consumer) {
        if (instances <= 0) {
            return;
        }
        try {
            Shader shader = WorldFx.shader(name);
            if (shader == null) {
                return;
            }
            if (!SkyShaderRenderer.levelViewProjection(viewProj)) {
                return;
            }
            Framebuffer mainRenderTarget = MinecraftClient.getInstance().getFramebuffer();
            if (mainRenderTarget == null) {
                return;
            }
            try (RawGlStateCapture capture = RawGlStateCapture.capture();){
                if (RawFramebufferUtil.bindDirect(mainRenderTarget)) {
                    GlStateManager._disableScissorTest();
                    GlStateManager._disableCull();
                    GlStateManager._depthMask((boolean)false);
                    if (isThroughWalls) {
                        GlStateManager._disableDepthTest();
                    } else {
                        GlStateManager._enableDepthTest();
                        GlStateManager._depthFunc((int)515);
                    }
                    GlStateManager._enableBlend();
                    GlStateManager._blendFuncSeparate((int)1, (int)771, (int)1, (int)771);
                    GL14.glBlendEquation((int)32774);
                    if (emptyVao == 0) {
                        emptyVao = GL30.glGenVertexArrays();
                    }
                    GL30.glBindVertexArray((int)emptyVao);
                    int prevSampler = 0;
                    if (tex != 0) {
                        GlStateManager._activeTexture((int)33984);
                        prevSampler = GL11.glGetInteger((int)35097);
                        GlStateManager._bindTexture((int)tex);
                        GL33.glBindSampler((int)0, (int)0);
                    }
                    shader.bind();
                    shader.setUniformMatrix4f("uViewProj", viewProj.get(mat));
                    WorldFx.setAxes(shader);
                    if (consumer != null) {
                        consumer.accept(shader);
                    }
                    GL31.glDrawArraysInstanced((int)5, (int)0, (int)4, (int)instances);
                    shader.unbind();
                    GL30.glBindVertexArray((int)0);
                    if (tex != 0) {
                        GL33.glBindSampler((int)0, (int)prevSampler);
                    }
                }
            }
        }
        catch (Throwable throwable) {
            // empty catch block
        }
    }

    private static void setAxes(Shader shader) {
        SkyShaderRenderer.cameraAxes(axR, axU, axF);
        shader.setUniform3f("uRight", axR[0], axR[1], axR[2]);
        shader.setUniform3f("uUp", axU[0], axU[1], axU[2]);
        shader.setUniform3f("uFwd", axF[0], axF[1], axF[2]);
    }

    public static void axes(float[] right, float[] up, float[] fwd) {
        SkyShaderRenderer.cameraAxes(right, up, fwd);
    }

    private static void createVao() {
        vao = GL30.glGenVertexArrays();
        vbo = GL15.glGenBuffers();
        GL30.glBindVertexArray((int)vao);
        GL15.glBindBuffer((int)34962, (int)vbo);
        GL20.glEnableVertexAttribArray((int)0);
        GL20.glVertexAttribPointer((int)0, (int)3, (int)5126, (boolean)false, (int)44, (long)0L);
        GL20.glEnableVertexAttribArray((int)1);
        GL20.glVertexAttribPointer((int)1, (int)2, (int)5126, (boolean)false, (int)44, (long)12L);
        GL20.glEnableVertexAttribArray((int)2);
        GL20.glVertexAttribPointer((int)2, (int)4, (int)5126, (boolean)false, (int)44, (long)20L);
        GL20.glEnableVertexAttribArray((int)3);
        GL20.glVertexAttribPointer((int)3, (int)2, (int)5126, (boolean)false, (int)44, (long)36L);
        GL30.glBindVertexArray((int)0);
    }

    private static Shader shader(String name) {
        Shader shader = shaders.get(name);
        if (shader == null && !failed.contains(name)) {
            try {
                shader = new Shader("worldfx", name);
                shaders.put(name, shader);
            }
            catch (Exception exception) {
                failed.add(name);
            }
            return shader;
        }
        return shader;
    }
}

