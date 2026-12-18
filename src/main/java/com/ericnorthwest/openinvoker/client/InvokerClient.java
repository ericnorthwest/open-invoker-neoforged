package com.ericnorthwest.openinvoker.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.ericnorthwest.openinvoker.HudLayout;
import com.ericnorthwest.openinvoker.OpenInvokerNeoforged;
import com.ericnorthwest.openinvoker.InvokerNetwork;
import com.ericnorthwest.openinvoker.Spell;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.HitResult.Type;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid = "openinvoker", value = Dist.CLIENT, bus = EventBusSubscriber.Bus.GAME)
public final class InvokerClient {
   private static int attackCadence = 6;
   private static final Map<UUID, InvokerNetwork.Snapshot> STATES = new HashMap<>();
   private static InvokerModel model;
   private static int handTicks;
   private static int handAction;
   private static int attackDelay;
   private static final int[] COLORS = new int[]{-8926721, -4752641, -23747};
   private static final String[] ACTIONS = new String[]{"quas", "wex", "exort", "invoke", "first", "second"};
   private static final int[] DEFAULTS = new int[]{90, 88, 67, 82, 71, 86};
   public static final KeyMapping[] KEYS = new KeyMapping[6];
   private static final Set<String> ORIGINAL_ICONS;

   private static InvokerModel model() {
      if (model == null) {
         model = new InvokerModel();
      }

      return model;
   }

   public static void accept(InvokerNetwork.Snapshot s) {
      STATES.put(s.player(), s);
   }

   public static InvokerNetwork.Snapshot local() {
      Minecraft mc = Minecraft.getInstance();
      return mc.player == null ? null : STATES.get(mc.player.getUUID());
   }

   public static void send(int action) {
      PacketDistributor.sendToServer(new InvokerNetwork.Request(action));
   }

   @SubscribeEvent
   public static void inventory(ScreenEvent.Init.Post e) {
      Screen screen = e.getScreen();
      if (screen instanceof InventoryScreen || screen instanceof CreativeModeInventoryScreen) {
         AbstractContainerScreen<?> container = (AbstractContainerScreen<?>)screen;
         e.addListener(new InvokerClient.InvokerTab(container));
      }
   }

   @SubscribeEvent
   public static void layoutTab(ScreenEvent.Render.Pre e) {
      for (GuiEventListener child : e.getScreen().children()) {
         if (child instanceof InvokerClient.InvokerTab tab) {
            tab.position();
         }
      }
   }

   @SubscribeEvent
   public static void attack(InputEvent.InteractionKeyMappingTriggered event) {
      Minecraft mc = Minecraft.getInstance();
      InvokerNetwork.Snapshot s = local();
      if (event.isAttack() && mc.player != null && mc.screen == null && s != null && s.active() && mc.player.getMainHandItem().isEmpty()) {
         if (mc.hitResult == null || mc.hitResult.getType() != Type.BLOCK) {
            event.setCanceled(true);
            event.setSwingHand(false);
            if (attackDelay == 0 && !HexRenderer.isHexed(mc.player)) {
               send(7);
               attackCadence += 4;
               attackDelay = 8 + attackCadence / 7;
               attackCadence %= 7;
               handAction = 7;
               handTicks = 10;
            }
         }
      }
   }

