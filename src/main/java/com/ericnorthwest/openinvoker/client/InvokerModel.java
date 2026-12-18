package com.ericnorthwest.openinvoker.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.ericnorthwest.openinvoker.OpenInvokerNeoforged;
import com.ericnorthwest.openinvoker.InvokerNetwork;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

public final class InvokerModel {
   private static final float[][] COLORS = new float[][]{
      {0.28F, 0.075F, 0.42F}, {0.95F, 0.68F, 0.23F}, {0.88F, 0.73F, 0.62F}, {0.92F, 0.91F, 0.86F}, {0.1F, 0.055F, 0.15F}, {0.54F, 0.8F, 1.0F}
   };
   private final List<ModelPart> roots = new ArrayList<>();

   public InvokerModel() {
      for (int i = 0; i < COLORS.length; i++) {
         this.roots.add(build(i));
      }
   }

   private static PartDefinition node(PartDefinition root, String name, float x, float y, float z) {
      return root.addOrReplaceChild(name, CubeListBuilder.create(), PartPose.offset(x, y, z));
   }

   private static void box(PartDefinition p, String name, float x, float y, float z, float w, float h, float d) {
      p.addOrReplaceChild(name, CubeListBuilder.create().texOffs(0, 0).addBox(x, y, z, w, h, d), PartPose.ZERO);
   }

   private static ModelPart build(int material) {
      MeshDefinition m = new MeshDefinition();
      PartDefinition root = m.getRoot();
      PartDefinition head = node(root, "head", 0.0F, 0.0F, 0.0F);
      PartDefinition body = node(root, "body", 0.0F, 0.0F, 0.0F);
      PartDefinition right = node(root, "right", -5.0F, 2.0F, 0.0F);
      PartDefinition left = node(root, "left", 5.0F, 2.0F, 0.0F);
      PartDefinition rl = node(root, "rl", -2.0F, 12.0F, 0.0F);
      PartDefinition ll = node(root, "ll", 2.0F, 12.0F, 0.0F);
      PartDefinition cape = node(root, "cape", 0.0F, 1.0F, 3.0F);
      if (material == 0) {
         box(body, "robe", -4.0F, 0.0F, -2.0F, 8.0F, 12.0F, 4.0F);
         box(body, "skirt", -4.5F, 10.0F, -2.5F, 9.0F, 8.0F, 5.0F);
         box(right, "sleeve", -3.0F, -2.0F, -2.5F, 5.0F, 9.0F, 5.0F);
         box(left, "sleeve", -2.0F, -2.0F, -2.5F, 5.0F, 9.0F, 5.0F);
         box(body, "collarL", 4.0F, -6.0F, 0.0F, 3.0F, 8.0F, 4.0F);
         box(body, "collarR", -7.0F, -6.0F, 0.0F, 3.0F, 8.0F, 4.0F);
         box(body, "collarBack", -6.0F, -6.0F, 3.0F, 12.0F, 8.0F, 2.0F);
         box(cape, "cloth", -5.0F, 0.0F, 0.0F, 10.0F, 20.0F, 1.0F);
      } else if (material == 1) {
         box(body, "belt", -4.6F, 9.0F, -2.6F, 9.2F, 2.0F, 5.2F);
         box(body, "front", -1.3F, 0.0F, -2.3F, 2.6F, 18.0F, 0.5F);
         box(body, "trimL", 6.7F, -6.0F, -0.2F, 0.6F, 8.0F, 4.5F);
         box(body, "trimR", -7.3F, -6.0F, -0.2F, 0.6F, 8.0F, 4.5F);
         box(body, "trimBack", -7.0F, -6.4F, 3.0F, 14.0F, 0.8F, 2.3F);
         box(right, "cuff", -3.2F, 6.0F, -2.7F, 5.4F, 2.0F, 5.4F);
         box(left, "cuff", -2.2F, 6.0F, -2.7F, 5.4F, 2.0F, 5.4F);
         box(head, "crown", -4.2F, -7.0F, -4.2F, 8.4F, 1.0F, 8.4F);
      } else if (material == 2) {
         box(head, "face", -4.0F, -8.0F, -4.0F, 8.0F, 8.0F, 8.0F);
         box(right, "hand", -2.5F, 8.0F, -2.0F, 4.0F, 2.8F, 4.0F);
         box(left, "hand", -1.5F, 8.0F, -2.0F, 4.0F, 2.8F, 4.0F);
      } else if (material == 3) {
         box(head, "hair", -4.4F, -8.7F, -4.0F, 8.8F, 2.0F, 8.5F);
         box(head, "hairBack", -4.3F, -7.0F, 2.8F, 8.6F, 8.0F, 1.6F);
         box(head, "hairL", -4.5F, -7.0F, -2.0F, 1.0F, 5.0F, 6.0F);
         box(head, "hairR", 3.5F, -7.0F, -2.0F, 1.0F, 5.0F, 6.0F);
         box(head, "browL", -3.2F, -5.4F, -4.15F, 2.7F, 0.7F, 0.3F);
         box(head, "browR", 0.5F, -5.4F, -4.15F, 2.7F, 0.7F, 0.3F);
      } else if (material == 4) {
         box(rl, "boot", -2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F);
         box(ll, "boot", -2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F);
         box(head, "mouth", -1.3F, -1.5F, -4.1F, 2.6F, 0.4F, 0.2F);
      } else {
         box(head, "eyeL", -2.8F, -4.5F, -4.2F, 1.8F, 0.7F, 0.3F);
         box(head, "eyeR", 1.0F, -4.5F, -4.2F, 1.8F, 0.7F, 0.3F);
         box(body, "gem", -1.0F, 3.0F, -2.7F, 2.0F, 2.0F, 1.0F);
      }

      return LayerDefinition.create(m, 64, 64).bakeRoot();
   }

