package dev.horizon.knife;

/** The three knives. Palette: 0 spine steel, 1 flat steel, 2 ground edge, 3 and 4 grip, 5 gold, 6 accent, 7 dark. */
final class KnifeModels {
    static final float[] KARAMBIT_TIP = {33.0f, -20.0f};

    private KnifeModels() { }

    static KnifeMesh butterflyBlade() {
        KnifeMesh m = new KnifeMesh();
        // clip point blade
        m.ribbon(new float[][]{{0, 2.4f, 0, -1.6f}, {3, 2.6f, 3, -2.2f}, {10, 2.7f, 10, -2.4f}, {15, 2.6f, 15, -2.3f},
            {18, 1.6f, 18, -2.0f}, {21, 0.9f, 21, -1.3f}, {23.5f, 0.2f, 23.5f, 0.0f}}, 0.75f, 0.24f, 0.36f, 0, 1, 2);
        // accent fuller along the flat
        m.ribbon(new float[][]{{3, 0.9f, 3, 0.2f}, {9, 1.0f, 9, 0.2f}, {15, 0.9f, 15, 0.4f}}, 0.82f, 0.3f, 0.3f, 6, 6, 6);
        m.ribbon(new float[][]{{-1.6f, 2.8f, -1.6f, -2.2f}, {0.4f, 2.8f, 0.4f, -2.2f}}, 1.0f, 0.2f, 0.2f, 5, 5, 5);
        m.pin(1.6f, 0.4f, 0.8f, 0.9f, 5);
        return m;
    }

    /** side = 1 is the upper handle, -1 the lower one. */
    static KnifeMesh butterflyHandle(int side) {
        float c = side * 2.1f;
        KnifeMesh m = new KnifeMesh();
        m.ribbon(new float[][]{{-22, c + 0.6f, -22, c - 0.6f}, {-20.5f, c + 1.5f, -20.5f, c - 1.5f}, {-12, c + 1.25f, -12, c - 1.25f},
            {-3, c + 1.4f, -3, c - 1.4f}, {-0.8f, c + 0.9f, -0.8f, c - 0.9f}}, 1.05f, 0.3f, 0.3f, 3, 4, 3);
        // accent inlay and pins
        m.ribbon(new float[][]{{-18, c + 0.3f, -18, c - 0.3f}, {-5, c + 0.3f, -5, c - 0.3f}}, 1.15f, 0.3f, 0.3f, 6, 6, 6);
        m.pin(-20, c, 0.7f, 1.2f, 5);
        m.pin(-2.4f, c, 0.7f, 1.2f, 5);
        return m;
    }

    static KnifeMesh karambit() {
        KnifeMesh m = new KnifeMesh();
        // hooked blade: a curve from the guard down to the tip, narrowing on the way
        int n = 14;
        float[][] blade = new float[n + 1][];
        for (int i = 0; i <= n; i++) {
            float t = i / (float) n, u = 1 - t;
            float x = u * u * 0 + 2 * u * t * 27 + t * t * KARAMBIT_TIP[0];
            float y = u * u * 0 + 2 * u * t * 3 + t * t * KARAMBIT_TIP[1];
            float dx = 2 * u * 27 + 2 * t * (KARAMBIT_TIP[0] - 27), dy = 2 * u * 3 + 2 * t * (KARAMBIT_TIP[1] - 3);
            float len = (float) Math.sqrt(dx * dx + dy * dy), w = 4.6f * (float) Math.pow(1 - t, 0.7) + 0.1f;
            blade[i] = new float[]{x - dy / len * w, y + dx / len * w, x + dy / len * w, y - dx / len * w};
        }
        m.ribbon(blade, 1.2f, 0.22f, 0.42f, 0, 1, 2);
        m.ribbon(new float[][]{{-2.5f, 5.4f, -2.5f, -5.4f}, {0.5f, 5.4f, 0.5f, -5.4f}}, 1.8f, 0.2f, 0.2f, 5, 5, 5);
        m.ribbon(new float[][]{{-28, 2.6f, -28, -4.6f}, {-21, 3.8f, -21, -3.0f}, {-14, 3.2f, -14, -4.2f}, {-8, 4.0f, -8, -3.4f},
            {-2, 3.6f, -2, -4.0f}}, 2.0f, 0.3f, 0.3f, 3, 4, 3);
        m.ribbon(new float[][]{{-25, 0.4f, -25, -1.0f}, {-5, 0.7f, -5, -0.7f}}, 2.15f, 0.3f, 0.3f, 6, 6, 6);
        m.pin(-22, -0.4f, 1.4f, 2.3f, 5);
        m.pin(-7, 0, 1.4f, 2.3f, 5);
        // finger ring
        int steps = 20;
        float[][] ring = new float[steps + 1][];
        for (int i = 0; i <= steps; i++) {
            double a = Math.PI * 2 * i / steps;
            float cos = (float) Math.cos(a), sin = (float) Math.sin(a);
            ring[i] = new float[]{-33 + cos * 6.4f, -1 + sin * 6.4f, -33 + cos * 3.8f, -1 + sin * 3.8f};
        }
        m.ribbon(ring, 1.4f, 0.3f, 0.3f, 0, 1, 2);
        return m;
    }

    static float katanaBow(float x) {
        float t = (x - 1) / 48.0f;
        return 4.0f * t * t;
    }

    static KnifeMesh katana() {
        KnifeMesh m = new KnifeMesh();
        int n = 16;
        float[][] blade = new float[n + 1][];
        for (int i = 0; i <= n; i++) {
            float x = 1 + 48.0f * i / n, bow = katanaBow(x);
            // the last sections close into the slanted tip
            float tip = Math.max(0f, (i - (n - 2)) / 2.0f);
            blade[i] = new float[]{x, bow + 1.9f - 0.3f * tip, x, bow - 0.9f + 2.4f * tip};
        }
        m.ribbon(blade, 0.55f, 0.25f, 0.4f, 0, 1, 2);
        m.ribbon(new float[][]{{-0.4f, 3.4f, -0.4f, -2.6f}, {1.0f, 3.4f, 1.0f, -2.6f}}, 1.8f, 0.2f, 0.2f, 5, 5, 5);
        m.ribbon(new float[][]{{-15, 1.5f, -15, -0.7f}, {-7, 1.7f, -7, -0.7f}, {-0.4f, 1.8f, -0.4f, -0.8f}}, 0.95f, 0.3f, 0.3f, 3, 4, 3);
        for (int i = 0; i < 4; i++) m.pin(-12.5f + i * 3.4f, 0.5f, 1.0f, 1.05f, 6);
        m.ribbon(new float[][]{{-16.6f, 1.7f, -16.6f, -0.9f}, {-15, 1.7f, -15, -0.9f}}, 1.1f, 0.2f, 0.2f, 5, 5, 5);
        return m;
    }
}
