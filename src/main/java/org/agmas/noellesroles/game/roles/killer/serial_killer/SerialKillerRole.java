package org.agmas.noellesroles.game.roles.killer.serial_killer;

import io.wifi.starrailexpress.api.NormalRole;
import org.agmas.noellesroles.utils.TestRoleHelper;

import net.minecraft.resources.ResourceLocation;

/**
 * 连环杀手（Spark 联动职业）：杀手阵营。
 *
 * <p>
 * 开局随机锁定一名非杀手阵营的玩家作为目标（优先排除拥有无敌 / 隐身效果的玩家），
 * 目标在中途获得无敌或隐身时自动更换。目标在本能透视中显示为蓝色框。
 * 亲手击杀目标额外获得 50 金币，若本次用刀 / 左轮手枪完成击杀，
 * 对应武器的冷却减少 50%。商店沿用杀手默认商店。
 * </p>
 *
 * <p>
 * 全部规则逻辑集中在 {@code SerialKillerRoleData} 中，本类只保留职业常量。
 * </p>
 */
public class SerialKillerRole extends NormalRole {

    /** 本能透视中目标专属的蓝色框颜色（ARGB，与 {@code Color#getRGB()} 格式一致）。 */
    public static final int TARGET_COLOR = 0xFF2F6BFF;

    public SerialKillerRole(ResourceLocation identifier, int color, boolean isInnocent, boolean canUseKiller,
            MoodType moodType, int maxSprintTime, boolean canSeeTime) {
        super(identifier, color, isInnocent, canUseKiller, moodType, maxSprintTime, canSeeTime);
        // 连环杀手是新加入的职业，标记为测试中职业
        TestRoleHelper.markAsTestRole(this);
    }
}
