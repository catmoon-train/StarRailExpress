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

package org.agmas.noellesroles.role_data.innocence;

import io.wifi.starrailexpress.api.data.RoleDataContext;
import io.wifi.starrailexpress.api.impl.SimpleRoleData;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.data.WaypointManager;
import io.wifi.starrailexpress.util.WaypointSync;
import org.agmas.noellesroles.ConfigWorldComponent;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.NotNull;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * 冒险家的职业数据（航点能力等）。
 *
 * <p>攀爬不在这里：攀爬状态像体力条一样挂在 Player 自己身上
 * （{@code PlayerClimbState}），所以冒险家只要
 * {@code AdventurerRole#canClimbWalls(Player)} 返回 true（PEAK 爬山图）就能爬，
 * 不需要自己的 RoleData 参与。
 */
public class AdventurerRoleData extends SimpleRoleData {

    /** 节流提示信息的间隔（仅用于避免持续性危害刷屏，不影响免疫本身）。 */
    private static final int MESSAGE_COOLDOWN_TICKS = 70; // 3.5 s
    private static final int WAYPOINT_COOLDOWN_TICKS = 120 * 20;
    private static final int WAYPOINT_DURATION_TICKS = 180 * 20; // 3 minutes
    /** 冒险家标点的颜色：ARGB 金色。 */
    private static final int ADVENTURER_WAYPOINT_COLOR = 0xFFFFD479;

    /** Death reasons the adventurer is immune to. */
    public static final Set<ResourceLocation> ENVIRONMENTAL_DEATHS = Set.of(
            GameConstants.DeathReasons.MANHOLE_SUFFOCATION,
            GameConstants.DeathReasons.STALACTITE_IMPALE,
            GameConstants.DeathReasons.FLAMETHROWER_BURNED,
            GameConstants.DeathReasons.BOULDER_CRUSH,
            GameConstants.DeathReasons.INCINERATOR_PUSHED,
            GameConstants.DeathReasons.FROZEN,
            GameConstants.DeathReasons.THIRST,
            GameConstants.DeathReasons.STARVED,
            GameConstants.DeathReasons.DROWNED,
            GameConstants.DeathReasons.SELF_LOST,
            GameConstants.DeathReasons.ANCIENT_BITE,
            // 机关地图的激光轰击装置：死因为激光穿透
            GameConstants.DeathReasons.LASER_PENETRATE);

    public static boolean isEnvironmentalDeath(ResourceLocation deathReason) {
        // Set.of(...).contains(null) 会抛 NPE，死因缺失时按「不是环境死因」处理。
        return deathReason != null && ENVIRONMENTAL_DEATHS.contains(deathReason);
    }

    public int waypointCooldown;
    public int waypointTimer; // remaining ticks until auto-off, 0 = inactive
    /**
     * Per-death-reason message throttle remaining (ticks); immunity itself is
     * unconditional.
     */
    public final Map<ResourceLocation, Integer> messageCooldowns = new HashMap<>();

    public AdventurerRoleData(RoleDataContext context) {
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
        waypointCooldown = 0;
        waypointTimer = 0;
        messageCooldowns.clear();
        sync();
    }

    @Override
    public void clear() {
        // 冒险家死亡 / 换职业 / 局末重置后 serverTick 不再运行，3 分钟计时器会半路停摆。
        // 无条件清一次临时标点（幂等），避免它残留到下一局。
        if (player instanceof ServerPlayer sp && sp.getServer() != null) {
            WaypointSync.clearAdventurerWaypoints(sp.getServer());
        }
        init();
    }

    @Override
    public void serverTick() {
        if (!SREGameWorldComponent.KEY.get(player.level()).isRole(player, ModRoles.ADVENTURER))
            return;

        if (waypointCooldown > 0)
            waypointCooldown--;

        // Waypoint auto-off after 3 minutes
        if (waypointTimer > 0) {
            waypointTimer--;
            if (waypointTimer == 0) {
                waypointOff(true);
            }
        }

        messageCooldowns.replaceAll((k, v) -> Math.max(0, v - 1));
        messageCooldowns.values().removeIf(v -> v <= 0);

        if (player.tickCount % 20 == 0)
            sync();
    }

    /**
     * 冒险家无条件免疫场景方块的环境致死：本方法始终返回 true（阻止该死亡）。
     * 仅按死因节流提示信息，避免持续性危害（如喷火装置、雾区）反复触发刷屏。
     * 
     * @return 始终为 true，表示应阻止此环境死亡。
     */
    public boolean blockEnvironmentalDeath(ResourceLocation deathReason) {
        if (!messageCooldowns.containsKey(deathReason)) {
            messageCooldowns.put(deathReason, MESSAGE_COOLDOWN_TICKS);
            if (player instanceof ServerPlayer sp) {
                sp.displayClientMessage(
                        Component.translatable("message.noellesroles.adventurer.immunity")
                                .withStyle(ChatFormatting.GREEN),
                        true);
            }
        }
        return true;
    }

    /**
     * 在当前位置创建一个全队可见的临时标点，{@link #WAYPOINT_DURATION_TICKS} 后自动清除。
     *
     * <p>标点放在 {@link WaypointManager#ADVENTURER_PATH} 这条独立通道里：不落盘、
     * 不受 OP 的全局路径点开关影响，由全量同步下发给所有客户端。</p>
     */
    public void useWaypointAbility() {
        if (!(player instanceof ServerPlayer sp))
            return;
        if (waypointCooldown > 0) {
            sp.displayClientMessage(
                    Component.translatable("message.noellesroles.adventurer.waypoint_cooldown",
                            (waypointCooldown + 19) / 20).withStyle(ChatFormatting.RED),
                    true);
            return;
        }

        MinecraftServer server = sp.getServer();
        if (server == null)
            return;

        // 同名覆盖：冷却 120s 短于持续 180s，冷却结束后再按技能即把标点移到脚下并重新计时。
        WaypointManager.get(server).addAdventurerWaypoint(
                sp.getName().getString(), sp.blockPosition(), ADVENTURER_WAYPOINT_COLOR);
        // 全量重广播后客户端立即出现该标点；清除时同样靠全量重广播把它撤掉。
        WaypointSync.syncToAll(server);

        waypointCooldown = WAYPOINT_COOLDOWN_TICKS;
        waypointTimer = WAYPOINT_DURATION_TICKS;
        sp.displayClientMessage(
                Component.translatable("message.noellesroles.adventurer.waypoint_on")
                        .withStyle(ChatFormatting.GOLD),
                true);
        ConfigWorldComponent.onPlayerUsedSkill(sp);
        sync();
    }

    /** 清除本局临时标点并按需提示（技能到时 / 职业被移除 / 生命周期复位）。 */
    private void waypointOff(boolean notify) {
        waypointTimer = 0;
        if (player instanceof ServerPlayer sp) {
            if (sp.getServer() != null) {
                WaypointSync.clearAdventurerWaypoints(sp.getServer());
            }
            if (notify) {
                sp.displayClientMessage(
                        Component.translatable("message.noellesroles.adventurer.waypoint_off")
                                .withStyle(ChatFormatting.GRAY),
                        true);
            }
        }
    }

    @Override
    public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider p) {
        tag.putInt("wpCd", waypointCooldown);
    }

    @Override
    public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider p) {
        waypointCooldown = tag.getInt("wpCd");
    }

}
