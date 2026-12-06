package org.agmas.noellesroles.game.command_block.item;

import io.wifi.starrailexpress.content.item.ChargeableThrowableItem;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.content.entity.RollingStoneEntity;

/** 按住右键拉栓蓄力，松手向前召唤一颗滚石，蓄得越久滚得越快。 */
public class SummonRollingStoneItem extends ChargeableThrowableItem {

    public SummonRollingStoneItem(Properties properties) {
        super(properties);
    }

    @Override
    protected boolean canStartCharging(Level level, Player player, ItemStack stack, InteractionHand hand) {
        return !player.isSpectator() && !player.getCooldowns().isOnCooldown(this);
    }

    @Override
    protected void playThrowSound(Level level, LivingEntity user) {
        // 滚石生成时自身会播放落地声，无需额外投掷音效。
    }

    @Override
    protected float getFullChargeSpeed(ItemStack stack, LivingEntity user) {
        // 滚石内部固定基速为 0.42，这里返回 1 表示满蓄力使用原始倍率。
        return 1.0F;
    }

    @Override
    protected void onThrow(Level level, LivingEntity user, ItemStack stack, float velocity) {
        if (!(user instanceof ServerPlayer serverPlayer) || !(level instanceof ServerLevel serverLevel)) {
            return;
        }
        Direction dir = Direction.fromYRot(user.getYRot());
        if (dir.getAxis().isVertical()) {
            dir = Direction.NORTH;
        }
        Vec3 pos = user.position().add(dir.getStepX() * 1.4D, 0.2D, dir.getStepZ() * 1.4D);
        RollingStoneEntity.spawn(serverLevel, pos, dir, serverPlayer, velocity);
        serverPlayer.getCooldowns().addCooldown(this, 20);
    }
}
