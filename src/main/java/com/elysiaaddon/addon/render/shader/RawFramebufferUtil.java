package com.elysiaaddon.addon.render.shader;

import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import java.lang.reflect.Method;
import net.minecraft.client.texture.GlTexture;
import net.minecraft.client.gl.Framebuffer;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

public final class RawFramebufferUtil {
    private static int fbo = 0;
    private static boolean loggedBadTexture = false;
    private static boolean loggedIncomplete = false;

    private RawFramebufferUtil() {
    }

    public static void copy(Framebuffer src, Framebuffer dst, boolean copyDepth) {
        RenderSystem.assertOnRenderThread();
        if (RawFramebufferUtil.isUsable(src) && RawFramebufferUtil.isUsable(dst)) {
            CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
            int minW = Math.min(src.textureWidth, dst.textureWidth);
            int minH = Math.min(src.textureHeight, dst.textureHeight);
            GpuTexture color1 = src.getColorAttachment();
            GpuTexture color2 = dst.getColorAttachment();
            if (color1 != null && color2 != null) {
                encoder.copyTextureToTexture(color1, color2, 0, 0, 0, 0, 0, minW, minH);
            }
            if (copyDepth) {
                GpuTexture depth1 = src.getDepthAttachment();
                GpuTexture depth2 = dst.getDepthAttachment();
                if (depth1 != null && depth2 != null) {
                    encoder.copyTextureToTexture(depth1, depth2, 0, 0, 0, 0, 0, minW, minH);
                }
            }
        }
    }

    public static void clear(Framebuffer target) {
        RenderSystem.assertOnRenderThread();
        if (RawFramebufferUtil.isUsable(target)) {
            CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
            GpuTexture color = target.getColorAttachment();
            if (color != null && !color.isClosed()) {
                encoder.clearColorTexture(color, 0);
            }
        }
    }

    public static void clearColorAndDepth(Framebuffer target) {
        RenderSystem.assertOnRenderThread();
        if (RawFramebufferUtil.isUsable(target)) {
            CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
            GpuTexture color = target.getColorAttachment();
            GpuTexture depth = target.getDepthAttachment();
            if (color != null && !color.isClosed()) {
                if (depth != null && !depth.isClosed()) {
                    encoder.clearColorAndDepthTextures(color, 0, depth, 1.0);
                } else {
                    encoder.clearColorTexture(color, 0);
                }
            }
        }
    }

    public static boolean bindDirect(Framebuffer target) {
        int depthGlId;
        RenderSystem.assertOnRenderThread();
        if (!RawFramebufferUtil.isUsable(target)) {
            return false;
        }
        int prevFbo = GL11.glGetInteger((int)36006);
        int colorGlId = RawFramebufferUtil.getGlId(target.getColorAttachment());
        GpuTexture depth = target.getDepthAttachment();
        int n = depthGlId = depth != null && !depth.isClosed() ? RawFramebufferUtil.getGlId(depth) : 0;
        if (colorGlId == 0 || !GL11.glIsTexture((int)colorGlId) || depthGlId != 0 && !GL11.glIsTexture((int)depthGlId)) {
            return false;
        }
        for (int i = 0; i < 2; ++i) {
            RawFramebufferUtil.ensureFbo();
            RawFramebufferUtil.attach(colorGlId, depthGlId);
            int status = GL30.glCheckFramebufferStatus((int)36160);
            if (status == 36053) {
                GL11.glDrawBuffer((int)36064);
                GL11.glViewport((int)0, (int)0, (int)target.textureWidth, (int)target.textureHeight);
                return true;
            }
            RawFramebufferUtil.deleteFbo();
        }
        GL30.glBindFramebuffer((int)36160, (int)(GL30.glIsFramebuffer((int)prevFbo) ? prevFbo : 0));
        return false;
    }

    private static void attach(int colorTex, int depthTex) {
        GL30.glBindFramebuffer((int)36160, (int)fbo);
        GL30.glFramebufferTexture2D((int)36160, (int)36064, (int)3553, (int)colorTex, (int)0);
        GL30.glFramebufferTexture2D((int)36160, (int)36096, (int)3553, (int)depthTex, (int)0);
    }

    public static void invalidate() {
        if (fbo != 0) {
            int draw = GL11.glGetInteger((int)36006);
            int read = GL11.glGetInteger((int)36010);
            GL30.glBindFramebuffer((int)36160, (int)fbo);
            GL30.glFramebufferTexture2D((int)36160, (int)36064, (int)3553, (int)0, (int)0);
            GL30.glFramebufferTexture2D((int)36160, (int)36096, (int)3553, (int)0, (int)0);
            GL30.glBindFramebuffer((int)36009, (int)(draw == fbo ? 0 : draw));
            GL30.glBindFramebuffer((int)36008, (int)(read == fbo ? 0 : read));
        }
    }

    public static void dispose() {
        RawFramebufferUtil.deleteFbo();
    }

    private static void deleteFbo() {
        if (fbo != 0) {
            if (GL11.glGetInteger((int)36006) == fbo) {
                GL30.glBindFramebuffer((int)36009, (int)0);
            }
            if (GL11.glGetInteger((int)36010) == fbo) {
                GL30.glBindFramebuffer((int)36008, (int)0);
            }
            GL30.glDeleteFramebuffers((int)fbo);
            fbo = 0;
        }
    }

    public static void unbind() {
        GL30.glBindFramebuffer((int)36160, (int)0);
    }

    public static int getColorTextureId(Framebuffer target) {
        return target == null ? 0 : RawFramebufferUtil.getGlId(target.getColorAttachment());
    }

    public static int getDepthTextureId(Framebuffer target) {
        return target == null ? 0 : RawFramebufferUtil.getGlId(target.getDepthAttachment());
    }

    private static boolean isUsable(Framebuffer target) {
        return target != null && target.textureWidth > 0 && target.textureHeight > 0 && target.getColorAttachment() != null;
    }

    private static void ensureFbo() {
        if (fbo == 0) {
            fbo = GL30.glGenFramebuffers();
        }
    }

    public static int getGlId(GpuTexture texture) {
        if (texture == null || texture.isClosed()) {
            return 0;
        }
        if (texture instanceof GlTexture) {
            GlTexture glTexture = (GlTexture)texture;
            return glTexture.getGlId();
        }
        try {
            Method method = texture.getClass().getMethod("glId", new Class[0]);
            return (Integer)method.invoke((Object)texture, new Object[0]);
        }
        catch (Exception e) {
            return 0;
        }
    }
}

