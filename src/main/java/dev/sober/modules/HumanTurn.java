package dev.sober.modules;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Human-like turning for the silent rotation. Replaces the straight "ease" step:
 * speed ramps up and down (no instant jumps), every tick is a little different, and the aim has a slow hand tremor.
 */
public final class HumanTurn {
    private static double velYaw;
    private static double velPitch;
    private static long lastYawNs;
    private static long lastPitchNs;
    private static long ticks;
    private static final double PHASE_A = ThreadLocalRandom.current().nextDouble(Math.PI * 2);
    private static final double PHASE_B = ThreadLocalRandom.current().nextDouble(Math.PI * 2);
    private static final double PHASE_C = ThreadLocalRandom.current().nextDouble(Math.PI * 2);
    private static final double PHASE_D = ThreadLocalRandom.current().nextDouble(Math.PI * 2);

    private HumanTurn() {
    }

    /** Degrees to turn in yaw this tick (signed). Same arguments as the old limitedStep: remaining angle, ease share, max step. */
    public static double stepYaw(double delta, double ease, double limit) {
        long now = System.nanoTime();
        if (now - lastYawNs > 200_000_000L) {
            velYaw = 0.0;
        }
        lastYawNs = now;
        ticks++;
        double tremor = 0.34 * Math.sin(ticks * 0.83 + PHASE_A) + 0.18 * Math.sin(ticks * 2.1 + PHASE_B);
        double move = step(delta + tremor, velYaw, ease, limit);
        velYaw = move;
        return move;
    }

    public static double stepPitch(double delta, double ease, double limit) {
        long now = System.nanoTime();
        if (now - lastPitchNs > 200_000_000L) {
            velPitch = 0.0;
        }
        lastPitchNs = now;
        double tremor = 0.24 * Math.sin(ticks * 0.71 + PHASE_C) + 0.12 * Math.sin(ticks * 1.9 + PHASE_D);
        double move = step(delta + tremor, velPitch, ease, limit);
        velPitch = move;
        return move;
    }

    /** One smoothed step toward {@code delta}; never turns past the target in a single tick. */
    static double step(double delta, double velocity, double ease, double limit) {
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        double size = Math.abs(delta);
        if (size < 1.0E-6) {
            return 0.0;
        }
        double dir = Math.signum(delta);
        double chase = size * clamp(ease * (0.7 + 0.55 * rnd.nextDouble()), 0.15, 0.9);
        chase = Math.max(chase, Math.min(size, 0.35));
        double cap = limit * (0.65 + 0.35 * rnd.nextDouble());
        double want = Math.min(Math.min(chase, cap), size);
        double current = velocity * dir;
        current += (want - current) * 0.5;
        if (current < 0.0) {
            current = 0.0;
        }
        current += (rnd.nextDouble() - 0.5) * 0.12 * Math.min(1.0, size / 6.0);
        current = Math.min(Math.max(current, 0.0), size);
        return dir * current;
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
