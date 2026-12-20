package dev.horizon.knife;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.render.VertexConsumer;
import org.joml.Matrix4f;

/** Voxel model turned into flat coloured quads (only faces that are not hidden by a neighbouring voxel). */
public final class KnifeMesh {
    private static final float[] FACE_SHADE = {0.80f, 0.68f, 1.00f, 0.52f, 0.86f, 0.64f};
    private final float[] quads;
    private final int count;

    private KnifeMesh(float[] quads, int count) {
        this.quads = quads;
        this.count = count;
    }

    /** Adds every quad to the consumer, coloured from the palette (index = ink), brightness baked in. */
    public void emit(VertexConsumer consumer, Matrix4f position, int[] palette) {
        for (int q = 0; q < this.count; ++q) {
            int base = q * 14;
            int ink = Math.max(0, Math.min(palette.length - 1, (int) this.quads[base + 12]));
            float brightness = this.quads[base + 13];
            int argb = palette[ink];
            int r = Math.min(255, Math.round(((argb >> 16) & 0xFF) * brightness));
            int g = Math.min(255, Math.round(((argb >> 8) & 0xFF) * brightness));
            int b = Math.min(255, Math.round((argb & 0xFF) * brightness));
            int color = 0xFF000000 | r << 16 | g << 8 | b;
            for (int v = 0; v < 4; ++v) {
                consumer.vertex(position, this.quads[base + v * 3], this.quads[base + v * 3 + 1], this.quads[base + v * 3 + 2]).color(color);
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
            List<float[]> out = new ArrayList<>();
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
                    out.add(quad(x, y, z, axis, sign, ink, shade * FACE_SHADE[face]));
                }
            }
            float[] all = new float[out.size() * 14];
            for (int i = 0; i < out.size(); ++i) {
                System.arraycopy(out.get(i), 0, all, i * 14, 14);
            }
            return new KnifeMesh(all, out.size());
        }

        private static int signExtend(int v) {
            return (v << 11) >> 11;
        }

        private static float[] quad(int x, int y, int z, int axis, int sign, float ink, float brightness) {
            float[] pos = {x, y, z};
            pos[axis] += sign > 0 ? 1.0f : 0.0f;
            int u = (axis + 1) % 3;
            int w = (axis + 2) % 3;
            float[] q = new float[14];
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
