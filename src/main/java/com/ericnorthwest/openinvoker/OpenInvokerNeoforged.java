package com.ericnorthwest.openinvoker;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(OpenInvokerNeoforged.MODID)
public class OpenInvokerNeoforged {
   public static final String MODID = "openinvoker";
   public static final Logger LOGGER = LogUtils.getLogger();

   public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(BuiltInRegistries.ITEM, MODID);
   public static final DeferredHolder<Item, Item> SCYTHE = ITEMS.register("scythe_of_vyse", () -> new InvokerItems(false));
   public static final DeferredHolder<Item, Item> REFRESHER = ITEMS.register("refresher_orb", () -> new InvokerItems(true));
   public static final DeferredHolder<Item, Item> ESSENCE = ITEMS.register("essence", () -> new Item(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC)) {
      public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
         if (player instanceof ServerPlayer p) {
            InvokerLogic.toggle(p);
         }

         return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
      }
   });

   public static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(BuiltInRegistries.MOB_EFFECT, MODID);
   public static final DeferredHolder<MobEffect, MobEffect> HEX = EFFECTS.register(
      "hex",
      () -> (new MobEffect(MobEffectCategory.HARMFUL, 11656289) {})
         .addAttributeModifier(Attributes.MOVEMENT_SPEED, ResourceLocation.fromNamespaceAndPath(MODID, "hex_slow"), -0.8, Operation.ADD_MULTIPLIED_TOTAL)
   );

   public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(BuiltInRegistries.ENTITY_TYPE, MODID);
   public static final DeferredHolder<EntityType<?>, EntityType<ArcaneVisual>> VISUAL = ENTITIES.register(
      "arcane_visual",
      () -> EntityType.Builder.of(ArcaneVisual::new, MobCategory.MISC).sized(0.1F, 0.1F).clientTrackingRange(8).updateInterval(1).build("openinvoker:arcane_visual")
   );

   public static ResourceLocation id(String path) {
      return ResourceLocation.fromNamespaceAndPath(MODID, path);
   }

   public OpenInvokerNeoforged(IEventBus modEventBus, ModContainer modContainer) {
      ITEMS.register(modEventBus);
      EFFECTS.register(modEventBus);
      InvokerSounds.register(modEventBus);
      ENTITIES.register(modEventBus);
      net.neoforged.neoforge.common.NeoForge.EVENT_BUS.register(InvokerLogic.class);
      net.neoforged.neoforge.common.NeoForge.EVENT_BUS.register(InvokerAttack.class);
      net.neoforged.neoforge.common.NeoForge.EVENT_BUS.register(SpellEngine.class);
      modEventBus.addListener(this::creative);
      modEventBus.addListener(InvokerNetwork::register);
      modContainer.registerConfig(net.neoforged.fml.config.ModConfig.Type.COMMON, InvokerConfig.SPEC);
   }

   private void creative(BuildCreativeModeTabContentsEvent e) {
      if (e.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
         e.accept(ESSENCE.value());
         e.accept(SCYTHE.value());
         e.accept(REFRESHER.value());
      }
   }
}