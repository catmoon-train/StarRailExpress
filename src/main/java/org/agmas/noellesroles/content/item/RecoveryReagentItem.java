package org.agmas.noellesroles.content.item;

import io.wifi.starrailexpress.content.item.ChargeableThrowableItem;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.content.entity.RecoveryReagentEntity;
import org.agmas.noellesroles.init.ModEntities;

import java.util.List;

/**
 * 康复试剂（护士体系）。
 *
 * <p>按住右键拉栓蓄力，松手丢出，蓄得越久扔得越远。落地后使半径 4 格内的玩家获得
 * 「虚拟血量恢复」效果 30 秒（见 {@link RecoveryReagentEntity}）。
 */
public class RecoveryReagentItem extends ChargeableThrowableItem {

    public RecoveryReagentItem(Properties properties) {
        super(properties);
    }

    @Override
    protected float getFullChargeSpeed(ItemStack stack, LivingEntity user) {
        return 0.5F;
    }

    @Override
    protected void onThrow(Level level, LivingEntity user, ItemStack stack, float velocity) {
        RecoveryReagentEntity entity = new RecoveryReagentEntity(ModEntities.RECOVERY_REAGENT, level);
        entity.setOwner(user);
        entity.setPosRaw(user.getX(), user.getEyeY() - 0.1, user.getZ());
        entity.shootFromRotation(user, user.getXRot(), user.getYRot(), 0.0F, velocity, 1.0F);
        level.addFreshEntity(entity);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable(getDescriptionId() + ".tooltip")
                .withStyle(ChatFormatting.GRAY));
        super.appendHoverText(stack, context, tooltip, flag);
    }
}
