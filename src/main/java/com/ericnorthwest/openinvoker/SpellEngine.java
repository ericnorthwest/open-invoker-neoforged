package com.ericnorthwest.openinvoker;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

public final class SpellEngine {
   private static final Map<ServerLevel, List<SpellEngine.Effect>> EFFECTS = new IdentityHashMap<>();
   private static final Map<ServerLevel, Map<BlockPos, Long>> METEOR_FIRE = new IdentityHashMap<>();

   public static boolean cast(ServerPlayer p, Spell spell) {
      return cast(p, spell, false);
   }

   public static boolean cast(ServerPlayer p, Spell spell, boolean alt) {
      ServerLevel level = p.serverLevel();
      InvokerState state = InvokerLogic.state(p);
      List<SpellEngine.Effect> effects = EFFECTS.computeIfAbsent(level, l -> new ArrayList<>());
      int needed = spell == Spell.CHAOS_METEOR && state.upgrade(1)
         ? 3
         : (spell == Spell.FORGE_SPIRIT ? Balance.spiritCount(state.upgrade(0)) : (spell == Spell.DEAFENING_BLAST ? Balance.blastCount(state.upgrade(2)) : 1));
      if (effects.stream().filter(a -> !a.closed && a.owner.equals(p.getUUID())).count() + needed > 64L) {
         return false;
      }

      Vec3 d = InvokerLogic.forward(p);
      switch (spell) {
         case COLD_SNAP:
            LivingEntity t1 = InvokerLogic.aimed(p, 28.0, false);
            if (t1 == null) {
               return false;
            }

            t1.getPersistentData().putLong("invoker_snap", level.getGameTime() + Progression.ticks(state.quas, 3.0, 5.8));
            t1.getPersistentData().putInt("invoker_snap_rank", state.quas);
            InvokerLogic.damage(p, t1, (float)Progression.rank(state.quas, 0.7, 2.0));
            break;
         case GHOST_WALK:
            state.ghost = 240;
            InvokerLogic.applyGhost(p);
            break;
         case ALACRITY:
            LivingEntity t2 = (LivingEntity)(p.isShiftKeyDown() ? InvokerLogic.aimed(p, 24.0, true) : p);
            if (t2 == null) {
               return false;
            }

            InvokerLogic.alacrity(t2, Progression.rank(state.exort, 10.0, 94.0) * 6.5 / 94.0 * 0.65F, Progression.rank(state.wex, 10.0, 94.0) * 0.7 / 94.0);
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, t2.getX(), t2.getY() + 1.0, t2.getZ(), 30, 0.5, 0.7, 0.5, 0.08);
            SpellEngine.Effect aura = new SpellEngine.Effect(p, 7, t2.position(), d);
            aura.attached = t2;
            effects.add(aura);
            break;
         case TORNADO:
            effects.add(new SpellEngine.Effect(p, 0, p.position().add(0.0, 0.1, 0.0).add(d.scale(1.2)), d));
            break;
         case CHAOS_METEOR:
            Vec3 point1 = InvokerLogic.point(p, 32.0);
            if (point1 == null) {
               return false;
            }

            effects.add(new SpellEngine.Effect(p, 1, point1, d));
            if (state.upgrade(1)) {
               for (int sign : new int[]{-1, 1}) {
                  Vec3 side = new Vec3(d.z, 0.0, -d.x).scale(sign * 3);
                  Vec3 landing = ground(level, point1.add(side), p);
                  if (landing == null) {
                     landing = point1.add(side);
                  }

                  if (level.isLoaded(BlockPos.containing(landing))) {
                     effects.add(new SpellEngine.Effect(p, 1, landing, d.yRot((float)CombatRules.meteorSideAngle(sign))));
                  }
               }
            }
            break;
         case EMP:
            Vec3 point2 = InvokerLogic.point(p, 32.0);
            if (point2 == null) {
               return false;
            }

            effects.add(new SpellEngine.Effect(p, 2, point2.add(0.0, 1.0, 0.0), d));
            break;
         case SUN_STRIKE:
            if (state.upgrade(3) && !alt) {
               List<Vec3> strikes = cataclysmPoints(p);
               if (strikes.isEmpty()) {
                  return false;
               }

               SpellEngine.Effect cat = new SpellEngine.Effect(p, 8, p.position(), d);
               cat.strikes = strikes;
               cat.createMarkers();
               effects.add(cat);
            } else {
               Vec3 point3 = InvokerLogic.point(p, 64.0);
               if (point3 == null) {
                  return false;
               }

               effects.add(new SpellEngine.Effect(p, 3, point3, d));
            }
            break;
         case ICE_WALL:
            Vec3 point4 = ground(level, p.position().add(d.scale(3.0)), p);
            if (point4 == null) {
               return false;
            }

            effects.add(new SpellEngine.Effect(p, 4, point4, d));
            break;
         case DEAFENING_BLAST:
            int count1 = Balance.blastCount(state.upgrade(2));
            Set<UUID> sharedHits = new HashSet<>();

            for (int i = 0; i < count1; i++) {
               Vec3 dir = d.yRot((float)CombatRules.blastAngle(i, count1));
               SpellEngine.Effect wave = new SpellEngine.Effect(p, 5, p.position().add(0.0, 1.0, 0.0).add(dir.scale(0.6)), dir);
               wave.hit = sharedHits;
               effects.add(wave);
            }
            break;
         case FORGE_SPIRIT:
            int count2 = Balance.spiritCount(state.upgrade(0));
            List<Blaze> pending = new ArrayList<>();

            for (int i = 0; i < count2; i++) {
               Blaze spirit = (Blaze)((EntityType<Blaze>)EntityType.BLAZE).create(level);
               if (spirit == null) {
                  return false;
               }

               Vec3 side = new Vec3(d.z, 0.0, -d.x).scale((i - (count2 - 1) / 2.0) * 1.8);
               Vec3 point5 = p.position().add(d.scale(2.0)).add(side);
               spirit.setPos(point5);
               if (!level.isLoaded(BlockPos.containing(point5)) || !level.noCollision(spirit)) {
                  return false;
               }

               pending.add(spirit);
            }

            for (SpellEngine.Effect old : effects) {
               if (old.kind == 6 && old.owner.equals(p.getUUID())) {
                  old.close();
               }
            }

            for (int i = 0; i < pending.size(); i++) {
               Blaze spirit = pending.get(i);
               spirit.setNoAi(true);
               spirit.setPersistenceRequired();
               spirit.setCustomName(Component.literal("Forge Spirit"));
               spirit.getPersistentData().putUUID("invoker_owner", p.getUUID());
               spirit.getPersistentData().putLong("invoker_spirit_expiry", level.getGameTime() + Progression.ticks(state.quas, 24.0, 66.0));
               if (spirit.getAttribute(Attributes.MAX_HEALTH) != null) {
                  spirit.getAttribute(Attributes.MAX_HEALTH).setBaseValue(Progression.rank(state.quas, 12.0, 40.0));
               }

               spirit.setHealth(spirit.getMaxHealth());
               if (spirit.getAttribute(Attributes.ARMOR) != null) {
                  spirit.getAttribute(Attributes.ARMOR).setBaseValue(state.exort - 1);
               }
               level.addFreshEntity(spirit);
               SpellEngine.Effect effect = new SpellEngine.Effect(p, 6, spirit.position(), d);
               effect.spirit = spirit;
               effect.slot = i - (count2 - 1) / 2.0;
               effects.add(effect);
            }
      }

