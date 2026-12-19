/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package org.agmas.noellesroles.game.train;
import io.wifi.utils.SreI18n;

import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMSounds;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.content.block_entity.scene.TrainDepartureBlockEntity;
import org.agmas.noellesroles.init.ModSceneBlocks;
import org.agmas.noellesroles.packet.TrainPackets;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 服务端列车调度：出发点方块在自身 tick 中登记配置，列车一旦发车就由本类统一推进。
 *
 * <p>这样列车驶离出发点后即使那个区块被卸载，也会继续沿直线行驶；同时不需要每 tick 扫描全世界方块。
 * 客户端只收到「发车 / 到站」两个包，具体位置由双方的游戏刻同步计算，不存在每 tick 的位置包。
 */
public final class TrainRuntime {
    /** 列车速度（格/刻）。 */
    public static final double SPEED_BLOCKS_PER_TICK = 0.75D;
    /** 鸣笛间隔：10 秒。 */
    private static final int HORN_INTERVAL_TICKS = 200;
    /** 鸣笛可听距离。 */
    private static final double HORN_RANGE_SQ = 48.0D * 48.0D;

    private static final Map<BlockPos, Departure> DEPARTURES = new LinkedHashMap<>();
    private static final List<Train> ACTIVE = new ArrayList<>();
    private static final AtomicInteger NEXT_ID = new AtomicInteger(1);

    private TrainRuntime() {
    }

    /**
     * 开局地图重置完成后调用：按「地图制作 / 重置阶段」收集好的出发点缓存登记配置。
     *
     * <p>以前这里是按游玩区逐区块读方块实体：区块没加载还要 {@code level.getChunk} 同步加载、
     * 甚至现场生成地形，几百个区块就能把主线程卡住十几秒；而且范围稍微对不上（比如游玩区 Y 范围
     * 和出发点高度不一致）就一个出发点都登记不到，玩家远离出发点时倒计时还会冻结。</p>
     *
     * <p>现在出发点配置统一随走地图方块的流程收集进 {@link TrainDepartureCache}：
     * {@code /tmm:game scan}（区域扫描）、{@code /tmm:game reset blocks copy}（逐格复制）、
     * 压缩地图包 {@code .sremap} 的加载与开局极速粘贴都会顺带写一份缓存。开局只读缓存登记，
     * 完全不碰区块；再对「已经加载」的区块用现成方块实体刷一次配置（让玩家刚在游戏里改过的
     * 间隔 / 模型立刻生效），这一步只调用 {@code getChunkNow}，绝不加载或生成区块。</p>
     */
    public static void registerDepartures(ServerLevel level) {
        DEPARTURES.clear();
        if (level == null) {
            return;
        }
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(level);
        long now = level.getGameTime();

        // 1) 制作阶段收集好的缓存：开局零扫描、零区块加载
        List<TrainDepartureCache.Entry> cached = TrainDepartureCache.loadArea(level,
                areas == null ? null : areas.mapName);
        int found = 0;
        for (TrainDepartureCache.Entry entry : cached) {
            if (registerCached(level, entry, now)) {
                found++;
            }
        }

        // 2) 已加载区块里的出发点：用当前方块实体配置刷新（不加载 / 生成任何区块）
        AABB playArea = null;
        if (areas != null) {
            AABB configured = areas.getPlayArea();
            if (configured != null && configured.getXsize() >= 2.0D && configured.getZsize() >= 2.0D) {
                playArea = configured;
            }
        }
        int scanned = 0;
        if (playArea != null) {
            int minChunkX = Mth.floor(playArea.minX) >> 4;
            int maxChunkX = Mth.floor(playArea.maxX) >> 4;
            int minChunkZ = Mth.floor(playArea.minZ) >> 4;
            int maxChunkZ = Mth.floor(playArea.maxZ) >> 4;
            for (int chunkZ = minChunkZ; chunkZ <= maxChunkZ; chunkZ++) {
                for (int chunkX = minChunkX; chunkX <= maxChunkX; chunkX++) {
                    LevelChunk chunk = level.getChunkSource().getChunkNow(chunkX, chunkZ);
                    if (chunk == null) {
                        continue;
                    }
                    scanned++;
                    for (BlockEntity be : chunk.getBlockEntities().values()) {
                        if (!(be instanceof TrainDepartureBlockEntity departure)) {
                            continue;
                        }
                        BlockPos pos = be.getBlockPos();
                        if (!playArea.contains(pos.getCenter())) {
                            continue;
                        }
                        boolean existed = DEPARTURES.containsKey(pos);
                        registerConfigured(level, pos, departure, now);
                        if (!existed) {
                            found++;
                        }
                    }
                }
            }
        }
        org.agmas.noellesroles.Noellesroles.LOGGER.info(
                SreI18n.tr("sre.auto.b9f999917db8"), scanned, found);
    }

