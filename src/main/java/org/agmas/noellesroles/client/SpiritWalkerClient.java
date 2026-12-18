package org.agmas.noellesroles.client;

import io.wifi.starrailexpress.api.data.RoleData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import org.agmas.noellesroles.role_data.innocence.SpiritWalkerRoleData;

/**
 * 灵界行者客户端处理：灵魂离体期间关闭本地玩家的实体碰撞，实现「能穿墙」。
 *
 * <p>
 * 服务端同样会关闭碰撞（{@code ServerPlayer#noPhysics}），两者保持一致才不会出现位置回弹。
 * 回归本体 / 退出职业时同步恢复。
 * </p>
 */
public final class SpiritWalkerClient {

    /** 上一次是否已经把本地玩家的碰撞关掉。 */
    private static boolean applied;

    private SpiritWalkerClient() {
    }

    public static void tick(Minecraft client) {
        LocalPlayer player = client.player;
        if (player == null) {
            applied = false;
            return;
        }
        SpiritWalkerRoleData data = RoleData.getNullable(SpiritWalkerRoleData.class, player);
        boolean soulOut = data != null && data.isSoulOut();
        if (soulOut == applied) {
            return;
        }
        applied = soulOut;
        player.noPhysics = soulOut;
        if (!soulOut) {
            player.fallDistance = 0.0F;
        }
    }
}
