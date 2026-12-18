package org.agmas.noellesroles.game.roles.innocence.planner;

import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.api.RoleSkill.RoleSkillContext;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.util.ShopEntry;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.economy.MoneyFlow;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role_data.innocence.PlannerRoleData;
import org.agmas.noellesroles.utils.MoneyUtils;
import org.agmas.noellesroles.utils.TestRoleHelper;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * 规划大师（Spark 联动职业）：平民阵营。
 *
 * <p>
 * 被动「预知」：随时知道自身下一个任务的种类与刷新时间（HUD 显示，与统一技能 HUD 结合），
 * 具体逻辑见 {@link PlannerRoleData}。
 * </p>
 *
 * <p>
 * 技能「推荐任务」：花费 25 金币，为准星下 32 格内、视线可及的玩家添加一项任务
 * （不会与目标已有任务重复）；准星下没有人时推荐给自己；冷却 35 秒。
 * </p>
 *
 * <p>
 * 专属道具「任务单」：75 金币，右键 5 格内指针指向的玩家把它的任务换成新任务，对着空气右键刷新自己。
 * </p>
 */
public class PlannerRole extends NormalRole {

    public PlannerRole(ResourceLocation identifier, int color, boolean isInnocent, boolean canUseKiller,
            MoodType moodType, int maxSprintTime, boolean canSeeTime) {
        super(identifier, color, isInnocent, canUseKiller, moodType, maxSprintTime, canSeeTime);
        // 规划大师是新加入的职业，标记为测试中职业
        TestRoleHelper.markAsTestRole(this);
    }

    // ------------------------------------------------------------------
    // 商店
    // ------------------------------------------------------------------

    @Override
    public List<ShopEntry> getShopEntries() {
        return getShopEntries(null);
    }

    @Override
    public List<ShopEntry> getShopEntries(@Nullable Player player) {
        List<ShopEntry> shop = new ArrayList<>();
        shop.add(new ShopEntry(ModItems.TASK_SHEET.getDefaultInstance(),
                PlannerRoleData.TASK_SHEET_PRICE, ShopEntry.Type.TOOL));
        return shop;
    }

    // ------------------------------------------------------------------
    // 技能：推荐任务
    // ------------------------------------------------------------------

    /**
     * 技能：花费 25 金币给准星 32 格内、视线可及的玩家推荐一项任务；
     * 准星下没有人时推荐给自己。
     *
     * @return 是否成功（成功后才会扣除金币与冷却）
     */
    public static boolean recommendTask(RoleSkillContext context) {
        ServerPlayer planner = context.player();
        if (planner == null || planner.isSpectator() || !GameUtils.isPlayerAliveAndSurvival(planner)) {
            return false;
        }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.maybeGet(planner.level()).orElse(null);
        if (gameWorld == null || !gameWorld.isRunning() || !gameWorld.isRole(planner, ModRoles.PLANNER)) {
            return false;
        }
        PlannerRoleData data = RoleData.getNullable(PlannerRoleData.class, planner);
        if (data == null) {
            return false;
        }
        if (!MoneyUtils.hasBalance(planner, PlannerRoleData.RECOMMEND_COST)) {
            MoneyUtils.sendNotEnoughtMoneyMessage(planner, PlannerRoleData.RECOMMEND_COST);
            return false;
        }
        ServerPlayer target = findAimedPlayer(planner, PlannerRoleData.RECOMMEND_RANGE);
        boolean self = target == null;
        if (self) {
            // 准星下没有人时，推荐给自己。
            target = planner;
        }
        if (!data.recommendTo(planner, target)) {
            planner.displayClientMessage(
                    Component.translatable("message.noellesroles.planner.recommend_failed")
                            .withStyle(ChatFormatting.RED),
                    true);
            return false;
        }
        MoneyUtils.cost(planner, PlannerRoleData.RECOMMEND_COST);
        MoneyFlow.recordExpense(planner, MoneyFlow.ExpenseType.SKILL, PlannerRoleData.RECOMMEND_COST,
                Component.translatable("skill.noellesroles.planner.recommend"));
        if (self) {
            planner.displayClientMessage(
                    Component.translatable("message.noellesroles.planner.recommend_self"), true);
        } else {
            planner.displayClientMessage(
                    Component.translatable("message.noellesroles.planner.recommend_someone", target.getName()), true);
        }
        return true;
    }

    /**
     * 沿视线（准星指向）在指定距离内找到第一个可瞄准的玩家，且视线不能被方块挡住。
     */
    public static @Nullable ServerPlayer findAimedPlayer(ServerPlayer viewer, double range) {
        if (viewer == null || viewer.level() == null) {
            return null;
        }
        Vec3 eye = viewer.getEyePosition();
        Vec3 look = viewer.getViewVector(1.0F);
        Vec3 end = eye.add(look.scale(range));
        AABB searchBox = viewer.getBoundingBox().expandTowards(look.scale(range)).inflate(1.0D);
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(viewer, eye, end, searchBox,
                entity -> entity instanceof ServerPlayer candidate && candidate != viewer
                        && !candidate.isSpectator()
                        && io.wifi.starrailexpress.event.TargetingEvents.ALLOW_SKILL_TARGET.invoker()
                                .allow(viewer, candidate),
                range * range);
        if (hit == null || !(hit.getEntity() instanceof ServerPlayer target)) {
            return null;
        }
        // 视线遮挡判定：被方块挡住不算准星指向到。
        BlockHitResult blockHit = viewer.level().clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, viewer));
        if (blockHit.getType() == HitResult.Type.BLOCK
                && eye.distanceTo(blockHit.getLocation()) < eye.distanceTo(hit.getLocation())) {
            return null;
        }
        return target;
    }
}
