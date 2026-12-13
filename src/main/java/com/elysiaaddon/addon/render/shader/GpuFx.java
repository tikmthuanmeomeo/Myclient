package com.elysiaaddon.addon.render.shader;

import com.elysiaaddon.addon.render.shader.WorldFx;
import com.mojang.blaze3d.opengl.GlStateManager;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.system.MemoryUtil;

public final class GpuFx {
    public static final String[] SKY = new String[]{"Snow", "Rain", "Sakura", "Embers", "Fireflies", "Starfall", "Leaves", "Hearts"};
    public static final String[] HIT = new String[]{"Sparks", "Stars", "Hearts", "Shards", "Blood", "Magic", "Nova", "Confetti"};
    static final float[] HIT_LIFE = new float[]{0.6f, 0.9f, 1.2f, 0.9f, 0.8f, 1.1f, 0.7f, 1.4f};
    static final int SIZE = 96;
    static final float[] heights = new float[9216];
    static int hmOriginX;
    static int hmOriginZ;
    static int hmBaseY;
    static boolean hmValid;
    static boolean hmDirty;
    static long hmBuiltAt;
    static int hmTex;
    static FloatBuffer hmBuf;
    static final List<Burst> bursts;
    static final float[] uBurst;
    static final float[] uInfo;
    static int burstCounter;

    private GpuFx() {
    }