   @SubscribeEvent
   public static void tick(ClientTickEvent.Post e) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.level != null && mc.player != null && !mc.isPaused()) {
         STATES.replaceAll(
            (id, sx) -> {
               int[] cd = (int[])sx.cooldowns().clone();

               for (int ix = 0; ix < 10; ix++) {
                  cd[ix] = Math.max(0, cd[ix] - 1);
               }

               return new InvokerNetwork.Snapshot(
                  id,
                  sx.active(),
                  sx.practice(),
                  sx.orbs(),
                  sx.first(),
                  sx.second(),
                  cd,
                  Math.max(0, sx.ghost() - 1),
                  Math.max(0, sx.castTicks() - 1),
                  sx.xp(),
                  sx.quas(),
                  sx.wex(),
                  sx.exort(),
                  sx.upgrades()
               );
            }
         );
         if (handTicks > 0) {
            handTicks--;
         }

         if (attackDelay > 0) {
            attackDelay--;
         }

         InvokerNetwork.Snapshot s = STATES.get(mc.player.getUUID());

         for (int i = 0; i < 6; i++) {
            while (KEYS[i].consumeClick()) {
               if (mc.screen == null && mc.player.isAlive() && !mc.player.hasEffect(OpenInvokerNeoforged.HEX) && s != null && s.active()) {
                  PacketDistributor.sendToServer(new InvokerNetwork.Request(i, Screen.hasAltDown()));
                  handAction = i;
                  handTicks = i < 3 ? 8 : 10;
               }
            }
         }

         if (mc.player.tickCount % 200 == 0) {
            STATES.keySet().removeIf(id -> mc.level.getPlayerByUUID(id) == null);
         }
      }
   }

   @SubscribeEvent
   public static void disconnect(ClientPlayerNetworkEvent.LoggingOut e) {
      STATES.clear();
      handTicks = 0;
      attackDelay = 0;
      attackCadence = 6;
   }

   @SubscribeEvent
   public static void render(RenderPlayerEvent.Pre e) {
      Player p = e.getEntity();
      InvokerNetwork.Snapshot s = STATES.get(p.getUUID());
      Minecraft mc = Minecraft.getInstance();
      if (HexRenderer.render(p, e.getPartialTick(), e.getPoseStack(), e.getMultiBufferSource(), e.getPackedLight())) {
         e.setCanceled(true);
      } else if (s != null && s.active() && !p.isSpectator() && mc.player != null) {
         e.setCanceled(true);
         if (s.ghost() <= 0 && !p.isInvisibleTo(mc.player)) {
            PoseStack pose = e.getPoseStack();
            pose.pushPose();
            float time = p.tickCount + e.getPartialTick();

            for (int i = 0; i < 3; i++) {
               float a = time * 0.055F + i * (float) Math.PI * 2.0F / 3.0F;
               int color = COLORS[Math.floorMod(s.orbs()[i], 3)];
               ArcaneRenderer.box(
                  pose,
                  e.getMultiBufferSource(),
                  (float)Math.cos(a) * 0.85F,
                  1.3F + (float)Math.sin(a * 2.0F) * 0.13F,
                  (float)Math.sin(a) * 0.85F,
                  0.22F,
                  0.22F,
                  0.22F,
                  (color >> 16 & 0xFF) / 255.0F,
                  (color >> 8 & 0xFF) / 255.0F,
                  (color & 0xFF) / 255.0F,
                  0.95F,
                  time * 0.045F
               );
            }

            pose.mulPose(Axis.YP.rotationDegrees(180.0F - Mth.rotLerp(e.getPartialTick(), p.yBodyRotO, p.yBodyRot)));
            if (p.deathTime > 0) {
               pose.mulPose(Axis.ZP.rotationDegrees(Math.min(90, p.deathTime * 5)));
            }

            pose.scale(-1.0F, -1.0F, 1.0F);
            pose.translate(0.0, -1.501 + (p.isCrouching() ? 0.12 : 0.0), 0.0);
            model().render(p, s, e.getPartialTick(), pose, e.getMultiBufferSource(), e.getPackedLight());
            pose.popPose();
         }
      }
   }

   @SubscribeEvent
   public static void hand(RenderHandEvent e) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player != null) {
         boolean hiddenItem = e.getItemStack().is(OpenInvokerNeoforged.SCYTHE.value()) || e.getItemStack().is(OpenInvokerNeoforged.REFRESHER.value());
         InvokerNetwork.Snapshot s = STATES.get(mc.player.getUUID());
         if (s != null && s.active()) {
            e.setCanceled(true);
            if (s.ghost() <= 0) {
               boolean left = e.getHand() == InteractionHand.OFF_HAND;
               PoseStack arms = e.getPoseStack();
               arms.pushPose();
               float pulse = (float)Math.sin(Math.PI * Math.max(0.0F, handTicks - e.getPartialTick()) / (handAction < 3 ? 8 : 10));
               if (handAction < 3) {
                  if (left == (handAction % 2 == 0)) {
                     arms.translate(0.0, pulse * 0.19, -pulse * 0.08);
                     arms.mulPose(Axis.XP.rotationDegrees(-pulse * 12.0F));
                  }
               } else {
                  arms.translate(left ? -pulse * 0.025 : pulse * 0.025, pulse * 0.025, -pulse * 0.2);
               }

               model().hand(arms, e.getMultiBufferSource(), left, e.getSwingProgress());
               arms.popPose();
               if (!hiddenItem && !e.getItemStack().isEmpty()) {
                  PoseStack pose = e.getPoseStack();
                  pose.pushPose();
                  pose.translate(left ? -0.55 : 0.55, -0.25, -0.85);
                  pose.scale(0.65F, 0.65F, 0.65F);
                  mc.getEntityRenderDispatcher()
                     .getItemInHandRenderer()
                     .renderItem(
                        mc.player,
                        e.getItemStack(),
                        left ? ItemDisplayContext.FIRST_PERSON_LEFT_HAND : ItemDisplayContext.FIRST_PERSON_RIGHT_HAND,
                        left,
                        pose,
                        e.getMultiBufferSource(),
                        e.getPackedLight()
                     );
                  pose.popPose();
               }
            }
         }
      }
   }

   private static String key(int i) {
      return KEYS[i].getTranslatedKeyMessage().getString();
   }

   public static void hud(GuiGraphics g, int w, int h) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player != null && !mc.options.hideGui && !mc.player.isSpectator()) {
         InvokerNetwork.Snapshot s = STATES.get(mc.player.getUUID());
         if (s != null && s.active()) {
            HudLayout layout = HudLayout.fit(h);
            int size = layout.size();
            int top = layout.top();
            int gap = layout.gap();

            for (Spell spell : Spell.values()) {
               int id = spell.ordinal();
               int yy = top + id * (size + gap);
               int cd = s.cooldowns()[id];
               icon(g, spell.name().toLowerCase(Locale.ROOT), 5, yy, size);
               if (cd > 0) {
                  g.fill(5, yy, 5 + size, yy + size, -1728053248);
                  g.drawCenteredString(mc.font, String.format(Locale.ROOT, "%.1f", cd / 20.0F), 5 + size / 2, yy + (size - 8) / 2, -1);
               }
            }

            int y = h - 112;
            int c = w / 2;

            for (int i = 0; i < 3; i++) {
               int o = Math.floorMod(s.orbs()[i], 3);
               icon(g, new String[]{"quas", "wex", "exort"}[o], c - 53 + i * 27, y, 24);
            }

            icon(g, "invoke", c + 30, y, 24);
            g.drawCenteredString(mc.font, key(3), c + 42, y + 25, -1648451);

            for (int i = 0; i < 2; i++) {
               Spell spell = Spell.byId(i == 0 ? s.first() : s.second());
               int x = c - 36 + i * 40;
               int yy = y + 40;
               g.fill(x - 1, yy - 1, x + 33, yy + 33, -868999106);
               if (spell != null) {
                  icon(g, spell.name().toLowerCase(Locale.ROOT), x, yy, 32);
                  int cd = s.cooldowns()[spell.ordinal()];
                  if (cd > 0) {
                     g.fill(x, yy, x + 32, yy + 32, -1728053248);
                     g.drawCenteredString(mc.font, String.format(Locale.ROOT, "%.1f", cd / 20.0F), x + 16, yy + 12, -1);
                  }
               }

               g.drawCenteredString(mc.font, key(4 + i), x + 16, yy + 34, -1648451);
            }
         }
      }
   }

   public static void icon(GuiGraphics g, String n, int x, int y, int size) {
      int inset = Math.min((size - 1) / 2, Math.max(2, (int)Math.ceil(size * 0.18)));
      int inner = Math.max(1, size - inset * 2);
      inner = Math.min(size, Math.max(1, Math.round(inner * 1.5F)));
      inset = (size - inner) / 2;
      g.fill(x, y, x + size, y + size, -585690337);
      int pixels = ORIGINAL_ICONS.contains(n) ? 128 : 32;
      g.blit(OpenInvokerNeoforged.id("textures/gui/" + n + ".png"), x + inset, y + inset, inner, inner, 0.0F, 0.0F, pixels, pixels, pixels, pixels);
   }

   static {
      for (int i = 0; i < 6; i++) {
         final int index = i;
         KEYS[i] = new KeyMapping(
            "key.openinvoker." + ACTIONS[i],
            KeyConflictContext.IN_GAME,
            com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM,
            DEFAULTS[i],
            "key.categories.openinvoker"
         ) {
            public int compareTo(KeyMapping other) {
               for (int j = 0; j < InvokerClient.KEYS.length; j++) {
                  if (InvokerClient.KEYS[j] == other) {
                     return Integer.compare(index, j);
                  }
               }

               return super.compareTo(other);
            }
         };
      }

      ORIGINAL_ICONS = Set.of(
         "deafening_blast",
         "chaos_meteor",
         "forge_spirit",
         "sun_strike",
         "alacrity",
         "tornado",
         "emp",
         "ice_wall",
         "ghost_walk",
         "cold_snap",
         "invoke",
         "exort",
         "wex",
         "quas"
      );
   }

   private static final class InvokerTab extends Button {
      private final AbstractContainerScreen<?> screen;

      InvokerTab(AbstractContainerScreen<?> screen) {
         super(0, 0, 28, 28, Component.literal("Invoker"), b -> Minecraft.getInstance().setScreen(new InvokerScreen(screen)), DEFAULT_NARRATION);
         this.screen = screen;
         this.setTooltip(Tooltip.create(Component.literal("Invoker")));
         this.position();
      }

      void position() {
         int left = this.screen.getGuiLeft();
         int right = left + this.screen.getXSize();
         boolean book = this.screen instanceof InventoryScreen inv && inv.getRecipeBookComponent().isVisible();
         int x = left - 32;
         if (book) {
            x = right + 4;
            if (x + 28 > this.screen.width - 2) {
               x = 2;
            }
         }

         this.setX(Math.max(2, Math.min(this.screen.width - 30, x)));
         this.setY(Math.max(2, Math.min(this.screen.height - 30, this.screen.getGuiTop() + 34)));
      }

      public void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partial) {
         g.fill(this.getX(), this.getY(), this.getX() + 28, this.getY() + 28, this.isHoveredOrFocused() ? -11910 : -7900847);
         InvokerClient.icon(g, "invoke", this.getX() + 2, this.getY() + 2, 24);
      }
   }

   @EventBusSubscriber(modid = "openinvoker", value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
   public static final class Registration {
      @SubscribeEvent
      public static void keys(RegisterKeyMappingsEvent e) {
         for (KeyMapping k : InvokerClient.KEYS) {
            e.register(k);
         }
      }

      @SubscribeEvent
      public static void renderers(EntityRenderersEvent.RegisterRenderers e) {
         e.registerEntityRenderer(OpenInvokerNeoforged.VISUAL.value(), ArcaneRenderer::new);
      }

      @SubscribeEvent
      public static void overlays(RegisterGuiLayersEvent e) {
         e.registerAboveAll(OpenInvokerNeoforged.id("hud"), (gui, deltaTracker) -> InvokerClient.hud(gui, gui.guiWidth(), gui.guiHeight()));
      }
   }
}