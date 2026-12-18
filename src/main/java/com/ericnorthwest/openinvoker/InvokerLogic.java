package com.ericnorthwest.openinvoker;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.boss.EnderDragonPart;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.entity.player.PlayerXpEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

public final class InvokerLogic {
   private static final Map<UUID, InvokerState> STATES = new HashMap<>();
   public static final String DATA = "invoker_state";
   public static final ResourceLocation ATTACK = OpenInvokerNeoforged.id("alacrity_damage");
   public static final ResourceLocation SPEED = OpenInvokerNeoforged.id("alacrity_speed");
   public static final ResourceLocation ARMOR = OpenInvokerNeoforged.id("spirit_armor");
   public static final ResourceLocation CONTROL = OpenInvokerNeoforged.id("invoker_control");
   private static final ResourceLocation ORB_DAMAGE = OpenInvokerNeoforged.id("orb_damage");
   private static final ResourceLocation ORB_SPEED = OpenInvokerNeoforged.id("orb_speed");
   private static final ResourceLocation ORB_ATTACK = OpenInvokerNeoforged.id("orb_attack");
   private static final ResourceLocation ORB_HEALTH = OpenInvokerNeoforged.id("orb_health");
   private static final ResourceLocation ORB_ARMOR = OpenInvokerNeoforged.id("orb_armor");
   private static final ResourceLocation GHOST_SPEED = OpenInvokerNeoforged.id("ghost_speed");

   public static InvokerState state(ServerPlayer p) {
      return STATES.computeIfAbsent(p.getUUID(), id -> {
         CompoundTag saved = p.getPersistentData().getCompound("invoker_state");
         InvokerState s = InvokerState.load(saved);
         if (saved.isEmpty() || !s.walletInitialized) {
            s.xp = vanillaXp(p);
            s.walletInitialized = true;
            p.getPersistentData().put("invoker_state", s.save());
         }

         return s;
      });
   }

   public static void persist(ServerPlayer p) {
      p.getPersistentData().put("invoker_state", state(p).save());
   }

   public static void sync(ServerPlayer p) {
      if (!(p instanceof FakePlayer)) {
         InvokerNetwork.sync(p);
      }
   }

   public static void message(ServerPlayer p, String text) {
      p.displayClientMessage(Component.literal(text), false);
   }

   public static void toggle(ServerPlayer p) {
      if (p.isAlive() && !p.isSpectator() && !controlled(p)) {
         InvokerState s = state(p);
         if (!s.active && p.getPersistentData().getBoolean("PrimalBeastActive")) {
            message(p, "Leave Primal Beast form first");
         } else {
            s.active = !s.active;
            s.ghost = 0;
            if (!s.active) {
               SpellEngine.cancel(p);
               InvokerAttack.cancel(p);
            }

            p.getPersistentData().put("invoker_state", s.save());
            sync(p);
            sound(p.serverLevel(), p.position(), SoundEvents.ENCHANTMENT_TABLE_USE, 1.0F, s.active ? 0.7F : 1.4F);
            message(p, s.active ? "Invoker" : "Invoker off");
         }
      }
   }

   public static void request(ServerPlayer p, int action) {
      request(p, action, false);
   }

   public static void request(ServerPlayer p, int action, boolean alt) {
      if (p.isAlive() && !p.isSpectator() && !controlled(p)) {
         InvokerState s = state(p);
         long tick = p.level().getGameTime();
         if (s.requestTick != tick) {
            s.requestTick = tick;
            s.requests = 0;
         }

         if (++s.requests <= 12) {
            if (action == 7) {
               InvokerAttack.begin(p);
            } else if (action == 6) {
               toggle(p);
            } else if (action >= 10 && action <= 12) {
               learnOrb(p, action - 10);
            } else if (action >= 20 && action <= 25) {
               purchase(p, action);
            } else if (s.active) {
               if (action >= 0 && action <= 2) {
                  s.addOrb(action);
                  sound(p.serverLevel(), p.position(), SoundEvents.AMETHYST_BLOCK_CHIME, 0.25F, 0.8F + action * 0.3F);
               } else if (action == 3) {
                  s.invoke();
                  InvokerSounds.play(p.serverLevel(), p.position(), "invoke");
               } else if (action == 4 || action == 5) {
                  cast(p, Spell.byId(action == 4 ? s.first : s.second), alt);
               }

               sync(p);
            }
         }
      }
   }

