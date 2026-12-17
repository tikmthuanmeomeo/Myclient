package dev.zenoware;

import java.util.HashMap;
import java.util.Map;
import java.util.function.IntPredicate;
import java.util.function.Predicate;
import net.minecraft.util.math.BlockPos;
public final class CrystalTimingTracker {
    private final Map<Integer, Long> longByInteger = new HashMap<Integer, Long>();
    private BlockPos blockPos;
    private long longValue;
    private long longValue2;
    private long longValue3;

    public void prune(long l, IntPredicate intPredicate, Predicate<BlockPos> filter) {
        this.longByInteger.entrySet().removeIf(arg -> l >= (Long)arg.getValue() || !intPredicate.test((Integer)arg.getKey()));
        if (this.blockPos != null && (l >= this.longValue || filter.test(this.blockPos))) {
            this.blockPos = null;
        }
    }

    public boolean canBreak(long l2, int i) {
        return l2 >= this.longValue2 && !this.longByInteger.containsKey(i);
    }

    public boolean canPlace(long l3) {
        return l3 >= this.longValue3 && this.blockPos == null && this.longByInteger.isEmpty();
    }

    public boolean hasPendingBreak() {
        return !this.longByInteger.isEmpty();
    }

    public boolean hasPendingPlace() {
        return this.blockPos != null;
    }

    public void recordBreak(long l4, int i2, int i3) {
        this.recordBreakWithDelay(l4, i2, i3, 10);
    }

    public void recordPlace(long l5, BlockPos pos, int i4, boolean flag) {
        this.recordPlaceWithTimeout(l5, pos, i4, flag, 10);
    }

    public void recordBreakWithDelay(long l6, int i5, int i6, int i7) {
        this.longValue2 = l6 + (long)Math.max(1, i6);
        this.longByInteger.put(i5, l6 + (long)Math.clamp((long)i7, 2, 40));
    }

    public void recordPlaceWithTimeout(long l7, BlockPos pos2, int i8, boolean flag2, int i9) {
        this.longValue3 = l7 + (long)Math.max(1, i8);
        if (flag2) {
            this.blockPos = pos2.toImmutable();
            this.longValue = l7 + (long)Math.clamp((long)i9, 2, 40);
        }
    }

    public void delayPlace(long l8, int i10) {
        this.longValue3 = l8 + (long)Math.max(1, i10);
    }

    public void reset() {
        this.longByInteger.clear();
        this.blockPos = null;
        this.longValue = 0L;
        this.longValue3 = 0L;
        this.longValue2 = 0L;
    }
}

