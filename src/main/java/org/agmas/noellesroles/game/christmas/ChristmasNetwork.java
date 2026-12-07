package org.agmas.noellesroles.game.christmas;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.christmas.role.SantaHandler;

import java.util.ArrayList;
import java.util.List;

/** 每位玩家独立构造的下行快照；绝不广播职业私有信息。 */
public final class ChristmasNetwork {
    private static final int MAX_ENTRIES = 128;
    private static boolean registered;
    private ChristmasNetwork() {}

    public record Wish(String name, BlockPos position) {}

    public record Snapshot(ResourceLocation dimension, boolean active, int bombTicks,
                           List<BlockPos> fakeGifts, List<Wish> wishes) implements CustomPacketPayload {
        public static final Type<Snapshot> ID = new Type<>(Noellesroles.id("christmas_state"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Snapshot> CODEC = StreamCodec.ofMember(
                (packet, buf) -> {
                    buf.writeResourceLocation(packet.dimension());
                    buf.writeBoolean(packet.active());
                    buf.writeVarInt(packet.bombTicks());
                    buf.writeVarInt(packet.fakeGifts().size());
                    for (BlockPos pos : packet.fakeGifts()) buf.writeBlockPos(pos);
                    buf.writeVarInt(packet.wishes().size());
                    for (Wish wish : packet.wishes()) {
                        buf.writeUtf(wish.name(), 128);
                        buf.writeBoolean(wish.position() != null);
                        if (wish.position() != null) buf.writeBlockPos(wish.position());
                    }
                }, buf -> {
                    ResourceLocation dimension = buf.readResourceLocation();
                    boolean active = buf.readBoolean();
                    int ticks = buf.readVarInt();
                    if (ticks < 0 || ticks > 72000) throw new IllegalArgumentException("Invalid Christmas countdown");
                    List<BlockPos> gifts = new ArrayList<>();
                    for (int i = 0, size = readSize(buf); i < size; i++) gifts.add(buf.readBlockPos());
                    List<Wish> wishes = new ArrayList<>();
                    for (int i = 0, size = readSize(buf); i < size; i++) {
                        String name = buf.readUtf(128);
                        wishes.add(new Wish(name, buf.readBoolean() ? buf.readBlockPos() : null));
                    }
                    return new Snapshot(dimension, active, ticks, gifts, wishes);
                });
        public Snapshot {
            fakeGifts = List.copyOf(fakeGifts);
            wishes = List.copyOf(wishes);
        }
        @Override public Type<? extends CustomPacketPayload> type() { return ID; }
    }

    private static int readSize(RegistryFriendlyByteBuf buf) {
        int size = buf.readVarInt();
        if (size < 0 || size > MAX_ENTRIES) throw new IllegalArgumentException("Invalid Christmas state size");
        return size;
    }

    public static void register() {
        if (registered) return;
        registered = true;
        PayloadTypeRegistry.playS2C().register(Snapshot.ID, Snapshot.CODEC);
    }

    public static void sync(ServerLevel level) {
        var session = ChristmasRuntime.session(level);
        var game = SREGameWorldComponent.KEY.get(level);
        if (session == null || game.getGameStatus() != SREGameWorldComponent.GameStatus.ACTIVE) {
            syncEmpty(level);
            return;
        }
        for (ServerPlayer player : level.players()) {
            if (!ServerPlayNetworking.canSend(player, Snapshot.ID)) continue;
            if (!ChristmasRuntime.eligible(player)) {
                ServerPlayNetworking.send(player, empty(level));
                continue;
            }
            var role = game.getRole(player);
            ResourceLocation roleId = role == null ? null : role.identifier();
            List<BlockPos> gifts = List.of();
            List<Wish> wishes = List.of();
            if (Noellesroles.id("christmas_reindeer").equals(roleId)) {
                gifts = session.gifts.fakePositions(player).stream().limit(MAX_ENTRIES).toList();
            } else if (Noellesroles.id("christmas_santa").equals(roleId)) {
                wishes = SantaHandler.wishlist(player).stream().limit(MAX_ENTRIES)
                        .map(name -> new Wish(name, positionOf(level, name))).toList();
            }
            int ticks = Math.clamp(session.bombs.remaining(player), 0, 72000);
            ServerPlayNetworking.send(player, new Snapshot(level.dimension().location(), true, ticks, gifts, wishes));
        }
    }

    private static BlockPos positionOf(ServerLevel level, String name) {
        for (ServerPlayer target : level.players()) {
            if (target.getGameProfile().getName().equals(name) && ChristmasRuntime.eligible(target)) {
                return target.blockPosition();
            }
        }
        return null;
    }

    private static Snapshot empty(ServerLevel level) {
        return new Snapshot(level.dimension().location(), false, 0, List.of(), List.of());
    }

    public static void syncEmpty(ServerLevel level) {
        Snapshot packet = empty(level);
        for (ServerPlayer player : level.players()) {
            if (ServerPlayNetworking.canSend(player, Snapshot.ID)) ServerPlayNetworking.send(player, packet);
        }
    }
}
