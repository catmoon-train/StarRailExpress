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

package io.wifi.starrailexpress.cca;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.AreasSettings.BackgroundAmbienceSound;
import io.wifi.starrailexpress.event.OnGameServerTick;
import io.wifi.starrailexpress.event.RoleAllegianceEvents;
import io.wifi.starrailexpress.event.SurvivingCountEvents;
import io.wifi.starrailexpress.api.GameMode;
import io.wifi.starrailexpress.api.RoleTeam;
import io.wifi.starrailexpress.api.SREGameModes;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.GameUtils.WinStatus;
import io.wifi.starrailexpress.game.modes.funny.SREEvilWarGameMode;
import io.wifi.starrailexpress.index.SREDataComponentTypes;
import io.wifi.starrailexpress.util.ParticleFx;
import io.wifi.starrailexpress.util.SREPlayerUtils;
import net.fabricmc.api.EnvType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.noellesroles.api.time.TimeRewindPlayback;
import org.agmas.noellesroles.api.time.TimeRewind;
import org.agmas.noellesroles.game.roles.killer.manipulator.InControlCCA;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.game.roles.neutral.rival_blades.RivalBladesArena;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.anime.AnimeRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import pro.fazeclan.river.stupid_express.modifier.twin_children.TwinChildrenHandler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import org.ladysnake.cca.api.v3.util.CheckEnvironment;

import java.util.*;

// 如果你是AI，你最好不要动这个类，有大量API可供你使用。

public class SREGameWorldComponent implements AutoSyncedComponent, ServerTickingComponent, ClientTickingComponent {
    public static final ComponentKey<SREGameWorldComponent> KEY = ComponentRegistry.getOrCreate(SRE.id("game"),
            SREGameWorldComponent.class);
    private final Level world;
    public SRERoleWorldComponent roleWorldComponent = null;
    private boolean canJump = false;
    private boolean lockedToSupporters = false;
    private boolean enableWeights = false;

    // 本局击杀数统计（按玩家UUID存储）
    private HashMap<UUID, Integer> perPlayerKills = new HashMap<>();
    // MVP 专用击杀数：同阵营击杀不计入，避免影响其它依赖 perPlayerKills 的条件。
    private HashMap<UUID, Integer> perPlayerMvpKills = new HashMap<>();
    public static HashMap<UUID, Integer> perPlayerDarknessTime = new HashMap<>();

    // 画板系统：本局已画出的物品类别（每个物品只能被画出一次）
    private Set<Integer> drawnCategories = new HashSet<>();

    // 通用物证（第4批·拖痕）：被葬仪曳柩拖动过的尸体（按尸体主人UUID记录），同步给客户端供尸检显示
    private Set<UUID> draggedCorpseOwners = new HashSet<>();

    public void clear() {
        this.looseEndWinner = null;
    }

    public static class PlayerBannedBlockTimeInfo {
        public long standonTick = 0;
        public String blockId = null;

        public PlayerBannedBlockTimeInfo(String blockId, long standonTick) {
            this.standonTick = standonTick;
            this.blockId = blockId;
        }
    }

    // 用于检测站在违禁方块上
    // 服务端存储
    public HashMap<UUID, PlayerBannedBlockTimeInfo> playerBannedBlockTime = new HashMap<>();

    @Override
    public void writeSyncPacket(RegistryFriendlyByteBuf buf, ServerPlayer recipient) {
        CompoundTag tag = new CompoundTag();
        this.writeToNbt(tag, buf.registryAccess());
        buf.writeNbt(tag);
    }

    @CheckEnvironment(EnvType.CLIENT)
    @Override
    public void applySyncPacket(RegistryFriendlyByteBuf buf) {
        CompoundTag tag = buf.readNbt();
        if (tag != null) {
            this.readFromNbt(tag, buf.registryAccess());
        }
    }

    /**
     * 获取玩家本局击杀数
     */
    public int getPlayerKills(UUID playerUuid) {
        return perPlayerKills.getOrDefault(playerUuid, 0);
    }

    /**
     * 增加玩家本局击杀数
     */
    public void addPlayerKill(UUID playerUuid) {
        perPlayerKills.merge(playerUuid, 1, Integer::sum);
    }

    /**
     * 重置本局击杀数统计
     */
    public void resetPerPlayerKills() {
        perPlayerKills.clear();
        perPlayerMvpKills.clear();
    }

    /** 获取玩家本局计入 MVP 的击杀数。 */
    public int getPlayerMvpKills(UUID playerUuid) {
        return perPlayerMvpKills.getOrDefault(playerUuid, 0);
    }

    /** 增加玩家本局计入 MVP 的击杀数。 */
    public void addPlayerMvpKill(UUID playerUuid) {
        perPlayerMvpKills.merge(playerUuid, 1, Integer::sum);
    }

    // ==================== 画板系统：已画出物品追踪 ====================

    /**
     * 检查某个物品类别是否已经被画出
     * 
     * @param category 物品类别ID
     * @return 是否已被画出
     */
    public boolean isCategoryDrawn(int category) {
        return drawnCategories.contains(category);
    }

    /**
     * 标记某个物品类别已被画出
     * 
     * @param category 物品类别ID
     */
    public void markCategoryDrawn(int category) {
        drawnCategories.add(category);
        sync();
    }

    /**
     * 重置画板已画出物品状态（新游戏开始时调用）
     */
    public void resetDrawnCategories() {
        drawnCategories.clear();
        sync();
    }

    /**
     * 获取所有已画出的物品类别
     * 
     * @return 已画出物品类别的副本
     */
    public Set<Integer> getDrawnCategories() {
        return new HashSet<>(drawnCategories);
    }

    // ==================== 通用物证：血迹路径（第2批）====================
    private static final class BloodSpot {
        final double x;
        final double y;
        final double z;
        final long spawnTick;

