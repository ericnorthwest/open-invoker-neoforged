package com.ericnorthwest.openinvoker;

public final class Balance {
   public static final float SPELL_FACTOR = 0.65F;
   public static final float SPIRIT_FACTOR = 0.6666667F;
   public static final int REFRESHER_TICKS = 2400;
   public static final int BLAST_DISARM_TICKS = 40;
   public static final int ATTACK_WINDUP = 3;
   public static final int ATTACK_INTERVAL = 12;
   public static final double ATTACK_RANGE = 10.0;
   public static final double ATTACK_SPEED = 1.26;

   private Balance() {
   }

   public static float spellDamage(float base, double config) {
      return base * 1.3F * 0.65F * (float)config;
   }

   public static int spiritCount(boolean talent) {
      return talent ? 2 : 1;
   }

   public static int blastCount(boolean talent) {
      return talent ? 8 : 1;
   }
}