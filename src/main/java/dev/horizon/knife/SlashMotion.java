package dev.horizon.knife;

/**
 * Slash poses in hand space, sampled from keyframes with Hermite/Catmull-Rom curves so the speed rises and falls
 * smoothly (wind-up, fast strike, overshoot, settle) instead of stopping at every key.
 * Channels: dx, dy, dz (blocks), roll (Z), yaw (Y), pitch (X) in degrees.
 */
public final class SlashMotion {
    public static final class Variant {
        final float[][] keys;
        public final float strikeStart;
        public final float strikeEnd;
        public final float power;

        Variant(float strikeStart, float strikeEnd, float power, float[][] keys) {
            this.strikeStart = strikeStart;
            this.strikeEnd = strikeEnd;
            this.power = power;
            this.keys = keys;
        }
    }

    // time, dx, dy, dz, roll, yaw, pitch
    public static final Variant DIAGONAL = new Variant(0.13f, 0.34f, 1.0f, new float[][]{
        {0.00f, 0.00f, 0.00f, 0.00f, 0.0f, 0.0f, 0.0f},
        {0.13f, 0.22f, 0.34f, 0.04f, 58.0f, 20.0f, -18.0f},
        {0.34f, -0.46f, -0.06f, -0.18f, -74.0f, -30.0f, 18.0f},
        {0.42f, -0.52f, -0.02f, -0.20f, -82.0f, -34.0f, 22.0f},
        {0.64f, -0.14f, 0.03f, -0.05f, -22.0f, -9.0f, 6.0f},
        {1.00f, 0.00f, 0.00f, 0.00f, 0.0f, 0.0f, 0.0f}});

    public static final Variant HORIZONTAL = new Variant(0.14f, 0.36f, 0.9f, new float[][]{
        {0.00f, 0.00f, 0.00f, 0.00f, 0.0f, 0.0f, 0.0f},
        {0.14f, 0.34f, 0.10f, 0.10f, 26.0f, 38.0f, 2.0f},
        {0.36f, -0.52f, 0.04f, -0.14f, -34.0f, -50.0f, 6.0f},
        {0.45f, -0.58f, 0.03f, -0.16f, -40.0f, -56.0f, 8.0f},
        {0.66f, -0.16f, 0.00f, -0.04f, -12.0f, -16.0f, 2.0f},
        {1.00f, 0.00f, 0.00f, 0.00f, 0.0f, 0.0f, 0.0f}});

    public static final Variant FINISHER = new Variant(0.18f, 0.40f, 1.5f, new float[][]{
        {0.00f, 0.00f, 0.00f, 0.00f, 0.0f, 0.0f, 0.0f},
        {0.18f, 0.04f, 0.48f, 0.16f, 14.0f, 2.0f, -40.0f},
        {0.40f, -0.08f, -0.34f, -0.26f, -26.0f, -6.0f, 42.0f},
        {0.49f, -0.10f, -0.40f, -0.28f, -30.0f, -8.0f, 48.0f},
        {0.72f, -0.03f, -0.08f, -0.06f, -8.0f, -2.0f, 10.0f},
        {1.00f, 0.00f, 0.00f, 0.00f, 0.0f, 0.0f, 0.0f}});

    public static final Variant UPPERCUT = new Variant(0.15f, 0.38f, 1.1f, new float[][]{
        {0.00f, 0.00f, 0.00f, 0.00f, 0.0f, 0.0f, 0.0f},
        {0.15f, 0.10f, -0.30f, 0.06f, -30.0f, 14.0f, 30.0f},
        {0.38f, -0.34f, 0.30f, -0.20f, 52.0f, -22.0f, -36.0f},
        {0.47f, -0.38f, 0.34f, -0.21f, 60.0f, -26.0f, -42.0f},
        {0.70f, -0.10f, 0.08f, -0.05f, 16.0f, -7.0f, -10.0f},
        {1.00f, 0.00f, 0.00f, 0.00f, 0.0f, 0.0f, 0.0f}});

    public static final Variant STAB = new Variant(0.20f, 0.40f, 1.0f, new float[][]{
        {0.00f, 0.00f, 0.00f, 0.00f, 0.0f, 0.0f, 0.0f},
        {0.20f, 0.10f, 0.02f, 0.24f, -18.0f, 22.0f, -6.0f},
        {0.40f, -0.30f, 0.14f, -0.50f, 24.0f, -34.0f, -20.0f},
        {0.52f, -0.30f, 0.14f, -0.48f, 26.0f, -34.0f, -20.0f},
        {0.76f, -0.08f, 0.04f, -0.10f, 7.0f, -9.0f, -5.0f},
        {1.00f, 0.00f, 0.00f, 0.00f, 0.0f, 0.0f, 0.0f}});

    private SlashMotion() { }

    private static float tangent(float[][] k, int i, int c) {
        if (i <= 0 || i >= k.length - 1) return 0.0f;
        return (k[i + 1][c] - k[i - 1][c]) / (k[i + 1][0] - k[i - 1][0]);
    }

    private static float smooth(float x) {
        x = Math.max(0.0f, Math.min(1.0f, x));
        return x * x * (3.0f - 2.0f * x);
    }

    /** Fills out[0..5] with dx, dy, dz, roll, yaw, pitch. dir mirrors the slash, amp scales it slightly per swing. */
    public static void sample(Variant v, float t, float dir, float amp, float[] out) {
        float[][] k = v.keys;
        t = Math.max(0.0f, Math.min(1.0f, t));
        int i = 0;
        while (i < k.length - 2 && t > k[i + 1][0]) ++i;
        float h = k[i + 1][0] - k[i][0];
        float u = (t - k[i][0]) / h;
        float u2 = u * u;
        float u3 = u2 * u;
        float h00 = 2.0f * u3 - 3.0f * u2 + 1.0f;
        float h10 = u3 - 2.0f * u2 + u;
        float h01 = -2.0f * u3 + 3.0f * u2;
        float h11 = u3 - u2;
        for (int c = 1; c <= 6; ++c) {
            float value = h00 * k[i][c] + h10 * h * tangent(k, i, c) + h01 * k[i + 1][c] + h11 * h * tangent(k, i + 1, c);
            out[c - 1] = value * amp;
        }
        out[0] *= dir;
        out[3] *= dir;
        out[4] *= dir;
        // impact: a short damped shake right after the strike lands
        float s = t - v.strikeEnd;
        if (s > 0.0f) {
            float damp = (float) Math.exp(-s * 11.0f);
            out[1] += (float) Math.sin(s * 58.0f) * damp * 0.006f * v.power;
            out[3] += (float) Math.sin(s * 58.0f) * damp * 2.6f * v.power * dir;
            out[5] += (float) Math.cos(s * 47.0f) * damp * 1.8f * v.power;
        }
    }

    /** 0..1: how strongly the slash effects (glow, trail, sparks) are active at swing time t. */
    public static float envelope(Variant v, float t) {
        return smooth((t - v.strikeStart) / 0.05f) * (1.0f - smooth((t - v.strikeEnd) / 0.12f));
    }
}
