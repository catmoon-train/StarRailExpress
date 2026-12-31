package io.wifi.starrailexpress.game.modes.funny.nianshou;

import io.wifi.StarRailExpressID;
import net.minecraft.resources.ResourceLocation;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** 一局的安全期地图、预约和战斗救援。网络入口常驻，世界、玩家与候选只由当前局持有。 */
public final class NianSpawns {
    private static final int MAX_SITES = 32;
    private final ServerLevel level;
    private final UUID roundId;
    private final NianSpawnScan scan;
    private final NianSpawnBookings bookings;
    private final Map<UUID, ServerPlayer> viewers = new LinkedHashMap<>();
    private final Map<UUID, Long> lastPick = new HashMap<>();
    private Map<UUID, Vec3> homes = Map.of();
    private boolean deployed, closed, dirty;
    private int review;

    public NianSpawns(ServerLevel level, UUID roundId) {
        this.level = level;
        this.roundId = roundId;
        this.scan = new NianSpawnScan(level);
        this.bookings = new NianSpawnBookings(roundId);
    }

    public static void register() {
        PayloadTypeRegistry.playS2C().register(Snapshot.ID, Snapshot.CODEC);
        PayloadTypeRegistry.playC2S().register(Request.ID, Request.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Request.ID, (request, context) -> context.server().execute(() -> {
            ServerPlayer sender = context.player();
            var round = SRENianShouGameMode.currentRound(sender.serverLevel());
            var spawns = round == null ? null : round.openSpawns(sender);
            if (spawns != null) spawns.request(sender, request);
        }));
    }

    private void request(ServerPlayer sender, Request request) {
        UUID owner = sender.getUUID();
        if (closed || deployed || sender.serverLevel() != level || sender.hasDisconnected()
                || viewers.get(owner) != sender || !roundId.equals(request.roundId)) return;
        if (request.id == 0) {
            dirty = true;
            return;
        }
        if (!bookings.sites.containsKey(request.id) || lastPick.getOrDefault(owner, Long.MIN_VALUE) == level.getGameTime())
            return;
        lastPick.put(owner, level.getGameTime());
        // 同一刻多次点击只复核一次；拒绝改选不能先释放原预约。响应合并到下一次安全期同步。
        if (!bookings.taken(owner, request.id)) {
            var world = new NianSpawnScan.World(level, viewers.values());
            var space = world.space(sender, bookings.others(owner));
            if (!bookings.choose(request.roundId, owner, request.id, space::valid)) bookings.discard(request.id);
        }
        dirty = true;
    }

    public void tick(List<ServerPlayer> beasts, int remainingTicks) {
        if (closed || deployed || remainingTicks <= 0) return;
        for (var player : List.copyOf(viewers.values())) {
            if (!beasts.contains(player)) leave(player);
        }
        for (var player : beasts) if (viewers.put(player.getUUID(), player) != player) dirty = true;
        bookings.retain(viewers.keySet());
        if (beasts.isEmpty()) return;

        int target = Math.clamp(beasts.size() * 2, 12, MAX_SITES);
        if (bookings.sites.size() < target || remainingTicks % 10 == 0) {
            var world = new NianSpawnScan.World(level, beasts);
            var space = world.space(beasts.size() == 1 ? beasts.getFirst() : null, List.of());
            if (remainingTicks % 10 == 0 && !bookings.sites.isEmpty()) {
                var ids = List.copyOf(bookings.sites.keySet());
                int id = ids.get(Math.floorMod(review++, ids.size()));
                if (!space.valid(bookings.sites.get(id))) {
                    bookings.discard(id);
                    dirty = true;
                }
            }
            if (bookings.sites.size() < target) {
                Vec3 site = scan.search(world, space, bookings::separate, false);
                if (site != null) {
                    bookings.offer(site);
                    dirty = true;
                }
            }
        }
        if (dirty || remainingTicks % 20 == 0) {
            for (ServerPlayer player : beasts) {
                UUID owner = player.getUUID();
                var sites = bookings.sites.entrySet().stream().map(e ->
                        new Site(e.getKey(), e.getValue(), bookings.taken(owner, e.getKey()))).toList();
                send(player, new Snapshot(roundId, remainingTicks, bookings.selected(owner), sites));
            }
            dirty = false;
        }
    }

    /** 先复核整组，再以旁观身份归还镜头、落位；出战资格只由本局统一开启。 */
    boolean deploy(List<ServerPlayer> beasts) {
        if (closed || deployed || beasts.isEmpty() || beasts.stream().anyMatch(p -> !p.isSpectator()
                || p.serverLevel() != level || !p.isAlive() || p.hasDisconnected())) return false;
        dismissAll();
        var live = new LinkedHashMap<UUID, ServerPlayer>();
        for (var player : beasts) live.put(player.getUUID(), player);
        bookings.retain(live.keySet());
        var world = new NianSpawnScan.World(level, beasts);
        homes = bookings.plan(List.copyOf(live.keySet()), (id, placed) -> world.space(live.get(id), placed),
                space -> scan.search(world, space, p -> true, true));
        if (homes.size() != beasts.size()) return false;
        live.forEach((id, player) -> {
            player.setCamera(player);
            move(player, homes.get(id));
        });
        deployed = true;
        bookings.retain(List.of());
        return true;
    }

