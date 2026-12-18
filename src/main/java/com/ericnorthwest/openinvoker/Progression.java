package com.ericnorthwest.openinvoker;

public final class Progression {
   public static final int MAX_LEVEL = 60;
   public static final int MAX_ORB = 8;
   public static final int MAX_POINTS = 21;
   public static final int HEX_COST = 189;
   public static final int REFRESHER_COST = 441;
   public static final int UPGRADE_COST = 55;
   public static final int MAX_XP = 8670;
   public static final int ORB_BUDGET = 7820;

   private Progression() {
   }

   public static int xpAtLevel(int level) {
      int l = Math.max(0, Math.min(10000, level));
      if (l <= 16) {
         return l * l + 6 * l;
      } else {
         return l <= 31 ? (5 * l * l - 81 * l + 720) / 2 : (9 * l * l - 325 * l + 4440) / 2;
      }
   }

   public static int xpToNext(int level) {
      return xpAtLevel(level + 1) - xpAtLevel(level);
   }

   public static int level(int xp) {
      int l = 0;

      while (l < 60 && xp >= xpAtLevel(l + 1)) {
         l++;
      }

      return l;
   }

   public static int orbSpent(int learned) {
      int n = Math.max(0, Math.min(21, learned));
      return 7820 * n * n / 441;
   }

   public static int orbCost(int q, int w, int e) {
      int n = q + w + e - 3;
      return n >= 21 ? 0 : orbSpent(n + 1) - orbSpent(n);
   }

   public static int itemCost(int action) {
      return action == 20 ? 189 : 441;
   }

   public static int addXp(int current, int amount) {
      return (int)Math.min(2147483647L, Math.max(0L, current) + Math.max(0L, amount));
   }

   public static int clampOrb(int value) {
      return Math.max(1, Math.min(8, value));
   }

   public static double rank(int rank, double first, double last) {
      return first + (last - first) * (clampOrb(rank) - 1) / 7.0;
   }

   public static int ticks(int rank, double firstSeconds, double lastSeconds) {
      return (int)Math.round(rank(rank, firstSeconds, lastSeconds) * 20.0);
   }
}