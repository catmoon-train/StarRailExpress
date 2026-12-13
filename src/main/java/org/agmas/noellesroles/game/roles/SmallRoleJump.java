package org.agmas.noellesroles.game.roles;

import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.role_data.neutral.CockroachRoleData;
import org.agmas.noellesroles.role_data.vigilante.OdmScoutRoleData;

/** 只暂存地图禁跳属性，不改变其他控制效果或玩家的基础跳跃强度。 */
public final class SmallRoleJump {
    private static final ResourceLocation MAP_PENALTY = Noellesroles.id("no_jumping");
    private AttributeModifier suspended;

    public static boolean allowed(Player player) {
        var data = RoleData.getNullable(player);
        return data instanceof CockroachRoleData || (data instanceof OdmScoutRoleData scout
                && scout.miniMode && scout.transformTicks == 0 && !scout.psychoActive);
    }

    public void enable(ServerPlayer player) {
        var strength = player.getAttribute(Attributes.JUMP_STRENGTH);
        if (strength == null) return;
        var penalty = strength.getModifier(MAP_PENALTY);
        if (penalty != null) {
            suspended = penalty;
            strength.removeModifier(MAP_PENALTY);
        }
    }

    public void restore(ServerPlayer player) {
        if (suspended == null) return;
        var game = SREGameWorldComponent.KEY.get(player.level());
        var strength = player.getAttribute(Attributes.JUMP_STRENGTH);
        if (strength != null && game.getGameStatus() == SREGameWorldComponent.GameStatus.ACTIVE
                && !game.isJumpAvailable() && !player.hasPermissions(2)) {
            strength.addOrReplacePermanentModifier(suspended);
        }
        suspended = null;
    }
}
