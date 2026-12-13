package org.agmas.noellesroles.api.visual;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/** 南方大蟑螂公开外观状态；实体同步数据会自动同步给跟踪玩家的客户端。 */
public final class SouthernCockroachVisualState {
    private SouthernCockroachVisualState() {}

    /** 在该玩家的南方大蟑螂职业启用/退出时调用，退出时传 false。 */
    public static void setRoleEnabled(ServerPlayer player, boolean enabled) {
        if (player instanceof Accessor accessor) accessor.southernCockroach$setRoleEnabled(enabled);
    }

    /** 在扑倒技能附着到/离开目标时对目标调用，附着结束时传 false。 */
    public static void setSkillAttached(ServerPlayer target, boolean attached) {
        if (target instanceof Accessor accessor) accessor.southernCockroach$setSkillAttached(attached);
    }

    public static boolean wearsCostume(Player player) {
        return ((Accessor) player).southernCockroach$isRoleEnabled();
    }

    public static boolean seesAttachedCostume(Player target) {
        return ((Accessor) target).southernCockroach$isSkillAttached();
    }

    public interface Accessor {
        org.joml.Vector3f southernCockroach$offset();
        void southernCockroach$setOffset(org.joml.Vector3f offset);
        boolean southernCockroach$isRoleEnabled();
        boolean southernCockroach$isSkillAttached();
        void southernCockroach$setRoleEnabled(boolean enabled);
        void southernCockroach$setSkillAttached(boolean attached);
    }
}