    /** 不信任旧落点；原位失效时试其它候选或局部补搜，绝不回退到未经检查的房间坐标。 */
    public boolean rescue(ServerPlayer beast) {
        if (closed || !deployed || beast.serverLevel() != level || !beast.isAlive() || beast.isSpectator()
                || beast.hasDisconnected() || !homes.containsKey(beast.getUUID())) return false;
        var beasts = level.players().stream().filter(p -> homes.containsKey(p.getUUID())
                && p.isAlive() && !p.isSpectator()).toList();
        var world = new NianSpawnScan.World(level, beasts);
        var space = world.space(beast, List.of());
        Vec3 point = homes.get(beast.getUUID());
        if (!space.valid(point)) {
            point = bookings.sites.values().stream().filter(space::valid).findFirst()
                    .orElseGet(() -> scan.search(world, space, p -> true, true));
        }
        if (point == null) return false;
        move(beast, point);
        return true;
    }

    private static void move(ServerPlayer player, Vec3 feet) {
        player.stopRiding();
        player.stopSleeping();
        player.teleportTo(feet.x, feet.y, feet.z);
        player.setDeltaMovement(Vec3.ZERO);
        player.hurtMarked = true;
        player.fallDistance = 0;
        player.clearFire();
    }

    private static void send(ServerPlayer player, Snapshot state) {
        if (!player.hasDisconnected() && ServerPlayNetworking.canSend(player, Snapshot.ID))
            ServerPlayNetworking.send(player, state);
    }

    private void dismiss(ServerPlayer player) { send(player, new Snapshot(roundId, 0, 0, List.of())); }

    void leave(ServerPlayer player) {
        UUID id = player.getUUID();
        if (viewers.get(id) != player) return;
        viewers.remove(id);
        lastPick.remove(id);
        bookings.retain(viewers.keySet());
        dirty = true;
        dismiss(player);
    }

    private void dismissAll() {
        viewers.values().forEach(this::dismiss);
        viewers.clear();
        lastPick.clear();
    }

    public void close() {
        closed = true;
        dismissAll();
        bookings.retain(List.of());
        bookings.sites.clear();
        homes = Map.of();
    }

    /** 0 仅请求拉取最新地图；客户端没有传坐标、身份或时间的字段。 */
    public record Request(UUID roundId, int id) implements CustomPacketPayload {
        public static final Type<Request> ID = new Type<>(ResourceLocation.fromNamespaceAndPath(StarRailExpressID.MOD_ID, "nian_spawn_pick"));
        public static final StreamCodec<FriendlyByteBuf, Request> CODEC = StreamCodec.of(
                (buf, data) -> { buf.writeUUID(data.roundId); buf.writeVarInt(data.id); },
                buf -> new Request(buf.readUUID(), buf.readVarInt()));
        @Override public Type<Request> type() { return ID; }
    }

    public record Site(int id, Vec3 feet, boolean reserved) {}

    public record Snapshot(UUID roundId, int remainingTicks, int selectedId, List<Site> sites) implements CustomPacketPayload {
        public static final Type<Snapshot> ID = new Type<>(ResourceLocation.fromNamespaceAndPath(StarRailExpressID.MOD_ID, "nian_spawn_map"));
        public static final StreamCodec<FriendlyByteBuf, Snapshot> CODEC = StreamCodec.of(Snapshot::write, Snapshot::read);

        public Snapshot {
            if (sites.size() > MAX_SITES) throw new IllegalArgumentException("年兽候选点过多");
            sites = List.copyOf(sites);
        }

        private static void write(FriendlyByteBuf buf, Snapshot data) {
            buf.writeUUID(data.roundId);
            buf.writeVarInt(data.remainingTicks);
            buf.writeVarInt(data.selectedId);
            buf.writeVarInt(data.sites.size());
            for (var site : data.sites) {
                buf.writeVarInt(site.id);
                buf.writeDouble(site.feet.x);
                buf.writeDouble(site.feet.y);
                buf.writeDouble(site.feet.z);
                buf.writeBoolean(site.reserved);
            }
        }

        private static Snapshot read(FriendlyByteBuf buf) {
            UUID roundId = buf.readUUID();
            int ticks = buf.readVarInt(), selected = buf.readVarInt(), count = buf.readVarInt();
            if (count < 0 || count > MAX_SITES) throw new IllegalArgumentException("年兽候选点数量无效");
            var sites = new ArrayList<Site>(count);
            for (int i = 0; i < count; i++) {
                int id = buf.readVarInt();
                Vec3 feet = new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble());
                if (id <= 0 || !Double.isFinite(feet.lengthSqr())) throw new IllegalArgumentException("年兽候选点无效");
                sites.add(new Site(id, feet, buf.readBoolean()));
            }
            return new Snapshot(roundId, ticks, selected, sites);
        }

        @Override public Type<Snapshot> type() { return ID; }
    }
}
