package com.elysiaaddon.addon.render.shader;

import com.elysiaaddon.addon.modules.visual.SkyShaders;
import com.elysiaaddon.addon.render.shader.RawFramebufferUtil;
import com.elysiaaddon.addon.render.shader.RawGlStateCapture;
import com.elysiaaddon.addon.render.shader.SkyProgram;
import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.MinecraftClient;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.joml.Vector4f;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL33;

public final class SkyShaderRenderer {
    private static final Matrix4f levelProjection = new Matrix4f();
    private static boolean haveProjection = false;
    private static final Matrix4f viewRotation = new Matrix4f();
    private static boolean activeThisFrame = false;
    private static boolean activeLastFrame = false;
    private static final Map<String, SkyProgram> programs = new HashMap<String, SkyProgram>();
    private static final Set<String> failed = new HashSet<String>();
    private static SkyProgram upscaleProgram;
    private static boolean upscaleFailed;
    private static int noiseTex;
    private static int samplerRepeat;
    private static int samplerClamp;
    private static int vao;
    private static int vbo;
    private static int lowFbo;
    private static int lowTex;
    private static int lowW;
    private static int lowH;
    private static long lastNanos;
    private static double animTime;
    private static double celestialAngle;
    private static final Matrix4f tmpVP;
    private static final Matrix4f tmpInv;
    private static final Matrix3f tmpCel;
    private static final float[] mat4;
    private static final float[] mat3;
    private static final Vector3f CELESTIAL_AXIS;
    private static float dirSign;
    private static final Matrix4f projForPixel;
    private static final Vector4f tmpA;
    private static final Vector4f tmpB;

    private SkyShaderRenderer() {
    }

    public static void beginFrame(Matrix4fc viewRot, Matrix4fc proj) {
        activeLastFrame = activeThisFrame;
        activeThisFrame = false;
        if (viewRot != null) {
            viewRotation.set(viewRot);
        }
        if (proj != null) {
            levelProjection.set(proj);
            haveProjection = true;
        }
    }

    public static void captureProjection(Matrix4fc proj) {
        levelProjection.set(proj);
        haveProjection = true;
    }

    public static boolean levelViewProjection(Matrix4f out) {
        if (!haveProjection) {
            return false;
        }
        levelProjection.mul((Matrix4fc)viewRotation, out);
        return out.isFinite();
    }

    public static boolean levelProjection(Matrix4f out) {
        if (!haveProjection) {
            return false;
        }
        out.set((Matrix4fc)levelProjection);
        return out.isFinite();
    }

    public static void cameraAxes(float[] axR, float[] axU, float[] axF) {
        axR[0] = viewRotation.m00();
        axR[1] = viewRotation.m10();
        axR[2] = viewRotation.m20();
        axU[0] = viewRotation.m01();
        axU[1] = viewRotation.m11();
        axU[2] = viewRotation.m21();
        axF[0] = -viewRotation.m02();
        axF[1] = -viewRotation.m12();
        axF[2] = -viewRotation.m22();
    }

    public static boolean isActiveThisFrame() {
        return activeThisFrame;
    }

    public static boolean wasActiveLastFrame() {
        return activeLastFrame && SkyShaders.active();
    }

    public static boolean tryRender(boolean isEnd) {
        boolean ok;
        if (!SkyShaders.active()) {
            return false;
        }
        if (!SkyShaders.isRaymarching()) {
            return false;
        }
        if (isEnd && !SkyShaders.allowEndSky()) {
            return false;
        }
        try {
            ok = SkyShaderRenderer.draw();
        }
        catch (Throwable t) {
            ok = false;
        }
        activeThisFrame = ok;
        return ok;
    }