      InvokerSounds.play(level, p.position(), spell.name().toLowerCase(Locale.ROOT));
      return true;
   }

   public static List<Vec3> cataclysmPoints(ServerPlayer p) {
      List<Vec3> points = new ArrayList<>();
      Vec3 right = new Vec3(InvokerLogic.forward(p).z, 0.0, -InvokerLogic.forward(p).x);

      for (LivingEntity target : InvokerLogic.targets(p, p.position(), 14.0)) {
         if (target instanceof Mob) {
            for (int sign : new int[]{-1, 1}) {
               Vec3 at = target.position().add(right.scale(sign * 1.5));
               Vec3 floor = ground(p.serverLevel(), at, p);
               points.add(floor == null ? at : floor);
            }
         }
      }

      return points;
   }

   public static Vec3 ground(ServerLevel level, Vec3 at, Entity source) {
      Vec3 from = at.add(0.0, 2.0, 0.0);
      Vec3 to = at.add(0.0, -5.0, 0.0);
      if (!level.isLoaded(BlockPos.containing(at))) {
         return null;
      }

      HitResult hit = level.clip(new ClipContext(from, to, Block.COLLIDER, Fluid.NONE, source));
      return hit.getType() == Type.MISS ? null : hit.getLocation().add(0.0, 0.08, 0.0);
   }

   @SubscribeEvent
   public static void tick(LevelTickEvent.Post e) {
      if (e.getLevel() instanceof ServerLevel level) {
         Map<BlockPos, Long> fire = METEOR_FIRE.get(level);
         if (fire != null) {
            fire.entrySet().removeIf(entry -> {
               if (entry.getValue() <= level.getGameTime() && level.isLoaded(entry.getKey())) {
                  if (level.getBlockState(entry.getKey()).getBlock() instanceof BaseFireBlock) {
                     level.removeBlock(entry.getKey(), false);
                  }

                  return true;
               } else {
                  return false;
               }
            });
            if (fire.isEmpty()) {
               METEOR_FIRE.remove(level);
            }
         }

         List<SpellEngine.Effect> list = EFFECTS.get(level);
         if (list != null) {
            Iterator<SpellEngine.Effect> it = list.iterator();

            while (it.hasNext()) {
               SpellEngine.Effect a = it.next();
               if (!a.tick()) {
                  a.close();
                  it.remove();
               }
            }

            if (list.isEmpty()) {
               EFFECTS.remove(level);
            }
         }
      }
   }

   public static void cancel(ServerPlayer p) {
      for (List<SpellEngine.Effect> list : EFFECTS.values()) {
         for (SpellEngine.Effect e : list) {
            if (e.owner.equals(p.getUUID())) {
               e.close();
            }
         }
      }
   }

   public static void clear() {
      for (List<SpellEngine.Effect> list : EFFECTS.values()) {
         for (SpellEngine.Effect e : list) {
            e.close();
         }
      }

      EFFECTS.clear();
      METEOR_FIRE.forEach((level, fire) -> fire.keySet().forEach(at -> {
         if (level.isLoaded(at) && level.getBlockState(at).getBlock() instanceof BaseFireBlock) {
            level.removeBlock(at, false);
         }
      }));
      METEOR_FIRE.clear();
   }

   public static int activeEffects() {
      return EFFECTS.values().stream().mapToInt(List::size).sum();
   }

   private static final class Effect {
      final ServerPlayer caster;
      final UUID owner;
      final ServerLevel level;
      final int kind;
      final Vec3 direction;
      final Vec3 origin;
      final int q;
      final int w;
      final int e;
      Vec3 pos;
      int age;
      boolean closed;
      ArcaneVisual visual;
      Blaze spirit;
      LivingEntity attached;
      Set<UUID> hit = new HashSet<>();
      double slot;
      List<Vec3> strikes = List.of();
      final List<ArcaneVisual> markers = new ArrayList<>();

      Effect(ServerPlayer p, int kind, Vec3 pos, Vec3 direction) {
         this.caster = p;
         this.owner = p.getUUID();
         this.level = p.serverLevel();
         this.kind = kind;
         this.pos = pos;
         this.origin = pos;
         this.direction = direction;
         InvokerState s = InvokerLogic.state(p);
         this.q = s.quas;
         this.w = s.wex;
         this.e = s.exort;
         if (kind == 1) {
            this.pos = this.origin.add(0.0, CombatRules.meteorHeight(0), 0.0);
         }

         if (kind != 6 && kind != 8) {
            this.visual = this.makeVisual(kind, this.pos);
         }
      }

      ArcaneVisual makeVisual(int type, Vec3 at) {
         ArcaneVisual v = (ArcaneVisual)((EntityType<ArcaneVisual>)OpenInvokerNeoforged.VISUAL.value()).create(this.level);
         if (v != null) {
            v.kind(type);
            v.setPos(at);
            v.setYRot((float)Math.toDegrees(Math.atan2(-this.direction.x, this.direction.z)));
            v.setOldPosAndRot();
            this.level.addFreshEntity(v);
         }

         return v;
      }

      void createMarkers() {
         for (int i = 0; i < Math.min(64, this.strikes.size()); i++) {
            ArcaneVisual v = this.makeVisual(3, this.strikes.get(i));
            if (v != null) {
               this.markers.add(v);
            }
         }
      }

      void close() {
         this.closed = true;
         if (this.visual != null) {
            this.visual.discard();
         }

         if (this.spirit != null) {
            this.spirit.discard();
         }

         for (ArcaneVisual v : this.markers) {
            v.discard();
         }
      }

      boolean tick() {
         if (this.closed) {
            return false;
         }

         ServerPlayer p = this.level.getServer().getPlayerList().getPlayer(this.owner);
         if (p == null && this.caster instanceof FakePlayer) {
            p = this.caster;
         }

         if (p != null && p.isAlive() && p.level() == this.level && InvokerLogic.state(p).active && this.level.isLoaded(BlockPos.containing(this.pos))) {
            this.age++;

            boolean alive = switch (this.kind) {
               case 0 -> this.tornado(p);
               case 1 -> this.meteor(p);
               case 2 -> this.emp(p);
               case 3 -> this.sun(p);
               case 4 -> this.wall(p);
               case 5 -> this.blast(p);
               case 6 -> this.spirit(p);
               case 7 -> this.aura();
               case 8 -> this.cataclysm(p);
               case 9 -> this.radialBlast(p);
               default -> false;
            };
            if (this.visual != null) {
               this.visual.setPos(this.pos);
            }

            return alive;
         } else {
            return false;
         }
      }

      boolean clearPath(ServerPlayer p, Vec3 from, Vec3 to) {
         return this.level.clip(new ClipContext(from, to, Block.COLLIDER, Fluid.NONE, p)).getType() == Type.MISS;
      }

      boolean aura() {
         if (this.attached != null && this.attached.isAlive() && this.attached.level() == this.level) {
            this.pos = this.attached.position().add(0.0, this.attached.getBbHeight() + 0.45, 0.0);
            return this.age < 160;
         } else {
            return false;
         }
      }

      boolean tornado(ServerPlayer p) {
         Vec3 next = this.pos.add(this.direction.scale(0.65));
         if (!this.clearPath(p, this.pos.add(0.0, 0.7, 0.0), next.add(0.0, 0.7, 0.0))) {
            return false;
         }

         this.pos = next;

         for (LivingEntity t : InvokerLogic.spellTargets(p, this.pos.add(0.0, 1.0, 0.0), 2.4)) {
            if (this.hit.add(t.getUUID())) {
               InvokerLogic.lift(p, t, Progression.ticks(this.q, 1.2, 2.6), (float)Progression.rank(this.w, 95.0, 410.0) * 5.0F / 410.0F);
            }
         }

         return this.age < Math.round(Progression.rank(this.w, 1500.0, 3600.0) * 72.0 / 3600.0);
      }

      boolean meteor(ServerPlayer p) {
         float damage = (float)Progression.rank(this.e, 55.0, 195.0) * 7.0F / 195.0F;
         if (this.age <= 26) {
            this.pos = this.origin.add(0.0, CombatRules.meteorHeight(this.age), 0.0);
            if (this.age == 26) {
               this.igniteGround();
               InvokerLogic.sound(this.level, this.pos, SoundEvents.GENERIC_EXPLODE.value(), 1.3F, 0.6F);
               this.level.sendParticles(ParticleTypes.LAVA, this.pos.x, this.pos.y - 1.0, this.pos.z, 16, 0.8, 0.1, 0.8, 0.0);

               for (LivingEntity t : InvokerLogic.spellTargets(p, this.pos, 2.8)) {
                  t.igniteForTicks(100);
                  InvokerLogic.damage(p, t, damage);
               }
            }

            return true;
         } else {
            Vec3 next = this.pos.add(this.direction.scale(0.16666666666666666));
            Vec3 ground = SpellEngine.ground(this.level, next.add(0.0, -1.0, 0.0), p);
            if (ground == null) {
               return false;
            }

            next = new Vec3(next.x, ground.y + 1.0, next.z);
            if (!(next.y - this.pos.y > 1.5) && this.clearPath(p, this.pos, next)) {
               this.pos = next;
               if ((this.age - 26) % 10 == 0) {
                  for (LivingEntity t : InvokerLogic.spellTargets(p, this.pos, 2.8)) {
                     t.igniteForTicks(100);
                     InvokerLogic.damage(p, t, damage);
                  }
               }

               if (this.age % 4 == 0) {
                  this.igniteGround();
               }

               if (this.age % 3 == 0) {
                  this.level.sendParticles(ParticleTypes.FLAME, this.pos.x, this.pos.y - 0.7, this.pos.z, 7, 0.7, 0.15, 0.7, 0.02);
               }

               return this.age < 26L + Math.round(Progression.rank(this.w, 465.0, 1575.0) * 130.0 / 1575.0);
            } else {
               return false;
            }
         }
      }

      void igniteGround() {
         BlockPos at = BlockPos.containing(this.pos.x, this.pos.y - 1.0, this.pos.z);

         for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
               BlockPos f = at.offset(x, 0, z);
               if (this.level.isEmptyBlock(f)
                  && BaseFireBlock.canBePlacedAt(this.level, f, Direction.UP)
                  && this.level.setBlockAndUpdate(f, BaseFireBlock.getState(this.level, f))) {
                  SpellEngine.METEOR_FIRE.computeIfAbsent(this.level, l -> new HashMap<>()).put(f.immutable(), this.level.getGameTime() + 20L);
               }
            }
         }
      }

      boolean emp(ServerPlayer p) {
         if (this.age < 58) {
            return true;
         }

         for (LivingEntity t : InvokerLogic.spellTargets(p, this.pos, 9.0)) {
            InvokerLogic.damage(p, t, (float)Progression.rank(this.w, 100.0, 625.0) * 7.0F / 625.0F);
         }

         this.level.sendParticles(ParticleTypes.ELECTRIC_SPARK, this.pos.x, this.pos.y, this.pos.z, 160, 4.5, 2.0, 4.5, 0.3);
         InvokerLogic.sound(this.level, this.pos, SoundEvents.LIGHTNING_BOLT_THUNDER, 1.0F, 0.9F);
         return false;
      }

      boolean sun(ServerPlayer p) {
         if (this.age == 34) {
            for (LivingEntity t : InvokerLogic.spellTargets(p, this.pos, 2.6)) {
               InvokerLogic.damage(p, t, (float)Progression.rank(this.e, 175.0, 525.0) * 16.0F / 525.0F);
            }

            InvokerLogic.sound(this.level, this.pos, SoundEvents.BEACON_ACTIVATE, 1.1F, 1.5F);

            for (int y = 0; y < 18; y++) {
               this.level.sendParticles(ParticleTypes.END_ROD, this.pos.x, this.pos.y + y, this.pos.z, 3, 0.3, 0.3, 0.3, 0.01);
            }
         }

         return this.age < 60;
      }

      boolean cataclysm(ServerPlayer p) {
         if (this.age < 34 && this.strikes.size() > 64 && this.age % 4 == 0) {
            for (int j = 0; j < Math.min(32, this.strikes.size() - 64); j++) {
               Vec3 at = this.strikes.get(64 + (this.age / 4 * 32 + j) % (this.strikes.size() - 64));
               this.level.sendParticles(ParticleTypes.FLAME, at.x, at.y + 0.1, at.z, 3, 0.4, 0.0, 0.4, 0.0);
            }
         }

         if (this.age == 34) {
            for (Vec3 at : this.strikes) {
               if (this.level.isLoaded(BlockPos.containing(at))) {
                  for (LivingEntity t : InvokerLogic.spellTargets(p, at, 2.6)) {
                     InvokerLogic.damage(p, t, (float)Progression.rank(this.e, 175.0, 525.0) * 16.0F / 525.0F);
                  }
               }
            }

            InvokerLogic.sound(this.level, p.position(), SoundEvents.BEACON_ACTIVATE, 1.5F, 1.1F);
         }

         return this.age < 60;
      }

      boolean wall(ServerPlayer p) {
         if (this.age % 10 == 0) {
            Vec3 right = new Vec3(this.direction.z, 0.0, -this.direction.x);

            for (LivingEntity t : InvokerLogic.spellTargets(p, this.pos, 9.0)) {
               Vec3 delta = t.position().subtract(this.pos);
               double along = delta.dot(right);
               double across = delta.dot(this.direction);
               boolean dragon = t instanceof EnderDragon;
               if (Math.abs(along) < 8 + (dragon ? 4 : 0) && Math.abs(across) < (dragon ? 4 : 1) && Math.abs(delta.y) < (dragon ? 6 : 2)) {
                  t.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 25, Math.min(5, (this.q + 1) / 2)));
                  InvokerLogic.damage(p, t, (float)Progression.rank(this.e, 30.0, 72.0) * 2.0F / 72.0F);
               }
            }
         }

         return this.age < Progression.ticks(this.q, 3.0, 10.0);
      }

      boolean blast(ServerPlayer p) {
         Vec3 next = this.pos.add(this.direction.scale(0.55));
         if (!this.clearPath(p, this.pos, next)) {
            return false;
         }

         this.pos = next;
         double radius = 2.1 + Math.min(1.0, this.age * 0.025);

         for (LivingEntity t : InvokerLogic.spellTargets(p, this.pos, radius)) {
            if (this.hit.add(t.getUUID())) {
               this.blastHit(p, t, this.direction);
            }
         }

         return this.age < 50;
      }

      void blastHit(ServerPlayer p, LivingEntity t, Vec3 dir) {
         InvokerLogic.damage(p, t, (float)Progression.rank(this.e, 40.0, 320.0) * 6.0F / 320.0F);
         t.getPersistentData().putLong("invoker_disarm", this.level.getGameTime() + 40L);
         t.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 40, 10));
         if (!(t instanceof EnderDragon)) {
            t.getPersistentData().putLong("invoker_push", this.level.getGameTime() + Progression.ticks(this.q, 0.25, 1.5));
            t.getPersistentData().putDouble("invoker_push_x", dir.x / 6.0);
            t.getPersistentData().putDouble("invoker_push_z", dir.z / 6.0);
            t.hurtMarked = true;
         }
      }

      boolean radialBlast(ServerPlayer p) {
         double radius = this.age * 0.55;

         for (LivingEntity t : InvokerLogic.spellTargets(p, this.origin, radius + 1.6)) {
            if (!this.hit.contains(t.getUUID())) {
               AABB box = t.getBoundingBox();
               boolean dragon = t instanceof EnderDragon;
               if (!(box.minY > this.origin.y + (dragon ? 6.0 : 2.1)) && !(box.maxY < this.origin.y - 2.1)) {
                  Vec3 closest = new Vec3(
                     Math.max(box.minX, Math.min(this.origin.x, box.maxX)),
                     this.origin.y,
                     Math.max(box.minZ, Math.min(this.origin.z, box.maxZ))
                  );
                  double near = closest.distanceTo(this.origin);
                  if (!(near > radius + 1.6) && !(near < radius - 2.2)) {
                     Vec3 dir = t.position().subtract(this.origin).multiply(1.0, 0.0, 1.0).normalize();
                     if (dir.lengthSqr() < 0.001) {
                        dir = this.direction;
                     }

                     if (this.clearPath(p, this.origin, new Vec3(t.getX(), this.origin.y, t.getZ()))) {
                        this.hit.add(t.getUUID());
                        this.blastHit(p, t, dir);
                     }
                  }
               }
            }
         }

         return this.age < 50;
      }

      boolean spirit(ServerPlayer p) {
         if (this.spirit != null && this.spirit.isAlive()) {
            this.pos = this.spirit.position();
            if (InvokerLogic.controlled(this.spirit)) {
               return true;
            }

            Vec3 follow = p.position()
               .add(this.direction.scale(-4.0))
               .add(new Vec3(this.direction.z, 0.0, -this.direction.x).scale(this.slot * 2.0))
               .add(0.0, 1.0, 0.0);
            if (this.spirit.distanceToSqr(p) > 576.0) {
               if (this.level.noCollision(this.spirit, this.spirit.getBoundingBox().move(follow.subtract(this.pos)))) {
                  this.spirit.teleportTo(follow.x, follow.y, follow.z);
               }
            } else if (this.pos.distanceToSqr(follow) > 36.0) {
               Vec3 move = follow.subtract(this.pos).normalize().scale(0.18);
               this.spirit.setDeltaMovement(move);
               this.spirit.move(MoverType.SELF, move);
            }

            this.spirit.setDeltaMovement(Vec3.ZERO);
            if (this.age % 22 == 0) {
               LivingEntity target = p.getLastHurtMob();
               double range = Progression.rank(this.q, 305.0, 690.0) * 20.0 / 690.0;
               if (target == null || !InvokerLogic.valid(p, target) || target.distanceToSqr(this.spirit) > range * range || !this.spirit.hasLineOfSight(target)) {
                  target = InvokerLogic.spellTargets(p, this.pos, range)
                     .stream()
                     .filter(t -> (t instanceof Enemy || t instanceof EnderDragon) && this.spirit.hasLineOfSight(t))
                     .min(Comparator.comparingDouble(t -> t.distanceToSqr(this.spirit)))
                     .orElse(null);
               }

               if (target != null) {
                  this.spirit.getLookControl().setLookAt(target, 30.0F, 30.0F);
                  Vec3 start = this.pos.add(0.0, 1.0, 0.0);
                  Vec3 end = target.getBoundingBox().getCenter();

                  for (int i = 0; i < 15; i++) {
                     Vec3 at = start.lerp(end, i / 14.0);
                     this.level.sendParticles(ParticleTypes.FLAME, at.x, at.y, at.z, 1, 0.0, 0.0, 0.0, 0.0);
                  }

                  InvokerLogic.damage(p, target, (float)Progression.rank(this.e, 20.0, 90.0) * 4.0F / 90.0F * 0.6666667F);
                  InvokerLogic.armor(target);
                  InvokerLogic.sound(this.level, this.pos, SoundEvents.BLAZE_SHOOT, 0.4F, 1.4F);
               }
            }

            return this.age < Progression.ticks(this.q, 24.0, 66.0);
         } else {
            return false;
         }
      }
   }
}