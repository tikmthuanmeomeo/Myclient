package dev.horizon.modules;

import java.util.ArrayDeque;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;

/** Holds back the movement packets of one entity and applies them, in order, after a delay. Main thread only. */
public final class BackTrack {
    private record Held(long time, Runnable apply) { }

    private static final ArrayDeque<Held> QUEUE = new ArrayDeque<>();
    private static Entity target;
    private static ClientWorld world;
    private static long delay;
    private static long lastUpdate;
    private static boolean replaying;

    static void update(Entity newTarget, long ms) {
        if (newTarget != target) {
            releaseAll();
            target = newTarget;
            world = MinecraftClient.getInstance().world;
        }
        delay = ms;
        lastUpdate = System.currentTimeMillis();
    }

    /** @return true when the packet was kept for later and must not be handled now. */
    public static boolean hold(Entity entity, Runnable apply) {
        if (replaying || target == null || entity != target || delay <= 0 && QUEUE.isEmpty()) return false;
        QUEUE.add(new Held(System.currentTimeMillis(), apply));
        return true;
    }

    /** Called every client tick. */
    public static void tick() {
        if (target == null) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world != world) {
            // packets of the old world must never reach the new one
            QUEUE.clear();
            target = null;
            return;
        }
        long now = System.currentTimeMillis();
        // the aura stopped updating, the target is gone, or it got far away: stop holding
        if (now - lastUpdate > 250 || target.isRemoved() || mc.player == null || mc.player.distanceTo(target) > 8.0f) {
            releaseAll();
            return;
        }
        while (!QUEUE.isEmpty() && now - QUEUE.peek().time() >= delay) replay(QUEUE.poll());
    }

    static void releaseAll() {
        boolean sameWorld = MinecraftClient.getInstance().world == world;
        while (!QUEUE.isEmpty()) {
            Held held = QUEUE.poll();
            if (sameWorld) replay(held);
        }
        target = null;
    }

    private static void replay(Held held) {
        replaying = true;
        try {
            held.apply().run();
        } finally {
            replaying = false;
        }
    }

    private BackTrack() { }
}
