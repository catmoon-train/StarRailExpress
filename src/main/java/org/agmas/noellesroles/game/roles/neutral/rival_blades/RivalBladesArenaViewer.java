package org.agmas.noellesroles.game.roles.neutral.rival_blades;

import io.wifi.starrailexpress.content.block.SecurityMonitorBlock;
import io.wifi.starrailexpress.mixin.server.ChunkMapInvoker;
import io.wifi.starrailexpress.network.SecurityCameraModePayload;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundSetChunkCacheCenterPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.init.ModItems;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/** 临时斗场共用的观战终端；只推送斗场区块，不移动观战者本体。 */
public final class RivalBladesArenaViewer {
    private static final String ARENA = "rival_blades_arena";
    private static final String OWNER = "rival_blades_viewer";
    private static final Map<ServerLevel, ArenaView> ARENAS = new IdentityHashMap<>();
    private static final Map<ServerPlayer, Session> SESSIONS = new IdentityHashMap<>();
    /** 每 tick 复用的「待退出观战」缓冲，避免每 tick 新建集合。 */
    private static final List<ServerPlayer> PENDING_STOP = new ArrayList<>(8);
    private static final float[] YAW = {-45, 45, 135, -135};

    private RivalBladesArenaViewer() { }

    public static void register() {
        PayloadTypeRegistry.playC2S().register(Control.ID, Control.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Control.ID, (packet, context) -> {
            ServerPlayer player = context.player();
            switch (packet.action()) {
                case Control.NEXT -> use(player, false);
                case Control.PREVIOUS -> use(player, true);
                case Control.DROP -> {
                    if (!player.isSpectator()) return;
                    int slot = viewerSlot(player);
                    if (slot >= 0) {
                        player.getInventory().removeItemNoUpdate(slot);
                        player.getInventory().setChanged();
                        stopViewing(player);
                    }
                }
                default -> { }
            }
        });
        ServerTickEvents.END_WORLD_TICK.register(RivalBladesArenaViewer::tick);
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ArenaView arena = activeView(handler.player.serverLevel());
            if (arena != null) giveViewer(handler.player, arena);
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> SESSIONS.remove(handler.player));
    }

    /** 在斗场建好且 activeOrigin 可见后调用；同一场斗场内每名玩家只发放一次。 */
    public static void onArenaOpened(ServerLevel level) {
        BlockPos origin = RivalBladesArena.activeOrigin(level);
        if (origin == null || ARENAS.containsKey(level)) return;
        ArenaView arena = new ArenaView(origin);
        ARENAS.put(level, arena);
        for (ServerPlayer player : level.players()) giveViewer(player, arena);
    }

    /** 与双刃互斥的独立对决复用同一物品、切镜输入和跟踪会话。 */
    public interface Broadcast {
        boolean canWatch(ServerPlayer player);
        void prepareViewer(ItemStack stack);
        void startWatching(ServerPlayer player, int angle, boolean entering);
        CustomPacketPayload forAngle(CustomPacketPayload payload, int angle);
        void stopWatching(ServerPlayer player);
    }

    public static void openBroadcast(ServerLevel level, BlockPos origin, int size, int height, Broadcast feed) {
        if (ARENAS.containsKey(level)) return;
        ArenaView arena = new ArenaView(origin, size, height, feed);
        ARENAS.put(level, arena);
        for (ServerPlayer player : level.players()) giveViewer(player, arena);
    }

    public static void broadcast(Broadcast feed, CustomPacketPayload payload) {
        for (var entry : SESSIONS.entrySet()) {
            ServerPlayer viewer = entry.getKey();
            Session session = entry.getValue();
            if (session.arena.feed == feed && !viewer.hasDisconnected() && viewer.serverLevel() == session.level)
                ServerPlayNetworking.send(viewer, feed.forAngle(payload, session.angle));
        }
    }

    public static void closeBroadcast(ServerLevel level, @Nullable Broadcast feed) {
        ArenaView arena = ARENAS.get(level);
        if (arena != null && arena.feed == feed) close(level, arena);
    }

    /** 先退出观战再拆除斗场；可在清除 activeOrigin 之前或之后调用。 */
    public static void onArenaClosed(ServerLevel level) {
        closeBroadcast(level, null);
    }

    private static void close(ServerLevel level, ArenaView arena) {
        ARENAS.remove(level);
        for (ServerPlayer player : List.copyOf(SESSIONS.keySet())) {
            if (SESSIONS.get(player).arena == arena) stopViewing(player);
        }
        for (ServerPlayer player : level.players()) {
            var inventory = player.getInventory();
            for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
                ItemStack stack = inventory.getItem(slot);
                if (stack.is(ModItems.RIVAL_BLADES_VIEWER)) stack.setCount(0);
            }
            ItemStack carried = player.containerMenu.getCarried();
            if (carried.is(ModItems.RIVAL_BLADES_VIEWER)) carried.setCount(0);
        }
    }

    private static void giveViewer(ServerPlayer player, ArenaView arena) {
        if (arena.issued.contains(player.getUUID()) || player.getInventory().getFreeSlot() < 0) return;
        if (arena.feed != null && !arena.feed.canWatch(player)) return;
        ItemStack stack = ModItems.RIVAL_BLADES_VIEWER.getDefaultInstance();
        CompoundTag tag = new CompoundTag();
        tag.putUUID(ARENA, arena.id);
        tag.putUUID(OWNER, player.getUUID());
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        if (arena.feed != null) arena.feed.prepareViewer(stack);
        if (player.getInventory().add(stack)) arena.issued.add(player.getUUID());
    }

    private static @Nullable ArenaView activeView(ServerLevel level) {
        ArenaView arena = ARENAS.get(level);
        return arena != null && (arena.feed != null || arena.origin.equals(RivalBladesArena.activeOrigin(level))) ? arena : null;
    }

    public static boolean isValidViewer(ServerPlayer player, ItemStack stack) {
        if (!stack.is(ModItems.RIVAL_BLADES_VIEWER)) return false;
        ArenaView arena = activeView(player.serverLevel());
        if (arena == null || arena.feed != null && !arena.feed.canWatch(player)) return false;
        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        return tag.hasUUID(ARENA) && arena.id.equals(tag.getUUID(ARENA))
                && tag.hasUUID(OWNER) && player.getUUID().equals(tag.getUUID(OWNER));
    }

    private static int viewerSlot(ServerPlayer player) {
        var inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            if (isValidViewer(player, inventory.getItem(slot))) return slot;
        }
        return -1;
    }

    public static boolean use(ServerPlayer player, boolean previous) {
        ArenaView arena = activeView(player.serverLevel());
        Session session = SESSIONS.get(player);
        boolean hasViewer = session != null || player.isSpectator() ? viewerSlot(player) >= 0
                : isValidViewer(player, player.getMainHandItem()) || isValidViewer(player, player.getOffhandItem());
        if (arena == null || !hasViewer || !player.isAlive() || player.isSleeping()
                || player.getCamera() != player || !ServerPlayNetworking.canSend(player, SecurityCameraModePayload.ID)) {
            return false;
        }
        long now = player.serverLevel().getGameTime();
        boolean entering = session == null;
        if (session == null) {
            if (previous) return false;
            // 不使用实体相机：原版 ServerPlayer.setCamera 会把玩家本体传送到目标处。
            SecurityMonitorBlock.leaveCameraTracking(player);
            session = new Session(player.serverLevel(), arena);
            SESSIONS.put(player, session);
            var chunkMap = chunkMap(player.serverLevel());
            // 先按旧缓存中心卸载原视图，再切中心；即使本体就在斗场内也要重发重叠区块。
            chunkMap.sre$applyChunkTrackingView(player, ChunkTrackingView.EMPTY);
            player.connection.send(new ClientboundSetChunkCacheCenterPacket(arena.center.x, arena.center.z));
            chunkMap.sre$applyChunkTrackingView(player, arena.chunks);
        } else {
            if (session.arena != arena || now < session.nextSwitch) return true;
            session.angle = nextAngle(session.angle, previous);
        }
        session.nextSwitch = now + 4;
        int edge = arena.size - 3;
        int x = session.angle == 0 || session.angle == 3 ? 2 : edge;
        int z = session.angle < 2 ? 2 : edge;
        BlockPos cameraPos = arena.feed == null ? arena.origin.offset(x, arena.height - 2, z)
                : broadcastCamera(arena.origin, arena.size, session.angle);
        // 启用远端画面之前先绑定演员；否则首帧可能直接画出玩家皮肤。
        if (arena.feed != null) arena.feed.startWatching(player, session.angle, entering);
        // 机位包只发给请求者本人，并写明归属玩家：客户端会校验「这是不是我的包」，
        // 这样即便将来有人把机位包广播出去，也只可能影响本人。
        ServerPlayNetworking.send(player, new SecurityCameraModePayload(true, cameraPos, arena.origin,
                arena.feed == null ? YAW[session.angle] : broadcastYaw(session.angle), session.angle, true, player.getUUID()));
        return true;
    }

    /** 仅退出自己的斗场观战；普通监控台保留原本的退出行为。 */
    public static boolean stopViewing(ServerPlayer player) {
        Session session = SESSIONS.remove(player);
        if (session == null) return false;
        if (player.hasDisconnected()) return true;
        if (player.serverLevel() == session.level) {
            var chunkMap = chunkMap(session.level);
            // 先在客户端缓存仍指向斗场时卸载斗场，再恢复本体周围的区块和实体。
            chunkMap.sre$applyChunkTrackingView(player, ChunkTrackingView.EMPTY);
            chunkMap.sre$updateChunkTracking(player);
            session.level.getChunkSource().move(player);
        }
        ServerPlayNetworking.send(player, new SecurityCameraModePayload(false, BlockPos.ZERO, BlockPos.ZERO,
                0, -1, true, player.getUUID()));
        if (session.arena.feed != null) session.arena.feed.stopWatching(player);
        return true;
    }

    private static ChunkMapInvoker chunkMap(ServerLevel level) {
        return (ChunkMapInvoker) level.getChunkSource().chunkMap;
    }

    private static void tick(ServerLevel level) {
        ArenaView arena = ARENAS.get(level);
        if (arena == null) return;
        if (activeView(level) == null) {
            onArenaClosed(level);
            return;
        }
        boolean slowCheck = level.getGameTime() % 20 == 0;
        if (slowCheck) {
            for (ServerPlayer player : level.players()) giveViewer(player, arena);
        }
        // 复用缓冲区：每 tick 新建一份会话列表会产生无谓的 GC 压力，
        // 这里改成遍历活动集合、把要退出的玩家记进复用列表，循环结束后再统一移除。
        List<ServerPlayer> pendingStop = PENDING_STOP;
        pendingStop.clear();
        for (ServerPlayer player : SESSIONS.keySet()) {
            Session session = SESSIONS.get(player);
            if (session.level != level) continue;
            if (player.isRemoved() || player.serverLevel() != level || !player.isAlive() || player.isSleeping()
                    || player.getCamera() != player || (slowCheck && viewerSlot(player) < 0)) {
                // 观战器是否还在身上只需每秒查一次：清背包扫描在每 tick 做太浪费，
                // 丢件后最多 1 秒退出观战，玩家感知不到。
                pendingStop.add(player);
                continue;
            }
            // 原版在区块实际发出后才允许跟踪该区块里的实体。
            int pending = 0;
            for (ChunkPos chunk : arena.chunks.positions) {
                if (player.connection.chunkSender.isPending(chunk.toLong())) pending++;
            }
            if (session.pending != pending || slowCheck) {
                session.pending = pending;
                level.getChunkSource().move(player);
            }
        }
        for (ServerPlayer player : pendingStop) {
            stopViewing(player);
        }
        pendingStop.clear();
    }

    public static boolean overridesChunkTracking(ServerPlayer player) {
        Session session = SESSIONS.get(player);
        return session != null && session.level == player.serverLevel();
    }

    public static Vec3 entityTrackingOrigin(ServerPlayer player, Entity entity, Vec3 original) {
        Session session = SESSIONS.get(player);
        if (session != null && session.level == player.serverLevel() && session.level == entity.level()) {
            BlockPos origin = session.arena.origin;
            int size = session.arena.size;
            if (entity.getX() >= origin.getX() && entity.getX() < origin.getX() + size
                    && entity.getY() >= origin.getY() && entity.getY() < origin.getY() + session.arena.height
                    && entity.getZ() >= origin.getZ() && entity.getZ() < origin.getZ() + size) {
                return new Vec3(origin.getX() + size / 2.0, origin.getY(), origin.getZ() + size / 2.0);
            }
        }
        return original;
    }

    static int nextAngle(int angle, boolean previous) {
        return Math.floorMod(angle + (previous ? -1 : 1), YAW.length);
    }

    // 跟拍数据与远端实体到达之前，也必须能看到四个不同的固定视角。沿街道取景，不把相机埋进四角楼房。
    static BlockPos broadcastCamera(BlockPos origin, int size, int angle) {
        BlockPos center = origin.offset(size / 2, 0, size / 2);
        return switch (angle) {
            case 1 -> center.offset(-19, 7, 0);
            case 2 -> center.offset(19, 7, 0);
            case 3 -> center.offset(0, 14, -27);
            default -> center.offset(0, 10, 21);
        };
    }

    static float broadcastYaw(int angle) {
        return switch (angle) { case 1 -> -90; case 2 -> 90; case 3 -> 0; default -> 180; };
    }

    static List<ChunkPos> cameraChunks(BlockPos origin) {
        return cameraChunks(origin, RivalBladesArenaLayout.SIZE);
    }

    // Sodium 的每个渲染区块都需要八邻域；加载票据由对应战场持有。
    static List<ChunkPos> cameraChunks(BlockPos origin, int size) {
        return ChunkPos.rangeClosed(new ChunkPos(origin.offset(-16, 0, -16)),
                new ChunkPos(origin.offset(size - 1 + 16, 0, size - 1 + 16))).toList();
    }

    private static final class ArenaView {
        final UUID id = UUID.randomUUID();
        final BlockPos origin;
        final int size, height;
        final @Nullable Broadcast feed;
        final ChunkPos center;
        final ArenaChunks chunks;
        final Set<UUID> issued = new HashSet<>();

        ArenaView(BlockPos origin) {
            this(origin, RivalBladesArena.SIZE, RivalBladesArena.HEIGHT, null);
        }

        ArenaView(BlockPos origin, int size, int height, @Nullable Broadcast feed) {
            this.origin = origin;
            this.size = size;
            this.height = height;
            this.feed = feed;
            center = new ChunkPos(origin.offset(size / 2, 0, size / 2));
            chunks = new ArenaChunks(cameraChunks(origin, size));
        }
    }

    private record ArenaChunks(List<ChunkPos> positions) implements ChunkTrackingView {
        @Override public boolean contains(int x, int z, boolean searchAll) {
            return positions.contains(new ChunkPos(x, z));
        }

        @Override public void forEach(Consumer<ChunkPos> consumer) {
            positions.forEach(consumer);
        }
    }

    private static final class Session {
        final ServerLevel level;
        final ArenaView arena;
        /**
         * 当前机位序号：<b>每个玩家各自一份</b>（Session 以玩家为单位存放）。
         * <p>
         * 这里绝不能改成全局静态字段或按斗场共享，否则一个人切机位会连带改掉
         * 其它所有观战者的视角。
         */
        int angle;
        int pending = -1;
        long nextSwitch;

        Session(ServerLevel level, ArenaView arena) {
            this.level = level;
            this.arena = arena;
        }
    }

    /** 客户端仅可请求切换视角或丢弃自己的终端，不能提交坐标。 */
    public record Control(int action) implements CustomPacketPayload {
        public static final int NEXT = 0;
        public static final int PREVIOUS = 1;
        public static final int DROP = 2;
        public static final Type<Control> ID = new Type<>(ResourceLocation.fromNamespaceAndPath(
                "noellesroles", "rival_blades_viewer_control"));
        public static final StreamCodec<FriendlyByteBuf, Control> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Control::action, Control::new);

        @Override public Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }
}