   public static boolean cast(ServerPlayer p, Spell spell) {
      return cast(p, spell, false);
   }

   public static boolean cast(ServerPlayer p, Spell spell, boolean alt) {
      InvokerState s = state(p);
      if (!s.active || !p.isAlive() || p.isSpectator()) {
         return false;
      }

      if (spell == null) {
         message(p, "Not invoked");
         return false;
      }

      if (controlled(p)) {
         message(p, "Disabled");
         return false;
      }

      if (s.cooldowns[spell.ordinal()] > 0 && !s.practice) {
         message(p, "Cooldown");
         return false;
      }

      if (!SpellEngine.cast(p, spell, alt)) {
         message(p, "No target");
         return false;
      }

      if (spell != Spell.GHOST_WALK) {
         s.ghost = 0;
      }

      s.cooldowns[spell.ordinal()] = s.practice ? 0 : Math.max(1, (int)(spell.cooldown * 1.5 * InvokerConfig.COOLDOWN.get()));
      s.castTicks = 10;
      p.swing(InteractionHand.MAIN_HAND, true);
      sync(p);
      return true;
   }

   public static boolean valid(ServerPlayer p, LivingEntity target) {
      if (target != p && target.isAlive() && !target.isSpectator() && !p.isAlliedTo(target)) {
         if (target instanceof Player other && (other.isCreative() || !p.server.isPvpAllowed() || !p.canHarmPlayer(other))) {
            return false;
         } else if (target instanceof TamableAnimal tame && p.getUUID().equals(tame.getOwnerUUID())) {
            return false;
         } else {
            CompoundTag n = target.getPersistentData();
            return !n.hasUUID("invoker_owner") || !p.getUUID().equals(n.getUUID("invoker_owner"));
         }
      } else {
         return false;
      }
   }

   public static List<LivingEntity> targets(ServerPlayer p, Vec3 center, double radius) {
      return p.serverLevel()
         .getEntities(
            EntityTypeTest.forClass(LivingEntity.class), new AABB(center, center).inflate(radius), t -> valid(p, t) && distanceToBoxSquared(center, t.getBoundingBox()) <= radius * radius
         );
   }

   public static List<LivingEntity> spellTargets(ServerPlayer p, Vec3 center, double radius) {
      List<LivingEntity> found = new ArrayList<>(targets(p, center, radius));
      AABB volume = new AABB(center, center).inflate(radius).expandTowards(0.0, 4.0, 0.0);

      for (EnderDragon dragon : p.serverLevel().getEntities(EntityTypeTest.forClass(EnderDragon.class), volume.inflate(16.0), d -> valid(p, d))) {
         if (!found.contains(dragon)) {
            for (EnderDragonPart part : dragon.getSubEntities()) {
               if (part.getBoundingBox().intersects(volume)) {
                  found.add(dragon);
                  break;
               }
            }
         }
      }

      return found;
   }

   public static double distanceToBoxSquared(Vec3 point, AABB box) {
      double dx = Math.max(box.minX - point.x, Math.max(0.0, point.x - box.maxX));
      double dy = Math.max(box.minY - point.y, Math.max(0.0, point.y - box.maxY));
      double dz = Math.max(box.minZ - point.z, Math.max(0.0, point.z - box.maxZ));
      return dx * dx + dy * dy + dz * dz;
   }

   public static LivingEntity aimed(ServerPlayer p, double reach, boolean ally) {
      Vec3 from = p.getEyePosition();
      Vec3 end = from.add(p.getLookAngle().scale(reach));
      HitResult wall = p.level().clip(new ClipContext(from, end, Block.COLLIDER, Fluid.NONE, p));
      double max = from.distanceToSqr(wall.getLocation());
      LivingEntity best = null;

      for (LivingEntity t : p.serverLevel()
         .getEntities(
            EntityTypeTest.forClass(LivingEntity.class), p.getBoundingBox().expandTowards(p.getLookAngle().scale(reach)).inflate(1.0), tx -> tx != p && tx.isAlive() && (ally || valid(p, tx))
         )) {
         Optional<Vec3> hit = t.getBoundingBox().inflate(0.25).clip(from, end);
         if (hit.isPresent() && from.distanceToSqr(hit.get()) < max) {
            max = from.distanceToSqr(hit.get());
            best = t;
         }
      }

      for (EnderDragon dragon : p.serverLevel().getEntities(EntityTypeTest.forClass(EnderDragon.class), new AABB(from, end).inflate(16.0), t -> valid(p, t))) {
         for (EnderDragonPart part : dragon.getSubEntities()) {
            Optional<Vec3> hit = part.getBoundingBox().inflate(0.25).clip(from, end);
            if (hit.isPresent() && from.distanceToSqr(hit.get()) < max) {
               max = from.distanceToSqr(hit.get());
               best = dragon;
            }
         }
      }

      return best;
   }

