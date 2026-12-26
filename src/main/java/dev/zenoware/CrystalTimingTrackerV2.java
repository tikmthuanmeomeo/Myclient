package dev.zenoware;

import java.util.HashMap;
import java.util.Map;
import java.util.function.IntPredicate;
import java.util.function.Predicate;
import net.minecraft.util.math.BlockPos;

public final class CrystalTimingTrackerV2 {
    private final Map<Integer, Long> longByInteger = new HashMap<Integer, Long>();
    private BlockPos blockPos;
    private long longValue;
    private long longValue2;
    private long longValue3;

    public void prune(long l, IntPredicate intPredicate, Predicate<BlockPos> predicate) {
        this.longByInteger.entrySet().removeIf(entry -> l >= (Long)entry.getValue() || !intPredicate.test((Integer)entry.getKey()));
        if (this.blockPos != null && (l >= this.longValue || predicate.test(this.blockPos))) {
            this.blockPos = null;
        }
    }

    public boolean canBreak(long l, int n) {
        return l >= this.longValue2 && !this.longByInteger.containsKey(n);
    }

    public boolean canPlace(long l) {
        return l >= this.longValue3 && this.blockPos == null && this.longByInteger.isEmpty();
    }

    public boolean canPlaceSequential(long l) {
        return l >= this.longValue3;
    }

    public boolean hasPendingBreak() {
        return !this.longByInteger.isEmpty();
    }

    public boolean hasPendingPlace() {
        return this.blockPos != null;
    }

    public BlockPos getPendingPlace() {
        return this.blockPos;
    }

    public void clearPendingPlace() {
        this.blockPos = null;
        this.longValue = 0L;
    }

    public void clearPendingBreak(int n) {
        this.longByInteger.remove(n);
    }

    public void recordBreak(long l, int n, int n2) {
        this.recordBreakWithDelay(l, n, n2, 10);
    }

    public void recordPlace(long l, BlockPos class_23382, int n, boolean bl) {
        this.recordPlaceWithTimeout(l, class_23382, n, bl, 10);
    }

    public void recordBreakWithDelay(long l, int n, int n2, int n3) {
        this.longValue2 = l + (long)Math.max(1, n2);
        this.longByInteger.put(n, l + (long)Math.clamp((long)n3, 2, 40));
    }

    public void recordBreakExact(long l, int n, int n2, int n3) {
        this.longValue2 = l + (long)Math.max(0, n2);
        this.longByInteger.put(n, l + (long)Math.clamp((long)n3, 1, 40));
    }

    public void recordPlaceWithTimeout(long l, BlockPos class_23382, int n, boolean bl, int n2) {
        this.longValue3 = l + (long)Math.max(1, n);
        if (bl) {
            this.blockPos = class_23382.toImmutable();
            this.longValue = l + (long)Math.clamp((long)n2, 2, 40);
        }
    }

    public void recordPlaceExact(long l, BlockPos class_23382, int n, boolean bl, int n2) {
        this.longValue3 = l + (long)Math.max(0, n);
        if (bl) {
            this.blockPos = class_23382.toImmutable();
            this.longValue = l + (long)Math.clamp((long)n2, 1, 40);
        }
    }

    public void delayPlace(long l, int n) {
        this.longValue3 = l + (long)Math.max(1, n);
    }

    public void delayPlaceExact(long l, int n) {
        this.longValue3 = l + (long)Math.max(0, n);
    }

    public void reset() {
        this.longByInteger.clear();
        this.blockPos = null;
        this.longValue = 0L;
        this.longValue3 = 0L;
        this.longValue2 = 0L;
    }
}

