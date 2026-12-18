package com.ericnorthwest.openinvoker;

import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.ModConfigSpec.Builder;
import net.neoforged.neoforge.common.ModConfigSpec.DoubleValue;

public final class InvokerConfig {
   public static final ModConfigSpec SPEC;
   public static final DoubleValue DAMAGE;
   public static final DoubleValue COOLDOWN;

   static {
      Builder b = new Builder();
      DAMAGE = b.comment("Spell damage multiplier. Minecraft damage points: 2 points = 1 heart.").defineInRange("damageMultiplier", 1.0, 0.1, 20.0);
      COOLDOWN = b.comment("Cooldown multiplier; practice mode ignores cooldowns.").defineInRange("cooldownMultiplier", 1.0, 0.1, 10.0);
      SPEC = b.build();
   }
}