   public static Vec3 point(ServerPlayer p, double reach) {
      HitResult hit = p.level().clip(new ClipContext(p.getEyePosition(), p.getEyePosition().add(p.getLookAngle().scale(reach)), Block.COLLIDER, Fluid.NONE, p));
      if (hit.getType() == Type.MISS) {
         return null;
      }

      Vec3 at = hit.getLocation().add(0.0, 0.1, 0.0);
      return p.serverLevel().isLoaded(BlockPos.containing(at)) ? at : null;
   }

   public static Vec3 forward(ServerPlayer p) {
      Vec3 d = p.getLookAngle().multiply(1.0, 0.0, 1.0);
      return d.lengthSqr() < 0.001 ? new Vec3(0.0, 0.0, 1.0) : d.normalize();
   }

   public static void sound(ServerLevel level, Vec3 pos, SoundEvent event, float volume, float pitch) {
      level.playSound(null, pos.x, pos.y, pos.z, event, SoundSource.PLAYERS, volume, pitch);
   }

   public static void damage(ServerPlayer p, LivingEntity t, float amount) {
      if (valid(p, t)) {
         Holder<net.minecraft.world.damagesource.DamageType> type = p.level()
            .registryAccess()
            .lookupOrThrow(Registries.DAMAGE_TYPE)
            .getOrThrow(ResourceKey.create(Registries.DAMAGE_TYPE, OpenInvokerNeoforged.id("arcane")));
         DamageSource source = new DamageSource(type, p, p);
         float scaled = Balance.spellDamage(amount, InvokerConfig.DAMAGE.get());
         if (t instanceof EnderDragon dragon) {
            dragon.hurt(dragon.head, source, scaled);
         } else {
            t.hurt(source, scaled);
         }
      }
   }

   public static boolean timed(LivingEntity t, String key) {
      return t.getPersistentData().getLong(key) > t.level().getGameTime();
   }

   public static boolean controlled(LivingEntity t) {
      return timed(t, "invoker_lift") || timed(t, "invoker_stun") || t.hasEffect(OpenInvokerNeoforged.HEX);
   }

   public static void modifier(LivingEntity t, Holder<Attribute> attribute, ResourceLocation id, String name, double amount, Operation op) {
      AttributeInstance a = t.getAttribute(attribute);
      if (a != null) {
         AttributeModifier old = a.getModifier(id);
         if (old != null && old.amount() == amount && old.operation() == op) {
            return;
         }

         a.removeModifier(id);
         if (amount != 0.0) {
            a.addTransientModifier(new AttributeModifier(id, amount, op));
         }
      }
   }

   private static void passives(ServerPlayer p, InvokerState s) {
      int q = 0;
      int w = 0;
      int e = 0;
      if (s.active && p.isAlive()) {
         for (int orb : s.orbs) {
            if (orb == 0) {
               q++;
            } else if (orb == 1) {
               w++;
            } else if (orb == 2) {
               e++;
            }
         }
      }

      boolean enabled = s.active && p.isAlive();
      modifier(p, Attributes.ATTACK_DAMAGE, ORB_DAMAGE, "Exort", e * s.exort * 0.1, Operation.ADD_VALUE);
      modifier(p, Attributes.MOVEMENT_SPEED, ORB_SPEED, "Wex movement", w * s.wex * 0.006, Operation.ADD_MULTIPLIED_TOTAL);
      modifier(p, Attributes.ATTACK_SPEED, ORB_ATTACK, "Wex attack", w * s.wex * 0.01, Operation.ADD_MULTIPLIED_TOTAL);
      modifier(p, Attributes.MAX_HEALTH, ORB_HEALTH, "Quas strength", enabled ? s.quas * 0.25 : 0.0, Operation.ADD_VALUE);
      modifier(p, Attributes.ARMOR, ORB_ARMOR, "Wex agility", enabled ? s.wex * 0.15 : 0.0, Operation.ADD_VALUE);
      if (p.getHealth() > p.getMaxHealth()) {
         p.setHealth(p.getMaxHealth());
      }

      if (enabled && p.tickCount % 20 == 0) {
         p.heal(q * s.quas * 0.04F + (s.ghost > 0 ? s.quas * 0.08F : 0.0F));
      }

      if (!enabled || s.ghost == 0) {
         modifier(p, Attributes.MOVEMENT_SPEED, GHOST_SPEED, "Ghost Walk", 0.0, Operation.ADD_MULTIPLIED_TOTAL);
      }
   }

