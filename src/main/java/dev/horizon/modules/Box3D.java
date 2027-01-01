package dev.horizon.modules;

import dev.zenoware.module.BooleanSetting;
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
    private final NumberSetting fillR, fillG, fillB, fillA, lineR, lineG, lineB, lineA, width, fade;
    private final BooleanSetting walls;
    private final Map<BlockPos, Long> seen = new HashMap<>();

    interface Adder {
        <T extends dev.zenoware.module.Setting<?>> T add(T setting);
    }

    Box3D(Adder owner, int fill, int line) {
        fillR = channel(owner, "Fill Red", fill >> 16 & 255);
        fillG = channel(owner, "Fill Green", fill >> 8 & 255);
        fillB = channel(owner, "Fill Blue", fill & 255);
        fillA = channel(owner, "Fill Alpha", fill >>> 24);
        lineR = channel(owner, "Line Red", line >> 16 & 255);
        lineG = channel(owner, "Line Green", line >> 8 & 255);
        lineB = channel(owner, "Line Blue", line & 255);
        lineA = channel(owner, "Line Alpha", line >>> 24);
        width = owner.add(new NumberSetting("Line Width", "Thickness of the edges", 2.0, 0.5, 6.0, 0.5));
        fade = owner.add(new NumberSetting("Fade ms", "How long a box takes to disappear", 500.0, 0.0, 2000.0, 50.0));
        walls = owner.add(new BooleanSetting("Through Walls", "See the boxes behind blocks", true));
    }

    private static NumberSetting channel(Adder owner, String name, int value) {
        return owner.add(new NumberSetting(name, name, value, 0.0, 255.0, 1.0));
    }

    void show(Collection<BlockPos> positions) {
        long now = System.currentTimeMillis();
        for (BlockPos p : positions) seen.put(p.toImmutable(), now);
    }

    void clear() {
        seen.clear();
    }

    private static int argb(NumberSetting a, NumberSetting r, NumberSetting g, NumberSetting b, float k) {
        return Math.round(a.getValue().floatValue() * k) << 24 | r.getValue().intValue() << 16 | g.getValue().intValue() << 8 | b.getValue().intValue();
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
            int fill = argb(fillA, fillR, fillG, fillB, k), line = argb(lineA, lineR, lineG, lineB, k);
            if (fill >>> 24 > 3) {
                var g = GizmoDrawing.box(box, DrawStyle.filled(fill));
                if (walls.getValue()) g.ignoreOcclusion();
            }
            if (line >>> 24 > 3) {
                var g = GizmoDrawing.box(box, DrawStyle.stroked(line, width.getValue().floatValue()));
                if (walls.getValue()) g.ignoreOcclusion();
            }
        }
    }
}
