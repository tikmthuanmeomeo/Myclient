package dev.horizon.knife;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;

/**
 * A knife made of bevelled ribbons: each part is a list of cross sections (spine point, edge point), thickened
 * towards the middle, so blades have a flat, a spine bevel and a bright ground edge instead of blocky voxels.
 */
public final class KnifeMesh {
    private record Quad(float[] xyz, float nx, float ny, float nz, int ink, float shade) { }

    private final List<Quad> quads = new ArrayList<>();

    /**
     * @param s      cross sections {topX, topY, bottomX, bottomY}
     * @param thick  half thickness in the middle
     * @param bevelTop and bevelBottom: share of the width used by each bevel
     */
    KnifeMesh ribbon(float[][] s, float thick, float bevelTop, float bevelBottom, int topInk, int flatInk, int bottomInk) {
        for (int i = 0; i + 1 < s.length; i++) {
            float[] a = s[i], b = s[i + 1];
            // brightness runs along the part like light sliding over steel
            float glide = 0.90f + 0.16f * (float) Math.sin(i * 0.55f);
            for (int side = 1; side >= -1; side -= 2) {
                float z = 0.5f + side * thick, mid = 0.5f + side * thick * 0.15f;
                float[] a1 = across(a, bevelTop), a2 = across(a, 1f - bevelBottom);
                float[] b1 = across(b, bevelTop), b2 = across(b, 1f - bevelBottom);
                add(a[0], a[1], mid, b[0], b[1], mid, b1[0], b1[1], z, a1[0], a1[1], z, side, topInk, 0.82f * glide);
                add(a1[0], a1[1], z, b1[0], b1[1], z, b2[0], b2[1], z, a2[0], a2[1], z, side, flatInk, (side > 0 ? 1.0f : 0.8f) * glide);
                add(a2[0], a2[1], z, b2[0], b2[1], z, b[2], b[3], mid, a[2], a[3], mid, side, bottomInk, 1.08f * glide);
            }
            // close the thin rim of spine and edge
            float near = 0.5f + thick * 0.15f, far = 0.5f - thick * 0.15f;
            add(a[0], a[1], near, a[0], a[1], far, b[0], b[1], far, b[0], b[1], near, 1, topInk, 0.6f);
            add(a[2], a[3], near, b[2], b[3], near, b[2], b[3], far, a[2], a[3], far, 1, bottomInk, 1.15f);
        }
        return this;
    }

    /** A small raised diamond, used for pins and gems. */
    KnifeMesh pin(float x, float y, float r, float thick, int ink) {
        for (int side = 1; side >= -1; side -= 2) {
            float z = 0.5f + side * thick;
            add(x - r, y, z, x, y - r, z, x + r, y, z, x, y + r, z, side, ink, side > 0 ? 1.1f : 0.85f);
        }
        return this;
    }

    private static float[] across(float[] section, float t) {
        return new float[]{section[0] + (section[2] - section[0]) * t, section[1] + (section[3] - section[1]) * t};
    }

    private void add(float x1, float y1, float z1, float x2, float y2, float z2, float x3, float y3, float z3,
                     float x4, float y4, float z4, int side, int ink, float shade) {
        float ux = x3 - x1, uy = y3 - y1, uz = z3 - z1, vx = x4 - x2, vy = y4 - y2, vz = z4 - z2;
        float nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx;
        float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (len < 1.0e-5f) return;
        // normals point away from the middle plane
        float flip = nz * side < 0 ? -1f : 1f;
        quads.add(new Quad(new float[]{x1, y1, z1, x2, y2, z2, x3, y3, z3, x4, y4, z4},
            nx / len * flip, ny / len * flip, nz / len * flip, ink, shade));
    }

    /** Blade metal (ink 0..2) is blended toward tint by tintK, used for the glow during a slash. */
    public void emit(VertexConsumer consumer, MatrixStack.Entry entry, int[] palette, int tint, float tintK, int light) {
        for (Quad q : quads) {
            int argb = palette[Math.max(0, Math.min(palette.length - 1, q.ink))];
            float r = ((argb >> 16) & 255) * q.shade, g = ((argb >> 8) & 255) * q.shade, b = (argb & 255) * q.shade;
            if (tintK > 0f && q.ink <= 2) {
                r += (((tint >> 16) & 255) - r) * tintK;
                g += (((tint >> 8) & 255) - g) * tintK;
                b += ((tint & 255) - b) * tintK;
            }
            int color = 0xFF000000 | Math.min(255, (int) r) << 16 | Math.min(255, (int) g) << 8 | Math.min(255, (int) b);
            for (int v = 0; v < 4; v++) {
                consumer.vertex(entry, q.xyz[v * 3], q.xyz[v * 3 + 1], q.xyz[v * 3 + 2]).color(color).texture(0.5f, 0.5f)
                    .overlay(OverlayTexture.DEFAULT_UV).light(light).normal(entry, q.nx, q.ny, q.nz);
            }
        }
    }
}
