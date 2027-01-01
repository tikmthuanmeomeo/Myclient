package dev.horizon.modules;

import dev.zenoware.module.BooleanSetting;
import dev.zenoware.module.ColorSetting;
import dev.zenoware.module.NumberSetting;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.render.DrawStyle;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.world.debug.gizmo.GizmoDrawing;

/** Real 3D boxes in the world with colours of their own, after Zio's placement render: filled sides, edges, fade out. */
final class Box3D {
    private final ColorSetting fill, line;
    private final NumberSetting width, fade;
    private final BooleanSetting walls;
    private final Map<BlockPos, Long> seen = new HashMap<>();

    interface Adder {
        <T extends dev.zenoware.module.Setting<?>> T add(T setting);
    }

    Box3D(Adder owner, int fillColor, int lineColor) {
        fill = owner.add(new ColorSetting("Fill", "Colour and opacity of the sides", fillColor));
        line = owner.add(new ColorSetting("Outline", "Colour and opacity of the edges", lineColor));
        width = owner.add(new NumberSetting("Line Width", "Thickness of the edges", 2.0, 0.5, 6.0, 0.5));
        fade = owner.add(new NumberSetting("Fade ms", "How long a box takes to disappear", 500.0, 0.0, 2000.0, 50.0));
        walls = owner.add(new BooleanSetting("Through Walls", "See the boxes behind blocks", true));
    }

    void show(Collection<BlockPos> positions) {
        long now = System.currentTimeMillis();
        for (BlockPos p : positions) seen.put(p.toImmutable(), now);
    }

    void clear() {
        seen.clear();
    }

    private static int faded(int argb, float k) {
        return Math.round((argb >>> 24) * k) << 24 | argb & 0xFFFFFF;
    }

    /** Called inside the frame's gizmo scope. */
    void render() {
        long now = System.currentTimeMillis();
        double life = Math.max(100.0, fade.getValue());
        seen.values().removeIf(t -> now - t > life);
        for (Map.Entry<BlockPos, Long> e : seen.entrySet()) {
            // full while it is current, then fading
            float k = fade.getValue() <= 0 ? 1f : (float) Math.max(0.0, Math.min(1.0, 1.0 - (now - e.getValue() - 60) / life));
            Box box = new Box(e.getKey());
            int side = faded(fill.getValue(), k), edge = faded(line.getValue(), k);
            if (side >>> 24 > 3) {
                var g = GizmoDrawing.box(box, DrawStyle.filled(side));
                if (walls.getValue()) g.ignoreOcclusion();
            }
            if (edge >>> 24 > 3) {
                var g = GizmoDrawing.box(box, DrawStyle.stroked(edge, width.getValue().floatValue()));
                if (walls.getValue()) g.ignoreOcclusion();
            }
        }
    }
}
