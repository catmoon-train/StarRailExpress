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

package org.agmas.noellesroles.content.block_entity.scene;

import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.util.ParticleFx;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.laser.LaserStrikeDirector;
import org.agmas.noellesroles.game.laser.LaserStrikeFx;
import org.agmas.noellesroles.game.wallbreak.WallBreakManager;
import org.agmas.noellesroles.init.ModSceneBlocks;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 激光轰击中心的方块实体。
 *
 * <p>只保存「配置」与「绑定序列」，运行时状态（本轮是否已轰击、下次允许轰击的 tick）都是瞬态的。
 *
 * <p>实现方式与飓风装置一致：<strong>没有全局管理器 / 注册表 / 全局 tick</strong>，
 * 全部由本方块自己的 {@link #serverTick} 驱动——地图里没放这个方块时，就完全没有实体在 tick，
 * 功能等于停用，不需要扫描结果，也不会额外加载任何区块。
 *
 * <p>轰击流程：{@link LaserStrikeDirector} 按序列选中本方块 → {@link #beginStrike(long)} 进入 10 秒预警
 * （发一次自定义形状粒子包，客户端自己画脉冲光圈）→ {@link #serverTick} 到点触发
 * {@link #impact(ServerLevel)}：音效 + 激光柱特效 + 圆柱范围内玩家因「激光穿透」死亡 + 可选破坏周边墙面。
 */
public class LaserStrikeCenterBlockEntity extends BlockEntity {

    /** 激光落下前的预警时长（tick）：10 秒。 */
    public static final int WARNING_TICKS = 200;

    /** 配置默认值。 */
    public static final int DEFAULT_INTERVAL_SECONDS = 60;
    public static final int DEFAULT_RADIUS = 4;
    public static final int DEFAULT_STRIKE_COUNT = 3;
    public static final int DEFAULT_SEQUENCE = 1;

    public static final int MAX_INTERVAL_SECONDS = 3600;
    public static final int MAX_RADIUS = 24;
    public static final int MAX_STRIKE_COUNT = 99;
    public static final int MAX_SEQUENCE = 99;

    // ─────────────── 持久化配置 ───────────────
    private int intervalSeconds = DEFAULT_INTERVAL_SECONDS;
    private int radius = DEFAULT_RADIUS;
    /** 一局内的轰击次数上限。 */
    private int strikeCount = DEFAULT_STRIKE_COUNT;
    /** 是否破坏周边墙面。 */
    private boolean breakBlocks = false;
    /** 轰击序列数（同一序列链内从小到大依次轰击）。 */
    private int sequence = DEFAULT_SEQUENCE;
    /** 通过绑定工具串起来的其它激光轰击中心（不含自身）。 */
    private final Set<BlockPos> linked = new HashSet<>();

    // ─────────────── 运行时状态（不存档） ───────────────
    /** 已对齐的局次编号，和 {@code LaserStrikeDirector.sessionId()} 不一致时就重置。 */
    private long session = Long.MIN_VALUE;
    /** 本局已轰击次数。 */
    private int strikesDone = 0;
    /** 本轮序列里是否已经轰击过。 */
    private boolean struckThisRound = false;
    /** 下次允许开始轰击的 tick。 */
    private long nextAllowedTick = 0L;
    /** 预警中的落点 tick，0 表示当前没有正在进行的轰击。 */
    private long impactTick = 0L;

    public LaserStrikeCenterBlockEntity(BlockPos pos, BlockState state) {
        super(ModSceneBlocks.LASER_STRIKE_CENTER_ENTITY, pos, state);
    }

    // ─────────────── 配置读写 ───────────────

    public int getIntervalSeconds() {
        return Mth.clamp(intervalSeconds, 1, MAX_INTERVAL_SECONDS);
    }

    public int getRadius() {
        return Mth.clamp(radius, 1, MAX_RADIUS);
    }

    public int getStrikeCount() {
        return Mth.clamp(strikeCount, 1, MAX_STRIKE_COUNT);
    }

    public boolean isBreakBlocks() {
        return breakBlocks;
    }

    public int getSequence() {
        return Mth.clamp(sequence, 1, MAX_SEQUENCE);
    }

    public void setConfig(int intervalSeconds, int radius, int strikeCount, boolean breakBlocks, int sequence) {
        this.intervalSeconds = Mth.clamp(intervalSeconds, 1, MAX_INTERVAL_SECONDS);
        this.radius = Mth.clamp(radius, 1, MAX_RADIUS);
        this.strikeCount = Mth.clamp(strikeCount, 1, MAX_STRIKE_COUNT);
        this.breakBlocks = breakBlocks;
        this.sequence = Mth.clamp(sequence, 1, MAX_SEQUENCE);
        setChanged();
    }

    // ─────────────── 序列绑定 ───────────────

    /** 同一序列链里的其它方块（不含自身）。 */
    public Set<BlockPos> linked() {
        return linked;
    }

    /** 把一整组坐标写入本方块（不含自身的会剔除）。 */
    public void attachGroup(Set<BlockPos> group) {
        linked.clear();
        for (BlockPos pos : group) {
            if (!pos.equals(worldPosition)) {
                linked.add(pos.immutable());
            }
        }
        setChanged();
    }

    public void removeLinked(BlockPos pos) {
        if (linked.remove(pos)) {
            setChanged();
        }
    }

    /** 断开本方块与整组的连接（对方块自身的 linked 同步清理）。 */
    public void clearGroup() {
        for (BlockPos other : new ArrayList<>(linked)) {
            // 必须先用 isLoaded 挡住未加载区块：区块卸载 / 保存世界期间调用 getBlockEntity
            // 会触发区块加载，直接卡死整个存档流程。
            if (level != null && level.isLoaded(other)
                    && level.getBlockEntity(other) instanceof LaserStrikeCenterBlockEntity be) {
                be.removeLinked(worldPosition);
            }
        }
        linked.clear();
        setChanged();
    }

    /** 本方块所在的整条序列链（含自身），越界/未加载的成员会被跳过。 */
    public List<BlockPos> chainMembers() {
        List<BlockPos> members = new ArrayList<>(linked.size() + 1);
        members.add(worldPosition.immutable());
        for (BlockPos pos : linked) {
            // 只在已加载区块里查找，绝不为了一条序列去强制加载区块。
            if (level != null && level.isLoaded(pos)
                    && level.getBlockEntity(pos) instanceof LaserStrikeCenterBlockEntity) {
                members.add(pos.immutable());
            }
        }
        return members;
    }

    // ─────────────── 运行时状态 ───────────────

    public boolean isStriking() {
        return impactTick > 0L;
    }

    public boolean isExhausted() {
        return strikesDone >= getStrikeCount();
    }

    public boolean hasStruckThisRound() {
        return struckThisRound;
    }

    public void markRoundStruck(boolean struck) {
        this.struckThisRound = struck;
    }

    public long getNextAllowedTick() {
        return nextAllowedTick;
    }

    /** 新的一局：清空计数，第一次轰击要等满一个间隔。 */
    public void resetForGame(long gameStart) {
        this.strikesDone = 0;
        this.struckThisRound = false;
        this.impactTick = 0L;
        this.nextAllowedTick = gameStart + getIntervalSeconds() * 20L;
    }

    /** 开始一次轰击（预警阶段）。 */
    public void beginStrike(long now) {
        this.strikesDone++;
        this.struckThisRound = true;
        this.nextAllowedTick = now + getIntervalSeconds() * 20L;
        this.impactTick = now + WARNING_TICKS;
        if (level instanceof ServerLevel serverLevel) {
            // 预警用一个自定义形状包：客户端按 radius 自己画光圈，10 秒内不重复发包。
            ParticleFx.sendCustom(serverLevel, LaserStrikeFx.WARNING, laserOrigin(),
                    WARNING_TICKS, getRadius());
        }
    }

    // ─────────────── tick ───────────────

    public static void serverTick(Level level, BlockPos pos, BlockState state, LaserStrikeCenterBlockEntity be) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        // 与飓风装置一致：只在局内工作，且完全由方块实体自己的 ticker 驱动。
        // 地图里没有这个方块 → 没有方块实体会 tick → 功能等于不存在（无需扫描、无需加载）。
        if (!GameUtils.isGameStarted) {
            be.impactTick = 0L;
            return;
        }
        long now = serverLevel.getGameTime();
        if (be.session != LaserStrikeDirector.sessionId()) {
            // 刚进入本局：清零计数，第一次轰击要等满一个间隔
            be.session = LaserStrikeDirector.sessionId();
            be.resetForGame(now);
        }
        if (be.impactTick > 0L && now >= be.impactTick) {
            be.impactTick = 0L;
            be.impact(serverLevel);
        }
        // 推进自己所在的序列链（同一条链上的方块每 tick 都会调用，内部按 tick 去重）
        LaserStrikeDirector.tick(serverLevel, be);
    }

    /** 激光落地：音效、特效、致死、可选破坏。 */
    private void impact(ServerLevel serverLevel) {
        BlockPos pos = worldPosition;
        Vec3 center = laserOrigin();
        int r = getRadius();

        // 音效：信标激活（音高 1.8） + 爆炸（保持原音高），音量放大让远处也能听清
        serverLevel.playSound(null, pos, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 3.0F, 1.8F);
        serverLevel.playSound(null, pos, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 3.0F, 1.0F);

        // 激光柱 + 落点冲击：一个自定义形状包，客户端负责完整的视觉表现。
        ParticleFx.sendCustom(serverLevel, LaserStrikeFx.BEAM, center, 24, r);
        // 落点火星：一个原版粒子包
        ParticleFx.burst(serverLevel, ParticleTypes.FLAME,
                center.x, center.y, center.z,
                Math.min(40 + r * 10, 160),
                r * 0.35D, 0.5D, r * 0.35D, 0.05D);

        killVictims(serverLevel, pos, r);

        if (breakBlocks) {
            WallBreakManager.breakWallsForLaser(serverLevel, pos, r);
        }
    }

    /**
     * 激光的生效点：方块正上方 1.5 格。
     *
     * <p>预警光圈、激光柱、落点冲击全部以这里为基准，避免贴在地面/方块表面上看不清。
     */
    public Vec3 laserOrigin() {
        return new Vec3(worldPosition.getX() + 0.5D, worldPosition.getY() + 1.5D, worldPosition.getZ() + 0.5D);
    }

    /**
     * 击杀圆柱范围内的玩家：水平距离在半径内即命中（激光穿透，墙体不挡）。
     * 使用非强制的 {@code killPlayer}，护盾 / 免疫等玩法规则仍然生效。
     */
    private static void killVictims(ServerLevel serverLevel, BlockPos pos, int r) {
        double half = r + 0.5D;
        AABB box = new AABB(
                pos.getX() + 0.5D - half, pos.getY() - 4.0D, pos.getZ() + 0.5D - half,
                pos.getX() + 0.5D + half, pos.getY() + 64.0D, pos.getZ() + 0.5D + half);
        double r2 = (double) r * r;
        for (Player player : serverLevel.getEntitiesOfClass(Player.class, box, Player::isAlive)) {
            if (player.isSpectator() || player.isCreative()) {
                continue;
            }
            double dx = player.getX() - (pos.getX() + 0.5D);
            double dz = player.getZ() - (pos.getZ() + 0.5D);
            if (dx * dx + dz * dz > r2) {
                continue;
            }
            if (!GameUtils.isPlayerAliveAndSurvival(player)) {
                continue;
            }
            GameUtils.killPlayer(player, true, null, GameConstants.DeathReasons.LASER_PENETRATE);
        }
    }

    // ─────────────── 存档 / 同步 ───────────────

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("IntervalSeconds", intervalSeconds);
        tag.putInt("Radius", radius);
        tag.putInt("StrikeCount", strikeCount);
        tag.putBoolean("BreakBlocks", breakBlocks);
        tag.putInt("Sequence", sequence);
        ListTag list = new ListTag();
        for (BlockPos pos : linked) {
            CompoundTag entry = new CompoundTag();
            entry.putInt("X", pos.getX());
            entry.putInt("Y", pos.getY());
            entry.putInt("Z", pos.getZ());
            list.add(entry);
        }
        tag.put("Linked", list);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("IntervalSeconds")) intervalSeconds = tag.getInt("IntervalSeconds");
        if (tag.contains("Radius")) radius = tag.getInt("Radius");
        if (tag.contains("StrikeCount")) strikeCount = tag.getInt("StrikeCount");
        if (tag.contains("BreakBlocks")) breakBlocks = tag.getBoolean("BreakBlocks");
        if (tag.contains("Sequence")) sequence = tag.getInt("Sequence");
        linked.clear();
        if (tag.contains("Linked", Tag.TAG_LIST)) {
            ListTag list = tag.getList("Linked", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                CompoundTag entry = list.getCompound(i);
                linked.add(new BlockPos(entry.getInt("X"), entry.getInt("Y"), entry.getInt("Z")));
            }
        }
    }

    @Override
    public @Nullable Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        saveAdditional(tag, registries);
        return tag;
    }

    // 注意：不要覆写 setRemoved()。
    // 区块卸载 / 存档刷盘（ChunkMap 的 clearAllBlockEntities）时也会调用它，
    // 在里面做任何跨坐标的区块查询都会触发区块加载，直接卡死存档流程。
    // 调度完全由各自方块实体的 ticker 驱动，卸载后自然不再 tick，无需注销任何全局表。
}
