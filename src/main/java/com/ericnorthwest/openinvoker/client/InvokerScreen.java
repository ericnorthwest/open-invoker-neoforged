package com.ericnorthwest.openinvoker.client;

import com.ericnorthwest.openinvoker.OpenInvokerNeoforged;
import com.ericnorthwest.openinvoker.InvokerNetwork;
import com.ericnorthwest.openinvoker.Progression;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffect;

public final class InvokerScreen extends Screen {
   private final Screen parent;
   private int tab;
   private int left;
   private int top;
   private final List<Button> actions = new ArrayList<>();
   private static final String[] ORBS = new String[]{"Quas", "Wex", "Exort"};
   private static final String[] UPGRADES = new String[]{"Forge Spirit x2", "Chaos Meteor x3", "Deafening Blast x8", "Cataclysm"};

   public InvokerScreen(Screen parent) {
      super(Component.literal("Invoker"));
      this.parent = parent;
   }

   protected void init() {
      this.left = (this.width - 300) / 2;
      this.top = Math.max(4, (this.height - 210) / 2);
      this.clearWidgets();
      this.actions.clear();
      String[] tabs = new String[]{"Orbs", "Items", "Upgrades"};

      for (int i = 0; i < 3; i++) {
         int selected = i;
         this.addRenderableWidget(Button.builder(Component.literal(tabs[i]), bx -> {
            this.tab = selected;
            this.init();
         }).bounds(this.left + 8 + i * 96, this.top + 27, 92, 20).build());
      }

      if (this.tab == 0) {
         for (int i = 0; i < 3; i++) {
            int orb = i;
            Button b = Button.builder(Component.literal("+"), button -> InvokerClient.send(10 + orb))
               .bounds(this.left + 251, this.top + 88 + i * 31, 32, 24)
               .build();
            this.actions.add((Button)this.addRenderableWidget(b));
         }
      }

      if (this.tab == 1) {
         for (int i = 0; i < 2; i++) {
            int action = 20 + i;
            Button b = Button.builder(Component.literal(Progression.itemCost(action) + " XP"), button -> InvokerClient.send(action))
               .bounds(this.left + 211, this.top + 83 + i * 51, 72, 24)
               .build();
            this.actions.add((Button)this.addRenderableWidget(b));
         }
      }

      if (this.tab == 2) {
         for (int i = 0; i < 4; i++) {
            int action = 22 + i;
            Button b = Button.builder(Component.literal("55 XP"), button -> InvokerClient.send(action))
               .bounds(this.left + 215, this.top + 74 + i * 26, 68, 22)
               .build();
            this.actions.add((Button)this.addRenderableWidget(b));
         }
      }

      this.addRenderableOnly(this::renderContent);
      this.addRenderableWidget(Button.builder(Component.literal("Back"), bx -> this.onClose()).bounds(this.left + 161, this.top + 183, 78, 20).build());
      this.addRenderableWidget(
         Button.builder(Component.literal("Transform"), bx -> InvokerClient.send(6)).bounds(this.left + 61, this.top + 183, 92, 20).build()
      );
      this.refresh();
   }

   private int balance() {
      InvokerNetwork.Snapshot s = InvokerClient.local();
      return s == null ? 0 : s.xp();
   }

   private void refresh() {
      InvokerNetwork.Snapshot s = InvokerClient.local();
      if (s == null) {
         this.actions.forEach(bx -> bx.active = false);
      } else {
         boolean allowed = this.minecraft.player != null
            && this.minecraft.player.isAlive()
            && !this.minecraft.player.isSpectator()
            && !this.minecraft.player.hasEffect(OpenInvokerNeoforged.HEX);
         int[] ranks = new int[]{s.quas(), s.wex(), s.exort()};

         for (int i = 0; i < this.actions.size(); i++) {
            Button b = this.actions.get(i);
            if (this.tab == 0) {
               b.active = allowed && ranks[i] < 8 && this.balance() >= Progression.orbCost(ranks[0], ranks[1], ranks[2]);
            }

            if (this.tab == 1) {
               b.active = allowed && this.balance() >= Progression.itemCost(20 + i) && this.minecraft.player.getInventory().getFreeSlot() >= 0;
               b.setTooltip(
                  Tooltip.create(
                     Component.literal(i == 0 ? "Hex: 2.8 s | Cooldown: 20 s" : "Refresh spells | Cooldown: 120 s\nDoes not refresh Scythe of Vyse")
                  )
               );
            }

            if (this.tab == 2) {
               boolean owned = (s.upgrades() & 1 << i) != 0;
               b.setMessage(Component.literal(owned ? "Owned" : "55 XP"));
               b.active = allowed && !owned && this.balance() >= 55;
               if (i == 3) {
                  b.setTooltip(Tooltip.create(Component.literal("Two Sun Strikes per mob within 14 blocks\nAlt + cast: Sun Strike")));
               }
            }
         }
      }
   }

