package com.ericnorthwest.openinvoker;

import net.minecraft.nbt.CompoundTag;

public final class InvokerState {
   public boolean active;
   public boolean practice;
   public boolean walletInitialized = true;
   public int attackCooldown;
   public int attackWindup;
   public int attackCadence = 6;
   public int[] orbs = new int[]{0, 0, 0};
   public int first = -1;
   public int second = -1;
   public int invokeCooldown;
   public int ghost;
   public int castTicks;
   public int[] cooldowns = new int[10];
   public int xp;
   public int quas = 1;
   public int wex = 1;
   public int exort = 1;
   public int upgrades;
   public int hexCooldown;
   public int refresherCooldown;
   public long requestTick = -1L;
   public int requests;

   public boolean upgrade(int id) {
      return id >= 0 && id < 4 && (this.upgrades & 1 << id) != 0;
   }

   public boolean learn(int orb) {
      if (orb == 0 && this.quas < 8) {
         this.quas++;
         return true;
      } else if (orb == 1 && this.wex < 8) {
         this.wex++;
         return true;
      } else if (orb == 2 && this.exort < 8) {
         this.exort++;
         return true;
      } else {
         return false;
      }
   }

   public void addOrb(int orb) {
      if (orb >= 0 && orb <= 2) {
         this.orbs[0] = this.orbs[1];
         this.orbs[1] = this.orbs[2];
         this.orbs[2] = orb;
      }
   }

   public void invoke() {
      Spell spell = Spell.recipe(this.orbs);
      if (spell != null) {
         int id = spell.ordinal();
         if (this.first != id) {
            this.second = this.first;
            this.first = id;
         }

         this.invokeCooldown = 0;
      }
   }

   public void tick() {
      this.attackCooldown = Math.max(0, this.attackCooldown - 1);
      this.hexCooldown = Math.max(0, this.hexCooldown - 1);
      this.refresherCooldown = Math.max(0, this.refresherCooldown - 1);
      this.invokeCooldown = 0;
      if (this.castTicks > 0) {
         this.castTicks--;
      }

      if (this.ghost > 0) {
         this.ghost--;
      }

      for (int i = 0; i < 10; i++) {
         this.cooldowns[i] = Math.max(0, this.cooldowns[i] - 1);
      }
   }

   public CompoundTag save() {
      CompoundTag n = new CompoundTag();
      n.putBoolean("active", this.active);
      n.putBoolean("practice", this.practice);
      n.putIntArray("orbs", this.orbs);
      n.putInt("first", this.first);
      n.putInt("second", this.second);
      n.putIntArray("cooldowns", this.cooldowns);
      n.putInt("invokeCooldown", this.invokeCooldown);
      n.putBoolean("walletV1", this.walletInitialized);
      n.putInt("xp", this.xp);
      n.putInt("quas", this.quas);
      n.putInt("wex", this.wex);
      n.putInt("exort", this.exort);
      n.putInt("upgrades", this.upgrades);
      n.putInt("hexCooldown", this.hexCooldown);
      n.putInt("refresherCooldown", this.refresherCooldown);
      return n;
   }

   public static InvokerState load(CompoundTag n) {
      InvokerState s = new InvokerState();
      if (n.isEmpty()) {
         return s;
      }

      s.active = n.getBoolean("active");
      s.practice = n.getBoolean("practice");
      s.walletInitialized = n.getBoolean("walletV1");
      s.xp = Math.max(0, n.getInt("xp"));
      s.quas = Progression.clampOrb(n.getInt("quas"));
      s.wex = Progression.clampOrb(n.getInt("wex"));
      s.exort = Progression.clampOrb(n.getInt("exort"));
      s.upgrades = n.getInt("upgrades") & 15;
      s.hexCooldown = Math.max(0, Math.min(400, n.getInt("hexCooldown")));
      s.refresherCooldown = Math.max(0, Math.min(2400, n.getInt("refresherCooldown")));
      s.invokeCooldown = 0;
      int[] o = n.getIntArray("orbs");
      if (Spell.recipe(o) != null) {
         s.orbs = o;
      }

      s.first = Spell.byId(n.getInt("first")) == null ? -1 : n.getInt("first");
      s.second = Spell.byId(n.getInt("second")) == null ? -1 : n.getInt("second");
      int[] cd = n.getIntArray("cooldowns");
      if (cd.length == 10) {
         for (int i = 0; i < 10; i++) {
            s.cooldowns[i] = Math.max(0, cd[i]);
         }
      }

      return s;
   }
}