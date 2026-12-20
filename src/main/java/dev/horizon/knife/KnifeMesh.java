package dev.horizon.knife;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.render.VertexConsumer;
import org.joml.Matrix4f;

/**
 * Voxel model turned into flat coloured quads. Only exposed faces exist, they are grouped by direction so whole
 * directions that face away from the camera can be skipped, and the colours are baked once per palette.
 */
public final class KnifeMesh {
    private static final float[] FACE_SHADE = {0.80f, 0.68f, 1.00f, 0.52f, 0.86f, 0.64f};
    private static final int STRIDE = 14;
    private final float[] quads;
    private final int[] faceStart;
    private int[] baked;
    private int[] bakedFor;

    private KnifeMesh(float[] quads, int[] faceStart) {
        this.quads = quads;
        this.faceStart = faceStart;
    }

    private static int lerpRgb(int a, int b, float t) {
        int r = Math.round(((a >> 16) & 0xFF) + (((b >> 16) & 0xFF) - ((a >> 16) & 0xFF)) * t);
        int g = Math.round(((a >> 8) & 0xFF) + (((b >> 8) & 0xFF) - ((a >> 8) & 0xFF)) * t);
        int bl = Math.round((a & 0xFF) + ((b & 0xFF) - (a & 0xFF)) * t);
        return 0xFF000000 | r << 16 | g << 8 | bl;
    }

    private void bake(int[] palette) {
        int count = this.faceStart[6];
        int[] out = new int[count];
        for (int q = 0; q < count; ++q) {
            int base = q * STRIDE;
            int ink = Math.max(0, Math.min(palette.length - 1, (int) this.quads[base + 12]));
            float brightness = this.quads[base + 13];
            int argb = palette[ink];
            int r = Math.min(255, Math.round(((argb >> 16) & 0xFF) * brightness));
            int g = Math.min(255, Math.round(((argb >> 8) & 0xFF) * brightness));
            int b = Math.min(255, Math.round((argb & 0xFF) * brightness));
            out[q] = 0xFF000000 | r << 16 | g << 8 | b;
        }
        this.baked = out;
        this.bakedFor = palette;
    }

    /**
     * Adds the quads of every face direction set in faceMask (bit = face index) to the consumer.
     * Blade metal (ink 0..2) is blended toward tint by tintK, used for the cyan glow during a slash.
     */
    public void emit(VertexConsumer consumer, Matrix4f position, int[] palette, int faceMask, int tint, float tintK) {
        if (this.bakedFor != palette) this.bake(palette);
        int[] colors = this.baked;
        for (int face = 0; face < 6; ++face) {
            if ((faceMask & 1 << face) == 0) continue;
            for (int q = this.faceStart[face]; q < this.faceStart[face + 1]; ++q) {
                int base = q * STRIDE;
                int color = colors[q];
                if (tintK > 0.0f && this.quads[base + 12] <= 2.0f) color = lerpRgb(color, tint, tintK);
                for (int v = 0; v < 4; ++v) {
                    consumer.vertex(position, this.quads[base + v * 3], this.quads[base + v * 3 + 1], this.quads[base + v * 3 + 2]).color(color);
                }
            }
        }
    }

    public static final class Voxels {
        private final Map<Long, float[]> cells = new HashMap<>();

        private static long key(int x, int y, int z) {
            return ((long) (x & 0x1FFFFF)) << 42 | ((long) (y & 0x1FFFFF)) << 21 | (long) (z & 0x1FFFFF);
        }

        public void set(int x, int y, int z, int ink, float shade) {
            this.cells.put(key(x, y, z), new float[]{ink, shade});
        }

        public boolean filled(int x, int y, int z) {
            return this.cells.containsKey(key(x, y, z));
        }

        /** The two arguments (blade span used by the original shine effect) are not needed for flat colours. */
        public KnifeMesh mesh(float bladeFrom, float bladeTo) {
            List<List<float[]>> byFace = new ArrayList<>();
            for (int i = 0; i < 6; ++i) byFace.add(new ArrayList<>());
            for (Map.Entry<Long, float[]> entry : this.cells.entrySet()) {
                long k = entry.getKey();
                int x = signExtend((int) ((k >> 42) & 0x1FFFFF));
                int y = signExtend((int) ((k >> 21) & 0x1FFFFF));
                int z = signExtend((int) (k & 0x1FFFFF));
                float ink = entry.getValue()[0];
                float shade = entry.getValue()[1];
                for (int face = 0; face < 6; ++face) {
                    int axis = face / 2;
                    int sign = face % 2 == 0 ? 1 : -1;
                    int nx = x + (axis == 0 ? sign : 0);
                    int ny = y + (axis == 1 ? sign : 0);
                    int nz = z + (axis == 2 ? sign : 0);
                    if (this.filled(nx, ny, nz)) continue;
                    byFace.get(face).add(quad(x, y, z, axis, sign, ink, shade * FACE_SHADE[face]));
                }
            }
            int total = 0;
            int[] start = new int[7];
            for (int f = 0; f < 6; ++f) {
                start[f] = total;
                total += byFace.get(f).size();
            }
            start[6] = total;
            float[] all = new float[total * STRIDE];
            int at = 0;
            for (int f = 0; f < 6; ++f) {
                for (float[] q : byFace.get(f)) {
                    System.arraycopy(q, 0, all, at, STRIDE);
                    at += STRIDE;
                }
            }
            return new KnifeMesh(all, start);
        }

        private static int signExtend(int v) {
            return (v << 11) >> 11;
        }

        private static float[] quad(int x, int y, int z, int axis, int sign, float ink, float brightness) {
            float[] pos = {x, y, z};
            pos[axis] += sign > 0 ? 1.0f : 0.0f;
            int u = (axis + 1) % 3;
            int w = (axis + 2) % 3;
            float[] q = new float[STRIDE];
            float[][] corners = {{0, 0}, {1, 0}, {1, 1}, {0, 1}};
            for (int c = 0; c < 4; ++c) {
                float[] p = {pos[0], pos[1], pos[2]};
                p[u] += corners[c][0];
                p[w] += corners[c][1];
                q[c * 3] = p[0];
                q[c * 3 + 1] = p[1];
                q[c * 3 + 2] = p[2];
            }
            q[12] = ink;
            q[13] = brightness;
            return q;
        }
    }
}