    private static boolean draw() {
        RenderSystem.assertOnRenderThread();
        Framebuffer mainFbo = MinecraftClient.getInstance().getFramebuffer();
        if (mainFbo == null || mainFbo.textureWidth <= 0 || mainFbo.textureHeight <= 0) {
            return false;
        }
        String preset = SkyShaders.preset();
        String shaderKey = SkyShaders.cleanName(preset);
        if (failed.contains(shaderKey)) {
            return false;
        }
        if (!SkyShaderRenderer.computeMatrices()) {
            return false;
        }
        SkyShaderRenderer.tickClocks();
        try (RawGlStateCapture capture = RawGlStateCapture.capture();){
            SkyProgram upscale;
            SkyProgram prog = SkyShaderRenderer.program(shaderKey);
            if (prog == null || !SkyShaderRenderer.ensureCommon()) {
                boolean bl = false;
                return bl;
            }
            float full = SkyShaders.getFull();
            boolean lowRes = full < 0.999f && !upscaleFailed;
            int width = mainFbo.textureWidth;
            int height = mainFbo.textureHeight;
            int targetW = lowRes ? Math.max(1, Math.round((float)width * full)) : width;
            int targetH = lowRes ? Math.max(1, Math.round((float)height * full)) : height;
            GlStateManager._disableDepthTest();
            GlStateManager._depthMask((boolean)false);
            GlStateManager._disableBlend();
            GlStateManager._disableCull();
            GlStateManager._disableScissorTest();
            GL11.glColorMask((boolean)true, (boolean)true, (boolean)true, (boolean)true);
            if (lowRes && !SkyShaderRenderer.ensureLowTarget(targetW, targetH)) {
                lowRes = false;
                targetW = width;
                targetH = height;
            }
            if (lowRes) {
                GL30.glBindFramebuffer((int)36160, (int)lowFbo);
                GL11.glDrawBuffer((int)36064);
                GlStateManager._viewport((int)0, (int)0, (int)targetW, (int)targetH);
            } else if (!RawFramebufferUtil.bindDirect(mainFbo)) {
                boolean bl = false;
                return bl;
            }
            int prevSampler = SkyShaderRenderer.boundSampler0();
            GlStateManager._activeTexture((int)33984);
            GlStateManager._bindTexture((int)noiseTex);
            GL33.glBindSampler((int)0, (int)samplerRepeat);
            GL20.glUseProgram((int)prog.value);
            SkyShaderRenderer.setUniforms(prog, preset, targetH);
            SkyShaderRenderer.drawTriangle();
            if (lowRes && (upscale = SkyShaderRenderer.upscale()) != null && RawFramebufferUtil.bindDirect(mainFbo)) {
                GlStateManager._bindTexture((int)lowTex);
                GL33.glBindSampler((int)0, (int)samplerClamp);
                GL20.glUseProgram((int)upscale.value);
                upscale.set1i("uSource", 0);
                SkyShaderRenderer.drawTriangle();
            }
            GL33.glBindSampler((int)0, (int)prevSampler);
            boolean bl = true;
            return bl;
        }
    }

    private static void setUniforms(SkyProgram prog, String preset, int height) {
        float[][] colors = SkyShaders.colors();
        float[] c1 = colors[0];
        float[] c2 = colors[1];
        float[] horizon = SkyShaders.horizon(preset, c1, c2);
        tmpInv.get(mat4);
        prog.setMat4("uInvViewProj", mat4);
        prog.set1i("uNoise", 0);
        prog.set1f("uTime", (float)(animTime % 10000.0));
        prog.set3f("uColor1", SkyShaderRenderer.lin(c1[0]), SkyShaderRenderer.lin(c1[1]), SkyShaderRenderer.lin(c1[2]));
        prog.set3f("uColor2", SkyShaderRenderer.lin(c2[0]), SkyShaderRenderer.lin(c2[1]), SkyShaderRenderer.lin(c2[2]));
        prog.set1f("uIntensity", SkyShaders.compute3());
        prog.set1f("uScale", SkyShaders.compute4());
        prog.set1f("uStars", SkyShaders.compute5());
        prog.set1f("uBrightness", SkyShaders.compute2());
        prog.set3f("uHorizon", horizon[0], horizon[1], horizon[2]);
        prog.set1f("uHorizonFog", SkyShaders.compute7());
        prog.set1f("uDirSign", dirSign);
        tmpCel.rotation((float)celestialAngle, (Vector3fc)CELESTIAL_AXIS).get(mat3);
        prog.setMat3("uCelestial", mat3);
        float abs = Math.abs(projForPixel.m11());
        prog.set1f("uPixel", abs > 1.0E-4f ? 2.0f / (abs * (float)height) : 0.002f);
    }

