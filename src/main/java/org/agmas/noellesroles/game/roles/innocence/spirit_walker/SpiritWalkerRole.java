package org.agmas.noellesroles.game.roles.innocence.spirit_walker;

import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.api.RoleSkill.RoleSkillContext;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.role_data.innocence.SpiritWalkerRoleData;
import org.agmas.noellesroles.utils.TestRoleHelper;

/**
 * 灵界行者（Spark 联动职业）：平民阵营。
 *
 * <p>
 * 按技能键使灵魂离开身体，原地留下一个玩家傀儡（{@code PuppeteerBodyEntity}）；
 * 灵魂态下可以飞行、穿墙，最远离开本体 30 格，持续 15 秒；再次按技能键返回本体。
 * 灵魂态附加的隐身 / 无敌 / 里世界滤镜 / 里世界视野 / 耳聋 / 本能隐匿在回归时全部清理。
 * 本体被摧毁时灵界行者直接死亡。
 * </p>
 *
 * <p>
 * 逻辑集中在 {@link SpiritWalkerRoleData} 中，本类只提供技能入口。
 * </p>
 */
public class SpiritWalkerRole extends NormalRole {

    /** 灵魂离体持续时间（15 秒）。 */
    public static final int SOUL_DURATION_TICKS = 15 * 20;
    /** 技能冷却时间（40 秒）。 */
    public static final int COOLDOWN_SECONDS = 40;
    /** 灵魂最远可以离开本体的距离（格）。 */
    public static final double MAX_SOUL_DISTANCE = 30.0D;

    public SpiritWalkerRole(ResourceLocation identifier, int color, boolean isInnocent, boolean canUseKiller,
            MoodType moodType, int maxSprintTime, boolean canSeeTime) {
        super(identifier, color, isInnocent, canUseKiller, moodType, maxSprintTime, canSeeTime);
        // 灵界行者是新加入的职业，标记为测试中职业
        TestRoleHelper.markAsTestRole(this);
    }

    /**
     * 技能：灵魂离体 / 返回本体。
     *
     * <p>
     * 已处于灵魂态时再次按下直接返回本体（开关型技能，冷却中仍可触发关闭），
     * 其余情况尝试让灵魂离开身体。
     * </p>
     *
     * @return 本次操作是否成功（成功才会消耗冷却）
     */
    public static boolean toggleSoul(RoleSkillContext context) {
        ServerPlayer player = context.player();
        if (player == null || player.isSpectator() || !GameUtils.isPlayerAliveAndSurvival(player)) {
            return false;
        }
        SpiritWalkerRoleData data = RoleData.getNullable(SpiritWalkerRoleData.class, player);
        if (data == null) {
            return false;
        }
        if (data.isSoulOut()) {
            data.returnToBody(player, false);
            return true;
        }
        return data.startSoulOut(player);
    }
}
