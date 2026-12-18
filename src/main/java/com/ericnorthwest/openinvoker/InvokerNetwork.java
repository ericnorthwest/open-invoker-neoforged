package com.ericnorthwest.openinvoker;

import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public final class InvokerNetwork {
   public static void register(RegisterPayloadHandlersEvent event) {
      var registrar = event.registrar("1");
      registrar.playToServer(Request.TYPE, Request.STREAM_CODEC, InvokerNetwork::handleRequest);
      registrar.playToClient(Snapshot.TYPE, Snapshot.STREAM_CODEC, InvokerNetwork::handleSnapshot);
      registrar.playToClient(HexStatus.TYPE, HexStatus.STREAM_CODEC, InvokerNetwork::handleHexStatus);
   }

   private static void handleRequest(Request m, IPayloadContext ctx) {
      if (ctx.player() instanceof ServerPlayer p) {
         ctx.enqueueWork(() -> InvokerLogic.request(p, m.action(), m.alt()));
      }
   }

   private static void handleSnapshot(Snapshot m, IPayloadContext ctx) {
      ctx.enqueueWork(() -> com.ericnorthwest.openinvoker.client.InvokerClient.accept(m));
   }

   private static void handleHexStatus(HexStatus m, IPayloadContext ctx) {
      ctx.enqueueWork(() -> com.ericnorthwest.openinvoker.client.HexRenderer.accept(m));
   }

   public static void hex(LivingEntity target, int ticks) {
      PacketDistributor.sendToPlayersTrackingEntityAndSelf(target, new HexStatus(target.getUUID(), ticks));
   }

   public static void hexTo(ServerPlayer observer, LivingEntity target) {
      MobEffectInstance effect = target.getEffect(OpenInvokerNeoforged.HEX);
      if (effect != null) {
         PacketDistributor.sendToPlayer(observer, new HexStatus(target.getUUID(), effect.getDuration()));
      }
   }

   public static void sync(ServerPlayer p) {
      PacketDistributor.sendToPlayersTrackingEntityAndSelf(p, Snapshot.of(p));
   }

   public static void syncTo(ServerPlayer observer, ServerPlayer p) {
      PacketDistributor.sendToPlayer(observer, Snapshot.of(p));
   }

   public record HexStatus(UUID entity, int ticks) implements CustomPacketPayload {
      public static final CustomPacketPayload.Type<HexStatus> TYPE = new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath("openinvoker", "hex_status"));
      public static final StreamCodec<FriendlyByteBuf, HexStatus> STREAM_CODEC = StreamCodec.composite(
         UUIDUtil.STREAM_CODEC,
         HexStatus::entity,
         ByteBufCodecs.VAR_INT,
         HexStatus::ticks,
         HexStatus::new
      );

      @Override
      public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
         return TYPE;
      }
   }

   public record Request(int action, boolean alt) implements CustomPacketPayload {
      public static final CustomPacketPayload.Type<Request> TYPE = new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath("openinvoker", "request"));
      public static final StreamCodec<FriendlyByteBuf, Request> STREAM_CODEC = StreamCodec.composite(
         ByteBufCodecs.VAR_INT,
         Request::action,
         ByteBufCodecs.BOOL,
         Request::alt,
         Request::new
      );

      public Request(int action) {
         this(action, false);
      }

      @Override
      public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
         return TYPE;
      }
   }

   public record Snapshot(
      UUID player,
      boolean active,
      boolean practice,
      int[] orbs,
      int first,
      int second,
      int[] cooldowns,
      int ghost,
      int castTicks,
      int xp,
      int quas,
      int wex,
      int exort,
      int upgrades
   ) implements CustomPacketPayload {
      public static final CustomPacketPayload.Type<Snapshot> TYPE = new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath("openinvoker", "snapshot"));

      static Snapshot of(ServerPlayer p) {
         InvokerState s = InvokerLogic.state(p);
         return new Snapshot(
            p.getUUID(),
            s.active,
            s.practice,
            (int[])s.orbs.clone(),
            s.first,
            s.second,
            (int[])s.cooldowns.clone(),
            s.ghost,
            s.castTicks,
            s.xp,
            s.quas,
            s.wex,
            s.exort,
            s.upgrades
         );
      }

      public static final StreamCodec<FriendlyByteBuf, Snapshot> STREAM_CODEC = new StreamCodec<>() {
         @Override
         public void encode(FriendlyByteBuf buf, Snapshot m) {
            buf.writeUUID(m.player());
            buf.writeBoolean(m.active());
            buf.writeBoolean(m.practice());

            for (int o : m.orbs()) {
               buf.writeByte(o);
            }

            buf.writeByte(m.first());
            buf.writeByte(m.second());

            for (int cd : m.cooldowns()) {
               buf.writeVarInt(cd);
            }

            buf.writeVarInt(m.ghost());
            buf.writeVarInt(m.castTicks());
            buf.writeVarInt(m.xp());
            buf.writeByte(m.quas());
            buf.writeByte(m.wex());
            buf.writeByte(m.exort());
            buf.writeByte(m.upgrades());
         }

         @Override
         public Snapshot decode(FriendlyByteBuf buf) {
            UUID p = buf.readUUID();
            boolean a = buf.readBoolean();
            boolean pr = buf.readBoolean();
            int[] o = new int[]{buf.readByte(), buf.readByte(), buf.readByte()};
            int f = buf.readByte();
            int s = buf.readByte();
            int[] c = new int[10];

            for (int i = 0; i < 10; i++) {
               c[i] = buf.readVarInt();
            }

            return new Snapshot(
               p,
               a,
               pr,
               o,
               f,
               s,
               c,
               buf.readVarInt(),
               buf.readVarInt(),
               buf.readVarInt(),
               buf.readUnsignedByte(),
               buf.readUnsignedByte(),
               buf.readUnsignedByte(),
               buf.readUnsignedByte()
            );
         }
      };

      @Override
      public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
         return TYPE;
      }
   }
}