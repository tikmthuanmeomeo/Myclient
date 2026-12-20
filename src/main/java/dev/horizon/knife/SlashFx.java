package dev.horizon.knife;

import java.util.Random;
import net.minecraft.client.render.VertexConsumer;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Cyan slash effects in hand space (which has the same axes as the view, so flat quads always face the camera):
 * a three-layer glowing ribbon along the blade edge built from a short history, and pooled spark particles.
 * Everything fades by age, independent of the vanilla swing, so the effect dies out smoothly after the swing.
 */
public final class SlashFx {
    private static final int HIST = 72;
    private static final int MAXP = 96;
    private static final float TRAIL_LIFE = 0.30f;
    private static final int OUTER = 0x00B8FF;
    private static final int MID = 0x19E3FF;
    private static final int CORE = 0xD8FFFF;
    private static final int SPARK_GLOW = 0x19E3FF;
    private static final int SPARK_CORE = 0xE8FFFF;

    private final long[] times = new long[HIST];
    private final float[] data = new float[HIST * 7];
    private final boolean[] starts = new boolean[HIST];
    private int head;
    private int count;

    private final float[] scratch = new float[HIST * 8];
    private final boolean[] scratchStart = new boolean[HIST];
    private final float[] mid = new float[8];

    private final float[] px = new float[MAXP];
    private final float[] py = new float[MAXP];
    private final float[] pz = new float[MAXP];
    private final float[] vx = new float[MAXP];
    private final float[] vy = new float[MAXP];
    private final float[] vz = new float[MAXP];
    private final float[] age = new float[MAXP];
    private final float[] life = new float[MAXP];
    private final float[] size = new float[MAXP];
    private int alive;
    private final Random random = new Random();

    public Random random() {
        return this.random;
    }

    public void clear() {
        this.count = 0;
        this.head = 0;
        this.alive = 0;
    }

    public boolean active(long now) {
        if (this.alive > 0) return true;
        if (this.count == 0) return false;
        int newest = (this.head + this.count - 1) % HIST;
        return (now - this.times[newest]) * 1.0e-9f < TRAIL_LIFE;
    }

    /** Remembers the blade edge (a to b, both in hand space) for the trail ribbon. */
    public void record(long now, Vector3f a, Vector3f b, float intensity, boolean start) {
        int w;
        if (this.count < HIST) {
            w = (this.head + this.count) % HIST;
            ++this.count;
        } else {
            w = this.head;
            this.head = (this.head + 1) % HIST;
        }
        this.times[w] = now;
        this.starts[w] = start;
        int o = w * 7;
        this.data[o] = a.x;
        this.data[o + 1] = a.y;
        this.data[o + 2] = a.z;
        this.data[o + 3] = b.x;
        this.data[o + 4] = b.y;
        this.data[o + 5] = b.z;
        this.data[o + 6] = intensity;
    }

    public void spawn(float x, float y, float z, float dx, float dy, float dz, float lifeSeconds, float sizeBlocks) {
        if (this.alive >= MAXP) return;
        int i = this.alive++;
        this.px[i] = x;
        this.py[i] = y;
        this.pz[i] = z;
        this.vx[i] = dx;
        this.vy[i] = dy;
        this.vz[i] = dz;
        this.age[i] = 0.0f;
        this.life[i] = lifeSeconds;
        this.size[i] = sizeBlocks;
    }

    public void update(float dt) {
        float drag = Math.max(0.0f, 1.0f - 2.2f * dt);
        for (int i = 0; i < this.alive; ) {
            this.age[i] += dt;
            if (this.age[i] >= this.life[i]) {
                int last = --this.alive;
                this.px[i] = this.px[last];
                this.py[i] = this.py[last];
                this.pz[i] = this.pz[last];
                this.vx[i] = this.vx[last];
                this.vy[i] = this.vy[last];
                this.vz[i] = this.vz[last];
                this.age[i] = this.age[last];
                this.life[i] = this.life[last];
                this.size[i] = this.size[last];
                continue;
            }
            this.vy[i] -= 0.7f * dt;
            this.vx[i] *= drag;
            this.vy[i] *= drag;
            this.vz[i] *= drag;
            this.px[i] += this.vx[i] * dt;
            this.py[i] += this.vy[i] * dt;
            this.pz[i] += this.vz[i] * dt;
            ++i;
        }
    }

    private static int argb(int rgb, float alpha) {
        int a = Math.round(Math.max(0.0f, Math.min(1.0f, alpha)) * 255.0f);
        return a << 24 | rgb;
    }

    private static float fade(float ageSeconds) {
        float u = Math.max(0.0f, 1.0f - ageSeconds / TRAIL_LIFE);
        return u * u * (0.5f + 0.5f * u);
    }

    private static void vert(VertexConsumer c, Matrix4f m, float x, float y, float z, int color) {
        c.vertex(m, x, y, z).color(color);
    }