    /** 按缓存里的一条出发点配置登记（配置未变时保留原有倒计时）。 */
    private static boolean registerCached(ServerLevel level, TrainDepartureCache.Entry entry, long now) {
        BlockPos pos = entry.pos();
        if (pos == null) {
            return false;
        }
        BlockPos key = pos.immutable();
        String model = entry.model == null ? "" : entry.model;
        int interval = entry.intervalTicks();
        boolean reversed = entry.reversed;
        float speed = entry.speedPerTick();
        BlockPos destination = entry.destination();
        Departure state = DEPARTURES.get(key);
        if (state == null || state.level != level || !Objects.equals(state.model, model)
                || state.interval != interval || state.reversed != reversed
                || Float.compare(state.speed, speed) != 0
                || !Objects.equals(state.destination, destination)) {
            DEPARTURES.put(key, new Departure(level, model, interval, destination, reversed, speed,
                    now + interval));
        }
        return true;
    }

    /**
     * 登记（或按最新配置刷新）一个出发点。配置未变时不重置倒计时，
     * 因此玩家靠近已加载的出发点不会让计时重新开始。
     */
    private static void registerConfigured(ServerLevel level, BlockPos pos,
            TrainDepartureBlockEntity be, long now) {
        String model = be.getModelFile();
        int interval = be.getIntervalTicks();
        boolean reversed = be.isReversed();
        float speed = be.getSpeed();
        BlockPos destination = be.getDestination();
        BlockPos key = pos.immutable();
        Departure state = DEPARTURES.get(key);
        if (state == null || state.level != level || !Objects.equals(state.model, model)
                || state.interval != interval || state.reversed != reversed
                || Float.compare(state.speed, speed) != 0
                || !Objects.equals(state.destination, destination)) {
            DEPARTURES.put(key, new Departure(level, model, interval, destination, reversed, speed,
                    now + interval));
        }
    }

    /** 出发点方块实体的 ticker 仍保留：只负责配置变更后的重新登记，不再推进发车。 */
    public static void tickDeparture(ServerLevel level, BlockPos pos, TrainDepartureBlockEntity be) {
        if (!GameUtils.isGameStarted) {
            return;
        }
        registerConfigured(level, pos, be, level.getGameTime());
    }

    /** 全局服务端 tick（由 SREEventRegister 的 END_SERVER_TICK 调用一次）。 */
    public static void tick(MinecraftServer server) {
        if (!GameUtils.isGameStarted) {
            stopAll();
            DEPARTURES.clear();
            return;
        }
        // 发车计时改由全局 tick 推进：出发点区块未加载、附近没有玩家时同样按点发车。
        // 这里只遍历内存中的登记表（通常个位数），不访问方块、不加载区块。
        for (Iterator<Map.Entry<BlockPos, Departure>> it = DEPARTURES.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<BlockPos, Departure> entry = it.next();
            Departure state = entry.getValue();
            long now = state.level.getGameTime();
            if (now < state.nextDeparture) {
                continue;
            }
            state.nextDeparture = now + state.interval;
            if (state.model == null || state.model.isEmpty() || state.destination == null) {
                continue;
            }
            if (TrainModelStore.load(state.level, state.model) == null) {
                continue;
            }
            spawn(state.level, entry.getKey(), state);
        }
        for (Iterator<Train> it = ACTIVE.iterator(); it.hasNext(); ) {
            Train train = it.next();
            if (advance(train)) {
                it.remove();
            }
        }
    }

