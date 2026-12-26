package dev.horizon.modules;

import java.util.Locale;

/** Estimates server TPS from the world time the server sends about once a second. Main thread only. */
public final class TpsTracker {
    private static long lastWorldTime = -1;
    private static long lastNanos;
    private static double tps = -1;

    public static void onWorldTime(long worldTime) {
        long now = System.nanoTime();
        long ticks = worldTime - lastWorldTime;
        double seconds = (now - lastNanos) / 1e9;
        // skip the first sample, other worlds and bunched packets
        if (lastWorldTime >= 0 && ticks > 0 && ticks <= 100 && seconds > 0.25) {
            double sample = Math.min(20.0, ticks / seconds);
            tps = tps < 0 ? sample : tps * 0.7 + sample * 0.3;
        } else if (ticks < 0 || ticks > 100) {
            tps = -1;
        }
        lastWorldTime = worldTime;
        lastNanos = now;
    }

    public static String text() {
        return tps < 0 ? "-" : String.format(Locale.ROOT, "%.1f", tps);
    }

    private TpsTracker() { }
}