    private static boolean computeMatrices() {
        if (!haveProjection) {
            return false;
        }
        projForPixel.set((Matrix4fc)levelProjection);
        levelProjection.mul((Matrix4fc)viewRotation, tmpVP);
        if (!tmpVP.isFinite() || Math.abs(tmpVP.determinant()) < 1.0E-12f) {
            return false;
        }
        tmpVP.invert(tmpInv);
        if (!tmpInv.isFinite()) {
            return false;
        }
        tmpInv.transform(0.0f, 0.0f, -1.0f, 1.0f, tmpA);
        tmpInv.transform(0.0f, 0.0f, 1.0f, 1.0f, tmpB);
        float dx = SkyShaderRenderer.tmpB.x * SkyShaderRenderer.tmpA.w - SkyShaderRenderer.tmpA.x * SkyShaderRenderer.tmpB.w;
        float dy = SkyShaderRenderer.tmpB.y * SkyShaderRenderer.tmpA.w - SkyShaderRenderer.tmpA.y * SkyShaderRenderer.tmpB.w;
        float dz = SkyShaderRenderer.tmpB.z * SkyShaderRenderer.tmpA.w - SkyShaderRenderer.tmpA.z * SkyShaderRenderer.tmpB.w;
        float nx = -viewRotation.m02();
        float ny = -viewRotation.m12();
        float nz = -viewRotation.m22();
        dirSign = dx * nx + dy * ny + dz * nz < 0.0f ? -1.0f : 1.0f;
        return true;
    }

    private static void tickClocks() {
        long nanoTime = System.nanoTime();
        double dt = lastNanos == 0L ? 0.0 : (double)(nanoTime - lastNanos) / 1.0E9;
        lastNanos = nanoTime;
        dt = Math.max(0.0, Math.min(dt, 0.1));
        animTime += dt * (double)SkyShaders.compute();
        celestialAngle = (celestialAngle + dt * (double)SkyShaders.compute6() * 0.010471975511965976) % (Math.PI * 2);
    }

    private static float lin(float v) {
        return (float)Math.pow(Math.max(v, 0.0f), 2.2);
    }

    private static SkyProgram program(String name) {
        SkyProgram prog = programs.get(name);
        if (prog != null) {
            return prog;
        }
        try {
            prog = SkyProgram.preset(name);
            programs.put(name, prog);
            return prog;
        }
        catch (Throwable t) {
            failed.add(name);
            return null;
        }
    }

    private static SkyProgram upscale() {
        if (upscaleProgram == null && !upscaleFailed) {
            try {
                upscaleProgram = SkyProgram.upscale();
            }
            catch (Throwable t) {
                upscaleFailed = true;
            }
        }
        return upscaleProgram;
    }

    private static boolean ensureCommon() {
        if (vao == 0) {
            int prevVao = GL11.glGetInteger((int)34229);
            int prevVbo = GL11.glGetInteger((int)34964);
            vao = GL30.glGenVertexArrays();
            vbo = GL15.glGenBuffers();
            GL30.glBindVertexArray((int)vao);
            GL15.glBindBuffer((int)34962, (int)vbo);
            GL15.glBufferData((int)34962, (float[])new float[]{-1.0f, -1.0f, 0.0f, 3.0f, -1.0f, 0.0f, -1.0f, 3.0f, 0.0f}, (int)35044);
            GL20.glEnableVertexAttribArray((int)0);
            GL20.glVertexAttribPointer((int)0, (int)3, (int)5126, (boolean)false, (int)12, (long)0L);
            GL30.glBindVertexArray((int)prevVao);
            GL15.glBindBuffer((int)34962, (int)prevVbo);
        }
        if (samplerRepeat == 0) {
            samplerRepeat = SkyShaderRenderer.makeSampler(10497);
            samplerClamp = SkyShaderRenderer.makeSampler(33071);
        }
        if (noiseTex == 0) {
            noiseTex = SkyShaderRenderer.buildNoise();
        }
        return noiseTex != 0;
    }

