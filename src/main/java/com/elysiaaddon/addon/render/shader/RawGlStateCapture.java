package com.elysiaaddon.addon.render.shader;

import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

public final class RawGlStateCapture
implements AutoCloseable {
    private final int drawFramebuffer;
    private final int readFramebuffer;
    private final int viewportX;
    private final int viewportY;
    private final int viewportWidth;
    private final int viewportHeight;
    private final int scissorX;
    private final int scissorY;
    private final int scissorWidth;
    private final int scissorHeight;
    private final int program;
    private final int vertexArray;
    private final int arrayBuffer;
    private final int activeTexture;
    private final int[] textureBindings = new int[3];
    private final boolean blend;
    private final boolean depthTest;
    private final boolean cull;
    private final boolean scissorEnabled;
    private final boolean depthMask;
    private final boolean colorMaskRed;
    private final boolean colorMaskGreen;
    private final boolean colorMaskBlue;
    private final boolean colorMaskAlpha;
    private final int blendSrcRgb;
    private final int blendDstRgb;
    private final int blendSrcAlpha;
    private final int blendDstAlpha;
    private final int blendEquationRgb;
    private boolean closed;

    private RawGlStateCapture() {
        RenderSystem.assertOnRenderThread();
        this.drawFramebuffer = GL11.glGetInteger((int)36006);
        this.readFramebuffer = GL11.glGetInteger((int)36010);
        this.program = GL11.glGetInteger((int)35725);
        this.vertexArray = GL11.glGetInteger((int)34229);
        this.arrayBuffer = GL11.glGetInteger((int)34964);
        IntBuffer ib = BufferUtils.createIntBuffer((int)4);
        GL11.glGetIntegerv((int)2978, (IntBuffer)ib);
        this.viewportX = ib.get(0);
        this.viewportY = ib.get(1);
        this.viewportWidth = ib.get(2);
        this.viewportHeight = ib.get(3);
        ib.clear();
        GL11.glGetIntegerv((int)3088, (IntBuffer)ib);
        this.scissorX = ib.get(0);
        this.scissorY = ib.get(1);
        this.scissorWidth = ib.get(2);
        this.scissorHeight = ib.get(3);
        this.activeTexture = GL11.glGetInteger((int)34016);
        for (int i = 0; i < 3; ++i) {
            GlStateManager._activeTexture((int)(33984 + i));
            this.textureBindings[i] = GL11.glGetInteger((int)32873);
        }
        GlStateManager._activeTexture((int)this.activeTexture);
        this.blend = GL11.glIsEnabled((int)3042);
        this.depthTest = GL11.glIsEnabled((int)2929);
        this.cull = GL11.glIsEnabled((int)2884);
        this.scissorEnabled = GL11.glIsEnabled((int)3089);
        this.depthMask = GL11.glGetBoolean((int)2930);
        ByteBuffer bb = BufferUtils.createByteBuffer((int)4);
        GL11.glGetBooleanv((int)3107, (ByteBuffer)bb);
        this.colorMaskRed = bb.get(0) != 0;
        this.colorMaskGreen = bb.get(1) != 0;
        this.colorMaskBlue = bb.get(2) != 0;
        this.colorMaskAlpha = bb.get(3) != 0;
        this.blendSrcRgb = GL11.glGetInteger((int)32969);
        this.blendDstRgb = GL11.glGetInteger((int)32968);
        this.blendSrcAlpha = GL11.glGetInteger((int)32971);
        this.blendDstAlpha = GL11.glGetInteger((int)32970);
        this.blendEquationRgb = GL11.glGetInteger((int)32777);
    }

    public static RawGlStateCapture capture() {
        return new RawGlStateCapture();
    }

    @Override
    public void close() {
        if (!this.closed) {
            this.closed = true;
            RenderSystem.assertOnRenderThread();
            GL30.glBindFramebuffer((int)36009, (int)this.drawFramebuffer);
            GL30.glBindFramebuffer((int)36008, (int)this.readFramebuffer);
            GlStateManager._viewport((int)this.viewportX, (int)this.viewportY, (int)this.viewportWidth, (int)this.viewportHeight);
            if (this.scissorEnabled) {
                GlStateManager._enableScissorTest();
                GlStateManager._scissorBox((int)this.scissorX, (int)this.scissorY, (int)this.scissorWidth, (int)this.scissorHeight);
            } else {
                GlStateManager._disableScissorTest();
            }
            if (this.blend) {
                GlStateManager._enableBlend();
            } else {
                GlStateManager._disableBlend();
            }
            GlStateManager._blendFuncSeparate((int)this.blendSrcRgb, (int)this.blendDstRgb, (int)this.blendSrcAlpha, (int)this.blendDstAlpha);
            GL14.glBlendEquation((int)this.blendEquationRgb);
            if (this.depthTest) {
                GlStateManager._enableDepthTest();
            } else {
                GlStateManager._disableDepthTest();
            }
            GlStateManager._depthMask((boolean)this.depthMask);
            if (this.cull) {
                GlStateManager._enableCull();
            } else {
                GlStateManager._disableCull();
            }
            GL11.glColorMask((boolean)this.colorMaskRed, (boolean)this.colorMaskGreen, (boolean)this.colorMaskBlue, (boolean)this.colorMaskAlpha);
            for (int i = 0; i < 3; ++i) {
                GlStateManager._activeTexture((int)(33984 + i));
                GlStateManager._bindTexture((int)this.textureBindings[i]);
            }
            GlStateManager._activeTexture((int)this.activeTexture);
            GL20.glUseProgram((int)this.program);
            GL30.glBindVertexArray((int)this.vertexArray);
            GL15.glBindBuffer((int)34962, (int)this.arrayBuffer);
        }
    }
}