   public static int vanillaXp(ServerPlayer p) {
      return Progression.xpAtLevel(p.experienceLevel) + Math.round(p.experienceProgress * p.getXpNeededForNextLevel());
   }

   public static int spendableXp(ServerPlayer p) {
      return state(p).xp;
   }

   public static boolean learnOrb(ServerPlayer p, int orb) {
      InvokerState s = state(p);
      if (p.isAlive() && !p.isSpectator() && !controlled(p) && orb >= 0 && orb <= 2) {
         int rank = orb == 0 ? s.quas : (orb == 1 ? s.wex : s.exort);
         if (rank >= 8) {
            return false;
         } else {
            int cost = Progression.orbCost(s.quas, s.wex, s.exort);
            if (s.xp >= cost && s.learn(orb)) {
               s.xp -= cost;
               persist(p);
               sync(p);
               return true;
            } else {
               return false;
            }
         }
      } else {
         return false;
      }
   }

   public static boolean purchase(ServerPlayer p, int action) {
      if (p.isAlive() && !p.isSpectator() && !controlled(p) && action >= 20 && action <= 25) {
         InvokerState s = state(p);
         boolean item = action < 22;
         int cost = item ? Progression.itemCost(action) : 55;
         if (s.xp >= cost && (item || !s.upgrade(action - 22)) && (!item || p.getInventory().getFreeSlot() >= 0)) {
            if (item) {
               ItemStack stack = new ItemStack(action == 20 ? OpenInvokerNeoforged.SCYTHE.value() : OpenInvokerNeoforged.REFRESHER.value());
               if (!p.getInventory().add(stack)) {
                  return false;
               }
            } else {
               s.upgrades |= 1 << action - 22;
            }

            s.xp -= cost;
            p.containerMenu.broadcastChanges();
            persist(p);
            sync(p);
            return true;
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   @SubscribeEvent(priority = EventPriority.LOWEST)
   public static void experience(PlayerXpEvent.XpChange e) {
      if (e.getAmount() > 0 && e.getEntity() instanceof ServerPlayer p) {
         InvokerState s = state(p);
         s.xp = Progression.addXp(s.xp, e.getAmount());
         persist(p);
         sync(p);
      }
   }

   private static void restoreItemCooldowns(ServerPlayer p) {
      InvokerState s = state(p);
      if (s.hexCooldown > 0) {
         p.getCooldowns().addCooldown(OpenInvokerNeoforged.SCYTHE.value(), s.hexCooldown);
      }

      if (s.refresherCooldown > 0) {
         p.getCooldowns().addCooldown(OpenInvokerNeoforged.REFRESHER.value(), s.refresherCooldown);
      }
   }

   @SubscribeEvent
   public static void respawn(PlayerEvent.PlayerRespawnEvent e) {
      if (e.getEntity() instanceof ServerPlayer p) {
         restoreItemCooldowns(p);
         sync(p);
      }
   }

   @SubscribeEvent
   public static void interactEntity(PlayerInteractEvent.EntityInteract e) {
      if (e.getEntity().hasEffect(OpenInvokerNeoforged.HEX)) {
         e.setCanceled(true);
         return;
      }

      if (e.getTarget() instanceof LivingEntity living && e.getItemStack().is(OpenInvokerNeoforged.SCYTHE.value())) {
         if (e.getEntity() instanceof ServerPlayer p) {
            InvokerItems.hex(p, living);
         }

         e.setCanceled(true);
         e.setCancellationResult(InteractionResult.SUCCESS);
      }
   }

   @SubscribeEvent
   public static void interactEntitySpecific(PlayerInteractEvent.EntityInteractSpecific e) {
      if (e.getEntity().hasEffect(OpenInvokerNeoforged.HEX)) {
         e.setCanceled(true);
         return;
      }

      if (e.getTarget() instanceof LivingEntity living && e.getItemStack().is(OpenInvokerNeoforged.SCYTHE.value())) {
         if (e.getEntity() instanceof ServerPlayer p) {
            InvokerItems.hex(p, living);
         }

         e.setCanceled(true);
         e.setCancellationResult(InteractionResult.SUCCESS);
      }
   }

   @SubscribeEvent
   public static void useItem(LivingEntityUseItemEvent.Start e) {
      if (e.getEntity().hasEffect(OpenInvokerNeoforged.HEX)) {
         e.setCanceled(true);
      }
   }

   @SubscribeEvent
   public static void breakBlock(BlockEvent.BreakEvent e) {
      if (e.getPlayer().hasEffect(OpenInvokerNeoforged.HEX)) {
         e.setCanceled(true);
      }
   }

   public static void alacrity(LivingEntity t) {
      alacrity(t, 6.5, 0.7);
   }

   public static void alacrity(LivingEntity t, double damage, double speed) {
      modifier(t, Attributes.ATTACK_DAMAGE, ATTACK, "Invoker Alacrity damage", damage, Operation.ADD_VALUE);
      modifier(t, Attributes.ATTACK_SPEED, SPEED, "Invoker Alacrity speed", speed, Operation.ADD_MULTIPLIED_TOTAL);
      t.getPersistentData().putLong("invoker_alacrity", t.level().getGameTime() + 160L);
   }

   public static void armor(LivingEntity t) {
      modifier(t, Attributes.ARMOR, ARMOR, "Invoker spirit armor", -4.0, Operation.ADD_VALUE);
      t.getPersistentData().putLong("invoker_armor", t.level().getGameTime() + 100L);
   }

   public static void lift(ServerPlayer p, LivingEntity t) {
      InvokerState s = state(p);
      lift(p, t, Progression.ticks(s.quas, 1.2, 2.6), (float)Progression.rank(s.wex, 1.2, 5.0));
   }

   public static void lift(ServerPlayer p, LivingEntity t, int duration, float damage) {
      if (t instanceof EnderDragon) {
         damage(p, t, damage);
      } else if (!(t.getBbHeight() > 6.0F) && !timed(t, "invoker_lift")) {
         CompoundTag n = t.getPersistentData();
         long now = t.level().getGameTime();
         n.putLong("invoker_lift", now + duration);
         n.putInt("invoker_lift_duration", duration);
         n.putFloat("invoker_lift_damage", damage);
         n.putDouble("invoker_baseY", t.getY());
         n.putDouble("invoker_x", t.getX());
         n.putDouble("invoker_z", t.getZ());
         n.putUUID("invoker_lifter", p.getUUID());
      }
   }

   public static void applyGhost(ServerPlayer p) {
      p.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 10, 0, false, false));

      for (Mob mob : p.serverLevel().getEntities(EntityTypeTest.forClass(Mob.class), p.getBoundingBox().inflate(32.0), m -> m.getTarget() == p)) {
         mob.setTarget(null);
      }

      InvokerState s = state(p);
      modifier(p, Attributes.MOVEMENT_SPEED, GHOST_SPEED, "Ghost Walk", Progression.rank(s.wex, -0.2, 0.15), Operation.ADD_MULTIPLIED_TOTAL);

      for (LivingEntity t : targets(p, p.position(), 4.0)) {
         t.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 15, Math.min(3, (s.quas - 1) / 2), false, true));
      }
   }

   @SubscribeEvent
   public static void playerTick(PlayerTickEvent.Post e) {
      if (e.getEntity() instanceof ServerPlayer p) {
         InvokerState s = state(p);
         s.tick();
         InvokerAttack.tick(p, s);
         passives(p, s);
         if (s.active && p.getPersistentData().getBoolean("PrimalBeastActive")) {
            s.active = false;
            s.ghost = 0;
            SpellEngine.cancel(p);
            sync(p);
         }

         if (p.isAlive() && !p.isSpectator()) {
            if (s.active && s.ghost > 0 && p.tickCount % 5 == 0) {
               applyGhost(p);
            }

            if (s.active && p.tickCount % 10 == 0) {
               sync(p);
            }

            if (p.tickCount % 40 == 0) {
               p.getPersistentData().put("invoker_state", s.save());
            }
         } else {
            if (s.active) {
               s.active = false;
               s.ghost = 0;
               SpellEngine.cancel(p);
               sync(p);
            }
         }
      }
   }

   @SubscribeEvent
   public static void entityTick(net.neoforged.neoforge.event.tick.EntityTickEvent.Post e) {
      if (e.getEntity() instanceof LivingEntity living) {
         livingTick(living);
      }
   }

   public static void livingTick(LivingEntity t) {
      if (!t.level().isClientSide) {
         CompoundTag n = t.getPersistentData();
         long now = t.level().getGameTime();
         boolean hex = t.hasEffect(OpenInvokerNeoforged.HEX);
         if (!n.isEmpty() || hex) {
            if (hex != n.getBoolean("invoker_hex_visible")) {
               if (hex) {
                  n.putBoolean("invoker_hex_visible", true);
               } else {
                  n.remove("invoker_hex_visible");
               }

               InvokerNetwork.hex(t, hex ? t.getEffect(OpenInvokerNeoforged.HEX).getDuration() : 0);
            }

            if (timed(t, "invoker_lift")) {
               int left = (int)(n.getLong("invoker_lift") - now);
               double rise = Math.min(4.2, (n.getInt("invoker_lift_duration") - left) * 0.33);
               Vec3 desired = new Vec3(n.getDouble("invoker_x"), n.getDouble("invoker_baseY") + rise, n.getDouble("invoker_z"));
               if (t.level().noCollision(t, t.getBoundingBox().move(desired.subtract(t.position())))) {
                  t.teleportTo(desired.x, desired.y, desired.z);
               }

               t.setDeltaMovement(Vec3.ZERO);
               t.hurtMarked = true;
               t.fallDistance = 0.0F;
            } else if (n.contains("invoker_lifter")) {
               UUID owner = n.getUUID("invoker_lifter");
               n.remove("invoker_lifter");
               n.remove("invoker_lift");
               t.fallDistance = 0.0F;
               n.putLong("invoker_fall_protect", now + 50L);
               ServerPlayer p = ((ServerLevel)t.level()).getServer().getPlayerList().getPlayer(owner);
               if (p != null && p.level() == t.level()) {
                  damage(p, t, n.getFloat("invoker_lift_damage"));
               }

               for (String key : new String[]{"invoker_lift_damage", "invoker_lift_duration", "invoker_baseY", "invoker_x", "invoker_z"}) {
                  n.remove(key);
               }
            }

            if (timed(t, "invoker_push") && !timed(t, "invoker_lift")) {
               t.move(MoverType.SELF, new Vec3(n.getDouble("invoker_push_x"), 0.0, n.getDouble("invoker_push_z")));
               t.setDeltaMovement(0.0, t.getDeltaMovement().y, 0.0);
               t.hurtMarked = true;
            }

            if (!timed(t, "invoker_lift") && !timed(t, "invoker_stun") && !timed(t, "invoker_push")) {
               AttributeInstance movement = t.getAttribute(Attributes.MOVEMENT_SPEED);
               if (movement != null) {
                  movement.removeModifier(CONTROL);
               }
            } else {
               modifier(t, Attributes.MOVEMENT_SPEED, CONTROL, "Invoker control", -1.0, Operation.ADD_MULTIPLIED_TOTAL);
            }

            if (timed(t, "invoker_stun")) {
               t.setDeltaMovement(0.0, Math.min(0.0, t.getDeltaMovement().y), 0.0);
               t.hurtMarked = true;
            }

            if (t instanceof Mob mob) {
               if (t.hasEffect(OpenInvokerNeoforged.HEX)) {
                  if (!n.contains("invoker_hex_ai")) {
                     n.putBoolean("invoker_hex_ai", mob.isNoAi());
                  }

                  mob.setNoAi(true);
                  mob.setTarget(null);
                  mob.getNavigation().stop();
               } else if (n.contains("invoker_hex_ai")) {
                  mob.setNoAi(n.getBoolean("invoker_hex_ai"));
                  n.remove("invoker_hex_ai");
               }
            }

            cleanupModifier(t, n, "invoker_alacrity", now, Attributes.ATTACK_DAMAGE, ATTACK);
            if (!timed(t, "invoker_alacrity")) {
               AttributeInstance a = t.getAttribute(Attributes.ATTACK_SPEED);
               if (a != null) {
                  a.removeModifier(SPEED);
               }
            }

            cleanupModifier(t, n, "invoker_armor", now, Attributes.ARMOR, ARMOR);
            if (now % 20L == 0L) {
               for (String key : new String[]{"invoker_stun", "invoker_push", "invoker_disarm", "invoker_snap", "invoker_snap_next", "invoker_fall_protect"}) {
                  if (n.contains(key) && n.getLong(key) <= now) {
                     n.remove(key);
                  }
               }

               if (!n.contains("invoker_push")) {
                  n.remove("invoker_push_x");
                  n.remove("invoker_push_z");
               }

               if (!n.contains("invoker_snap")) {
                  n.remove("invoker_snap_rank");
               }
            }

            if (n.contains("invoker_spirit_expiry") && n.getLong("invoker_spirit_expiry") <= now) {
               t.discard();
            }
         }
      }
   }

   private static void cleanupModifier(LivingEntity t, CompoundTag n, String key, long now, Holder<Attribute> attr, ResourceLocation id) {
      if (n.contains(key) && n.getLong(key) <= now) {
         AttributeInstance a = t.getAttribute(attr);
         if (a != null) {
            a.removeModifier(id);
         }

         n.remove(key);
      }
   }

   @SubscribeEvent
   public static void incoming(LivingIncomingDamageEvent e) {
      LivingEntity t = e.getEntity();
      if (!t.level().isClientSide) {
         if (e.getSource().getEntity() instanceof Mob mob && timed(mob, "invoker_disarm")) {
            e.setCanceled(true);
         } else if (e.getSource().getEntity() instanceof LivingEntity attacker && attacker.hasEffect(OpenInvokerNeoforged.HEX)) {
            e.setCanceled(true);
         } else if (timed(t, "invoker_lift")) {
            e.setCanceled(true);
         } else {
            ResourceKey<net.minecraft.world.damagesource.DamageType> arcane = ResourceKey.create(Registries.DAMAGE_TYPE, OpenInvokerNeoforged.id("arcane"));
            if (!e.getSource().is(arcane)
               && e.getSource().getEntity() instanceof LivingEntity attacker
               && (controlled(attacker) || timed(attacker, "invoker_disarm"))) {
               e.setCanceled(true);
            }
         }
      }
   }

   @SubscribeEvent
   public static void attack(AttackEntityEvent e) {
      if (!controlled(e.getEntity()) && !timed(e.getEntity(), "invoker_disarm")) {
         if (e.getEntity() instanceof ServerPlayer p && state(p).active && p.getMainHandItem().isEmpty()) {
            e.setCanceled(true);
            InvokerAttack.begin(p);
         } else {
            if (e.getEntity() instanceof ServerPlayer p && state(p).ghost > 0) {
               state(p).ghost = 0;
               sync(p);
            }
         }
      } else {
         e.setCanceled(true);
      }
   }

   @SubscribeEvent
   public static void spiritDrops(LivingDropsEvent e) {
      if (e.getEntity() instanceof Blaze && e.getEntity().getPersistentData().hasUUID("invoker_owner")) {
         e.getDrops().removeIf(drop -> drop.getItem().is(Items.BLAZE_ROD));
      }
   }

   @SubscribeEvent
   public static void fall(LivingFallEvent e) {
      if (timed(e.getEntity(), "invoker_fall_protect") || timed(e.getEntity(), "invoker_lift")) {
         e.setCanceled(true);
      }
   }

   @SubscribeEvent
   public static void target(LivingChangeTargetEvent e) {
      if (e.getNewAboutToBeSetTarget() instanceof ServerPlayer p && state(p).ghost > 0) {
         e.setNewAboutToBeSetTarget(null);
      }
   }

   @SubscribeEvent
   public static void hurt(LivingIncomingDamageEvent e) {
      LivingEntity t = e.getEntity();
      if (!t.level().isClientSide && !(e.getAmount() <= 0.0F)) {
         if (timed(t, "invoker_snap") && !timed(t, "invoker_snap_next")) {
            CompoundTag n = t.getPersistentData();
            int q = Math.max(1, n.getInt("invoker_snap_rank"));
            n.putLong("invoker_snap_next", t.level().getGameTime() + Progression.ticks(q, 0.8, 0.59));
            n.putLong("invoker_stun", t.level().getGameTime() + 8L);
            ((ServerLevel)t.level()).sendParticles(ParticleTypes.SNOWFLAKE, t.getX(), t.getY() + 1.0, t.getZ(), 12, 0.3, 0.5, 0.3, 0.02);
            InvokerSounds.play((ServerLevel)t.level(), t.position(), "cold_snap_tick");
            e.setAmount(e.getAmount() + (float)Progression.rank(q, 0.65, 1.95) * 0.65F);
         }

         if (e.getSource().getEntity() instanceof ServerPlayer p && state(p).ghost > 0) {
            state(p).ghost = 0;
            sync(p);
         }
      }
   }

   @SubscribeEvent
   public static void login(PlayerEvent.PlayerLoggedInEvent e) {
      if (e.getEntity() instanceof ServerPlayer p) {
         restoreItemCooldowns(p);
         sync(p);
      }
   }

   @SubscribeEvent
   public static void tracking(PlayerEvent.StartTracking e) {
      if (e.getEntity() instanceof ServerPlayer observer) {
         if (e.getTarget() instanceof ServerPlayer p) {
            InvokerNetwork.syncTo(observer, p);
         }

         if (e.getTarget() instanceof LivingEntity t) {
            InvokerNetwork.hexTo(observer, t);
         }
      }
   }

   @SubscribeEvent
   public static void logout(PlayerEvent.PlayerLoggedOutEvent e) {
      if (e.getEntity() instanceof ServerPlayer p) {
         InvokerState s = state(p);
         s.ghost = 0;
         p.getPersistentData().put("invoker_state", s.save());
         SpellEngine.cancel(p);
         InvokerAttack.cancel(p);
         STATES.remove(p.getUUID());
      }
   }

   @SubscribeEvent
   public static void clonePlayer(PlayerEvent.Clone e) {
      if (e.getEntity() instanceof ServerPlayer p) {
         InvokerState s = STATES.remove(p.getUUID());
         if (s == null) {
            s = InvokerState.load(e.getOriginal().getPersistentData().getCompound("invoker_state"));
         }

         s.active = false;
         s.ghost = 0;
         p.getPersistentData().put("invoker_state", s.save());
      }
   }

   @SubscribeEvent
   public static void dimension(PlayerEvent.PlayerChangedDimensionEvent e) {
      if (e.getEntity() instanceof ServerPlayer p) {
         state(p).ghost = 0;
         SpellEngine.cancel(p);
         InvokerAttack.cancel(p);
         sync(p);
      }
   }

   @SubscribeEvent
   public static void stopped(ServerStoppedEvent e) {
      InvokerAttack.clear();
      STATES.clear();
      SpellEngine.clear();
   }

   public static void resetCooldowns(ServerPlayer p) {
      InvokerState s = state(p);
      Arrays.fill(s.cooldowns, 0);
      s.invokeCooldown = s.hexCooldown = s.refresherCooldown = s.attackCooldown = s.attackWindup = 0;
      p.getCooldowns().removeCooldown(OpenInvokerNeoforged.SCYTHE.value());
      p.getCooldowns().removeCooldown(OpenInvokerNeoforged.REFRESHER.value());
      persist(p);
      sync(p);
   }

   @SubscribeEvent
   public static void commands(RegisterCommandsEvent e) {
      e.getDispatcher()
         .register(
            (LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal("openinvoker")
                        .then(
                           Commands.literal("help")
                              .executes(
                                 c -> {
                                    ((CommandSourceStack)c.getSource())
                                       .sendSuccess(
                                          () -> Component.literal("/give @s openinvoker:essence | /invoker practice on|off | /invoker resetcooldowns"), false
                                       );
                                    return 1;
                                 }
                              )
                        ))
                     .then(((LiteralArgumentBuilder)Commands.literal("resetcooldowns").requires(s -> s.hasPermission(2))).executes(c -> {
                        resetCooldowns(((CommandSourceStack)c.getSource()).getPlayerOrException());
                        ((CommandSourceStack)c.getSource()).sendSuccess(() -> Component.literal("Cooldowns reset"), false);
                        return 1;
                     })))
                  .then(
                     ((LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal("practice").requires(s -> s.hasPermission(2)))
                           .then(Commands.literal("on").executes(c -> {
                              ServerPlayer p = ((CommandSourceStack)c.getSource()).getPlayerOrException();
                              InvokerState s = state(p);
                              s.practice = true;
                              Arrays.fill(s.cooldowns, 0);
                              sync(p);
                              return 1;
                           })))
                        .then(Commands.literal("off").executes(c -> {
                           ServerPlayer p = ((CommandSourceStack)c.getSource()).getPlayerOrException();
                           state(p).practice = false;
                           sync(p);
                           return 1;
                        }))
                  ))
               .then(((LiteralArgumentBuilder)Commands.literal("transform").requires(s -> s.hasPermission(2))).executes(c -> {
                  toggle(((CommandSourceStack)c.getSource()).getPlayerOrException());
                  return 1;
               }))
         );
   }
}