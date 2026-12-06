package org.agmas.noellesroles.content.item;

import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.util.SREItemUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.MoneyUtils;

import java.util.List;

/**
 * 保修单：汽修工商店出售，可按 Q 丢给其他玩家。
 *
 * <p>非汽修工手持右键可花费 75 金币兑换一个随机轮椅部件，每名玩家每局至多两次。
 * 兑换所得部件会打上 {@link #WARRANTY_PART_TAG} 标记，只有这类部件可以按 Q 丢出。</p>
 */
public class WarrantyItem extends Item {
    /** 保修单兑换价格（金币）。 */
    public static final int PART_PRICE = 75;
    /** 每名玩家每局最多兑换次数。 */
    public static final int MAX_USES = 2;
    /** 保修单使用次数的记录 id（借用技能状态记录，每局开局自动清空）。 */
    private static final ResourceLocation USES_ID = Noellesroles.id("warranty_uses");
    /** 标记「由保修单兑换所得」的 NBT 键。 */
    public static final String WARRANTY_PART_TAG = "WarrantyPart";

    /** 可兑换的轮椅部件池（不含整车）。 */
    private static final List<Item> PARTS = List.of(
            ModItems.CHAIR_BUDGET_WHEEL,
            ModItems.CHAIR_WHEEL,
            ModItems.CHAIR_ADVANCED_WHEEL,
            ModItems.CHAIR_TRACK,
            ModItems.CHAIR_BUDGET_SEAT,
            ModItems.CHAIR_SEAT,
            ModItems.CHAIR_LAMP,
            ModItems.CHAIR_BATTERY,
            ModItems.CHAIR_DOCK,
            ModItems.CHAIR_MOTOR,
            ModItems.CHAIR_CARGO,
            ModItems.CHAIR_CANNON,
            ModItems.CHAIR_CANNON_SHELL);

    public WarrantyItem(Properties properties) {
        super(properties);
    }

    /** 该物品是否由保修单兑换所得。 */
    public static boolean isWarrantyPart(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data != null && data.copyTag().getBoolean(WARRANTY_PART_TAG);
    }

    /** 把部件标记为保修单兑换所得。 */
    public static ItemStack mark(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return stack;
        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        tag.putBoolean(WARRANTY_PART_TAG, true);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return stack;
    }

    /** 玩家本局已使用保修单的次数。 */
    public static int uses(Player player) {
        return SREAbilityPlayerComponent.KEY.get(player).getSkillState(USES_ID).castCount;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player user, InteractionHand hand) {
        ItemStack stack = user.getItemInHand(hand);
        if (level.isClientSide) return InteractionResultHolder.success(stack);
        if (!(user instanceof ServerPlayer player) || !GameUtils.isPlayerAliveAndSurvival(player)) {
            return InteractionResultHolder.fail(stack);
        }

        var game = SREGameWorldComponent.KEY.get(player.level());
        if (game.isRole(player, ModRoles.AUTO_MECHANIC)) {
            player.displayClientMessage(
                    Component.translatable("message.noellesroles.warranty.mechanic")
                            .withStyle(ChatFormatting.RED), true);
            return InteractionResultHolder.fail(stack);
        }

        var ability = SREAbilityPlayerComponent.KEY.get(player);
        var state = ability.getSkillState(USES_ID);
        if (state.castCount >= MAX_USES) {
            player.displayClientMessage(
                    Component.translatable("message.noellesroles.warranty.limit", MAX_USES)
                            .withStyle(ChatFormatting.RED), true);
            return InteractionResultHolder.fail(stack);
        }

        if (!MoneyUtils.cost(player, PART_PRICE)) {
            MoneyUtils.sendNotEnoughtMoneyMessage(player, PART_PRICE);
            return InteractionResultHolder.fail(stack);
        }

        Item part = PARTS.get(player.getRandom().nextInt(PARTS.size()));
        SREItemUtils.insertOrDropItem(player, mark(part.getDefaultInstance()));
        state.castCount++;
        ability.sync();
        player.displayClientMessage(
                Component.translatable("message.noellesroles.warranty.received", state.castCount, MAX_USES)
                        .withStyle(ChatFormatting.GREEN), true);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        tooltip.add(Component.translatable("item.noellesroles.warranty.tooltip", PART_PRICE, MAX_USES)
                .withStyle(ChatFormatting.GRAY));
    }
}
