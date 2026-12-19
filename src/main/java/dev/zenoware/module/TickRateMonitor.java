package dev.zenoware.module;

import java.util.Arrays;
import net.minecraft.util.math.MathHelper;

public final class TickRateMonitor {
    private static final float[] FLOATS = new float[20];
    private static int intValue;
    private static long longValue;

    private TickRateMonitor() {
    }

    public static void onTimeUpdate() {
        long l = System.nanoTime();
        if (longValue != -1L) {
            float f = (float)(l - longValue) / 1.0E9f;
            TickRateMonitor.FLOATS[TickRateMonitor.intValue % TickRateMonitor.FLOATS.length] = MathHelper.clamp((float)(20.0f / f), (float)0.0f, (float)20.0f);
            ++intValue;
        }
        longValue = l;
    }

    public static void reset() {
        Arrays.fill(FLOATS, 0.0f);
        intValue = 0;
        longValue = -1L;
    }

    public static float averageTps() {
        float f2 = 0.0f;
        float f3 = 0.0f;
        for (float f4 : FLOATS) {
            if (!(f4 > 0.0f)) continue;
            f2 += f4;
            f3 += 1.0f;
        }
        return MathHelper.clamp((float)(f2 / f3), (float)0.0f, (float)20.0f);
    }

    public static float tps() {
        float f5 = TickRateMonitor.averageTps();
        return Float.isFinite(f5) && f5 > 0.0f ? f5 : 20.0f;
    }

    static {
        longValue = -1L;
    }
}