   public void render(Player p, InvokerNetwork.Snapshot s, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
      float time = p.tickCount + partial;
      float walk = (p.walkDistO + (p.walkDist - p.walkDistO) * partial) * 4.0F;
      float speed = Math.min(1.0F, (float)p.getDeltaMovement().horizontalDistance() * 5.0F);

      for (int i = 0; i < this.roots.size(); i++) {
         ModelPart root = this.roots.get(i);
         root.getAllParts().forEach(ModelPart::resetPose);
         root.getChild("head").yRot = Mth.wrapDegrees(Mth.rotLerp(partial, p.yHeadRotO, p.yHeadRot) - Mth.rotLerp(partial, p.yBodyRotO, p.yBodyRot))
            * (float) (Math.PI / 180.0);
         root.getChild("head").xRot = p.getXRot() * (float) (Math.PI / 180.0);
         root.getChild("right").xRot = s.castTicks() > 0 ? -1.45F : Mth.cos(walk) * speed * 0.55F;
         root.getChild("left").xRot = s.castTicks() > 0 ? -1.25F : -Mth.cos(walk) * speed * 0.55F;
         root.getChild("right").zRot = 0.1F;
         root.getChild("left").zRot = -0.1F;
         root.getChild("rl").xRot = -Mth.cos(walk) * speed * 0.65F;
         root.getChild("ll").xRot = Mth.cos(walk) * speed * 0.65F;
         root.getChild("cape").xRot = 0.12F + speed * 0.25F + Mth.sin(time * 0.08F) * 0.035F;
         float[] c = COLORS[i];
         int color = (0xFF << 24) | ((int)(c[0] * 255.0F) << 16) | ((int)(c[1] * 255.0F) << 8) | (int)(c[2] * 255.0F);
         root.render(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(ArcaneRenderer.WHITE)), light, OverlayTexture.NO_OVERLAY, color);
      }

      for (boolean left : new boolean[]{false, true}) {
         ItemStack stack = left ? p.getOffhandItem() : p.getMainHandItem();
         if (!stack.isEmpty() && !stack.is(OpenInvokerNeoforged.SCYTHE.value()) && !stack.is(OpenInvokerNeoforged.REFRESHER.value())) {
            pose.pushPose();
            this.roots.get(0).getChild(left ? "left" : "right").translateAndRotate(pose);
            pose.translate(0.0, 0.65, 0.0);
            pose.mulPose(Axis.XP.rotationDegrees(-90.0F));
            pose.mulPose(Axis.YP.rotationDegrees(180.0F));
            Minecraft.getInstance()
               .getEntityRenderDispatcher()
               .getItemInHandRenderer()
               .renderItem(p, stack, left ? ItemDisplayContext.THIRD_PERSON_LEFT_HAND : ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, left, pose, buffers, light);
            pose.popPose();
         }
      }
   }

   public void hand(PoseStack pose, MultiBufferSource buffers, boolean left, float swing) {
      pose.pushPose();
      pose.translate(left ? -0.5 : 0.5, -0.5 - Mth.sin(swing * (float) Math.PI) * 0.12, -0.8);
      pose.mulPose(Axis.XP.rotationDegrees(-20.0F));
      ArcaneRenderer.box(pose, buffers, 0.0F, 0.0F, 0.0F, 0.22F, 0.42F, 0.23F, 0.3F, 0.075F, 0.43F, 1.0F, 0.0F);
      ArcaneRenderer.box(pose, buffers, 0.0F, 0.2F, 0.0F, 0.23F, 0.06F, 0.24F, 0.95F, 0.68F, 0.23F, 1.0F, 0.0F);
      ArcaneRenderer.box(pose, buffers, 0.0F, 0.27F, 0.0F, 0.17F, 0.12F, 0.18F, 0.88F, 0.73F, 0.62F, 1.0F, 0.0F);
      pose.popPose();
   }
}