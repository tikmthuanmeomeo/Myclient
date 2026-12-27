package dev.horizon.knife;

import java.util.HashMap;
import java.util.Map;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** A knife model plus how it sits in the hand (numbers taken from the Anubis butterfly / karambit / katana). */
public final class KnifeStyle {
    public static final String BUTTERFLY = "Butterfly";
    public static final String KARAMBIT = "Karambit";
    public static final String KATANA = "Katana";
    private static final Map<String, KnifeStyle> CACHE = new HashMap<>();

    public final String name;
    public final KnifeMesh[] parts;
    public final float voxel;
    public final float gripX;
    public final float gripY;
    public final Vector3f fist;
    public final Quaternionf rest;
    /** Deploy flip in degrees (0 = just raise it). */
    public final float flip;
    /** Blade edge from the guard to the tip in voxel coordinates: x0, y0, x1, y1 (drawn at z = 0.5). */
    public final float[] edge;

    private KnifeStyle(String name, KnifeMesh[] parts, float voxel, float gripX, float gripY, Vector3f fist, Vector3f blade, Vector3f spine, float flip, float[] edge) {
        this.name = name;
        this.parts = parts;
        this.voxel = voxel;
        this.gripX = gripX;
        this.gripY = gripY;
        this.fist = fist;
        this.flip = flip;
        this.edge = edge;
        Vector3f x = new Vector3f(blade).normalize();
        Vector3f y = new Vector3f(spine).fma(-spine.dot(x), x).normalize();
        this.rest = new Quaternionf().setFromNormalized(new Matrix3f(x, y, new Vector3f(x).cross(y)));
    }

    public static synchronized KnifeStyle of(String name) {
        KnifeStyle style = CACHE.get(name);
        if (style != null) return style;
        style = switch (name) {
            case BUTTERFLY -> new KnifeStyle(BUTTERFLY, new KnifeMesh[]{KnifeModels.butterflyHandle(1), KnifeModels.butterflyBlade(), KnifeModels.butterflyHandle(-1)},
                0.021f, -10.0f, 0.5f, new Vector3f(-0.06f, 0.06f, 0.02f), new Vector3f(-0.15f, 1.0f, -0.1f), new Vector3f(1.0f, 0.15f, 0.3f), -360.0f, new float[]{2.5f, 0.5f, 21.5f, -0.5f});
            case KARAMBIT -> new KnifeStyle(KARAMBIT, new KnifeMesh[]{KnifeModels.karambit()},
                0.012f, -14.0f, -1.0f, new Vector3f(-0.14f, 0.33f, 0.02f), new Vector3f(-0.5f, -0.8f, -0.3f), new Vector3f(0.8f, -0.5f, 0.35f), -540.0f, new float[]{12.0f, 2.0f, KnifeModels.KARAMBIT_TIP[0], KnifeModels.KARAMBIT_TIP[1]});
            case KATANA -> new KnifeStyle(KATANA, new KnifeMesh[]{KnifeModels.katana()},
                0.024f, -5.0f, 0.5f, new Vector3f(-0.06f, 0.02f, 0.02f), new Vector3f(-0.6f, 0.8f, -0.2f), new Vector3f(0.6f, 0.45f, 0.1f), -25.0f, new float[]{6.0f, KnifeModels.katanaBow(6) + 0.5f, 48.5f, KnifeModels.katanaBow(48) + 1.5f});
            default -> null;
        };
        if (style != null) CACHE.put(name, style);
        return style;
    }
}