    /** 距下一班发车的秒数；没有已配置的出发点时返回 -1。 */
    public static int nextDepartureSeconds() {
        if (!GameUtils.isGameStarted || DEPARTURES.isEmpty()) {
            return -1;
        }
        long min = Long.MAX_VALUE;
        for (Departure state : DEPARTURES.values()) {
            long remaining = state.nextDeparture - state.level.getGameTime();
            if (remaining < min) {
                min = remaining;
            }
        }
        if (min == Long.MAX_VALUE) {
            return -1;
        }
        return (int) Math.max(0L, (min + 19L) / 20L);
    }

    /** 距离下一班发车的 tick 数，供调试 / 时刻表使用。 */
    public static long nextDepartureTicks() {
        if (!GameUtils.isGameStarted || DEPARTURES.isEmpty()) {
            return -1L;
        }
        long min = Long.MAX_VALUE;
        for (Departure state : DEPARTURES.values()) {
            long remaining = state.nextDeparture - state.level.getGameTime();
            if (remaining < min) {
                min = remaining;
            }
        }
        return min == Long.MAX_VALUE ? -1L : Math.max(0L, min);
    }

    /** 时刻表上的一行：线路字母 + 距发车剩余秒数。 */
    public record DepartureInfo(char label, int seconds) {
    }

    /**
     * 当前维度、当前游玩区域内的发车班次，按剩余时间升序。
     *
     * <p>其它维度的出发点、以及落在模板区（游玩区域外）的出发点都会被排除；
     * 字母按出发点登记顺序固定分配，不随倒计时排序变化。
     */
    public static List<DepartureInfo> departureSchedule(ServerLevel level) {
        if (!GameUtils.isGameStarted || DEPARTURES.isEmpty() || level == null) {
            return List.of();
        }
        AABB playArea = null;
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(level);
        if (areas != null) {
            AABB configured = areas.getPlayArea();
            // 默认 / 未配置的空区域不作为过滤条件，避免误杀全部班次。
            if (configured != null && configured.getXsize() >= 2.0D && configured.getZsize() >= 2.0D) {
                playArea = configured;
            }
        }
        long now = level.getGameTime();
        List<DepartureInfo> result = new ArrayList<>();
        int index = 0;
        for (Map.Entry<BlockPos, Departure> entry : DEPARTURES.entrySet()) {
            Departure state = entry.getValue();
            if (state.level != level) {
                continue;
            }
            if (playArea != null && !playArea.contains(entry.getKey().getCenter())) {
                continue;
            }
            if (index >= 26) {
                break;
            }
            char label = (char) ('A' + index++);
            long remaining = state.nextDeparture - now;
            result.add(new DepartureInfo(label, (int) Math.max(0L, (remaining + 19L) / 20L)));
        }
        result.sort(Comparator.comparingInt(DepartureInfo::seconds));
        return result;
    }

    /** 发车：创建运行实例并广播一次发车包。 */
    private static void spawn(ServerLevel level, BlockPos origin, Departure state) {
        TrainModel model = TrainModelStore.load(level, state.model);
        if (model == null || state.destination == null) {
            return;
        }
        Vec3 start = Vec3.atCenterOf(origin);
        Vec3 destination = Vec3.atCenterOf(state.destination);
        double distance = start.distanceTo(destination);
        if (distance < 1.0D) {
            return;
        }
        // 模型以自身中心对齐线路点，所以要让车尾（半个车长）也越过终点，需多走半个车长。
        Vec3 end = extendPastDestination(model, start, destination);
        double travel = start.distanceTo(end);
        double speed = state.speed > 0.0F ? state.speed : SPEED_BLOCKS_PER_TICK;
        long duration = Math.max(20L, (long) Math.ceil(travel / speed));
        int yaw = computeYaw(model, start, destination, state.reversed);
        Train train = new Train(NEXT_ID.getAndIncrement(), state.model, level, start, end,
                level.getGameTime(), duration, model.width(), model.height(), model.depth(), yaw,
                level.getGameTime() + HORN_INTERVAL_TICKS, false);
        ACTIVE.add(train);
        broadcast(level, new TrainPackets.SpawnS2C(train.id, train.model, train.start, train.end,
                train.startTick, train.duration, train.yaw, false));
        // 发车瞬间先鸣笛；轰鸣声由客户端延迟淡入，保证「先汽笛、后轰隆」的顺序。
        level.playSound(null, start.x, start.y + model.height() * 0.6D, start.z,
                TMMSounds.AMBIENT_TRAIN_HORN, SoundSource.AMBIENT, 100.0F, 1.0F);
    }