    /** Draws the trail ribbon and the sparks. Called inside the deferred draw, in the same frame as update(). */
    public void render(VertexConsumer consumer, Matrix4f position, long now, float opacity, boolean trail, boolean particles) {
        if (trail) this.renderTrail(consumer, position, now, opacity);
        if (particles) this.renderParticles(consumer, position, opacity);
    }

    private void renderTrail(VertexConsumer consumer, Matrix4f pos, long now, float opacity) {
        int m = 0;
        for (int k = 0; k < this.count; ++k) {
            int i = (this.head + k) % HIST;
            float ageS = (now - this.times[i]) * 1.0e-9f;
            if (ageS >= TRAIL_LIFE) continue;
            int o = m * 8;
            System.arraycopy(this.data, i * 7, this.scratch, o, 6);
            this.scratch[o + 6] = ageS;
            this.scratch[o + 7] = this.data[i * 7 + 6];
            this.scratchStart[m] = this.starts[i];
            ++m;
        }
        for (int s = 0; s + 1 < m; ++s) {
            if (this.scratchStart[s + 1]) continue;
            boolean hasPrev = s > 0 && !this.scratchStart[s];
            boolean hasNext = s + 2 < m && !this.scratchStart[s + 2];
            for (int c = 0; c < 6; ++c) {
                float p1 = this.scratch[s * 8 + c];
                float p2 = this.scratch[(s + 1) * 8 + c];
                if (hasPrev && hasNext) {
                    float p0 = this.scratch[(s - 1) * 8 + c];
                    float p3 = this.scratch[(s + 2) * 8 + c];
                    this.mid[c] = 0.5625f * (p1 + p2) - 0.0625f * (p0 + p3);
                } else {
                    this.mid[c] = 0.5f * (p1 + p2);
                }
            }
            this.mid[6] = 0.5f * (this.scratch[s * 8 + 6] + this.scratch[(s + 1) * 8 + 6]);
            this.mid[7] = 0.5f * (this.scratch[s * 8 + 7] + this.scratch[(s + 1) * 8 + 7]);
            this.strip(consumer, pos, this.scratch, s * 8, this.mid, 0, opacity);
            this.strip(consumer, pos, this.mid, 0, this.scratch, (s + 1) * 8, opacity);
        }
    }

    private void strip(VertexConsumer c, Matrix4f pos, float[] p, int po, float[] q, int qo, float opacity) {
        float a0 = fade(p[po + 6]) * p[po + 7] * opacity;
        float a1 = fade(q[qo + 6]) * q[qo + 7] * opacity;
        if (a0 < 0.004f && a1 < 0.004f) return;
        this.layer(c, pos, p, po, q, qo, -0.14f, 1.14f, OUTER, a0 * 0.20f, a1 * 0.20f);
        this.layer(c, pos, p, po, q, qo, 0.0f, 1.0f, MID, a0 * 0.50f, a1 * 0.50f);
        this.layer(c, pos, p, po, q, qo, 0.5f, 1.0f, CORE, a0 * 0.90f, a1 * 0.90f);
    }

    private void layer(VertexConsumer c, Matrix4f pos, float[] p, int po, float[] q, int qo, float s0, float s1, int rgb, float a0, float a1) {
        int c0 = argb(rgb, a0);
        int c1 = argb(rgb, a1);
        vert(c, pos, lerp(p[po], p[po + 3], s0), lerp(p[po + 1], p[po + 4], s0), lerp(p[po + 2], p[po + 5], s0), c0);
        vert(c, pos, lerp(p[po], p[po + 3], s1), lerp(p[po + 1], p[po + 4], s1), lerp(p[po + 2], p[po + 5], s1), c0);
        vert(c, pos, lerp(q[qo], q[qo + 3], s1), lerp(q[qo + 1], q[qo + 4], s1), lerp(q[qo + 2], q[qo + 5], s1), c1);
        vert(c, pos, lerp(q[qo], q[qo + 3], s0), lerp(q[qo + 1], q[qo + 4], s0), lerp(q[qo + 2], q[qo + 5], s0), c1);
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    private void renderParticles(VertexConsumer consumer, Matrix4f pos, float opacity) {
        for (int i = 0; i < this.alive; ++i) {
            float u = this.age[i] / this.life[i];
            float a = (float) Math.pow(1.0f - u, 1.3) * opacity;
            float s = this.size[i] * (1.0f - 0.6f * u);
            this.diamond(consumer, pos, this.px[i], this.py[i], this.pz[i], s * 2.4f, argb(SPARK_GLOW, a * 0.28f));
            this.diamond(consumer, pos, this.px[i], this.py[i], this.pz[i], s, argb(SPARK_CORE, a));
        }
    }

    private void diamond(VertexConsumer c, Matrix4f pos, float x, float y, float z, float r, int color) {
        vert(c, pos, x - r, y, z, color);
        vert(c, pos, x, y + r, z, color);
        vert(c, pos, x + r, y, z, color);
        vert(c, pos, x, y - r, z, color);
    }
}