   public void tick() {
      this.refresh();
   }

   public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
      // Background is drawn by super.render() before widgets; content is drawn via addRenderableOnly.
      super.render(g, mouseX, mouseY, partial);
   }

   private void renderContent(GuiGraphics g, int mouseX, int mouseY, float partial) {
      g.fill(this.left, this.top, this.left + 300, this.top + 210, -266791902);
      g.fill(this.left, this.top, this.left + 300, this.top + 2, -2838940);
      g.drawCenteredString(this.font, this.title, this.left + 150, this.top + 10, -1451848);
      InvokerNetwork.Snapshot s = InvokerClient.local();
      if (s != null) {
         int cost = Progression.orbCost(s.quas(), s.wex(), s.exort());
         int xp = this.balance();
         int missing = Math.max(0, cost - xp);
         String progress = cost == 0 ? "Orbs: MAX" : "Orb: " + Math.min(xp, cost) + " / " + cost + " XP";
         g.drawString(this.font, progress, this.left + 10, this.top + 53, -1451848, false);
         g.drawString(this.font, "XP: " + this.balance(), this.left + 207, this.top + 53, -4332127, false);
         g.fill(this.left + 10, this.top + 66, this.left + 290, this.top + 70, -12963769);
         float f = cost == 0 ? 1.0F : Math.max(0.0F, Math.min(1.0F, (float)xp / cost));
         g.fill(this.left + 10, this.top + 66, this.left + 10 + (int)(280.0F * f), this.top + 70, -5074717);
         if (this.tab == 0) {
            int[] ranks = new int[]{s.quas(), s.wex(), s.exort()};
            g.drawString(
               this.font,
               cost == 0 ? "MAX" : (missing == 0 ? "Ready" : "Need " + missing + " XP") + " | Cost: " + cost + " XP",
               this.left + 10,
               this.top + 76,
               -2838940,
               false
            );

            for (int i = 0; i < 3; i++) {
               int y = this.top + 88 + i * 31;
               InvokerClient.icon(g, ORBS[i].toLowerCase(Locale.ROOT), this.left + 14, y, 26);
               g.drawString(this.font, ORBS[i], this.left + 48, y + 8, -1451848, false);
               g.drawString(this.font, ranks[i] + " / 8", this.left + 191, y + 8, -3426336, false);
            }
         } else if (this.tab == 1) {
            String[] names = new String[]{"Scythe of Vyse", "Refresher Orb"};
            String[] textures = new String[]{"scythe_of_vyse", "refresher_orb"};

            for (int i = 0; i < 2; i++) {
               int y = this.top + 78 + i * 51;
               InvokerClient.icon(g, textures[i], this.left + 11, y, 34);
               g.drawString(this.font, names[i], this.left + 52, y + 11, -1451848, false);
            }
         } else {
            for (int i = 0; i < 4; i++) {
               g.drawString(this.font, UPGRADES[i], this.left + 12, this.top + 81 + i * 26, -1451848, false);
            }
         }

         if (mouseX >= this.left + 10 && mouseX <= this.left + 290 && mouseY >= this.top + 64 && mouseY <= this.top + 72) {
            g.renderTooltip(
               this.font,
               Component.literal(cost == 0 ? "All orbs upgraded" : (missing == 0 ? "Orb upgrade ready" : "Next orb: " + missing + " XP needed")),
               mouseX,
               mouseY
            );
         }
      }
   }

   public boolean isPauseScreen() {
      return false;
   }

   public void onClose() {
      this.minecraft.setScreen(this.parent);
   }
}