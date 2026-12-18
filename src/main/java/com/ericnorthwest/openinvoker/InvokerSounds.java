package com.ericnorthwest.openinvoker;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class InvokerSounds {
   public static final DeferredRegister<SoundEvent> REGISTER = DeferredRegister.create(net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT, "openinvoker");
   private static final Map<String, DeferredHolder<SoundEvent, SoundEvent>> EVENTS = new HashMap<>();

   public static void play(ServerLevel l, Vec3 p, String id) {
      InvokerLogic.sound(l, p, (SoundEvent)EVENTS.get(id).value(), 1.25F, 1.0F);
   }

   static {
      for (String id : new String[]{
         "attack_windup",
         "attack_release",
         "hex",
         "refresher",
         "invoke",
         "deafening_blast",
         "chaos_meteor",
         "forge_spirit",
         "sun_strike",
         "alacrity",
         "tornado",
         "emp",
         "ice_wall",
         "ghost_walk",
         "cold_snap_tick",
         "cold_snap"
      }) {
         EVENTS.put(id, REGISTER.register(id, () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath("openinvoker", id))));
      }
   }

   public static void register(IEventBus bus) {
      REGISTER.register(bus);
   }
}