    /**
     * 计算模型中心实际要行驶到的位置：在终点之外再加半个车长，使车尾刚好抵达终点。
     *
     * <p>{@link #computeYaw} 会把模型长边对齐到行驶方向，所以沿线路的车长就是
     * {@code max(width, depth)}，车身以中心对称，故偏移量为车长的一半。
     */
    private static Vec3 extendPastDestination(TrainModel model, Vec3 start, Vec3 destination) {
        Vec3 delta = destination.subtract(start);
        double distance = delta.length();
        if (distance < 1.0E-4D) {
            return destination;
        }
        double halfLength = Math.max(model.width(), model.depth()) * 0.5D;
        return destination.add(delta.scale(halfLength / distance));
    }

    /**
     * 自动识别模型的长边作为列车长度方向，并让车头对准行驶方向。
     *
     * <p>约定：模型沿 Z 更长时，默认车头朝南（+Z）；沿 X 更长时默认车头朝东（+X）。
     * 返回的是 {@code Axis.YP.rotationDegrees} 使用的角度。
     *
     * <p>{@code reversed} 只把模型自身旋转 180°（车头朝后），
     * <b>不会</b>交换起终点，列车始终从出发点沿直线驶向终点。
     */
    private static int computeYaw(TrainModel model, Vec3 start, Vec3 end, boolean reversed) {
        double dx = end.x - start.x;
        double dz = end.z - start.z;
        Direction travel = Math.abs(dx) >= Math.abs(dz)
                ? (dx >= 0.0D ? Direction.EAST : Direction.WEST)
                : (dz >= 0.0D ? Direction.SOUTH : Direction.NORTH);
        Direction modelFront = model.depth() >= model.width() ? Direction.SOUTH : Direction.EAST;
        Direction target = reversed ? travel.getOpposite() : travel;
        return (int) ((modelFront.toYRot() - target.toYRot() + 720.0F) % 360.0F);
    }

    /** 推进一列运行中的列车；返回 true 表示已到站需要移除。 */
    private static boolean advance(Train train) {
        ServerLevel level = train.level;
        long now = level.getGameTime();
        double progress = (double) (now - train.startTick) / (double) train.duration;
        if (progress >= 1.0D) {
            broadcast(level, new TrainPackets.DespawnS2C(train.id));
            return true;
        }
        Vec3 pos = train.start.lerp(train.end, Mth.clamp(progress, 0.0D, 1.0D));

        // 碾压：以列车中心为基准的旋转后包围盒（90°/270° 时长宽互换）。
        boolean swapped = train.yaw == 90 || train.yaw == 270;
        double halfX = (swapped ? train.depth : train.width) * 0.5D;
        double halfZ = (swapped ? train.width : train.depth) * 0.5D;
        AABB box = new AABB(pos.x - halfX, pos.y - 0.5D, pos.z - halfZ,
                pos.x + halfX, pos.y + train.height, pos.z + halfZ).inflate(0.25D);
        for (Player player : level.getEntitiesOfClass(Player.class, box, Player::isAlive)) {
            if (player.isSpectator() || player.isCreative()
                    || !GameUtils.isPlayerAliveAndSurvival(player)) {
                continue;
            }
            // 碾压处播放「木门被撞破」音效，让撞击有实感；不排除任何玩家，附近的人都能听见。
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR, SoundSource.HOSTILE, 1.0F, 0.9F);
            GameUtils.forceKillPlayer(player, true, null, GameConstants.DeathReasons.FELL_OUT_OF_TRAIN);
        }

