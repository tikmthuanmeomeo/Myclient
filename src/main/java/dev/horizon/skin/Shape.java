package dev.horizon.skin;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;

/** A small untextured model made of coloured quads, in model units (16 = one block, y points down, -z is the front). */
final class Shape {
    private static final Identifier WHITE = Identifier.of("horizon", "textures/white.png");
    private static final int FULL_LIGHT = 0xF000F0;

    private record Quad(float[] v, float nx, float ny, float nz, int color, boolean glow) { }

    private final List<Quad> quads = new ArrayList<>();

    /** Four corners; the normal points away from (ox, oy, oz). */
    private Shape face(float[] v, float ox, float oy, float oz, int color, boolean glow) {
        float ux = v[6] - v[0], uy = v[7] - v[1], uz = v[8] - v[2], wx = v[9] - v[3], wy = v[10] - v[4], wz = v[11] - v[5];
        float nx = uy * wz - uz * wy, ny = uz * wx - ux * wz, nz = ux * wy - uy * wx;
        float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (len < 1.0e-5f) return this;
        float out = nx * (v[0] + v[6] - 2 * ox) + ny * (v[1] + v[7] - 2 * oy) + nz * (v[2] + v[8] - 2 * oz);
        float s = (out < 0 ? -1f : 1f) / len;
        quads.add(new Quad(v, nx * s, ny * s, nz * s, color, glow));
        return this;
    }

    Shape box(float x1, float y1, float z1, float x2, float y2, float z2, int color) {
        return box(x1, y1, z1, x2, y2, z2, color, false);
    }

    Shape box(float x1, float y1, float z1, float x2, float y2, float z2, int color, boolean glow) {
        float cx = (x1 + x2) / 2, cy = (y1 + y2) / 2, cz = (z1 + z2) / 2;
        face(new float[]{x1, y1, z1, x2, y1, z1, x2, y2, z1, x1, y2, z1}, cx, cy, cz, color, glow);
        face(new float[]{x1, y1, z2, x2, y1, z2, x2, y2, z2, x1, y2, z2}, cx, cy, cz, color, glow);
        face(new float[]{x1, y1, z1, x1, y1, z2, x1, y2, z2, x1, y2, z1}, cx, cy, cz, color, glow);
        face(new float[]{x2, y1, z1, x2, y1, z2, x2, y2, z2, x2, y2, z1}, cx, cy, cz, color, glow);
        face(new float[]{x1, y1, z1, x2, y1, z1, x2, y1, z2, x1, y1, z2}, cx, cy, cz, color, glow);
        face(new float[]{x1, y2, z1, x2, y2, z1, x2, y2, z2, x1, y2, z2}, cx, cy, cz, color, glow);
        return this;
    }

    /** A thin flat polygon in the x/y plane at depth z. Corners as x0, y0, x1, y1, ... around a centre it can see. */
    Shape plate(float z, float thick, int color, float... p) {
        int n = p.length / 2;
        float cx = 0, cy = 0;
        for (int i = 0; i < n; i++) {
            cx += p[i * 2] / n;
            cy += p[i * 2 + 1] / n;
        }
        for (int i = 0; i < n; i++) {
            float ax = p[i * 2], ay = p[i * 2 + 1], bx = p[(i + 1) % n * 2], by = p[(i + 1) % n * 2 + 1];
            for (float side : new float[]{z - thick / 2, z + thick / 2}) {
                face(new float[]{cx, cy, side, cx, cy, side, ax, ay, side, bx, by, side}, cx, cy, z, color, false);
            }
            face(new float[]{ax, ay, z - thick / 2, bx, by, z - thick / 2, bx, by, z + thick / 2, ax, ay, z + thick / 2}, cx, cy, z, color, false);
        }
        return this;
    }

    /** A feather or bone from (x1,y1) to (x2,y2): widest a third of the way along, pointed at the end. */
    Shape blade(float z, int color, float x1, float y1, float x2, float y2, float width) {
        float dx = x2 - x1, dy = y2 - y1, len = (float) Math.max(0.001, Math.hypot(dx, dy));
        float px = -dy / len * width / 2, py = dx / len * width / 2;
        return plate(z, 0.35f, color, x1 + px * 0.5f, y1 + py * 0.5f, x1 + dx * 0.35f + px, y1 + dy * 0.35f + py, x2, y2,
            x1 + dx * 0.35f - px, y1 + dy * 0.35f - py, x1 - px * 0.5f, y1 - py * 0.5f);
    }

    /** The side of a cone slice: a ring of radius r1 at (x1, y1, z1) joined to a ring of radius r2 at (x2, y2, z2). */
    Shape ring(int sides, float x1, float y1, float z1, float r1, float x2, float y2, float z2, float r2, int color, boolean glow) {
        for (int i = 0; i < sides; i++) {
            double a = Math.PI * 2 * i / sides, b = Math.PI * 2 * (i + 1) / sides;
            float ac = (float) Math.cos(a), as = (float) Math.sin(a), bc = (float) Math.cos(b), bs = (float) Math.sin(b);
            face(new float[]{x1 + ac * r1, y1, z1 + as * r1, x1 + bc * r1, y1, z1 + bs * r1, x2 + bc * r2, y2, z2 + bs * r2, x2 + ac * r2, y2, z2 + as * r2},
                (x1 + x2) / 2, (y1 + y2) / 2, (z1 + z2) / 2, color, glow);
        }
        return this;
    }

    void submit(MatrixStack matrices, OrderedRenderCommandQueue queue, int light) {
        queue.submitCustom(matrices, RenderLayers.entityCutoutNoCull(WHITE), (entry, consumer) -> {
            for (Quad q : quads) {
                for (int i = 0; i < 4; i++) {
                    consumer.vertex(entry, q.v[i * 3], q.v[i * 3 + 1], q.v[i * 3 + 2]).color(q.color).texture(0.5f, 0.5f)
                        .overlay(OverlayTexture.DEFAULT_UV).light(q.glow ? FULL_LIGHT : light).normal(entry, q.nx, q.ny, q.nz);
                }
            }
        });
    }
}
