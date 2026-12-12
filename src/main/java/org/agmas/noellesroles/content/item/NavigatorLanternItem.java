package org.agmas.noellesroles.content.item;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.init.ModItems;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * 迷航灯：迷航者商店专属限时道具（持续 30 秒，购买即开始倒计时）。
 * 快捷栏持有时恢复停电失去的杀手本能并可抵挡一次非强制死亡；持有期间无法击杀其他玩家。
 */
public class NavigatorLanternItem extends Item {
    public static final int DURATION_SECONDS = 30;
    public static final int DURATION_TICKS = DURATION_SECONDS * 20;
    private static final String EXPIRE_TIME_KEY = "navigator_lantern_expire";

    public NavigatorLanternItem(Properties properties) {
        super(properties);
    }

    /** 创建并立即启动 30 秒倒计时的迷航灯物品栈。 */
    public static ItemStack createTimedStack(Level level) {
        ItemStack stack = ModItems.NAVIGATOR_LANTERN.getDefaultInstance();
        if (level != null) {
            setExpireTime(stack, level.getGameTime() + DURATION_TICKS);
        }
        stack.setDamageValue(0);
        return stack;
    }

    public static long getExpireTime(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return -1L;
        }
        CustomData data = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
        CompoundTag tag = data.copyTag();
        return tag.contains(EXPIRE_TIME_KEY) ? tag.getLong(EXPIRE_TIME_KEY) : -1L;
    }

    private static void setExpireTime(ItemStack stack, long expireTime) {
        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        tag.putLong(EXPIRE_TIME_KEY, expireTime);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    public static boolean isExpired(ItemStack stack, Level level) {
        if (stack == null || stack.isEmpty() || !stack.is(ModItems.NAVIGATOR_LANTERN)) {
            return true;
        }
        long expireTime = getExpireTime(stack);
        return expireTime > 0 && level != null && level.getGameTime() >= expireTime;
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slotId, boolean isSelected) {
        super.inventoryTick(stack, level, entity, slotId, isSelected);
        if (level.isClientSide) {
            return;
        }
        if (entity instanceof Player player && player.isCreative()) {
            return;
        }
        long expireTime = getExpireTime(stack);
        if (expireTime <= 0) {
            expireTime = level.getGameTime() + DURATION_TICKS;
            setExpireTime(stack, expireTime);
            stack.setDamageValue(0);
            return;
        }

        long remainingTicks = expireTime - level.getGameTime();
        if (remainingTicks <= 0) {
            stack.setCount(0);
            if (entity instanceof ServerPlayer sp) {
                sp.containerMenu.broadcastChanges();
                level.playSound(null, sp.blockPosition(), SoundEvents.CANDLE_EXTINGUISH, SoundSource.PLAYERS, 0.8f, 1.0f);
                sp.displayClientMessage(Component.translatable("message.noellesroles.navigator.lantern_expired")
                        .withStyle(ChatFormatting.GRAY), true);
            }
            return;
        }

        int elapsedSeconds = (int) Math.min(DURATION_SECONDS - 1,
                Math.max(0L, (DURATION_TICKS - remainingTicks) / 20L));
        if (stack.getDamageValue() != elapsedSeconds) {
            stack.setDamageValue(elapsedSeconds);
        }
    }

    @Override
    public boolean isBarVisible(@NotNull ItemStack stack) {
        return getExpireTime(stack) > 0;
    }

    @Override
    public int getBarColor(@NotNull ItemStack stack) {
        return 0x4DD0E1;
    }

    @Override
    public boolean isEnchantable(@NotNull ItemStack stack) {
        return false;
    }

    @Override
    public void appendHoverText(@NotNull ItemStack stack, @NotNull TooltipContext context,
            @NotNull List<Component> tooltip, @NotNull TooltipFlag flag) {
        tooltip.add(Component.translatable("item.noellesroles.navigator_lantern.tooltip")
                .withStyle(ChatFormatting.GRAY));
        if (getExpireTime(stack) > 0) {
            int remainingSeconds = Math.max(1, DURATION_SECONDS - stack.getDamageValue());
            tooltip.add(Component.translatable("item.noellesroles.navigator_lantern.remaining",
                    String.valueOf(remainingSeconds)).withStyle(ChatFormatting.AQUA));
        }
        super.appendHoverText(stack, context, tooltip, flag);
    }
}
