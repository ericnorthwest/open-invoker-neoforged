package com.ericnorthwest.openinvoker;

public record HudLayout(int size, int gap, int top) {
   public static HudLayout fit(int height) {
      int gap = Math.min(3, Math.max(1, height / 100));
      int size = Math.max(1, Math.min(20, (height - 32 - 9 * gap) / 10));
      return new HudLayout(size, gap, Math.max(0, (height - (10 * size + 9 * gap)) / 2));
   }

   public int bottom() {
      return this.top + 10 * this.size + 9 * this.gap;
   }
}