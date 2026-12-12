package org.agmas.noellesroles.content.item;

import dev.doctor4t.ratatouille.util.TextUtils;
import io.wifi.starrailexpress.api.data.RoleData;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.role_data.killer.ScattererRoleData;

import java.util.List;

/** 散相客商店道具：空壳模具刀、留形扣和补形针。 */
public final class ScattererItem extends Item {
    public enum Kind {
        DECOY,
        BURST,
        CORE
    }

    private final Kind kind;

    public ScattererItem(Properties properties, Kind kind) {
        super(properties);
        this.kind = kind;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        // 补形针只需放在物品栏，主动使用不应产生客户端动作。
        if (kind == Kind.CORE) return InteractionResultHolder.pass(stack);
        if (level.isClientSide) {
            return InteractionResultHolder.sidedSuccess(stack, true);
        }
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResultHolder.fail(stack);
        }

        ScattererRoleData data = RoleData.getNullable(ScattererRoleData.class, serverPlayer);
        boolean success = data != null && (kind == Kind.DECOY
                ? data.useDecoy(serverPlayer)
                : data.beginBurst(serverPlayer));
        if (!success) {
            return InteractionResultHolder.fail(stack);
        }
        if (kind == Kind.BURST && !player.isCreative()) {
            player.getCooldowns().addCooldown(this, 120 * 20);
        }
        if (!player.isCreative()) {
            stack.shrink(1);
        }
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip,
            TooltipFlag flag) {
        tooltip.addAll(TextUtils.getTooltipForItem(this, Style.EMPTY.withItalic(false).withColor(ChatFormatting.GRAY)));
    }
}
