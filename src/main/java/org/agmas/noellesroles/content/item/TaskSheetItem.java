package org.agmas.noellesroles.content.item;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.game.roles.innocence.planner.PlannerRole;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role_data.innocence.PlannerRoleData;

import java.util.List;

/**
 * 任务单：规划大师专属道具（75 金币）。
 *
 * <p>
 * 右键 5 格内指针指向的玩家，把它的任务重新换成新任务
 * （目标同时存在普通任务与并列任务时两条都会刷新）；对着空气右键刷新自己的任务。
 * 刷新任务不等于完成任务，不会发放任何任务完成奖励。
 * </p>
 *
 * <p>
 * 规则本体在 {@link PlannerRoleData#refreshTasks(ServerPlayer)}，
 * 本类只做右键入口与提示。手持时不可见（{@code TMMItems.INVISIBLE_ITEMS}）。
 * </p>
 */
public class TaskSheetItem extends Item {

    public TaskSheetItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide()) {
            return InteractionResultHolder.sidedSuccess(stack, true);
        }
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResultHolder.fail(stack);
        }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.maybeGet(level).orElse(null);
        if (gameWorld == null || !gameWorld.isRunning()
                || !gameWorld.isRole(serverPlayer, ModRoles.PLANNER)
                || !GameUtils.isPlayerAliveAndSurvival(serverPlayer)) {
            serverPlayer.displayClientMessage(
                    Component.translatable("message.noellesroles.task_sheet.not_planner")
                            .withStyle(ChatFormatting.RED),
                    true);
            return InteractionResultHolder.fail(stack);
        }

        ServerPlayer target = PlannerRole.findAimedPlayer(serverPlayer, PlannerRoleData.TASK_SHEET_RANGE);
        ServerPlayer effective = target != null ? target : serverPlayer;
        if (!PlannerRoleData.refreshTasks(effective)) {
            serverPlayer.displayClientMessage(Component.translatable(target == null
                    ? "message.noellesroles.task_sheet.no_task_self"
                    : "message.noellesroles.task_sheet.no_task_target", effective.getName())
                    .withStyle(ChatFormatting.RED), true);
            return InteractionResultHolder.fail(stack);
        }

        if (target != null && target != serverPlayer) {
            serverPlayer.displayClientMessage(
                    Component.translatable("message.noellesroles.task_sheet.refreshed_target", target.getName()),
                    true);
            target.displayClientMessage(
                    Component.translatable("message.noellesroles.task_sheet.refreshed_by", serverPlayer.getName()),
                    true);
        } else {
            serverPlayer.displayClientMessage(
                    Component.translatable("message.noellesroles.task_sheet.refreshed_self"), true);
        }
        stack.shrink(1);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable(getDescriptionId() + ".tooltip").withStyle(ChatFormatting.GRAY));
        super.appendHoverText(stack, context, tooltip, flag);
    }
}
