package com.ericnorthwest.openinvoker.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.ericnorthwest.openinvoker.OpenInvokerNeoforged;
import com.ericnorthwest.openinvoker.InvokerNetwork;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Pig;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid = "openinvoker", value = Dist.CLIENT, bus = EventBusSubscriber.Bus.GAME)
public final class HexRenderer {
   private static final Map<UUID, Long> ACTIVE = new HashMap<>();
   private static Pig pig;
   private static boolean drawing;

   public static void accept(InvokerNetwork.HexStatus status) {
      ClientLevel level = Minecraft.getInstance().level;
      if (level != null) {
         if (status.ticks() <= 0) {
            ACTIVE.remove(status.entity());
         } else {
            ACTIVE.put(status.entity(), level.getGameTime() + Math.min(1200, status.ticks()));
         }
      }
   }

   public static boolean isHexed(LivingEntity target) {
      return target.hasEffect(OpenInvokerNeoforged.HEX) || ACTIVE.getOrDefault(target.getUUID(), 0L) > target.level().getGameTime();
   }

   @SubscribeEvent
   public static void tick(ClientTickEvent.Post event) {
      ClientLevel level = Minecraft.getInstance().level;
      if (level != null && level.getGameTime() % 40L == 0L) {
         ACTIVE.values().removeIf(until -> until <= level.getGameTime());
      }
   }

   @SubscribeEvent
   public static void living(RenderLivingEvent.Pre<?, ?> event) {
      if (render(event.getEntity(), event.getPartialTick(), event.getPoseStack(), event.getMultiBufferSource(), event.getPackedLight())) {
         event.setCanceled(true);
      }
   }

   public static boolean render(LivingEntity target, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
      if (!drawing && isHexed(target)) {
         Minecraft mc = Minecraft.getInstance();
         if (mc.level == null) {
            return false;
         }

         if (pig == null || pig.level() != mc.level) {
            pig = (Pig)((EntityType<Pig>)EntityType.PIG).create(mc.level);
         }

         if (pig == null) {
            return false;
         }

         pig.tickCount = target.tickCount;
         pig.yBodyRot = target.yBodyRot;
         pig.yBodyRotO = target.yBodyRotO;
         pig.yHeadRot = target.yHeadRot;
         pig.yHeadRotO = target.yHeadRotO;
         pig.setXRot(target.getXRot());
         pig.xRotO = target.xRotO;
         pig.hurtTime = target.hurtTime;
         drawing = true;
         pose.pushPose();

         try {
            pose.scale(0.65F, 0.65F, 0.65F);
            mc.getEntityRenderDispatcher().getRenderer(pig).render(pig, target.getYRot(), partial, pose, buffers, light);
         } finally {
            pose.popPose();
            drawing = false;
         }

         return true;
      } else {
         return false;
      }
   }

   @SubscribeEvent
   public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
      pig = null;
      ACTIVE.clear();
   }
}