    private static int makeSampler(int wrap) {
        int s = GL33.glGenSamplers();
        GL33.glSamplerParameteri((int)s, (int)10241, (int)9729);
        GL33.glSamplerParameteri((int)s, (int)10240, (int)9729);
        GL33.glSamplerParameteri((int)s, (int)10242, (int)wrap);
        GL33.glSamplerParameteri((int)s, (int)10243, (int)wrap);
        return s;
    }

    private static int buildNoise() {
        byte[] b1 = new byte[65536];
        byte[] b2 = new byte[65536];
        byte[] b3 = new byte[65536];
        int v = -1640531527;
        for (int i = 0; i < 65536; ++i) {
            int v1 = v ^ v << 13;
            int v2 = v1 ^ v1 >>> 17;
            int v3 = v2 ^ v2 << 5;
            b1[i] = (byte)(v3 >>> 24);
            int v4 = v3 ^ v3 << 13;
            int v5 = v4 ^ v4 >>> 17;
            int v6 = v5 ^ v5 << 5;
            b2[i] = (byte)(v6 >>> 24);
            int v7 = v6 ^ v6 << 13;
            int v8 = v7 ^ v7 >>> 17;
            v = v8 ^ v8 << 5;
            b3[i] = (byte)(v >>> 24);
        }
        ByteBuffer buf = BufferUtils.createByteBuffer((int)266240);
        for (int y = 0; y < 256; ++y) {
            for (int x = 0; x < 256; ++x) {
                int idx = y * 256 + x;
                int idx2 = (y - 17 & 0xFF) * 256 + (x - 37 & 0xFF);
                buf.put(b1[idx]).put(b1[idx2]).put(b2[idx]).put(b3[idx]);
            }
        }
        buf.position(0);
        buf.limit(262144);
        int prevActive = GL11.glGetInteger((int)34016);
        GlStateManager._activeTexture((int)33984);
        int prevTex = GL11.glGetInteger((int)32873);
        int prevPbo = GL11.glGetInteger((int)35055);
        int r1 = GL11.glGetInteger((int)3314);
        int r2 = GL11.glGetInteger((int)3316);
        int r3 = GL11.glGetInteger((int)3315);
        int r4 = GL11.glGetInteger((int)3317);
        GL15.glBindBuffer((int)35052, (int)0);
        GL11.glPixelStorei((int)3314, (int)0);
        GL11.glPixelStorei((int)3316, (int)0);
        GL11.glPixelStorei((int)3315, (int)0);
        GL11.glPixelStorei((int)3317, (int)1);
        int tex = GL11.glGenTextures();
        GlStateManager._bindTexture((int)tex);
        GL11.glTexParameteri((int)3553, (int)10241, (int)9729);
        GL11.glTexParameteri((int)3553, (int)10240, (int)9729);
        GL11.glTexParameteri((int)3553, (int)10242, (int)10497);
        GL11.glTexParameteri((int)3553, (int)10243, (int)10497);
        GL11.glTexParameteri((int)3553, (int)33085, (int)0);
        GL11.glTexImage2D((int)3553, (int)0, (int)32856, (int)256, (int)256, (int)0, (int)6408, (int)5121, (ByteBuffer)buf);
        GL11.glPixelStorei((int)3314, (int)r1);
        GL11.glPixelStorei((int)3316, (int)r2);
        GL11.glPixelStorei((int)3315, (int)r3);
        GL11.glPixelStorei((int)3317, (int)r4);
        GL15.glBindBuffer((int)35052, (int)prevPbo);
        GlStateManager._bindTexture((int)prevTex);
        GlStateManager._activeTexture((int)prevActive);
        return tex;
    }

