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

package org.agmas.noellesroles.role_data.vigilante;

import io.wifi.starrailexpress.api.data.RoleDataContext;
import io.wifi.starrailexpress.api.impl.SimpleRoleData;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.NotNull;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class GhostEyeRoleData extends SimpleRoleData {

    /** 被动扫描半径（格）。客户端轮廓判定与服务端一致。 */
    public static final int SCAN_RADIUS = 20;
    /** 单次扫描的轮廓显示时长（tick）= 2 秒。 */
    public static final int REVEAL_TICKS = 40;
    /** 隐身目标的显形时长缩减 60%（保留 40%）= 16 tick（0.8 秒）。 */
    public static final int INVISIBLE_REVEAL_TICKS = Math.max(1, (int) Math.round(REVEAL_TICKS * 0.4));
    private static final EntityDataAccessor<Byte> SHARED_FLAGS = new EntityDataAccessor<>(0,
            EntityDataSerializers.BYTE);
    private static final byte GLOWING_FLAG = 0x40;

    /** 距下一次扫描的剩余 tick（同步给本人客户端，供 HUD 显示）。 */
    public int scanCountdown = REVEAL_TICKS;
    /** 当前轮廓显示剩余 tick（同步给本人客户端）。 */
    public int revealTicks = 0;

    private final Set<Integer> ghostEyeGlowingEntityIds = new HashSet<>();

    public GhostEyeRoleData(RoleDataContext context) {
        super(context);
    }

    @Override
    public Player getPlayer() {
        return player;
    }

    @Override
    public boolean shouldSyncWith(ServerPlayer p) {
        return p == player;
    }

    @Override
    public void init() {
        scanCountdown = GameConstants.getInTicks(0, NoellesRolesConfig.HANDLER.instance().ghostEyeScanInterval);
        revealTicks = 0;
        if (player instanceof ServerPlayer sp) GhostEyeDomain.closeOwned(sp);
        clearGhostEyeGlow();
        sync();
    }

    @Override
    public void clear() {
        init();
    }

    // ==================== 主动·诡域入口 ====================

    /** 由 {@code AbilityHandler} 调用。展开成功才消耗技能冷却。 */
    public boolean deployDomain() {
        if (!(player instanceof ServerPlayer sp) || !GameUtils.isPlayerAliveAndSurvival(player))
            return false;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (!isGhostEyeRole(gameWorld, player))
            return false;

        int duration = GameConstants.getInTicks(0, NoellesRolesConfig.HANDLER.instance().ghostEyeDomainDuration);
        if (!GhostEyeDomain.open(sp, duration)) return false;
        sp.serverLevel().playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 0.8f, 0.6f);
        return true;
    }

    // ==================== 每 tick 处理 ====================

    @Override
    public void serverTick() {
        if (!(player instanceof ServerPlayer sp))
            return;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (!isGhostEyeRole(gameWorld, player) || !GameUtils.isPlayerAliveAndSurvival(player)) {
            clearGhostEyeGlow();
            return;
        }

        // 被动·鬼眼：周期性扫描
        if (scanCountdown > 0)
            scanCountdown--;
        if (scanCountdown <= 0) {
            scanCountdown = GameConstants.getInTicks(0, NoellesRolesConfig.HANDLER.instance().ghostEyeScanInterval);
            revealTicks = REVEAL_TICKS;
            // 仅向杨间本人播放扫描提示音，避免周期性暴露自身位置
            sp.playNotifySound(SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.6f, 1.4f);
            sync();
        }
        if (revealTicks > 0) {
            // 诡域内由直觉直接描边，不再额外篡改发光位，受困的第二位杨间也不能靠扫描透视。
            if (GhostEyeDomain.contains(sp)) clearGhostEyeGlow();
            else sendGhostEyeGlow(sp);
            revealTicks--;
            if (revealTicks == 0) {
                clearGhostEyeGlow();
                sync();
            }
        }
        // 每 20 tick（1 秒）同步一次，保证 HUD 倒计时平滑显示
        if (sp.serverLevel().getGameTime() % 20 == 0) {
            sync();
        }
    }

    public static boolean isGhostEyeRole(SREGameWorldComponent gameWorld, Player player) {
        if (gameWorld == null || player == null)
            return false;
        var role = gameWorld.getRole(player);
        return role != null && role.identifier().equals(ModRoles.GHOST_EYE_ID);
    }

    private void sendGhostEyeGlow(ServerPlayer viewer) {
        if (!(viewer.level() instanceof ServerLevel level))
            return;
        double radiusSq = SCAN_RADIUS * SCAN_RADIUS;
        AABB box = viewer.getBoundingBox().inflate(SCAN_RADIUS);

        for (ServerPlayer target : level.getEntitiesOfClass(ServerPlayer.class, box,
                GameUtils::isPlayerAliveAndSurvival)) {
            if (target == viewer || target.isSpectator() || GhostEyeDomain.separated(viewer, target))
                continue;
            if (target.distanceToSqr(viewer) > radiusSq)
                continue;
            // 隐身玩家仅在前 40% 的扫描时长内显形（时间 -60%）。
            if (target.isInvisible() && revealTicks <= REVEAL_TICKS - INVISIBLE_REVEAL_TICKS) {
                if (ghostEyeGlowingEntityIds.remove(target.getId())) {
                    byte flags = target.getEntityData().get(SHARED_FLAGS);
                    viewer.connection.send(new ClientboundSetEntityDataPacket(target.getId(),
                            List.of(new SynchedEntityData.DataValue<>(SHARED_FLAGS.id(), SHARED_FLAGS.serializer(),
                                    flags))));
                }
                continue;
            }

            byte flags = target.getEntityData().get(SHARED_FLAGS);
            byte glowingFlags = (byte) (flags | GLOWING_FLAG);
            viewer.connection.send(new ClientboundSetEntityDataPacket(target.getId(),
                    List.of(new SynchedEntityData.DataValue<>(SHARED_FLAGS.id(), SHARED_FLAGS.serializer(),
                            glowingFlags))));
            ghostEyeGlowingEntityIds.add(target.getId());
        }
    }

    private void clearGhostEyeGlow() {
        if (ghostEyeGlowingEntityIds.isEmpty()) return;
        if (!(player instanceof ServerPlayer viewer) || !(viewer.level() instanceof ServerLevel level)) {
            ghostEyeGlowingEntityIds.clear();
            return;
        }

        for (Integer entityId : new HashSet<>(ghostEyeGlowingEntityIds)) {
            if (!(level.getEntity(entityId) instanceof ServerPlayer target) || GhostEyeDomain.separated(viewer, target))
                continue;
            byte flags = target.getEntityData().get(SHARED_FLAGS);
            viewer.connection.send(new ClientboundSetEntityDataPacket(entityId,
                    List.of(new SynchedEntityData.DataValue<>(SHARED_FLAGS.id(), SHARED_FLAGS.serializer(), flags))));
        }
        ghostEyeGlowingEntityIds.clear();
    }

    @Override
    public void clientTick() {
        if (revealTicks > 0) {
            revealTicks--;
            if (revealTicks == 0) {
                SREClient.cachedHighLightMap.clear();
            }
        }
        if (scanCountdown > 0)
            scanCountdown--;
    }

    // ==================== NBT ====================

    @Override
    public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider p) {
        tag.putInt("revealTicks", revealTicks);
        tag.putInt("scanCountdown", scanCountdown);
    }

    @Override
    public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider p) {
        revealTicks = tag.getInt("revealTicks");
        scanCountdown = tag.getInt("scanCountdown");
        if (player.level().isClientSide)
            // 立即刷新本能高亮缓存，使白色轮廓的出现/消失更跟手
            SREClient.cachedHighLightMap.clear();
    }

    /**
     * 回溯发生在专用服务端，因此不能复用会触碰 {@link SREClient} 的同步读取方法。
     */
    @Override public void writeToRewindNbt(@NotNull CompoundTag tag, HolderLookup.Provider p) {
        tag.putInt("revealTicks", revealTicks);
        tag.putInt("scanCountdown", scanCountdown);
    }

    @Override public void readFromRewindNbt(@NotNull CompoundTag tag, HolderLookup.Provider p) {
        revealTicks = tag.getInt("revealTicks");
        scanCountdown = tag.getInt("scanCountdown");
    }

}