    public static Vec3d getCameraPos() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.gameRenderer != null && mc.gameRenderer.getCamera() != null) {
            return mc.gameRenderer.getCamera().getCameraPos();
        }
        return mc.player != null ? mc.player.getEyePos() : Vec3d.ZERO;
    }

    public static int skyStyle(String text) {
        for (int i = 0; i < SKY.length; ++i) {
            if (!SKY[i].equalsIgnoreCase(text)) continue;
            return i;
        }
        return 2;
    }

    public static int hitStyle(String text) {
        for (int i = 0; i < HIT.length; ++i) {
            if (!HIT[i].equalsIgnoreCase(text)) continue;
            return i;
        }
        return 0;
    }

    public static void tickHeightmap() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc != null && mc.world != null) {
            boolean needMove;
            Vec3d cameraPos = GpuFx.getCameraPos();
            int cx = (int)Math.floor(cameraPos.x);
            int cz = (int)Math.floor(cameraPos.z);
            long now = System.nanoTime();
            boolean bl = needMove = Math.abs(cx - (hmOriginX + 48)) > 10 || Math.abs(cz - (hmOriginZ + 48)) > 10;
            if (!hmValid || needMove || now - hmBuiltAt >= 2000000000L) {
                hmOriginX = cx - 48;
                hmOriginZ = cz - 48;
                hmBaseY = (int)Math.floor(cameraPos.y);
                for (int z = 0; z < 96; ++z) {
                    for (int x = 0; x < 96; ++x) {
                        int height = mc.world.getTopY(Heightmap.Type.MOTION_BLOCKING, hmOriginX + x, hmOriginZ + z);
                        GpuFx.heights[z * 96 + x] = height - hmBaseY;
                    }
                }
                hmValid = true;
                hmDirty = true;
                hmBuiltAt = now;
            }
        }
    }

    static int heightTexture() {
        boolean isNew;
        if (!hmValid) {
            return 0;
        }
        if (hmTex != 0 && !hmDirty) {
            return hmTex;
        }
        if (hmBuf == null) {
            hmBuf = MemoryUtil.memAllocFloat((int)9216);
        }
        hmBuf.clear();
        hmBuf.put(heights).flip();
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
        GL11.glPixelStorei((int)3317, (int)4);
        boolean bl = isNew = hmTex == 0;
        if (isNew) {
            hmTex = GL11.glGenTextures();
        }
        GlStateManager._bindTexture((int)hmTex);
        if (isNew) {
            GL11.glTexParameteri((int)3553, (int)10241, (int)9728);
            GL11.glTexParameteri((int)3553, (int)10240, (int)9728);
            GL11.glTexParameteri((int)3553, (int)33085, (int)0);
            GL11.glTexImage2D((int)3553, (int)0, (int)33326, (int)96, (int)96, (int)0, (int)6403, (int)5126, (FloatBuffer)hmBuf);
        } else {
            GL11.glTexSubImage2D((int)3553, (int)0, (int)0, (int)0, (int)96, (int)96, (int)6403, (int)5126, (FloatBuffer)hmBuf);
        }
        GL11.glPixelStorei((int)3314, (int)r1);
        GL11.glPixelStorei((int)3316, (int)r2);
        GL11.glPixelStorei((int)3315, (int)r3);
        GL11.glPixelStorei((int)3317, (int)r4);
        GL15.glBindBuffer((int)35052, (int)prevPbo);
        GlStateManager._bindTexture((int)prevTex);
        hmDirty = false;
        return hmTex;
    }

    public static void sky(int style, int count, float boxW, float boxH, float speed, float size, float[] c1, float[] c2, boolean natural, float opacity, boolean useHeight, float time) {
        Vec3d cam = GpuFx.getCameraPos();
        float maxW = Math.max(4.0f, Math.min(boxW, 46.0f) * 2.0f);
        float maxH = Math.max(6.0f, boxH * 2.5f);
        float modX = (float)GpuFx.mod(cam.x, maxW);
        float modY = (float)GpuFx.mod(cam.y, maxH);
        float modZ = (float)GpuFx.mod(cam.z, maxW);
        int hTex = useHeight ? GpuFx.heightTexture() : 0;
        boolean hasH = hTex != 0;
        float hmOffX = (float)(cam.x - (double)hmOriginX);
        float hmOffZ = (float)(cam.z - (double)hmOriginZ);
        float hmCamY = (float)(cam.y - (double)hmBaseY);
        WorldFx.drawInstanced("weather", count, false, hTex, shader -> {
            shader.setUniform1f("uTime", time);
            shader.setUniform2f("uBox", maxW, maxH);
            shader.setUniform3f("uCamMod", modX, modY, modZ);
            shader.setUniform1i("uStyle", style);
            shader.setUniform1f("uSize", size);
            shader.setUniform1f("uSpeed", speed);
            shader.setUniform1i("uHeight", 0);
            shader.setUniform2f("uHmOff", hmOffX, hmOffZ);
            shader.setUniform1f("uHmCamY", hmCamY);
            shader.setUniform1i("uUseHeight", hasH ? 1 : 0);
            shader.setUniform1i("uHmSize", 96);
            shader.setUniform3f("uColor1", c1[0], c1[1], c1[2]);
            shader.setUniform3f("uColor2", c2[0], c2[1], c2[2]);
            shader.setUniform1i("uNatural", natural ? 1 : 0);
            shader.setUniform1f("uOpacity", opacity);
        });
    }

    public static void addBurst(int style, double x, double y, double z, float scale) {
        float life = HIT_LIFE[Math.max(0, Math.min(HIT_LIFE.length - 1, style))];
        float seed = (float)burstCounter++ * 0.6180339f % 1.0f;
        bursts.add(new Burst(x, y, z, System.nanoTime(), seed, scale, life));
        while (bursts.size() > 32) {
            bursts.remove(0);
        }
    }

    public static boolean hasBursts() {
        return !bursts.isEmpty();
    }

    public static void renderBursts(int style, int count, float size, float[] c1, float[] c2, boolean natural, boolean throughWalls) {
        long now = System.nanoTime();
        bursts.removeIf(b -> (double)(now - b.nanoTime()) / 1.0E9 > (double)b.life());
        if (bursts.isEmpty()) {
            return;
        }
        Vec3d cam = GpuFx.getCameraPos();
        int active = bursts.size();
        Arrays.fill(uBurst, 0.0f);
        Arrays.fill(uInfo, 0.0f);
        for (int i = 0; i < active; ++i) {
            Burst b2 = bursts.get(i);
            GpuFx.uBurst[i * 4] = (float)(b2.x() - cam.x);
            GpuFx.uBurst[i * 4 + 1] = (float)(b2.y() - cam.y);
            GpuFx.uBurst[i * 4 + 2] = (float)(b2.z() - cam.z);
            GpuFx.uBurst[i * 4 + 3] = (float)((double)(now - b2.nanoTime()) / 1.0E9);
            GpuFx.uInfo[i * 4] = b2.seed();
            GpuFx.uInfo[i * 4 + 1] = b2.scale();
            GpuFx.uInfo[i * 4 + 2] = b2.life();
        }
        int instances = active * count;
        WorldFx.drawInstanced("burst", instances, throughWalls, 0, shader -> {
            shader.setUniform1i("uStyle", style);
            shader.setUniform1i("uPer", count);
            shader.setUniform1i("uCount", count);
            shader.setUniform1i("uActive", active);
            shader.setUniform1f("uSize", size);
            shader.setUniform3f("uColor1", c1[0], c1[1], c1[2]);
            shader.setUniform3f("uColor2", c2[0], c2[1], c2[2]);
            shader.setUniform1i("uNatural", natural ? 1 : 0);
            shader.setUniform4fv("uBurst", uBurst);
            shader.setUniform4fv("uInfo", uInfo);
        });
    }

    private static double mod(double val, double m) {
        double r = val % m;
        return r < 0.0 ? r + m : r;
    }

    static {
        hmValid = false;
        hmDirty = false;
        hmBuiltAt = 0L;
        hmTex = 0;
        bursts = new ArrayList<Burst>();
        uBurst = new float[128];
        uInfo = new float[128];
        burstCounter = 0;
    }

    public record Burst(double x, double y, double z, long nanoTime, float seed, float scale, float life) {
    }
}

