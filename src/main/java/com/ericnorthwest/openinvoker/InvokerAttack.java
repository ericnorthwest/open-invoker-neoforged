package com.ericnorthwest.openinvoker;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.EnderDragonPart;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

public final class InvokerAttack {
   private static final Map<ServerLevel, List<InvokerAttack.Bolt>> BOLTS = new IdentityHashMap<>();

   private static boolean canAttack(ServerPlayer p) {
      return p.isAlive()
         && !p.isSpectator()
         && InvokerLogic.state(p).active
         && p.getMainHandItem().isEmpty()
         && !InvokerLogic.controlled(p)
         && !InvokerLogic.timed(p, "invoker_disarm");
   }

   public static boolean begin(ServerPlayer p) {
      InvokerState s = InvokerLogic.state(p);
      if (canAttack(p) && s.attackCooldown <= 0 && s.attackWindup <= 0) {
         s.attackWindup = 3;
         s.attackCadence += 4;
         s.attackCooldown = 8 + s.attackCadence / 7;
         s.attackCadence %= 7;
         s.castTicks = 10;
         s.ghost = 0;
         InvokerSounds.play(p.serverLevel(), p.position(), "attack_windup");
         p.swing(InteractionHand.MAIN_HAND, true);
         InvokerLogic.sync(p);
         return true;
      } else {
         return false;
      }
   }

   public static void tick(ServerPlayer p, InvokerState s) {
      if (s.attackWindup != 0) {
         if (!canAttack(p)) {
            s.attackWindup = 0;
         } else if (--s.attackWindup == 0) {
            float damage = 1.3F * (float)p.getAttribute(Attributes.ATTACK_DAMAGE).getValue();
            BOLTS.computeIfAbsent(p.serverLevel(), l -> new ArrayList<>()).add(new InvokerAttack.Bolt(p, damage));
            InvokerSounds.play(p.serverLevel(), p.position(), "attack_release");
         }
      }
   }

   @SubscribeEvent
   public static void levelTick(LevelTickEvent.Post event) {
      if (event.getLevel() instanceof ServerLevel level) {
         List<InvokerAttack.Bolt> bolts = BOLTS.get(level);
         if (bolts != null) {
            bolts.removeIf(b -> {
               if (b.tick()) {
                  return false;
               }

               b.close();
               return true;
            });
            if (bolts.isEmpty()) {
               BOLTS.remove(level);
            }
         }
      }
   }

   public static void cancel(ServerPlayer p) {
      InvokerLogic.state(p).attackWindup = 0;

      for (List<InvokerAttack.Bolt> list : BOLTS.values()) {
         list.removeIf(b -> {
            if (!b.owner.getUUID().equals(p.getUUID())) {
               return false;
            }

            b.close();
            return true;
         });
      }
   }

   public static void clear() {
      for (List<InvokerAttack.Bolt> list : BOLTS.values()) {
         for (InvokerAttack.Bolt b : list) {
            b.close();
         }
      }

      BOLTS.clear();
   }

   private static final class Bolt {
      final ServerPlayer owner;
      final ServerLevel level;
      final Vec3 direction;
      final Vec3 muzzleOffset;
      final float damage;
      final ArcaneVisual visual;
      Vec3 pos;
      double travelled;

      Bolt(ServerPlayer p, float damage) {
         this.owner = p;
         this.level = p.serverLevel();
         this.direction = p.getLookAngle().normalize();
         this.pos = p.getEyePosition();
         this.damage = damage;
         double yaw = Math.toRadians(p.getYRot());
         double side = p.getMainArm() == HumanoidArm.RIGHT ? 1.0 : -1.0;
         this.muzzleOffset = new Vec3(-Math.cos(yaw) * 0.48 * side, -0.32, -Math.sin(yaw) * 0.48 * side);
         this.visual = (ArcaneVisual)((EntityType<ArcaneVisual>)OpenInvokerNeoforged.VISUAL.value()).create(this.level);
         if (this.visual != null) {
            this.visual.kind(10);
            this.visual.setPos(this.pos.add(this.muzzleOffset));
            this.visual.setYRot(p.getYRot());
            this.visual.setXRot(p.getXRot());
            this.visual.setOldPosAndRot();
            this.level.addFreshEntity(this.visual);
         }
      }

      boolean tick() {
         if (!this.owner.isRemoved() && this.owner.isAlive() && this.owner.level() == this.level && InvokerLogic.state(this.owner).active) {
            double step = Math.min(1.26, 10.0 - this.travelled);
            if (step <= 0.0) {
               return false;
            }

            Vec3 end = this.pos.add(this.direction.scale(step));
            if (!this.level.isLoaded(BlockPos.containing(end))) {
               return false;
            }

            HitResult wall = this.level.clip(new ClipContext(this.pos, end, Block.COLLIDER, Fluid.NONE, this.owner));
            double best = this.pos.distanceToSqr(wall.getLocation());
            LivingEntity target = null;
            AABB corridor = new AABB(this.pos, end).inflate(0.15);

            for (LivingEntity candidate : this.level.getEntities(EntityTypeTest.forClass(LivingEntity.class), corridor, t -> InvokerLogic.valid(this.owner, t))) {
               Optional<Vec3> hit = candidate.getBoundingBox().inflate(0.1).clip(this.pos, end);
               if (hit.isPresent() && this.pos.distanceToSqr(hit.get()) <= best) {
                  best = this.pos.distanceToSqr(hit.get());
                  target = candidate;
               }
            }

            for (EnderDragon dragon : this.level.getEntities(EntityTypeTest.forClass(EnderDragon.class), corridor.inflate(16.0), t -> InvokerLogic.valid(this.owner, t))) {
               for (EnderDragonPart part : dragon.getSubEntities()) {
                  Optional<Vec3> hit = part.getBoundingBox().clip(this.pos, end);
                  if (hit.isPresent() && this.pos.distanceToSqr(hit.get()) <= best) {
                     best = this.pos.distanceToSqr(hit.get());
                     target = dragon;
                  }
               }
            }

            if (target != null) {
               DamageSource source = this.owner.damageSources().playerAttack(this.owner);
               if (target instanceof EnderDragon dragon) {
                  dragon.hurt(dragon.head, source, this.damage);
               } else {
                  target.hurt(source, this.damage);
               }

               this.owner.setLastHurtMob(target);
               this.level
                  .sendParticles(
                     ParticleTypes.ELECTRIC_SPARK, target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(), 8, 0.15, 0.15, 0.15, 0.04
                  );
               return false;
            } else {
               if (wall.getType() != Type.MISS) {
                  return false;
               }

               this.travelled += step;
               this.pos = end;
               if (this.visual != null) {
                  this.visual.setPos(this.pos.add(this.muzzleOffset.scale(Math.max(0.0, 1.0 - this.travelled / 10.0))));
               }

               return this.travelled < 10.0;
            }
         } else {
            return false;
         }
      }

      void close() {
         if (this.visual != null) {
            this.visual.discard();
         }
      }
   }
}