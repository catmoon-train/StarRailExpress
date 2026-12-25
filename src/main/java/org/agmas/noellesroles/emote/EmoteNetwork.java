package org.agmas.noellesroles.emote;

import io.netty.buffer.ByteBuf;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.cca.SREPlayerSkinsComponent;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

public final class EmoteNetwork {
    private static final EmoteCooldowns COOLDOWNS = new EmoteCooldowns();
    private static final StreamCodec<ByteBuf, String> ID = ByteBufCodecs.stringUtf8(EmoteWheel.MAX_ID);

    private EmoteNetwork() {}

    public record Request(boolean equip, int slot, String id) implements CustomPacketPayload {
        public static final Type<Request> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("noellesroles", "emote_request"));
        static final StreamCodec<ByteBuf, Request> CODEC = StreamCodec.composite(ByteBufCodecs.BOOL, Request::equip,
                ByteBufCodecs.VAR_INT, Request::slot, ID, Request::id, Request::new);
        @Override public Type<Request> type() { return TYPE; }
    }

    public record Played(int actor, String id) implements CustomPacketPayload {
        public static final Type<Played> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("noellesroles", "emote_played"));
        static final StreamCodec<ByteBuf, Played> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Played::actor, ID, Played::id, Played::new);
        @Override public Type<Played> type() { return TYPE; }
    }

    public static void register() {
        EmoteCatalog.register();
        PayloadTypeRegistry.playC2S().register(Request.TYPE, Request.CODEC);
        PayloadTypeRegistry.playS2C().register(Played.TYPE, Played.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Request.TYPE, (msg, ctx) -> handle(ctx.player(), msg));
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % 200 == 0) COOLDOWNS.expire(server.getTickCount());
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> COOLDOWNS.clear());
    }

    public static boolean canPlay(Player player) {
        return player != null && player.isAlive() && !player.isRemoved() && !player.isSpectator()
                && !player.isSleeping() && !player.isInvisible();
    }

    private static void handle(ServerPlayer player, Request msg) {
        if (!SREConfig.instance().isItemSkinEnabled || player.isRemoved() || msg.slot < 0 || msg.slot >= EmoteWheel.SIZE) return;
        var skins = SREPlayerSkinsComponent.KEY.get(player);
        var wheel = EmoteWheel.load(skins.getEquippedSkin(EmoteWheel.KEY));
        if (msg.equip) {
            var next = wheel.assign(msg.slot, msg.id, id -> EmoteCatalog.owned(player, id));
            if (!next.equals(wheel)) skins.setEquippedSkinForItemType(EmoteWheel.KEY, next.encode());
            return;
        }
        if (!canPlay(player) || !wheel.allows(msg.slot, msg.id, id -> EmoteCatalog.owned(player, id))) return;
        var kind = EmoteCatalog.get(msg.id).kind();
        if (!COOLDOWNS.use(player.getUUID(), kind, player.serverLevel().getServer().getTickCount())) return;
        var played = new Played(player.getId(), msg.id);
        send(player, played);
        for (var viewer : PlayerLookup.tracking(player)) {
            if (viewer != player && !player.isInvisibleTo(viewer)) send(viewer, played);
        }
    }

    private static void send(ServerPlayer viewer, Played played) {
        if (ServerPlayNetworking.canSend(viewer, Played.TYPE)) ServerPlayNetworking.send(viewer, played);
    }
}