        // 汽笛：仅在附近有玩家时播放，避免空场景每 10 秒白发包。
        if (now >= train.nextHorn && hasPlayerNear(level, pos, HORN_RANGE_SQ)) {
            train.nextHorn = now + HORN_INTERVAL_TICKS;
            level.playSound(null, pos.x, pos.y + train.height * 0.6D, pos.z,
                    TMMSounds.AMBIENT_TRAIN_HORN, SoundSource.AMBIENT, 100.0F, 1.0F);
        }
        return false;
    }

    private static boolean hasPlayerNear(ServerLevel level, Vec3 pos, double rangeSq) {
        for (Player player : level.players()) {
            if (player.distanceToSqr(pos) <= rangeSq) {
                return true;
            }
        }
        return false;
    }

    private static void broadcast(ServerLevel level, TrainPackets.SpawnS2C packet) {
        for (ServerPlayer player : level.players()) {
            ServerPlayNetworking.send(player, packet);
        }
    }

    private static void broadcast(ServerLevel level, TrainPackets.DespawnS2C packet) {
        for (ServerPlayer player : level.players()) {
            ServerPlayNetworking.send(player, packet);
        }
    }

    /** 局末 / 服务器关闭时清理所有运行中的列车。 */
    public static void stopAll() {
        if (ACTIVE.isEmpty()) {
            return;
        }
        for (Train train : ACTIVE) {
            broadcast(train.level, new TrainPackets.DespawnS2C(train.id));
        }
        ACTIVE.clear();
    }

    /** 出发点界面「预览」：只给请求的玩家发一次模拟发车，不参与碾压与服务端音效。 */
    public static void preview(ServerPlayer player, BlockPos pos) {
        if (!(player.level() instanceof ServerLevel level)) {
            return;
        }
        if (!(level.getBlockEntity(pos) instanceof TrainDepartureBlockEntity be)) {
            return;
        }
        String model = be.getModelFile();
        BlockPos destination = be.getDestination();
        if (model == null || model.isEmpty() || destination == null) {
            player.displayClientMessage(Component.translatable("message.noellesroles.train.preview_unbound")
                    .withStyle(ChatFormatting.RED), true);
            return;
        }
        TrainModel trainModel = TrainModelStore.load(level, model);
        if (trainModel == null) {
            return;
        }
        Vec3 start = Vec3.atCenterOf(pos);
        Vec3 destinationCenter = Vec3.atCenterOf(destination);
        if (start.distanceTo(destinationCenter) < 1.0D) {
            return;
        }
        Vec3 end = extendPastDestination(trainModel, start, destinationCenter);
        int yaw = computeYaw(trainModel, start, destinationCenter, be.isReversed());
        double speed = Math.max(0.05D, be.getSpeed());
        long duration = Math.max(20L, (long) Math.ceil(start.distanceTo(end) / speed));
        ServerPlayNetworking.send(player, new TrainPackets.SpawnS2C(NEXT_ID.getAndIncrement(), model,
                start, end, level.getGameTime(), duration, yaw, true));
    }

    /** 出发点方块被破坏 / 绑定变更时清除对应登记。 */
    public static void forget(BlockPos pos) {
        DEPARTURES.remove(pos);
    }

    /** 世界卸载时清理缓存与运行实例。 */
    public static void onServerStopped() {
        stopAll();
        DEPARTURES.clear();
        TrainModelStore.clearCache();
    }

    private static final class Departure {
        final ServerLevel level;
        final String model;
        final int interval;
        final BlockPos destination;
        final boolean reversed;
        final float speed;
        long nextDeparture;

        Departure(ServerLevel level, String model, int interval, BlockPos destination, boolean reversed,
                  float speed, long nextDeparture) {
            this.level = level;
            this.model = model;
            this.interval = interval;
            this.destination = destination;
            this.reversed = reversed;
            this.speed = speed;
            this.nextDeparture = nextDeparture;
        }
    }

    private static final class Train {
        final int id;
        final String model;
        final ServerLevel level;
        final Vec3 start;
        final Vec3 end;
        final long startTick;
        final long duration;
        final int width;
        final int height;
        final int depth;
        final int yaw;
        long nextHorn;
        final boolean preview;

        Train(int id, String model, ServerLevel level, Vec3 start, Vec3 end, long startTick, long duration,
              int width, int height, int depth, int yaw, long nextHorn, boolean preview) {
            this.id = id;
            this.model = model;
            this.level = level;
            this.start = start;
            this.end = end;
            this.startTick = startTick;
            this.duration = duration;
            this.width = width;
            this.height = height;
            this.depth = depth;
            this.yaw = yaw;
            this.nextHorn = nextHorn;
            this.preview = preview;
        }
    }
}
