package com.ericnorthwest.openinvoker;

import java.util.Arrays;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.Item.Properties;
import net.minecraft.world.level.Level;

public final class InvokerItems extends Item {
   public static final int HEX_TICKS = 56;
   public static final int HEX_COOLDOWN = 400;
   public static final int REFRESHER_COOLDOWN = 2400;
   private final boolean refresher;

   public InvokerItems(boolean refresher) {
      super(new Properties().stacksTo(1).rarity(Rarity.EPIC));
      this.refresher = refresher;
   }

   public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
      ItemStack stack = player.getItemInHand(hand);
      if (level.isClientSide) {
         return InteractionResultHolder.success(stack);
      }

      if (player instanceof ServerPlayer p && p.isAlive() && !p.isSpectator() && !InvokerLogic.controlled(p)) {
         InvokerState s = InvokerLogic.state(p);
         if (this.refresher) {
            if (s.refresherCooldown > 0) {
               return InteractionResultHolder.fail(stack);
            }

            refresh(s);
            p.getCooldowns().addCooldown(this, 2400);
            InvokerSounds.play(p.serverLevel(), p.position(), "refresher");
         } else if (!hex(p, InvokerLogic.aimed(p, 20.0, false))) {
            return InteractionResultHolder.fail(stack);
         }

         s.ghost = 0;
         InvokerLogic.persist(p);
         InvokerLogic.sync(p);
         return InteractionResultHolder.success(stack);
      } else {
         return InteractionResultHolder.fail(stack);
      }
   }

   public static boolean hex(ServerPlayer p, LivingEntity target) {
      InvokerState s = InvokerLogic.state(p);
      if (!p.isAlive()
         || p.isSpectator()
         || InvokerLogic.controlled(p)
         || s.hexCooldown > 0
         || target == null
         || target.level() != p.level()
         || !InvokerLogic.valid(p, target)
         || target instanceof EnderDragon
         || target instanceof WitherBoss
         || InvokerLogic.distanceToBoxSquared(p.getEyePosition(), target.getBoundingBox()) > 400.0
         || !p.hasLineOfSight(target)) {
         return false;
      }

      if (!target.addEffect(new MobEffectInstance(OpenInvokerNeoforged.HEX, 56, 0, false, false))) {
         return false;
      }

      target.stopUsingItem();
      if (target instanceof Mob mob) {
         CompoundTag n = mob.getPersistentData();
         if (!n.contains("invoker_hex_ai")) {
            n.putBoolean("invoker_hex_ai", mob.isNoAi());
         }

         mob.setNoAi(true);
         mob.setTarget(null);
         mob.getNavigation().stop();
      }

      s.hexCooldown = 400;
      s.ghost = 0;
      p.getCooldowns().addCooldown(OpenInvokerNeoforged.SCYTHE.value(), 400);
      InvokerNetwork.hex(target, 56);
      InvokerSounds.play(p.serverLevel(), target.position(), "hex");
      InvokerLogic.persist(p);
      InvokerLogic.sync(p);
      return true;
   }

   public static void refresh(InvokerState s) {
      Arrays.fill(s.cooldowns, 0);
      s.invokeCooldown = 0;
      s.refresherCooldown = 2400;
   }
}