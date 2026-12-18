package com.ericnorthwest.openinvoker;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.entity.IEntityWithComplexSpawn;

public final class ArcaneVisual extends Entity implements IEntityWithComplexSpawn {
   private static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(ArcaneVisual.class, EntityDataSerializers.INT);
   private long born;
   private double targetX;
   private double targetY;
   private double targetZ;
   private int positionSteps;
   private static long particleTick = Long.MIN_VALUE;
   private static int particleBudget;

   public ArcaneVisual(EntityType<? extends ArcaneVisual> type, Level level) {
      super(type, level);
      this.noPhysics = true;
      this.born = level.getGameTime();
   }

   public void writeSpawnData(RegistryFriendlyByteBuf buffer) {
      buffer.writeVarInt(this.kind());
      buffer.writeLong(this.born);
   }

   public void readSpawnData(RegistryFriendlyByteBuf additionalData) {
      this.kind(additionalData.readVarInt());
      this.born = additionalData.readLong();
      this.setOldPosAndRot();
   }

   public float visualAge(float partial) {
      return (float)Math.max(0L, this.level().getGameTime() - this.born) + partial;
   }

   protected void defineSynchedData(SynchedEntityData.Builder builder) {
      builder.define(KIND, 0);
   }

   public int kind() {
      return (Integer)this.entityData.get(KIND);
   }

   public void kind(int kind) {
      this.entityData.set(KIND, kind);
   }

   protected void readAdditionalSaveData(CompoundTag n) {
   }

   protected void addAdditionalSaveData(CompoundTag n) {
   }

   public boolean shouldBeSaved() {
      return false;
   }

   public void lerpTo(double x, double y, double z, float yaw, float pitch, int steps) {
      if (this.kind() == 10 && steps != 0) {
         this.targetX = x;
         this.targetY = y;
         this.targetZ = z;
         this.positionSteps = 2;
         this.setYRot(yaw);
         this.setXRot(pitch);
      } else {
         super.lerpTo(x, y, z, yaw, pitch, steps);
         this.positionSteps = 0;
      }
   }

   public void tick() {
      super.tick();
      if (!this.level().isClientSide) {
         if (this.tickCount > 400) {
            this.discard();
         }
      } else {
         if (this.positionSteps > 0) {
            this.setPos(
               this.getX() + (this.targetX - this.getX()) / this.positionSteps,
               this.getY() + (this.targetY - this.getY()) / this.positionSteps,
               this.getZ() + (this.targetZ - this.getZ()) / this.positionSteps
            );
            this.positionSteps--;
         }

         long now = this.level().getGameTime();
         if (particleTick != now) {
            particleTick = now;
            particleBudget = 90;
         }

         if (particleBudget > 0 && this.level().getNearestPlayer(this, 48.0) != null) {
            int count = this.kind() == 1 ? 3 : (this.kind() != 0 && this.kind() != 2 ? 1 : 2);

            for (int i = 0; i < count && particleBudget > 0; particleBudget--) {
               double angle = (now * 0.24 + i * 2.1 + this.getId()) % (Math.PI * 2);
               double r = this.kind() == 1 ? 1.2 : (this.kind() == 3 ? 2.1 : 0.7);

               SimpleParticleType particle = switch (this.kind()) {
                  case 0, 4 -> ParticleTypes.SNOWFLAKE;
                  case 1 -> i == 0 ? ParticleTypes.SMOKE : ParticleTypes.FLAME;
                  case 2, 7 -> ParticleTypes.ELECTRIC_SPARK;
                  default -> ParticleTypes.END_ROD;
               };
               this.level()
                  .addParticle(
                     particle,
                     this.getX() + Math.cos(angle) * r,
                     this.getY() + (this.kind() == 0 ? (now + i) % 12L * 0.4 : 0.2),
                     this.getZ() + Math.sin(angle) * r,
                     -Math.sin(angle) * 0.015,
                     0.025,
                     Math.cos(angle) * 0.015
                  );
               i++;
            }
         }
      }
   }
}