    private static boolean ensureLowTarget(int w, int h) {
        if (lowFbo != 0 && lowW == w && lowH == h) {
            return true;
        }
        if (lowTex == 0) {
            lowTex = GL11.glGenTextures();
        }
        int prevActive = GL11.glGetInteger((int)34016);
        GlStateManager._activeTexture((int)33984);
        int prevTex = GL11.glGetInteger((int)32873);
        int prevPbo = GL11.glGetInteger((int)35055);
        GL15.glBindBuffer((int)35052, (int)0);
        GlStateManager._bindTexture((int)lowTex);
        GL11.glTexParameteri((int)3553, (int)10241, (int)9729);
        GL11.glTexParameteri((int)3553, (int)10240, (int)9729);
        GL11.glTexParameteri((int)3553, (int)33085, (int)0);
        GL11.glTexImage2D((int)3553, (int)0, (int)34842, (int)w, (int)h, (int)0, (int)6408, (int)5126, (FloatBuffer)null);
        GL15.glBindBuffer((int)35052, (int)prevPbo);
        GlStateManager._bindTexture((int)prevTex);
        GlStateManager._activeTexture((int)prevActive);
        if (lowFbo == 0) {
            lowFbo = GL30.glGenFramebuffers();
        }
        GL30.glBindFramebuffer((int)36160, (int)lowFbo);
        GL30.glFramebufferTexture2D((int)36160, (int)36064, (int)3553, (int)lowTex, (int)0);
        boolean ok = GL30.glCheckFramebufferStatus((int)36160) == 36053;
        lowW = ok ? w : 0;
        lowH = ok ? h : 0;
        return ok;
    }

    private static int boundSampler0() {
        GlStateManager._activeTexture((int)33984);
        return GL11.glGetInteger((int)35097);
    }

    private static void drawTriangle() {
        GL30.glBindVertexArray((int)vao);
        GL11.glDrawArrays((int)4, (int)0, (int)3);
        GL30.glBindVertexArray((int)0);
    }

    public static void dispose() {
        for (SkyProgram p : programs.values()) {
            p.delete();
        }
        programs.clear();
        if (upscaleProgram != null) {
            upscaleProgram.delete();
            upscaleProgram = null;
        }
        if (noiseTex != 0) {
            GL11.glDeleteTextures((int)noiseTex);
            noiseTex = 0;
        }
        if (lowTex != 0) {
            GL11.glDeleteTextures((int)lowTex);
            lowTex = 0;
        }
        if (lowFbo != 0) {
            GL30.glDeleteFramebuffers((int)lowFbo);
            lowFbo = 0;
        }
        if (samplerRepeat != 0) {
            GL33.glDeleteSamplers((int)samplerRepeat);
            samplerRepeat = 0;
        }
        if (samplerClamp != 0) {
            GL33.glDeleteSamplers((int)samplerClamp);
            samplerClamp = 0;
        }
        if (vbo != 0) {
            GL15.glDeleteBuffers((int)vbo);
            vbo = 0;
        }
        if (vao != 0) {
            GL30.glDeleteVertexArrays((int)vao);
            vao = 0;
        }
    }

    static {
        upscaleFailed = false;
        noiseTex = 0;
        samplerRepeat = 0;
        samplerClamp = 0;
        vao = 0;
        vbo = 0;
        lowFbo = 0;
        lowTex = 0;
        lowW = 0;
        lowH = 0;
        lastNanos = 0L;
        animTime = 0.0;
        celestialAngle = 0.0;
        tmpVP = new Matrix4f();
        tmpInv = new Matrix4f();
        tmpCel = new Matrix3f();
        mat4 = new float[16];
        mat3 = new float[9];
        CELESTIAL_AXIS = new Vector3f(0.0f, 0.766f, 0.643f);
        dirSign = 1.0f;
        projForPixel = new Matrix4f();
        tmpA = new Vector4f();
        tmpB = new Vector4f();
    }
}