        BloodSpot(double x, double y, double z, long spawnTick) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.spawnTick = spawnTick;
        }
    }

    /** 正在"滴血"的凶手：在 until 之前边走边沿途留血迹。 */
    private static final class Bleeder {
        long until;
        double lastX;
        double lastZ;
    }

    private final java.util.List<BloodSpot> bloodSpots = new java.util.ArrayList<>();
    private final java.util.Map<UUID, Bleeder> bleeders = new java.util.HashMap<>();
    private static final int MAX_BLOOD_SPOTS = 200;
    private static final double TRAIL_MIN_SPACING = 1.8; // 相邻血滴最小间距（格），降低密度
    private static final net.minecraft.core.particles.DustParticleOptions BLOOD_DUST = new net.minecraft.core.particles.DustParticleOptions(
            new org.joml.Vector3f(0.45f, 0.02f, 0.02f), 0.9f);

    /**
     * 凶手击杀后开始"滴血跟随"：在案发处落一滴，并标记凶手在 bleedTicks 内边走边沿途留血迹。
     * 仅服务端状态，靠粒子广播可见。
     */
    public void startKillerBleed(ServerPlayer killer,
            Vec3 site, long now, int bleedTicks) {
        if (!(world instanceof ServerLevel) || killer == null) {
            return;
        }
        addBloodSpotInternal(site.x, site.y + 0.05, site.z, now);
        Bleeder b = new Bleeder();
        b.until = now + bleedTicks;
        b.lastX = killer.getX();
        b.lastZ = killer.getZ();
        bleeders.put(killer.getUUID(), b);
    }

    private void addBloodSpotInternal(double x, double y, double z, long now) {
        bloodSpots.add(new BloodSpot(x, y, z, now));
        while (bloodSpots.size() > MAX_BLOOD_SPOTS) {
            bloodSpots.remove(0);
        }
    }

    /** 每 tick：推进滴血凶手沿途留迹；并按节奏重广播血迹粒子、到期移除。 */
    private void tickBlood(ServerLevel serverWorld) {
        long now = serverWorld.getGameTime();

        // 1) 凶手滴血跟随：移动足够距离才落一滴，天然稀疏，且跟着凶手走
        if (!bleeders.isEmpty()) {
            java.util.Iterator<java.util.Map.Entry<UUID, Bleeder>> bit = bleeders.entrySet().iterator();
            while (bit.hasNext()) {
                java.util.Map.Entry<UUID, Bleeder> en = bit.next();
                Bleeder b = en.getValue();
                if (now >= b.until) {
                    bit.remove();
                    continue;
                }
                net.minecraft.world.entity.player.Player p = serverWorld.getPlayerByUUID(en.getKey());
                if (!(p instanceof net.minecraft.server.level.ServerPlayer sp)
                        || !GameUtils.isPlayerAliveAndSurvival(sp)) {
                    bit.remove();
                    continue;
                }
                double dx = sp.getX() - b.lastX;
                double dz = sp.getZ() - b.lastZ;
                if (dx * dx + dz * dz >= TRAIL_MIN_SPACING * TRAIL_MIN_SPACING) {
                    addBloodSpotInternal(sp.getX(), sp.getY() + 0.05, sp.getZ(), now);
                    b.lastX = sp.getX();
                    b.lastZ = sp.getZ();
                }
            }
        }

        // 2) 重广播 + 到期移除（每 12 tick，每点仅 1 粒，避免过密）
        if (bloodSpots.isEmpty() || now % 12 != 0) {
            return;
        }
        int maxAge = io.wifi.starrailexpress.SREConfig.instance().forensicBloodTrailSeconds * 20;
        if (maxAge <= 0) {
            return;
        }
        java.util.Iterator<BloodSpot> it = bloodSpots.iterator();
        int liveSpots = 0;
        double minX = Double.MAX_VALUE, minY = Double.MAX_VALUE, minZ = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE, maxY = -Double.MAX_VALUE, maxZ = -Double.MAX_VALUE;
        while (it.hasNext()) {
            BloodSpot s = it.next();
            if (now - s.spawnTick >= maxAge) {
                it.remove();
                continue;
            }
            liveSpots++;
            minX = Math.min(minX, s.x);
            minY = Math.min(minY, s.y);
            minZ = Math.min(minZ, s.z);
            maxX = Math.max(maxX, s.x);
            maxY = Math.max(maxY, s.y);
            maxZ = Math.max(maxZ, s.z);
        }
        if (liveSpots > 0) {
            // 整条血迹重播合并为一个包，散布上限 16 格以免长轨迹被摊成一整片
            ParticleFx.regionCapped(serverWorld, BLOOD_DUST,
                    new net.minecraft.world.phys.AABB(minX, minY, minZ, maxX, maxY, maxZ),
                    liveSpots, 0.0D, 16.0D);
        }
    }

    public void clearBloodTrail() {
        bloodSpots.clear();
        bleeders.clear();
    }

    // ==================== 通用物证：拖痕（第4批）====================
    /** 标记某尸体被拖动过（按尸体主人UUID）。仅在首次记录时同步，避免每tick刷同步。 */
    public void markCorpseDragged(UUID corpseOwner) {
        if (corpseOwner == null) {
            return;
        }
        if (draggedCorpseOwners.add(corpseOwner)) {
            sync();
        }
    }

    public boolean wasCorpseDragged(UUID corpseOwner) {
        return corpseOwner != null && draggedCorpseOwners.contains(corpseOwner);
    }

    public int getPlayerCount() {
        return startingPlayerCount;
    }

    public BackgroundAmbienceSound getOutsideSoundType() {
        var b = AreasWorldComponent.KEY.get(world);
        if (b.areasSettings == null)
            return null;
        return b.areasSettings.sceneOutsideSound;
    }

    public boolean isOutsideSoundsAvailable() {
        var b = AreasWorldComponent.KEY.get(world);
        if (b.areasSettings == null)
            return false;
        return b.areasSettings.haveOutsideSound;
    }

    /**
     * 这里的技能指的部分职业（难民词条）
     */
    public boolean isSkillAvailable = false;

    public void enableSkillsAndSync() {
        isSkillAvailable = true;
        sync();
    }

    public void disableSkillsAndSync() {
        isSkillAvailable = false;
        sync();
    }

    public boolean isJumpAvailable() {
        return canJump;
    }

    public void setJumpAvailable(boolean available) {
        this.canJump = available;
        this.sync();
    }

    public boolean isSyncRole() {
        return syncRole;
    }

    public SREGameWorldComponent setSyncRole(boolean syncRole) {
        this.syncRole = syncRole;
        return this;
    }

    private boolean syncRole = false;

    public void setWeightsEnabled(boolean enabled) {
        this.enableWeights = enabled;
    }

    public boolean areWeightsEnabled() {
        return enableWeights;
    }

    public enum GameStatus {
        INACTIVE, STARTING, INITIATING, ACTIVE, STOPPING
    }

    public GameMode gameMode = SREGameModes.MURDER;

    public boolean bound = true;

    public GameStatus gameStatus = GameStatus.INACTIVE;
    public int fade = 0;

    public int psychosActive = 0;

    public UUID looseEndWinner;

    private GameUtils.WinStatus lastWinStatus = GameUtils.WinStatus.NONE;

    private float backfireChance = 0f;

    public SREGameWorldComponent(Level world) {
        this.world = world;
    }

    // 记录开局时的玩家数量（用于基于开局人数计算的逻辑）
    private int startingPlayerCount = 0;

    public int getStartingPlayerCount() {
        return startingPlayerCount;
    }

    public void setStartingPlayerCount(int count) {
        this.startingPlayerCount = Math.max(0, count);
        this.sync();
    }

    public void sync() {
        SREGameWorldComponent.KEY.sync(this.world);
    }

    public boolean isBound() {
        return bound;
    }

    public void setBound(boolean bound) {
        this.bound = bound;
        this.sync();
    }

    public int getFade() {
        return fade;
    }

    public void setFade(int fade) {
        this.fade = Mth.clamp(fade, 0, GameConstants.FADE_TIME + GameConstants.FADE_PAUSE);
    }

    public void setGameStatus(GameStatus gameStatus) {
        this.gameStatus = gameStatus;
        this.sync();
    }

    public GameStatus getGameStatus() {
        return gameStatus;
    }

    public boolean canPickUpRevolver(@NotNull Player player) {
        return getRole(player) != null && getRole(player).canPickUpRevolver();
    }

    public boolean isRunning() {
        return this.gameStatus == GameStatus.ACTIVE || this.gameStatus == GameStatus.STOPPING
                || this.gameStatus == GameStatus.INITIATING;
    }

    public void addRole(Player player, SRERole role) {
        this.addRole(player.getUUID(), role);
    }

    public void addRole(Player player, SRERole role, boolean sync) {
        this.addRole(player.getUUID(), role, sync);
    }

    public void syncRolesNow() {
        if (roleWorldComponent == null) {
            roleWorldComponent = SRERoleWorldComponent.KEY.get(world);
        }
        roleWorldComponent.syncNow();
    }

    public void syncRoles() {
        if (roleWorldComponent == null) {
            roleWorldComponent = SRERoleWorldComponent.KEY.get(world);
        }
        roleWorldComponent.sync();
    }

    public void addRole(UUID player, SRERole role, boolean sync) {
        if (roleWorldComponent == null) {
            roleWorldComponent = SRERoleWorldComponent.KEY.get(world);
        }
        roleWorldComponent.addRole(player, role, sync);
    }

    public void addRole(UUID player, SRERole role) {
        if (roleWorldComponent == null) {
            roleWorldComponent = SRERoleWorldComponent.KEY.get(world);
        }
        roleWorldComponent.addRole(player, role);
    }

    public void removeRole(Player player) {
        if (roleWorldComponent == null) {
            roleWorldComponent = SRERoleWorldComponent.KEY.get(world);
        }
        roleWorldComponent.removeRole(player);
    }

    public void resetRole(SRERole role) {
        if (roleWorldComponent == null) {
            roleWorldComponent = SRERoleWorldComponent.KEY.get(world);
        }
        roleWorldComponent.resetRole(role);
    }

    public void setRoles(List<UUID> players, SRERole role) {
        if (roleWorldComponent == null) {
            roleWorldComponent = SRERoleWorldComponent.KEY.get(world);
        }
        roleWorldComponent.setRoles(players, role);
    }

    public HashMap<UUID, SRERole> getRoles() {
        if (roleWorldComponent == null) {
            roleWorldComponent = SRERoleWorldComponent.KEY.get(world);
        }
        return roleWorldComponent.getRoles();
    }

    public SRERole getRole(Player player) {
        if (roleWorldComponent == null) {
            roleWorldComponent = SRERoleWorldComponent.KEY.get(world);
        }
        return roleWorldComponent.getRole(player);
    }

    public @Nullable SRERole getRole(UUID uuid) {
        if (roleWorldComponent == null) {
            roleWorldComponent = SRERoleWorldComponent.KEY.get(world);
        }
        return roleWorldComponent.getRole(uuid);
    }

    /**
     * 查询玩家实际阵营身份，不改变当前能力职业；具体身份规则由业务模块覆盖。
     *
     * <p>
     * 解析顺序：{@link RoleAllegianceEvents#OVERRIDE}（业务模块的特殊身份覆盖）→ 修饰符声明的
     * 「阵营修饰符标记」（{@link RoleTeam#campMarkOf}，如带「迷途」修饰符的船长被纳入杀手阵营）
     * → 能力职业本身。标记属于真实阵营；带伪装的职业（{@link SRERole#setHiddenTeam}，如魔术师）
     * 会连同伪装团队一起折算，判定层仍按伪装算、真实层按标记算。
     */
    public @Nullable SRERole getAllegianceRole(@Nullable Player player) {
        if (player == null) return null;
        SRERole override = RoleAllegianceEvents.OVERRIDE.invoker().resolve(player.level(), player.getUUID());
        if (override != null) return override;
        SRERole marked = campMarkedRole(player.level(), player.getUUID());
        return marked != null ? marked : getRole(player);
    }

    /** 按 UUID 查询实际阵营，支持离线身份、世界修饰符与阵营修饰符标记，不依赖在线玩家实例。 */
    public @Nullable SRERole getAllegianceRole(@Nullable UUID uuid) {
        if (uuid == null) return null;
        SRERole override = RoleAllegianceEvents.OVERRIDE.invoker().resolve(world, uuid);
        if (override != null) return override;
        SRERole marked = campMarkedRole(world, uuid);
        return marked != null ? marked : getRole(uuid);
    }

    /**
     * 把玩家身上修饰符的「阵营修饰符标记」折算成阵营代表职业；没有标记时返回 {@code null}。
     * 见 {@link SREModifier#setCampMark(RoleTeam)}。
     *
     * <p>
     * 标记是<b>真实阵营</b>：代表职业的真实阵营即标记阵营，所以真实层判定（{@code isKiller} /
     * {@code isInnocentCamp} / {@code isKillerTeamReal} / {@code isInnocentTeamReal}）按标记算。
     * 玩家同时还伪装成别的团队（{@link SRERole#setHiddenTeam}，如魔术师隐藏成杀手团队）时，代表职业
     * 会把同一个隐藏身份一并带上：判定层继续按伪装算，真实层仍按标记算，两层都不会丢。
     */
    private @Nullable SRERole campMarkedRole(@Nullable net.minecraft.world.level.Level level, @Nullable UUID uuid) {
        RoleTeam mark = RoleTeam.campMarkOf(level, uuid);
        if (mark == null) {
            return null;
        }
        SRERole ability = getRole(uuid);
        return RoleTeam.campMarkRepresentative(mark, ability == null ? null : ability.getHiddenTeam());
    }

    /**
     * No Neutrals!
     * 
     * @return
     */
    public List<UUID> getAllKillerPlayers() {
        if (roleWorldComponent == null) {
            roleWorldComponent = SRERoleWorldComponent.KEY.get(world);
        }
        return roleWorldComponent.getAllKillerPlayers();
    }

    /**
     * Include Neutrals!
     * 
     * @return
     */
    public List<UUID> getAllKillerTeamPlayers() {
        if (roleWorldComponent == null) {
            roleWorldComponent = SRERoleWorldComponent.KEY.get(world);
        }
        return roleWorldComponent.getAllKillerTeamPlayers();
    }

    public List<UUID> getAllWithRole(SRERole role) {
        if (roleWorldComponent == null) {
            roleWorldComponent = SRERoleWorldComponent.KEY.get(world);
        }
        return roleWorldComponent.getAllWithRole(role);
    }

    public boolean isRole(@NotNull Player player, SRERole role) {
        if (roleWorldComponent == null) {
            roleWorldComponent = SRERoleWorldComponent.KEY.get(world);
        }
        return roleWorldComponent.isRole(player, role);
    }

    public boolean isRole(@NotNull UUID uuid, SRERole role) {
        if (roleWorldComponent == null) {
            roleWorldComponent = SRERoleWorldComponent.KEY.get(world);
        }
        return roleWorldComponent.isRole(uuid, role);
    }

    /** 杀手方中立（权威实现 {@link RoleTeam#isNeutralForKiller(SRERole)}）。 */
    public boolean isNeutralForKiller(@NotNull Player player) {
        return RoleTeam.isNeutralForKiller(getAllegianceRole(player));
    }

    public boolean canUseKillerFeatures(@NotNull Player player) {
        var role = getAllegianceRole(player);
        return role != null && role.canUseKiller();
    }

    public boolean isInnocent(@NotNull UUID player) {
        var role = getAllegianceRole(player);
        return role != null && role.isInnocent();
    }

    public boolean isInnocent(@NotNull Player player) {
        var role = getAllegianceRole(player);
        return role != null && role.isInnocent();
    }

    public void clearRoleMap(boolean sync) {
        if (roleWorldComponent == null) {
            roleWorldComponent = SRERoleWorldComponent.KEY.get(world);
        }
        roleWorldComponent.clearRoleMap(sync);
        psychosActive = 0;
        if (sync) {
            sync();
        }
    }

    public void clearRoleMap() {
        this.clearRoleMap(true);
    }

    public int getPsychosActive() {
        return psychosActive;
    }

    public boolean isPsychoActive() {
        return psychosActive > 0;
    }

    public GameMode getGameMode() {
        return gameMode == null ? SREGameModes.MURDER : gameMode;
    }

    public void setGameMode(GameMode gameMode) {
        this.gameMode = gameMode;
        this.sync();
    }

    public UUID getLooseEndWinner() {
        return this.looseEndWinner;
    }

    public void setLooseEndWinner(UUID looseEndWinner) {
        this.looseEndWinner = looseEndWinner;
        this.sync();
    }

    public boolean isLockedToSupporters() {
        return lockedToSupporters;
    }

    public void setLockedToSupporters(boolean lockedToSupporters) {
        this.lockedToSupporters = lockedToSupporters;
    }

    @Deprecated
    public GameUtils.WinStatus getLastWinStatus() {
        return lastWinStatus;
    }

    @Deprecated
    public void setLastWinStatus(GameUtils.WinStatus lastWinStatus) {
        this.lastWinStatus = lastWinStatus;
        this.sync();
    }

    public float getBackfireChance() {
        return backfireChance;
    }

    public void setBackfireChance(float backfireChance) {
        this.backfireChance = backfireChance;
        this.sync();
    }

    @Override
    public boolean shouldSyncWith(ServerPlayer sp) {
        return true;
    }

    @Override
    public void readFromNbt(@NotNull CompoundTag nbtCompound, HolderLookup.Provider wrapperLookup) {
        // this.lockedToSupporters = nbtCompound.getBoolean("LockedToSupporters");
        // this.enableWeights = nbtCompound.getBoolean("EnableWeights");
        this.canJump = nbtCompound.contains("canJump") ? nbtCompound.getBoolean("canJump") : false;
        // this.syncRole = nbtCompound.getBoolean("SyncRole");
        // if (!syncRole) {
        if (nbtCompound.contains("StartingPlayerCount")) {
            this.startingPlayerCount = nbtCompound.getInt("StartingPlayerCount");
        } else {
            this.startingPlayerCount = 0;
        }
        if (nbtCompound.contains("GameMode")) {
            this.gameMode = SREGameModes.GAME_MODES.get(ResourceLocation.parse(nbtCompound.getString("GameMode")));
            if (nbtCompound.contains("GameModeData", Tag.TAG_COMPOUND)) {
                this.gameMode.readFromNbt(nbtCompound.getCompound("GameModeData"), wrapperLookup);
            }
        } else
            this.gameMode = null;
        if (nbtCompound.contains("GameStatus"))
            this.gameStatus = GameStatus.valueOf(nbtCompound.getString("GameStatus"));
        else
            this.gameStatus = GameStatus.INACTIVE;
        if (nbtCompound.contains("PsychosActive"))
            this.psychosActive = nbtCompound.getInt("PsychosActive");
        else
            this.psychosActive = 0;
        this.isSkillAvailable = nbtCompound.contains("isSkillAvailable") ? nbtCompound.getBoolean("isSkillAvailable")
                : false;
        // this.backfireChance = nbtCompound.getFloat("BackfireChance");
        if (nbtCompound.contains("LooseEndWinner")) {
            this.looseEndWinner = nbtCompound.getUUID("LooseEndWinner");
        } else {
            this.looseEndWinner = null;
        }
        // 读取画板已画出物品类别
        this.drawnCategories.clear();
        if (nbtCompound.contains("DrawnCategories", Tag.TAG_LIST)) {
            ListTag drawnList = nbtCompound.getList("DrawnCategories", Tag.TAG_INT);
            for (Tag tag : drawnList) {
                this.drawnCategories.add(((net.minecraft.nbt.IntTag) tag).getAsInt());
            }
        }
        // 读取被拖动过的尸体
        this.draggedCorpseOwners.clear();
        if (nbtCompound.contains("DraggedCorpses", Tag.TAG_LIST)) {
            for (UUID u : uuidListFromNbt(nbtCompound, "DraggedCorpses")) {
                this.draggedCorpseOwners.add(u);
            }
        }
        // }else {
    }

    public ArrayList<UUID> uuidListFromNbt(CompoundTag nbtCompound, String listName) {
        ArrayList<UUID> ret = new ArrayList<>();
        for (Tag e : nbtCompound.getList(listName, Tag.TAG_INT_ARRAY)) {
            ret.add(NbtUtils.loadUUID(e));
        }
        return ret;
    }

    @Override
    public void writeToNbt(@NotNull CompoundTag nbtCompound, HolderLookup.Provider wrapperLookup) {

        if (this.gameMode != null) {
            nbtCompound.putString("GameMode", this.gameMode.identifier.toString());
            CompoundTag gameModeTag = new CompoundTag();
            this.gameMode.writeToNbt(gameModeTag, wrapperLookup);
            nbtCompound.put("GameModeData", gameModeTag);

            if (this.looseEndWinner != null)
                nbtCompound.putUUID("LooseEndWinner", this.looseEndWinner);
        }
        if (gameStatus == GameStatus.INACTIVE) {
            return;
        }
        // nbtCompound.putBoolean("LockedToSupporters", lockedToSupporters);
        // nbtCompound.putBoolean("EnableWeights", enableWeights);
        // nbtCompound.putBoolean("SyncRole", syncRole);

        if (canJump)
            nbtCompound.putBoolean("canJump", canJump);
        if (isSkillAvailable)
            nbtCompound.putBoolean("isSkillAvailable", isSkillAvailable);
        // if (!this.syncRole) {
        nbtCompound.putString("GameStatus", this.gameStatus.name());
        nbtCompound.putInt("StartingPlayerCount", startingPlayerCount);
        // nbtCompound.putInt("Fade", fade);
        nbtCompound.putInt("PsychosActive", psychosActive);
        // 保存画板已画出物品类别
        if (!drawnCategories.isEmpty()) {
            ListTag drawnList = new ListTag();
            for (Integer category : drawnCategories) {
                drawnList.add(net.minecraft.nbt.IntTag.valueOf(category));
            }
            nbtCompound.put("DrawnCategories", drawnList);
        }
        // 保存被拖动过的尸体
        if (!draggedCorpseOwners.isEmpty()) {
            nbtCompound.put("DraggedCorpses", nbtFromUuidList(new ArrayList<>(draggedCorpseOwners)));
        }
    }

    public ListTag nbtFromUuidList(List<UUID> list) {
        ListTag ret = new ListTag();
        for (UUID player : list) {
            ret.add(NbtUtils.createUUID(player));
        }
        return ret;
    }

    @Override
    public void clientTick() {
        tickCommon();

        if (this.isRunning()) {
            if (gameMode == null)
                return;
            gameMode.tickClientGameLoop(this.world);
        }
    }

    @Override
    public void serverTick() {
        tickCommon();

        if (!(this.world instanceof ServerLevel serverWorld)) {
            return;
        }

        AreasWorldComponent areas = AreasWorldComponent.KEY.get(serverWorld);
        // 重置移动到游戏开始前
        // // attempt to reset the play area
        // if (--ticksUntilNextResetAttempt == 0) {
        // if (GameUtils.tryResetTrain(serverWorld)) {
        // queueTrainReset();
        // } else {
        // // GameUtils.getAllTaskPoints(serverWorld);
        // ticksUntilNextResetAttempt = -1;
        // OnTrainAreaHaveReseted.EVENT.invoker().onWorldHaveReseted(serverWorld);
        // }
        // }

        {
            if (this.gameStatus == GameStatus.ACTIVE || this.gameStatus == GameStatus.INITIATING) {
                var alivePlayers = new ArrayList<>(serverWorld.players());
                // 回溯期间的旁观者只是临时保护状态，仍属于尚未离场的玩家。
                alivePlayers.removeIf(p -> !GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(p)
                        && !TimeRewind.isSmoothRewinding(p));
                if (alivePlayers.isEmpty() && (gameMode == null || gameMode.shouldStopWhenNoPlayers())) {
                    SREGameRoundEndComponent.KEY.get(serverWorld).setRoundEndData(
                            new ArrayList<>(serverWorld.players()),
                            WinStatus.NO_PLAYER);
                    GameUtils.stopGame(serverWorld);
                    return;
                }

                for (ServerPlayer player : serverWorld.players()) {
                    if (!GameUtils.isPlayerAliveAndSurvival(player) && isBound()
                            && !player.isCreative()) {
                        this.gameMode.limitSpectatorPlayer(player, this, areas);
                    }
                }
                var gameWorldComponent = SREGameWorldComponent.KEY.get(world);
                var worldModifierComponent = WorldModifierComponent.KEY.get(world);
                for (ServerPlayer player : serverWorld.players()) {
                    if (GameUtils.isPlayerAliveAndSurvival(player, worldModifierComponent)) {
                        if (gameMode.requiresAssignedRole() && gameWorldComponent.getRole(player) == null) {
                            player.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
                            continue;
                        }

                        if (gameMode.enableEnvironmentDetection()
                                && !TimeRewindPlayback.isActive(player.getUUID())) {
                            playerEnvironmentDetection(player, areas, this);
                        }
                        if (world.getGameTime() % 40 == 0) {
                            if (!io.wifi.starrailexpress.training.TrainingRules.isTrainingWorld(serverWorld)
                                    && GameUtils.isPlayerInLobby(player)) {
                                SRE.LOGGER.info("Found a wrong player in lobby. Send it back to its houses: {}",
                                        player.getScoreboardName());
                                GameUtils.teleportBackToRoom(player);
                                player.displayClientMessage(
                                        Component.translatable("message.noellesroles.commands.stuck.success"), true);
                            }
                        }
                    }
                }

                // Update total play time for active players (batched once per second to reduce dirty churn)
                if (serverWorld.getGameTime() % 20 == 0) {
                    for (ServerPlayer player : serverWorld.players()) {
                        if (GameUtils.isPlayerAliveAndSurvival(player)) {
                            io.wifi.starrailexpress.stats.PlayerStatsManager.get(player).addPlayTime(20);
                        }
                    }
                }
                if (gameMode == null) {
                    GameUtils.stopGame(serverWorld);
                    return;
                }

                // run game loop logic
                gameMode.tickServerGameLoop(serverWorld, this);

                if (!SREGameTimeComponent.KEY.get(serverWorld).isTimeFrozen()) {
                    OnGameServerTick.EVENT.invoker().onGameServerTick(serverWorld);
                }

                tickBlood(serverWorld);
            }
        }
    }

    public static void playerEnvironmentDetection(ServerPlayer player, AreasWorldComponent areas,
            SREGameWorldComponent gameCCA) {
        if (player.isSpectator() || player.isCreative())
            return;
        SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
        // 领域位于地图外（咒术师在负 Z，愚者/祈月者在正 Z），压路机下砸穿层期间也可能短暂入水或越界，
        // 这些状态都不按地图高度、水域等环境规则处死，也不累计禁用方块与黑暗计时。
        if (ModEffects.isInAnyDomain(player) || RivalBladesArena.protectsFighter(player)
                || org.agmas.noellesroles.game.dio.RoadRollerAttack.isActive(player.getUUID())) {
            gameCCA.playerBannedBlockTime.remove(player.getUUID());
            perPlayerDarknessTime.remove(player.getUUID());
            return;
        }
        if (areas.areasSettings.randomTrain || player.getZ() < 19000) {
            if (gameCCA.getGameMode().enablePlayAreaDetections()) {
                if (checkPlayerIsOutOfAreas(player, areas)) {
                    if (org.agmas.noellesroles.game.roles.killer.manipulator.InControlCCA
                            .bounceBackIfControlled(player)) {
                        return;
                    }
                    if (player.getY() < areas.playArea.minY
                            && gameCCA.getGameMode() instanceof SREEvilWarGameMode evilWar
                            && evilWar.tryRescueLooseEndVariantFromVoid(player, gameCCA)) {
                        return;
                    }
                    GameUtils.killPlayer(player, false,
                            player.getLastHurtByMob() instanceof Player killerPlayer ? killerPlayer : null,
                            GameConstants.DeathReasons.FELL_OUT_OF_TRAIN);
                    if (GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(player)
                            && checkPlayerIsOutOfAreas(player, areas)) {
                        GameUtils.forceKillPlayer(player, false,
                                player.getLastHurtByMob() instanceof Player killerPlayer ? killerPlayer : null,
                                GameConstants.DeathReasons.FELL_OUT_OF_TRAIN);
                    }
                }
            }

            checkPlayerBannedBlocks(player, areas, gameCCA);
            checkPlayerDarkness(player, areas, gameCCA);

            if (!areas.areasSettings.canUnderWater) {
                if (checkPlayerUnderwater(player)) {
                    if (InControlCCA
                            .bounceBackIfControlled(player)) {
                        return;
                    }
                    GameUtils.killPlayer(player, false,
                            player.getLastHurtByMob() instanceof Player killerPlayer ? killerPlayer : null,
                            GameConstants.DeathReasons.CANNOT_SWIM);
                            
                    player.updateFluidOnEyes();
                    player.updateInWaterStateAndDoFluidPushing();

                    if (GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(player)
                            && isHeadUnderWater(player)) {
                        GameUtils.forceKillPlayer(player, false,
                                player.getLastHurtByMob() instanceof Player killerPlayer ? killerPlayer : null,
                                GameConstants.DeathReasons.CANNOT_SWIM);
                    }
                }
            }
            if (!areas.areasSettings.allowInDeepWater) {
                if (checkPlayerIsInDeepWater(player, areas)) {

                    if (InControlCCA
                            .bounceBackIfControlled(player)) {
                        return;
                    }
                    GameUtils.killPlayer(player, false,
                            player.getLastHurtByMob() instanceof Player killerPlayer ? killerPlayer : null,
                            GameConstants.DeathReasons.CANNOT_SWIM);
                    player.updateFluidOnEyes();
                    player.updateInWaterStateAndDoFluidPushing();

                    if (GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(player)
                            && checkPlayerIsInDeepWater(player, areas)) {
                        GameUtils.forceKillPlayer(player, false,
                                player.getLastHurtByMob() instanceof Player killerPlayer ? killerPlayer : null,
                                GameConstants.DeathReasons.CANNOT_SWIM);
                    }
                }
            }
            if (!areas.areasSettings.canSimpleSwim) {
                if (checkPlayerIsSwiming(player, areas)) {
                    if (InControlCCA
                            .bounceBackIfControlled(player)) {
                        return;
                    }
                    GameUtils.killPlayer(player, false,
                            player.getLastHurtByMob() instanceof Player killerPlayer ? killerPlayer : null,
                            GameConstants.DeathReasons.CANNOT_SWIM);
                    if (GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(player)
                            && checkPlayerIsSwiming(player, areas)) {
                        GameUtils.forceKillPlayer(player, false,
                                player.getLastHurtByMob() instanceof Player killerPlayer ? killerPlayer : null,
                                GameConstants.DeathReasons.CANNOT_SWIM);
                    }
                }
            }
            if (!areas.areasSettings.canInLava) {
                if (checkPlayerIsInLava(player, areas)) {

                    if (InControlCCA
                            .bounceBackIfControlled(player)) {
                        return;
                    }
                    GameUtils.killPlayer(player, false,
                            player.getLastHurtByMob() instanceof Player killerPlayer ? killerPlayer : null,
                            GameConstants.DeathReasons.LAVA);
                            
                    player.updateFluidOnEyes();
                    player.updateInWaterStateAndDoFluidPushing();

                    if (GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(player)
                            && checkPlayerIsInLava(player, areas)) {
                        GameUtils.forceKillPlayer(player, false,
                                player.getLastHurtByMob() instanceof Player killerPlayer ? killerPlayer : null,
                                GameConstants.DeathReasons.LAVA);
                    }
                }
            }

        } else {
            gameCCA.playerBannedBlockTime.remove(player.getUUID());
            perPlayerDarknessTime.remove(player.getUUID());
            // 实际领域成员已在上方返回；远端区域里的普通玩家仍须正常判定越界。
            GameUtils.killPlayer(player, false,
                    player.getLastHurtByMob() instanceof Player killerPlayer ? killerPlayer : null,
                    GameConstants.DeathReasons.FELL_OUT_OF_TRAIN);
            if (!GameUtils.isPlayerEliminated(player) && (player.getZ() >= 19000)) {
                GameUtils.forceKillPlayer(player, false,
                        player.getLastHurtByMob() instanceof Player killerPlayer ? killerPlayer : null,
                        GameConstants.DeathReasons.FELL_OUT_OF_TRAIN);
            }
        }

    }

    public static boolean isInDarkness(ServerPlayer player) {
        final var level = player.serverLevel();
        if (player.hasEffect(MobEffects.NIGHT_VISION)) {
            return false;
        }
        if (player.getMainHandItem().is(ModItems.FLASHLIGHT)) {
            if (player.getMainHandItem().getOrDefault(SREDataComponentTypes.STATUS, false))
                return false;
        }
        return level.getBrightness(LightLayer.BLOCK, BlockPos.containing(player.getEyePosition())) < 3
                && (level.getBrightness(LightLayer.SKY,
                        BlockPos.containing(player.getEyePosition())) < 10
                        || level.getDayTime() > 13000);
    }

    private static void checkPlayerDarkness(ServerPlayer player, AreasWorldComponent areas,
            SREGameWorldComponent gameCCA) {
        if (player.isSpectator() || player.isCreative())
            return;
        if (player.hasEffect(ModEffects.SAFE_TIME)) {
            return;
        }
        if (areas.areasSettings.deadInDarknessTime > 0) {
            final var level = player.level();
            if (SREWorldBlackoutComponent.KEY.get(level).isBlackoutActive()) {
                int time = perPlayerDarknessTime.getOrDefault(player.getUUID(), 0);
                if (time > 0 && level.getGameTime() % 20 == 1) {
                    player.displayClientMessage(
                            Component.translatable("message.starrailexpress.darkness_warn.warning.blackout",
                                    (areas.areasSettings.deadInDarknessTime - time) / 20),
                            true);
                }
                return;
            }
            var role = RoleUtils.getPlayerRole(player);
            // 黑暗致死按真实阵营：隐藏身份为杀手阵营的职业（魔术师）仍会像平民一样被黑暗吞没。
            if (role == null || role.isActualKillerTeam()) {
                if (perPlayerDarknessTime.containsKey(player.getUUID()))
                    perPlayerDarknessTime.remove(player.getUUID());
                return;
            }
            if (isInDarkness(player)) {
                int time = perPlayerDarknessTime.getOrDefault(player.getUUID(), 0);

                if (time > areas.areasSettings.deadInDarknessTime) {
                    // 免疫黑暗死亡的职业不会被黑暗判定致死
                    if (role == null || !role.isDarknessImmune()) {
                        GameUtils.killPlayer(player, true, null, GameConstants.DeathReasons.DEATH_IN_DARKNESS);
                    }
                    perPlayerDarknessTime.remove(player.getUUID());
                } else {
                    perPlayerDarknessTime.put(player.getUUID(), time + 1);
                    if (time % 20 == 1) {
                        player.displayClientMessage(
                                Component.translatable("message.starrailexpress.darkness_warn.warning",
                                        (areas.areasSettings.deadInDarknessTime - time) / 20),
                                true);
                    }
                }
            } else {
                if (perPlayerDarknessTime.containsKey(player.getUUID()))
                    perPlayerDarknessTime.remove(player.getUUID());
            }
        }
    }

    private static void checkPlayerBannedBlocks(ServerPlayer player, AreasWorldComponent areas,
            SREGameWorldComponent gameCCA) {
        final var level = player.level();
        if (level.getGameTime() % 2 != 0) // 2tick 检测一次
            return;
        if (player.isSpectator()) {
            if (gameCCA.playerBannedBlockTime.containsKey(player.getUUID()))
                gameCCA.playerBannedBlockTime.remove(player.getUUID());
            return;
        }
        var role = RoleUtils.getPlayerRole(player);
        if (role == null) {
            if (gameCCA.playerBannedBlockTime.containsKey(player.getUUID()))
                gameCCA.playerBannedBlockTime.remove(player.getUUID());
            return;
        }
        final var pos1 = SREGameWorldComponent.findNearestSupportBelow(player, 3);
        if (pos1 == null)
            return;
        final var blockState1 = level.getBlockState(pos1);
        final String blockId1 = getBlockId(blockState1);
        PlayerBannedBlockTimeInfo nowInfo = gameCCA.playerBannedBlockTime.getOrDefault(player.getUUID(), null);
        for (var info : areas.areasSettings.bannedBlock) {
            if (info.blockId() == null)
                continue;
            var res = ResourceLocation.tryParse(info.blockId());
            if (res == null)
                continue;
            var infoBlockId = res.toString();
            if (info.blockId().equalsIgnoreCase(blockId1)) {
                boolean canDead = true;
                if (isKillerTeamRoleStatic(role)) {
                    if (info.deathTimeForKillers() < 0) {
                        canDead = false;
                    }
                } else {
                    if (info.deathTimeForInnocent() < 0) {
                        canDead = false;
                    }
                }
                if (canDead) {
                    if (InControlCCA
                            .bounceBackIfControlled(player)) {
                        return;
                    }
                    if (nowInfo == null || nowInfo.standonTick <= 0) {
                        gameCCA.playerBannedBlockTime.put(player.getUUID(),
                                new PlayerBannedBlockTimeInfo(infoBlockId, level.getGameTime()));
                    } else if (infoBlockId.equalsIgnoreCase(infoBlockId)) {
                        if (isKillerTeamRoleStatic(role)) {
                            if (level.getGameTime() - nowInfo.standonTick > info.deathTimeForKillers()) {
                                if (org.agmas.noellesroles.game.roles.killer.manipulator.InControlCCA
                                        .bounceBackIfControlled(player)) {
                                    return;
                                }
                                GameUtils.killPlayer(player, true, null, GameConstants.DeathReasons.TOUCH_INCORRECT);
                                if (gameCCA.playerBannedBlockTime.containsKey(player.getUUID()))
                                    gameCCA.playerBannedBlockTime.remove(player.getUUID());
                            }
                        } else {
                            if (level.getGameTime() - nowInfo.standonTick > info.deathTimeForInnocent()) {
                                if (org.agmas.noellesroles.game.roles.killer.manipulator.InControlCCA
                                        .bounceBackIfControlled(player)) {
                                    return;
                                }
                                GameUtils.forceKillPlayer(player, true, null,
                                        GameConstants.DeathReasons.TOUCH_INCORRECT);
                                if (gameCCA.playerBannedBlockTime.containsKey(player.getUUID()))
                                    gameCCA.playerBannedBlockTime.remove(player.getUUID());
                            }
                        }

                    } else {
                        if (org.agmas.noellesroles.game.roles.killer.manipulator.InControlCCA
                                .bounceBackIfControlled(player)) {
                            return;
                        }
                        gameCCA.playerBannedBlockTime.put(player.getUUID(),
                                new PlayerBannedBlockTimeInfo(infoBlockId, level.getGameTime()));
                    }
                    return;
                }
            }
        }
        if (gameCCA.playerBannedBlockTime.containsKey(player.getUUID()))
            gameCCA.playerBannedBlockTime.remove(player.getUUID());
    }

    public static String getBlockId(BlockState state) {
        if (state == null || state.getBlock() == null)
            return "";
        final var res = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        if (res == null)
            return "";
        return res.toString();
    }

    private static boolean checkPlayerIsInLava(ServerPlayer player, AreasWorldComponent areas) {
        if (player.isInLava()) {
            return true;
        }
        if (player.getVehicle() != null) {
            if (player.getVehicle().isInLava())
                return true;
        }
        return false;
    }

    private static boolean checkPlayerIsOutOfAreas(ServerPlayer player, AreasWorldComponent areas) {
        if (player.getY() < areas.playArea.minY || player.getY() > areas.playArea.maxY) {
            return true;
        }
        return false;
    }

    private static boolean checkPlayerUnderwater(ServerPlayer player) {
        return isHeadUnderWater(player);
    }

    private static boolean checkPlayerIsInDeepWater(ServerPlayer player, AreasWorldComponent areas) {
        if (isHeadUnderWater(player)) {
            return true;
        }
        if (player.getVehicle() != null) {
            if (isHeadUnderWater(player.getVehicle()))
                return true;
        }

        final var block = player.level()
                .getBlockState(new BlockPos((int) player.getX(), (int) player.getY(), (int) player.getZ())).getBlock();
        final var block1 = player.level()
                .getBlockState(new BlockPos((int) player.getX(), (int) (player.getY() - 1), (int) player.getZ()))
                .getBlock();
        if (block == Blocks.WATER && block1 == Blocks.WATER) {
            return true;
        }
        return false;
    }

    private static boolean checkPlayerIsSwiming(ServerPlayer player, AreasWorldComponent areas) {
        if (!isHeadUnderWater(player)) {
            if (player.getVehicle() != null) {
                if (!isHeadUnderWater(player.getVehicle()))
                    return false;
            } else {
                return false;
            }
        }
        final var block = player.level()
                .getBlockState(new BlockPos((int) player.getX(), (int) player.getY(), (int) player.getZ())).getBlock();
        final var block1 = player.level()
                .getBlockState(new BlockPos((int) player.getX(), (int) (player.getY() + 1), (int) player.getZ()))
                .getBlock();
        final var block2 = player.level()
                .getBlockState(new BlockPos((int) player.getX(), (int) (player.getY() + 2), (int) player.getZ()))
                .getBlock();
        if ((block == Blocks.WATER && block1 == Blocks.WATER && block2 == Blocks.WATER)) {
            return true;
        }
        return false;
    }

    /**
     * 头部（眼睛）是否浸在水中。
     *
     * <p>
     * 不能直接用 {@link net.minecraft.world.entity.Entity#isUnderWater()} 判定体型被强制缩小的玩家：
     * 它读 {@code wasEyeInWater}，而眼高会被 SCALE 属性一起缩放（{@code LivingEntity#getDimensions}
     * 走 {@code EntityDimensions.scale(scale)}，宽度/高度/眼高同时乘缩放）。典型受害者：
     * <ul>
     * <li>下方双生之子：半身缩放后眼高只剩 {@code 1.62 * 0.5 = 0.81}，但叠起来整体仍是 1.8 高；</li>
     * <li>卡布奇诺咖啡师：{@code ChinoRole#onAssignedModifiers} 强制给侏儒修饰符
     * （{@code TraitorAndModifiers#DWARF_MODIFIER}，{@code -0.33} 乘算 → 缩放 {@code 0.67}），
     * 站立眼高 {@code 1.62 * 0.67 = 1.085}、蹲下 {@code 1.27 * 0.67 = 0.851}。</li>
     * </ul>
     * 两者都会在「普通玩家走进 1 格浅水完全没事」的水面高度（水源约 0.875）被判成眼睛入水。因此对
     * {@link #needsNormalEyeHeight(Player)} 为真的玩家按普通玩家站立眼高判定，其余实体（含上方双生
     * 之子与各类载具）保持原版语义。
     */
    private static boolean isHeadUnderWater(net.minecraft.world.entity.Entity entity) {
        if (entity == null) {
            return false;
        }
        if (!(entity instanceof Player player) || !needsNormalEyeHeight(player)) {
            return entity.isUnderWater();
        }
        double eyeY = headCheckEyeY(player);
        BlockPos eyePos = BlockPos.containing(entity.getX(), eyeY, entity.getZ());
        FluidState fluid = entity.level().getFluidState(eyePos);
        if (fluid.isEmpty() || !fluid.is(FluidTags.WATER)) {
            return false;
        }
        return eyeY < eyePos.getY() + fluid.getHeight(entity.level(), eyePos);
    }

    /**
     * 「头顶（眼睛）入水」判定是否需要按正常体型玩家的眼高来算。
     *
     * <p>目前两类玩家会被强制缩小体型，导致 {@code getEyeY()} 低于普通玩家、进浅水即被判成眼睛入水：
     * 下方双生之子（半身缩放）与卡布奇诺咖啡师（强制侏儒修饰符 {@code -0.33} 乘算 → {@code 0.67}）。
     * 判定按「与正常玩家一致」统一放宽，不会因此漏判真正的深水。
     */
    private static boolean needsNormalEyeHeight(Player player) {
        if (player == null) {
            return false;
        }
        if (TwinChildrenHandler.isStackedLower(player)) {
            return true;
        }
        SREGameWorldComponent game = getInstance(player);
        return game != null && game.isRole(player, AnimeRoles.KAFU_CHINO);
    }

    /** 见 {@link #needsNormalEyeHeight(Player)}；蹲下也按站立眼高算，判定只会更宽松。 */
    private static double headCheckEyeY(Player player) {
        if (player != null && TwinChildrenHandler.isStackedLower(player)) {
            return TwinChildrenHandler.stackedHeadCheckEyeY(player);
        }
        return player == null ? 0.0D : player.getY() + TwinChildrenHandler.NORMAL_EYE_HEIGHT;
    }

    private void tickCommon() {
        if (roleWorldComponent == null) {
            roleWorldComponent = SRERoleWorldComponent.KEY.get(world);
        }
        // fade and start / stop game
        if (this.getGameStatus() == GameStatus.STARTING || this.getGameStatus() == GameStatus.STOPPING) {
            boolean holdStop = this.getGameStatus() == GameStatus.STOPPING
                    && (org.agmas.noellesroles.game.MirrorReunionEndEgg.shouldHoldFade(world)
                            || org.agmas.noellesroles.game.command_block.CommandBlockFinaleManager.shouldHoldFade(world));
            if (!holdStop) {
                boolean snap = this.getGameStatus() == GameStatus.STOPPING
                        && (org.agmas.noellesroles.game.MirrorReunionEndEgg.consumeSnapFinalize(world)
                                || org.agmas.noellesroles.game.command_block.CommandBlockFinaleManager.consumeSnapFinalize(world));
                this.setFade(snap ? GameConstants.FADE_TIME + GameConstants.FADE_PAUSE : fade + 1);

                if (this.getFade() >= GameConstants.FADE_TIME + GameConstants.FADE_PAUSE) {
                    if (world instanceof ServerLevel serverWorld) {
                        if (this.getGameStatus() == GameStatus.STARTING)
                            GameUtils.initializeGame(serverWorld);
                        if (this.getGameStatus() == GameStatus.STOPPING)
                            GameUtils.finalizeGame(serverWorld);
                    } else {
                        if (this.getGameStatus() == GameStatus.STARTING)
                            this.setGameStatus(GameStatus.ACTIVE);
                        if (this.getGameStatus() == GameStatus.STOPPING)
                            this.setGameStatus(GameStatus.INACTIVE);
                    }
                }
            }
        } else if (this.fade > 0) {
            if (gameMode != null && gameMode.hasPreSounds() && gameStatus == GameStatus.ACTIVE) {
                this.fade = 0;
            } else {
                this.fade--;
            }
        }

        if (this.isRunning()) {
            if (gameMode == null) {
                return;
            }
            gameMode.tickCommonGameLoop(this.world);
        }
    }

    public boolean canSeeKillerTeammate(Player player) {
        var role = getAllegianceRole(player);
        return role != null && role.canSeeTeammateKillerRole();
    }

    /**
     * 杀手团队（判定层，权威实现 {@link RoleTeam#isKillerTeam(SRERole)}）：
     * 杀手阵营 + 杀手方中立 + 隐藏身份为杀手团队（含杀手阵营）的职业，如魔术师。
     * <p>胜利结算 / 存活人数统计不适用，请用 {@code canIncreaseSurviving*} 等真实阵营口径。
     */
    public boolean isKillerTeamRole(SRERole role) {
        return RoleTeam.isKillerTeam(role);
    }

    /**
     * 杀手团队（真实层，{@link RoleTeam#isKillerTeamReal(SRERole)}）：忽略隐藏身份，
     * 如魔术师真实仍是平民。
     * <p>用于小脑（误杀）判定这类必须按真实阵营结算的地方。
     */
    public boolean isActualKillerTeamRole(SRERole role) {
        return RoleTeam.isKillerTeamReal(role);
    }

    /** 真正的杀手（{@link RoleTeam#isKiller(SRERole)}，不含隐藏身份为杀手阵营的职业）。 */
    public boolean isKillerRole(SRERole role) {
        return RoleTeam.isKiller(role);
    }

    /** 真实层：该玩家是否属于杀手阵营（不看隐藏身份）。 */
    public boolean isActualKillerTeam(UUID player) {
        return player != null && isActualKillerTeamRole(this.getAllegianceRole(player));
    }

    public boolean isKillerTeam(UUID player) {
        if (player != null) {
            return isKillerTeamRole(this.getAllegianceRole(player));
        }
        return false;
    }

    public boolean isKillerTeam(Player player) {
        if (player != null) {
            return isKillerTeam(player.getUUID());
        }
        return false;
    }

    public static boolean isKillerTeamStatic(Player player) {
        if (player != null) {
            return getInstance(player).isKillerTeam(player.getUUID());
        }
        return false;
    }

    public static boolean isInnocentStatic(Player player) {
        if (player != null) {
            return getInstance(player).isInnocent(player.getUUID());
        }
        return false;
    }

    /** 杀手团队（判定层）：权威实现 {@link RoleTeam#isKillerTeam(SRERole)}。 */
    public static boolean isKillerTeamRoleStatic(SRERole role) {
        return RoleTeam.isKillerTeam(role);
    }

    /** 真正的杀手：权威实现 {@link RoleTeam#isKiller(SRERole)}。 */
    public static boolean isKillerRoleStatic(SRERole role) {
        return RoleTeam.isKiller(role);
    }

    /**
     * 好人团队判定（{@link #isKillerTeamRoleStatic(SRERole)} 的对偶），
     * 权威实现 {@link RoleTeam#isInnocentTeam(SRERole)}：
     * 乘客阵营 + 警长阵营 + 好人方中立 + 隐藏身份为好人团队（含乘客 / 警长 / 好人方中立）的职业。
     * <p>与杀手团队互斥（隐藏身份优先）。
     */
    public static boolean isInnocentTeamRoleStatic(SRERole role) {
        return RoleTeam.isInnocentTeam(role);
    }

    /** 好人团队（真实层，忽略隐藏身份）：{@link RoleTeam#isInnocentTeamReal(SRERole)}。 */
    public static boolean isActualInnocentTeamRoleStatic(SRERole role) {
        return RoleTeam.isInnocentTeamReal(role);
    }

    /**
     * 好人团队（判定层，{@link RoleTeam#isInnocentTeam(SRERole)}）：
     * 乘客 + 警长 + 好人方中立 + 隐藏身份为好人团队（含乘客 / 警长 / 好人方中立）的职业。
     * <p>需要真实阵营口径请用 {@link RoleTeam#isInnocentTeamReal(SRERole)}。
     */
    public boolean isInnocentTeam(UUID player) {
        if (player != null) {
            return isInnocentTeamRoleStatic(this.getAllegianceRole(player));
        }
        return false;
    }

    /** 好人团队（判定层），与 {@link #isInnocentTeam(UUID)} 同义。 */
    public boolean isInnocentTeam(Player player) {
        if (player != null) {
            return isInnocentTeam(player.getUUID());
        }
        return false;
    }

    /** 好人团队（判定层），静态入口。 */
    public static boolean isInnocentTeamStatic(Player player) {
        if (player != null) {
            return getInstance(player).isInnocentTeam(player.getUUID());
        }
        return false;
    }

    /** 中立团队（判定层，{@link RoleTeam#isNeutralTeam(SRERole)}）。 */
    public boolean isNeutralTeam(@NotNull UUID player) {
        return RoleTeam.isNeutralTeam(getAllegianceRole(player));
    }

    /** 中立团队（判定层）。 */
    public boolean isNeutralTeam(@NotNull Player player) {
        return isNeutralTeam(player.getUUID());
    }

    public boolean canAutoAddMoney(ServerPlayer player) {
        var role = this.getRole(player);
        if (role == null)
            return false;
        return role.canAutoAddMoney();
    }

    /** 该职业是否拥有被动游戏币收入（自然增长游戏币）。 */
    public boolean canAutoAddMiniGameToken(ServerPlayer player) {
        var role = this.getRole(player);
        if (role == null)
            return false;
        return role.canAutoAddMiniGameToken();
    }

    public boolean isVigilanteTeam(ServerPlayer player) {
        var role = this.getRole(player);
        if (role == null)
            return false;
        return role.isVigilanteTeam();
    }

    public int getRoleType(Player player) {
        if (player == null) {
            return -1;
        }
        SRERole role = this.getRole(player);
        return RoleUtils.getRoleType(role);
    }

    /**
     * 获取当前场上剩余玩家阵营信息（返回阵营数量）
     */
    public static class AlivePlayerRoleTeamInfo {
        public final int innocent;
        public final int all_neturals;
        public final int neturals_for_killer;
        public final int custom_winner_neturals;
        public final int killer;
        public final int vigilante;

        public AlivePlayerRoleTeamInfo(int innocent, int vigilante, int all_neturals, int neturals_for_killer,
                int custom_winner_neturals, int killer) {
            this.innocent = innocent;
            this.all_neturals = all_neturals;
            this.neturals_for_killer = neturals_for_killer;
            this.custom_winner_neturals = custom_winner_neturals;
            this.killer = killer;
            this.vigilante = vigilante;
        }

        public boolean hasKiller() {
            return killer > 0;
        }

        public boolean hasKillerTeam() {
            return killer + neturals_for_killer > 0;
        }

        public boolean hasNeuturals() {
            return all_neturals > 0;
        }

        public boolean hasNeuturalsForKiller() {
            return neturals_for_killer > 0;
        }

        public boolean hasVigilante() {
            return vigilante > 0;
        }

        public boolean hasInnocentAndVigilante() {
            return innocent + vigilante > 0;
        }

        public boolean hasCustomWinnerNeturals() {
            return custom_winner_neturals > 0;
        }
    }

    public AlivePlayerRoleTeamInfo getAlivePlayerRoleTeamInfo() {
        List<UUID> players = SREPlayerUtils.getServerPlayersUUID(world);
        int innocent = 0;
        int all_neturals = 0;
        int neturals_for_killer = 0;
        int custom_winner_neturals = 0;
        int killer = 0;
        int vigilante = 0;
        for (var p : players) {
            if (!SREPlayerUtils.isPlayerAlive(this.world, p)) {
                continue;
            }
            SRERole role = getAllegianceRole(p);
            if (role == null) {
                continue;
            }
            if (role.isVigilanteTeam()) {
                vigilante++;
            } else if (role.isInnocent() && !role.isNeutrals()) {
                innocent++;
            } else if (role.isNeutrals()) {
                all_neturals++;
                if (role.isNeutralForKiller()) {
                    neturals_for_killer++;
                } else {
                    custom_winner_neturals++;
                }
            } else {
                killer++;
            }
        }
        return new AlivePlayerRoleTeamInfo(innocent, vigilante, all_neturals, neturals_for_killer,
                custom_winner_neturals, killer);
    }

    public static SREGameWorldComponent getInstance(Player player) {
        return KEY.get(player.level());
    }

    public static SREGameWorldComponent getInstance(Level level) {
        return KEY.get(level);
    }

    public boolean isInnocentTeamRole(SRERole role) {
        return isInnocentTeamRoleStatic(role);
    }

    public static BlockPos findNearestSupportBelow(Player player, int maxDistance) {
        Level level = player.level();
        BlockPos.MutableBlockPos mutablePos = new BlockPos.MutableBlockPos();

        // 玩家脚部的实际世界坐标（浮点数）
        double feetY = player.getY();

        for (int i = 0; i < maxDistance; i++) {
            // 关键修正：从玩家脚部所在的方块层开始（i=0），依次往下（i=1, 2...）
            mutablePos.set(
                    player.blockPosition().getX(),
                    player.blockPosition().getY() - i, // 注意这里是 -i，不是 -1 - i
                    player.blockPosition().getZ());

            BlockState state = level.getBlockState(mutablePos);
            if (state.isAir()) {
                continue;
            }

            // 获取针对玩家的碰撞箱（注意 CollisionContext.of(player) 很重要）
            VoxelShape shape = state.getCollisionShape(level, mutablePos, CollisionContext.of(player));
            if (shape.isEmpty()) {
                continue;
            }

            // 获取这个方块碰撞箱在世界中的最高点 Y 值
            double topY = mutablePos.getY() + shape.max(Direction.Axis.Y);

            // 判定条件：
            // 1. 碰撞箱顶部必须 <= 玩家脚底高度（在脚下，不能把玩家顶起来）
            // 2. 脚底到方块顶部的垂直距离必须小于 1.2 格（约等于跳跃高度，防止隔着几格空气站上去）
            if (topY <= feetY && (feetY - topY) < 1.2) {
                return mutablePos.immutable();
            }
        }
        return null;
    }

    public boolean canIncreaseSurvivingInnocents(Player player) {
        var role = getAllegianceRole(player);
        if (role == null)
            return false;
        Boolean override = resolveSurvivingCountOverride(player, RoleTeam.Team.INNOCENT);
        if (override != null)
            return override;
        if (isDualCountDeadlock(role)) {
            return false;
        }
        return role.canIncreaseSurvivingInnocents();
    }

    public boolean canIncreaseSurvivingKillers(ServerPlayer player) {
        var role = getAllegianceRole(player);
        if (role == null)
            return false;
        Boolean override = resolveSurvivingCountOverride(player, RoleTeam.Team.KILLER);
        if (override != null)
            return override;
        if (isDualCountDeadlock(role)) {
            return false;
        }
        return role.canIncreaseSurvivingKillers();
    }

    /**
     * 玩家维度的存活人数结算口径覆盖（{@link SurvivingCountEvents#SURVIVING_COUNT}）。
     *
     * @return {@code true} 计入该侧存活人数，{@code false} 不计入，{@code null} 沿用职业默认口径
     */
    private Boolean resolveSurvivingCountOverride(Player player, RoleTeam.Team team) {
        if (player == null) {
            return null;
        }
        return SurvivingCountEvents.SURVIVING_COUNT.invoker().resolve(player, team);
    }

    /**
     * 「双重计数」死锁判定与放行。
     *
     * <p>
     * 当一个职业同时被设置了「结算计入好人」与「结算计入杀手」时，它会被同时计入两侧
     * （相当于一个职业占 1 好人 + 1 杀手共 2 人）。若场上<b>所有</b>存活玩家的职业都是这类
     * 双重计数职业，好人与杀手计数恒 ≥ 1，常规阵营结算（KILLERS / PASSENGERS）永远无法
     * 发生，游戏无法结束。
     *
     * <p>
     * 该情况下两个计数方法对双重计数职业均返回 false（放行）：结算流程继续走
     * AllowGameEnd → CustomWinnerClass 的各职业胜利判断逻辑（独立胜利「只剩自己」
     * 「只剩自己和指定职业」「存活到最后」、跟随获胜等按各自条件判定结算）。
     */
    private boolean isDualCountDeadlock(SRERole role) {
        // 非双重计数职业快速短路，不做全场遍历
        if (!role.canIncreaseSurvivingInnocents() || !role.canIncreaseSurvivingKillers()) {
            return false;
        }
        boolean anyDualCounted = false;
        for (var p : world.players()) {
            if (!(p instanceof ServerPlayer sp) || !GameUtils.isPlayerAliveAndSurvival(sp)) {
                continue;
            }
            var r = getAllegianceRole(sp);
            if (r == null || !r.canIncreaseSurvivingInnocents() || !r.canIncreaseSurvivingKillers()) {
                return false;
            }
            anyDualCounted = true;
        }
        return anyDualCounted;
    }

    public int refreshPsychoCount(boolean sync) {
        int count = 0;
        var players = world.players();
        for (var pl : players) {
            if (!GameUtils.isPlayerSpectator(pl)) {
                var ppc = SREPlayerPsychoComponent.KEY.maybeGet(pl).orElse(null);
                if (ppc != null) {
                    if (ppc.psychoTicks > 0) {
                        count++;
                    }
                }
            }
        }
        this.psychosActive = count;
        if (sync) {
            sync();
        }
        return count;
    }

    public static boolean isNeutalsRoleStatic(SRERole r) {
        if (r == null) {
            return false;
        }
        return r.isNeutrals() && !r.isNeutralForInnocent() && !r.isNeutralForKiller();
    }

    public boolean hasRole(Player player) {
        if (player == null)
            return false;
        return getRole(player) != null;
    }

    public static boolean isInnocentRoleStatic(SRERole value) {
        if (value == null) {
            return false;
        }
        return value.isInnocent();
    }
}
