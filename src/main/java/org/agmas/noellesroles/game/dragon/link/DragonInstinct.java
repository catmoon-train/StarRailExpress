package org.agmas.noellesroles.game.dragon.link;

import io.wifi.starrailexpress.event.client.ClientGameplayEvents;
import io.wifi.starrailexpress.event.client.CommonInstinctEvents;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.util.TrueFalseAndCustomResult;
import io.wifi.starrailexpress.util.TrueFalseResult;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.dragon.DragonData;
import org.agmas.noellesroles.role.ModRoles;

/** 仅在客户端初始化，不修改全局职业实例的直觉权限。 */
public final class DragonInstinct {
    private DragonInstinct() {}

    public static boolean opposite(Player self, Player other) {
        return (DragonData.isBoy(self) && DragonData.isDragon(other))
                || (DragonData.isDragon(self) && DragonData.isBoy(other));
    }

    public static void register() {
        var phase = Noellesroles.id("dragon_link");
        // 恶龙职业本身已授权直觉。相认后放行原开关、特殊道具以及禁本能判定。
        ClientGameplayEvents.INSTINCT_OVERRIDE.addPhaseOrdering(phase, Event.DEFAULT_PHASE);
        ClientGameplayEvents.INSTINCT_OVERRIDE.register(phase, player ->
                player != null && DragonData.isDragon(player) && GameUtils.isPlayerAliveAndSurvival(player)
                        && !DragonData.isBonded(player) ? TrueFalseResult.FALSE : TrueFalseResult.PASS);

        // 此事件首个非 PASS 生效，必须排在通用描边及杀手队友高亮之前。
        var highlights = CommonInstinctEvents.ALIVE_COMMON_BEFORE_EVENT;
        highlights.addPhaseOrdering(phase, Event.DEFAULT_PHASE);
        highlights.register(phase, (self, target, enabled) -> {
            if (DragonData.isDragon(self) && !DragonData.isBonded(self)) return TrueFalseAndCustomResult.disallow();
            if (!(target instanceof Player other) || !opposite(self, other)) {
                return TrueFalseAndCustomResult.pass();
            }
            if (!DragonData.partners(self, other) || !GameUtils.isPlayerAliveAndSurvival(other)) {
                return TrueFalseAndCustomResult.disallow();
            }
            return TrueFalseAndCustomResult.custom(DragonData.isBoy(other)
                    ? ModRoles.DRAGON_BOY.color() : ModRoles.EVIL_DRAGON.color());
        });
    }
}
