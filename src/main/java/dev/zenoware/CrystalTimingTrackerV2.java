package dev.zenoware;

import java.util.HashMap;
import java.util.Map;
import java.util.function.IntPredicate;
import java.util.function.Predicate;
import net.minecraft.util.math.BlockPos;

public final class CrystalTimingTrackerV2 {
   private final Map<Integer, Long> longByInteger = new HashMap<>();
   private BlockPos blockPos;
   private long longValue;
   private long longValue2;
   private long longValue3;

   public void prune(long var1, IntPredicate var3, Predicate<BlockPos> var4) {
      this.longByInteger.entrySet().removeIf(var3x -> var1 >= var3x.getValue() || !var3.test(var3x.getKey()));
      if (this.blockPos != null && (var1 >= this.longValue || var4.test(this.blockPos))) {
         this.blockPos = null;
      }
   }

   public boolean canBreak(long var1, int var3) {
      return var1 >= this.longValue2 && !this.longByInteger.containsKey(var3);
   }

   public boolean canPlace(long var1) {
      return var1 >= this.longValue3 && this.blockPos == null && this.longByInteger.isEmpty();
   }

   public boolean canPlaceSequential(long var1) {
      return var1 >= this.longValue3;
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

   public void clearPendingBreak(int var1) {
      this.longByInteger.remove(var1);
   }

   public void recordBreak(long var1, int var3, int var4) {
      this.recordBreakWithDelay(var1, var3, var4, 10);
   }

   public void recordPlace(long var1, BlockPos var3, int var4, boolean var5) {
      this.recordPlaceWithTimeout(var1, var3, var4, var5, 10);
   }

   public void recordBreakWithDelay(long var1, int var3, int var4, int var5) {
      this.longValue2 = var1 + Math.max(1, var4);
      this.longByInteger.put(var3, var1 + Math.clamp((long)var5, 2, 40));
   }

   public void recordBreakExact(long var1, int var3, int var4, int var5) {
      this.longValue2 = var1 + Math.max(0, var4);
      this.longByInteger.put(var3, var1 + Math.clamp((long)var5, 1, 40));
   }

   public void recordPlaceWithTimeout(long var1, BlockPos var3, int var4, boolean var5, int var6) {
      this.longValue3 = var1 + Math.max(1, var4);
      if (var5) {
         this.blockPos = var3.toImmutable();
         this.longValue = var1 + Math.clamp((long)var6, 2, 40);
      }
   }

   public void recordPlaceExact(long var1, BlockPos var3, int var4, boolean var5, int var6) {
      this.longValue3 = var1 + Math.max(0, var4);
      if (var5) {
         this.blockPos = var3.toImmutable();
         this.longValue = var1 + Math.clamp((long)var6, 1, 40);
      }
   }

   public void delayPlace(long var1, int var3) {
      this.longValue3 = var1 + Math.max(1, var3);
   }

   public void delayPlaceExact(long var1, int var3) {
      this.longValue3 = var1 + Math.max(0, var3);
   }

   public void reset() {
      this.longByInteger.clear();
      this.blockPos = null;
      this.longValue = 0L;
      this.longValue3 = 0L;
      this.longValue2 = 0L;
   }
}
