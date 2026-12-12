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
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.christmas.role.SantaHandler;

import java.util.ArrayList;
import java.util.List;

/** 每位玩家独立构造的下行快照与视觉特效包；绝不广播职业私有信息。 */
public final class ChristmasNetwork {
    private static final int MAX_ENTRIES = 128;
    private static boolean registered;
    private ChristmasNetwork() {}

    public record Wish(String name, BlockPos position) {}

    public record Snapshot(ResourceLocation dimension, boolean active, int bombTicks,
                           int cheer, int cheerTarget, boolean miracleReady, boolean miracleLit,
                           int treeLevel, int treeOrnaments, int treeOrnamentTarget,
                           List<BlockPos> fakeGifts, List<BlockPos> trappedTrees,
                           List<Wish> wishes) implements CustomPacketPayload {
        public static final Type<Snapshot> ID = new Type<>(Noellesroles.id("christmas_state"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Snapshot> CODEC = StreamCodec.ofMember(
                (packet, buf) -> {
                    buf.writeResourceLocation(packet.dimension());
                    buf.writeBoolean(packet.active());
                    buf.writeVarInt(packet.bombTicks());
                    buf.writeVarInt(packet.cheer());
                    buf.writeVarInt(packet.cheerTarget());
                    buf.writeBoolean(packet.miracleReady());
                    buf.writeBoolean(packet.miracleLit());
                    buf.writeVarInt(packet.treeLevel());
                    buf.writeVarInt(packet.treeOrnaments());
                    buf.writeVarInt(packet.treeOrnamentTarget());
                    buf.writeVarInt(packet.fakeGifts().size());
                    for (BlockPos pos : packet.fakeGifts()) buf.writeBlockPos(pos);
                    buf.writeVarInt(packet.trappedTrees().size());
                    for (BlockPos pos : packet.trappedTrees()) buf.writeBlockPos(pos);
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
                    int cheer = Math.clamp(buf.readVarInt(), 0, 10000);
                    int cheerTarget = Math.clamp(buf.readVarInt(), 0, 10000);
                    boolean miracleReady = buf.readBoolean();
                    boolean miracleLit = buf.readBoolean();
                    int treeLevel = Math.clamp(buf.readVarInt(), 0, 10);
                    int treeOrnaments = Math.clamp(buf.readVarInt(), 0, 1000);
                    int treeOrnamentTarget = Math.clamp(buf.readVarInt(), 0, 1000);
                    List<BlockPos> gifts = new ArrayList<>();
                    for (int i = 0, size = readSize(buf); i < size; i++) gifts.add(buf.readBlockPos());
                    List<BlockPos> trapped = new ArrayList<>();
                    for (int i = 0, size = readSize(buf); i < size; i++) trapped.add(buf.readBlockPos());
                    List<Wish> wishes = new ArrayList<>();
                    for (int i = 0, size = readSize(buf); i < size; i++) {
                        String name = buf.readUtf(128);
                        wishes.add(new Wish(name, buf.readBoolean() ? buf.readBlockPos() : null));
                    }
                    return new Snapshot(dimension, active, ticks, cheer, cheerTarget, miracleReady, miracleLit,
                            treeLevel, treeOrnaments, treeOrnamentTarget, gifts, trapped, wishes);
                });
        public Snapshot {
            fakeGifts = List.copyOf(fakeGifts);
            trappedTrees = List.copyOf(trappedTrees);
            wishes = List.copyOf(wishes);
        }
        @Override public Type<? extends CustomPacketPayload> type() { return ID; }
    }

    public record ConfettiBurstPayload(ResourceLocation dimension, double x, double y, double z,
                                       double dx, double dy, double dz, int style, int intensity) implements CustomPacketPayload {
        public static final Type<ConfettiBurstPayload> ID = new Type<>(Noellesroles.id("christmas_confetti_burst"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ConfettiBurstPayload> CODEC = StreamCodec.ofMember(
                (packet, buf) -> {
                    buf.writeResourceLocation(packet.dimension());
                    buf.writeDouble(packet.x());
                    buf.writeDouble(packet.y());
                    buf.writeDouble(packet.z());
                    buf.writeDouble(packet.dx());
                    buf.writeDouble(packet.dy());
                    buf.writeDouble(packet.dz());
                    buf.writeVarInt(packet.style());
                    buf.writeVarInt(packet.intensity());
                }, buf -> new ConfettiBurstPayload(
                        buf.readResourceLocation(),
                        buf.readDouble(), buf.readDouble(), buf.readDouble(),
                        buf.readDouble(), buf.readDouble(), buf.readDouble(),
                        buf.readVarInt(),
                        Math.clamp(buf.readVarInt(), 1, 5)
                ));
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
        PayloadTypeRegistry.playS2C().register(ConfettiBurstPayload.ID, ConfettiBurstPayload.CODEC);
    }

    public static void sendBurst(ServerLevel level, Vec3 origin, Vec3 dir, int style, int intensity) {
        Vec3 norm = dir.lengthSqr() > 1e-4 ? dir.normalize() : new Vec3(0, 1, 0);
        ConfettiBurstPayload payload = new ConfettiBurstPayload(
                level.dimension().location(), origin.x, origin.y, origin.z,
                norm.x, norm.y, norm.z, style, Math.clamp(intensity, 1, 5));
        for (ServerPlayer player : level.players()) {
            if (player.distanceToSqr(origin) <= 64 * 64 && ServerPlayNetworking.canSend(player, ConfettiBurstPayload.ID)) {
                ServerPlayNetworking.send(player, payload);
            }
        }
    }

    public static void sync(ServerLevel level) {
        var session = ChristmasRuntime.session(level);
        var game = SREGameWorldComponent.KEY.get(level);
        if (session == null || game.getGameStatus() != SREGameWorldComponent.GameStatus.ACTIVE) {
            syncEmpty(level);
            return;
        }
        int treeLevel = session.trees.level();
        int treeOrnaments = session.trees.ornaments();
        int treeOrnamentTarget = session.trees.ornamentTarget();
        for (ServerPlayer player : level.players()) {
            if (!ServerPlayNetworking.canSend(player, Snapshot.ID)) continue;
            if (!ChristmasRuntime.eligible(player)) {
                ServerPlayNetworking.send(player, empty(level));
                continue;
            }
            var role = game.getRole(player);
            ResourceLocation roleId = role == null ? null : role.identifier();
            List<BlockPos> gifts = List.of();
            List<BlockPos> trappedTrees = List.of();
            List<Wish> wishes = List.of();
            int cheer = 0;
            int cheerTarget = 0;
            boolean miracleReady = false;
            boolean miracleLit = false;
            if (Noellesroles.id("christmas_reindeer").equals(roleId)) {
                gifts = session.gifts.fakePositions(player).stream().limit(MAX_ENTRIES).toList();
                trappedTrees = session.trees.trappedPositions(player).stream().limit(MAX_ENTRIES).toList();
            } else if (Noellesroles.id("christmas_santa").equals(roleId)) {
                wishes = SantaHandler.wishlist(player).stream().limit(MAX_ENTRIES)
                        .map(name -> new Wish(name, positionOf(level, name))).toList();
                cheer = SantaHandler.cheer(player);
                cheerTarget = SantaHandler.cheerTarget(player);
                miracleReady = SantaHandler.canLightMiracle(player);
                miracleLit = SantaHandler.isMiracleLit(player);
            }
            int ticks = Math.clamp(session.bombs.remaining(player), 0, 72000);
            ServerPlayNetworking.send(player, new Snapshot(level.dimension().location(), true, ticks,
                    cheer, cheerTarget, miracleReady, miracleLit, treeLevel, treeOrnaments, treeOrnamentTarget,
                    gifts, trappedTrees, wishes));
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
        return new Snapshot(level.dimension().location(), false, 0, 0, 0, false, false, 1, 0, 1,
                List.of(), List.of(), List.of());
    }

    public static void syncEmpty(ServerLevel level) {
        Snapshot packet = empty(level);
        for (ServerPlayer player : level.players()) {
            if (ServerPlayNetworking.canSend(player, Snapshot.ID)) ServerPlayNetworking.send(player, packet);
        }
    }
}
