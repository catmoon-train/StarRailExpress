package org.agmas.noellesroles.content.item;

import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.item.api.SREItemProperties;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.game.roles.neutral.rival_blades.RivalBladeCombat;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role_data.neutral.RivalBladesRoleData;

import java.util.List;

/**
 * 「对立双刀」专属长刀：
 * <ul>
 * <li>对决期间为觉醒形态：四段连招（横斩 / 逆撩 / 突进刺 / 终结劈）、右键格挡架势与拼刀 AB 角力；</li>
 * <li>宿敌被击败后转化为白板长刀：清空专属效果，仅保留基础近战虚拟伤害。</li>
 * </ul>
 */
public class RivalLongbladeItem extends Item
        implements SREItemProperties.LeftClickHurtable, SREItemProperties.TrainWeapon {

    private static final String BLANK_TAG = "RivalBlank";

    public RivalLongbladeItem(Properties properties) {
        super(properties);
    }

    public static Properties createProperties() {
        return new Item.Properties()
                .stacksTo(1)
                .attributes(SwordItem.createAttributes(Tiers.NETHERITE, 3, -2.2F));
    }

    public static ItemStack createBlankStack() {
        ItemStack stack = org.agmas.noellesroles.init.ModItems.RIVAL_LONGBLADE.getDefaultInstance();
        CustomData customData = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
        CompoundTag tag = customData.copyTag();
        tag.putBoolean(BLANK_TAG, true);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        stack.set(DataComponents.CUSTOM_NAME,
                Component.translatable("item.noellesroles.rival_longblade.blank"));
        return stack;
    }

    public static boolean isBlank(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
        return customData != null && customData.copyTag().getBoolean(BLANK_TAG);
    }

    public static boolean canPlayerUse(Player player) {
        if (player == null) {
            return false;
        }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        return gameWorld != null && gameWorld.isRole(player, ModRoles.RIVAL_BLADES);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!canPlayerUse(player)) {
            return InteractionResultHolder.pass(stack);
        }
        if (isBlank(stack)) {
            // 白板长刀没有右键招式；击杀后的原版冷却期间连右键按下也不响应
            if (player instanceof ServerPlayer sp
                    && sp.getCooldowns().isOnCooldown(stack.getItem())) {
                return InteractionResultHolder.fail(stack);
            }
            return InteractionResultHolder.pass(stack);
        }
        if (!level.isClientSide && player instanceof ServerPlayer sp) {
            RivalBladesRoleData data = RoleData.getNullable(RivalBladesRoleData.class, sp);
            if (data == null || data.phase != RivalBladesRoleData.Phase.DUELING) {
                return InteractionResultHolder.pass(stack);
            }
            if (!RivalBladeCombat.tryStartParry(sp, data)) {
                return InteractionResultHolder.fail(stack);
            }
        }
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity user) {
        return 14;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.NONE;
    }

    @Override
    public boolean onServerAttack(ServerPlayer attacker, ServerPlayer target, ItemStack mainhandItem) {
        if (isBlank(mainhandItem) && attacker.getCooldowns().isOnCooldown(mainhandItem.getItem())) {
            return false;
        }
        return RivalBladeCombat.handleLeftClickHit(attacker, target, mainhandItem);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        if (isBlank(stack)) {
            tooltip.add(Component.translatable("item.noellesroles.rival_longblade.tooltip.blank")
                    .withStyle(ChatFormatting.GRAY));
        } else {
            tooltip.add(Component.translatable("item.noellesroles.rival_longblade.tooltip.combo")
                    .withStyle(ChatFormatting.RED));
            tooltip.add(Component.translatable("item.noellesroles.rival_longblade.tooltip.clash")
                    .withStyle(ChatFormatting.AQUA));
        }
        super.appendHoverText(stack, context, tooltip, flag);
    }
}
