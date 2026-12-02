package io.wifi.starrailexpress.api;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * 独立中立胜利条件排除统一接口。
 *
 * <p>当某职业或特殊状态（如「对立双刀」、黑白熊、轮盘恶魔等）存在时，
 * 其它独立中立职业在统计存活玩家或判定“仅剩自己/本阵营”独立胜利条件时，
 * 应通过本接口排除这些玩家，方便后续直接扩展更多动态规则或机制。</p>
 */
public final class VictoryExclusionApi {
    private VictoryExclusionApi() {
    }

    /**
     * 动态排除判断事件：任一监听器返回 {@code true} 即视为不计入其它独立胜利判断。
     */
    public static final Event<ExclusionPredicate> EXCLUDE_FROM_INDEPENDENT_WIN = EventFactory.createArrayBacked(
            ExclusionPredicate.class,
            listeners -> (level, player, checkerRoleId) -> {
                for (ExclusionPredicate listener : listeners) {
                    if (listener.isExcluded(level, player, checkerRoleId)) {
                        return true;
                    }
                }
                return false;
            });

    @FunctionalInterface
    public interface ExclusionPredicate {
        boolean isExcluded(Level level, Player player, @Nullable ResourceLocation checkerRoleId);
    }

    public static boolean isExcluded(@Nullable Player player) {
        return isExcluded(player, null);
    }

    public static boolean isExcluded(@Nullable Player player, @Nullable ResourceLocation checkerRoleId) {
        if (player == null || player.level() == null) {
            return false;
        }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        SRERole role = gameWorld != null ? gameWorld.getRole(player) : null;
        if (role != null && role.isExcludedFromOtherRoleVictory(player)) {
            return true;
        }
        return EXCLUDE_FROM_INDEPENDENT_WIN.invoker().isExcluded(player.level(), player, checkerRoleId);
    }

    public static List<ServerPlayer> getAlivePlayersForIndependentWin(
            ServerLevel level, @Nullable ResourceLocation checkerRoleId) {
        List<ServerPlayer> result = new ArrayList<>();
        if (level == null) {
            return result;
        }
        for (ServerPlayer player : level.players()) {
            if (GameUtils.isPlayerAliveAndSurvival(player) && !isExcluded(player, checkerRoleId)) {
                result.add(player);
            }
        }
        return result;
    }

    public static int countAliveForIndependentWin(ServerLevel level, @Nullable ResourceLocation checkerRoleId) {
        if (level == null) {
            return 0;
        }
        int count = 0;
        for (ServerPlayer player : level.players()) {
            if (GameUtils.isPlayerAliveAndSurvival(player) && !isExcluded(player, checkerRoleId)) {
                count++;
            }
        }
        return count;
    }
}
