package com.ericnorthwest.openinvoker;

public final class CombatRules {
   private CombatRules() {
   }

   public static double meteorHeight(int tick) {
      return Math.max(1.0, 14.0 - Math.max(0, tick) * 0.5);
   }

   public static double meteorSideAngle(int side) {
      return Math.toRadians(side * 30);
   }

   public static double blastAngle(int index, int count) {
      return index * Math.PI * 2.0 / count;
   }
}