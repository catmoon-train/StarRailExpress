package org.agmas.noellesroles.game.roles.innocence.spirit_walker;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.api.RoleSkill.RoleSkillContext;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.game.motion.Gesture;
import org.agmas.noellesroles.game.motion.SkillMotion;
import org.agmas.noellesroles.role_data.innocence.SpiritWalkerRoleData;
import org.agmas.noellesroles.utils.TestRoleHelper;

/**
 * 灵界行者（Spark 联动职业）：平民阵营。
 *
 * <p>
 * 按技能键使灵魂离开身体，原地留下一个玩家傀儡（{@code PuppeteerBodyEntity}）；
 * 灵魂态下可以飞行（飞行速度为正常的 25%）、穿墙，最远离开本体 30 格，持续 15 秒；再次按技能键返回本体。
 * 灵魂态附加的隐身 / 无敌 / 里世界滤镜 / 里世界视野 / 耳聋 / 本能隐匿在回归时全部清理。
 * 本体被摧毁时灵界行者直接死亡。
 * </p>
 *
 * <p>
 * 逻辑集中在 {@link SpiritWalkerRoleData} 中，本类只提供技能入口。
 * </p>
 */
public class SpiritWalkerRole extends NormalRole {

    /** 灵魂离体技能的 ID（冷却由 {@link SpiritWalkerRoleData} 在真正回到本体时写入）。 */
    public static final ResourceLocation SKILL_ID = SRE.id("spirit_walker_soul_out");
    /** 灵魂离体持续时间（15 秒）。 */
    public static final int SOUL_DURATION_TICKS = 15 * 20;
    /** 技能冷却时间（40 秒，从真正回到本体时开始计算）。 */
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
     * 技能冷却<b>只在真正回到本体时</b>才进入（由 {@link SpiritWalkerRoleData#returnToBody} 写入），
     * 离体本身不消耗冷却，所以统一技能管线这里始终返回 {@code false}：
     * 既不会在离体瞬间扣冷却，也不会在冷却中再次离体。
     * 冷却期间统一管线会直接拦下按键（非 toggleable）并提示剩余冷却。
     * </p>
     *
     * @return 恒为 {@code false}：本技能不通过管线消耗冷却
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
            // 返回本体：冷却会在 returnToBody 里从「回到本体的这一刻」开始计算。
            if (data.returnToBody(player, false)) SkillMotion.play(player, Gesture.WARP);
            return false;
        }
        // 冷却中不允许再次离体（统一管线对非 toggleable 技能也会先拦一次，这里再保险）。
        if (!context.skillReady()) {
            return false;
        }
        // 离体不进冷却：冷却要等到真正回到本体时才开始算。
        if (data.startSoulOut(player)) SkillMotion.play(player, Gesture.RISE);
        return false;
    }
}
