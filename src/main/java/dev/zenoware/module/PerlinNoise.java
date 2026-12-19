package dev.zenoware.module;

import java.util.Random;

public final class PerlinNoise {
    private final int[] ints = new int[512];

    public PerlinNoise() {
        this(System.currentTimeMillis());
    }

    public PerlinNoise(long l) {
        Random random = new Random(l);
        int[] is = new int[256];
        int i = 0;
        while (i < 256) {
            is[i] = i++;
        }
        for (int i4 = 0; i4 < 256; ++i4) {
            int i2 = random.nextInt(256 - i4) + i4;
            int i3 = is[i4];
            is[i4] = is[i2];
            is[i2] = i3;
        }
        for (int i5 = 0; i5 < 256; ++i5) {
            int n = is[i5];
            this.ints[i5 + 256] = n;
            this.ints[i5] = n;
        }
    }

    public double sample(double d, double d2, double d3) {
        int i6 = (int)Math.floor(d) & 0xFF;
        int i7 = (int)Math.floor(d2) & 0xFF;
        int i8 = (int)Math.floor(d3) & 0xFF;
        d -= Math.floor(d);
        d2 -= Math.floor(d2);
        d3 -= Math.floor(d3);
        double d4 = PerlinNoise.fade(d);
        double d5 = PerlinNoise.fade(d2);
        double d6 = PerlinNoise.fade(d3);
        int i9 = this.ints[i6] + i7;
        int i10 = this.ints[i9] + i8;
        int i11 = this.ints[i9 + 1] + i8;
        int i12 = this.ints[i6 + 1] + i7;
        int i13 = this.ints[i12] + i8;
        int i14 = this.ints[i12 + 1] + i8;
        return PerlinNoise.lerp(d6, PerlinNoise.lerp(d5, PerlinNoise.lerp(d4, PerlinNoise.grad(this.ints[i10], d, d2, d3), PerlinNoise.grad(this.ints[i13], d - 1.0, d2, d3)), PerlinNoise.lerp(d4, PerlinNoise.grad(this.ints[i11], d, d2 - 1.0, d3), PerlinNoise.grad(this.ints[i14], d - 1.0, d2 - 1.0, d3))), PerlinNoise.lerp(d5, PerlinNoise.lerp(d4, PerlinNoise.grad(this.ints[i10 + 1], d, d2, d3 - 1.0), PerlinNoise.grad(this.ints[i13 + 1], d - 1.0, d2, d3 - 1.0)), PerlinNoise.lerp(d4, PerlinNoise.grad(this.ints[i11 + 1], d, d2 - 1.0, d3 - 1.0), PerlinNoise.grad(this.ints[i14 + 1], d - 1.0, d2 - 1.0, d3 - 1.0))));
    }

    private static double fade(double d7) {
        return d7 * d7 * d7 * (d7 * (d7 * 6.0 - 15.0) + 10.0);
    }

    private static double lerp(double d8, double d9, double d10) {
        return d9 + d8 * (d10 - d9);
    }

    private static double grad(int i15, double d11, double d12, double d13) {
        double d14;
        int i16 = i15 & 0xF;
        double d = d14 = i16 < 8 ? d11 : d12;
        double d15 = i16 < 4 ? d12 : (i16 != 12 && i16 != 14 ? d13 : d11);
        return ((i16 & 1) == 0 ? d14 : -d14) + ((i16 & 2) == 0 ? d15 : -d15);
    }
}

