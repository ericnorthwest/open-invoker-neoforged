package com.ericnorthwest.openinvoker;

public enum Spell {
   COLD_SNAP("Cold Snap", 3, 0, 0, 160),
   GHOST_WALK("Ghost Walk", 2, 1, 0, 240),
   ICE_WALL("Ice Wall", 2, 0, 1, 200),
   EMP("EMP", 0, 3, 0, 220),
   TORNADO("Tornado", 1, 2, 0, 180),
   ALACRITY("Alacrity", 0, 2, 1, 160),
   SUN_STRIKE("Sun Strike", 0, 0, 3, 200),
   FORGE_SPIRIT("Forge Spirit", 1, 0, 2, 300),
   CHAOS_METEOR("Chaos Meteor", 0, 1, 2, 260),
   DEAFENING_BLAST("Deafening Blast", 1, 1, 1, 220);

   public final String label;
   public final int q;
   public final int w;
   public final int e;
   public final int cooldown;

   Spell(String label, int q, int w, int e, int cooldown) {
      this.label = label;
      this.q = q;
      this.w = w;
      this.e = e;
      this.cooldown = cooldown;
   }

   public static Spell recipe(int[] orbs) {
      if (orbs.length != 3) {
         return null;
      }

      int[] count = new int[3];

      for (int orb : orbs) {
         if (orb < 0 || orb > 2) {
            return null;
         }

         count[orb]++;
      }

      for (Spell s : values()) {
         if (s.q == count[0] && s.w == count[1] && s.e == count[2]) {
            return s;
         }
      }

      return null;
   }

   public static Spell byId(int id) {
      return id >= 0 && id < values().length ? values()[id] : null;
   }
}