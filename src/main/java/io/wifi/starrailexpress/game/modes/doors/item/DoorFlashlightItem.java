package io.wifi.starrailexpress.game.modes.doors.item;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.modes.doors.SREDoorGameMode;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * 安神手电筒：开启后抵消黑房 SAN 流失并给予微弱夜视。
 */
public class DoorFlashlightItem extends Item {
    private static final String TAG_ON = "DoorFlashlightOn";
    private static final String TAG_BATTERY = "DoorBattery";
    public static final int MAX_BATTERY_TICKS = 180 * 20;

    public DoorFlashlightItem(Properties properties) {
        super(properties);
    }

    public static boolean isTurnedOn(ItemStack stack) {
        if (stack.isEmpty() || !(stack.getItem() instanceof DoorFlashlightItem)) {
            return false;
        }
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return false;
        CompoundTag tag = data.copyTag();
        return tag.getBoolean(TAG_ON) && getBattery(stack) > 0;
    }

    public static int getBattery(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return MAX_BATTERY_TICKS;
        CompoundTag tag = data.copyTag();
        return tag.contains(TAG_BATTERY) ? tag.getInt(TAG_BATTERY) : MAX_BATTERY_TICKS;
    }

    private static void updateState(ItemStack stack, boolean on, int battery) {
        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        tag.putBoolean(TAG_ON, on);
        tag.putInt(TAG_BATTERY, Math.max(0, battery));
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide) {
            return InteractionResultHolder.success(stack);
        }
        int battery = getBattery(stack);
        if (battery <= 0) {
            updateState(stack, false, 0);
            player.displayClientMessage(Component.translatable("message.sre.door_mode.flashlight_empty")
                    .withStyle(ChatFormatting.RED), true);
            return InteractionResultHolder.fail(stack);
        }
        boolean nextOn = !isTurnedOn(stack);
        updateState(stack, nextOn, battery);
        level.playSound(null, player.blockPosition(), SoundEvents.LEVER_CLICK, SoundSource.PLAYERS, 0.7F, nextOn ? 1.4F : 0.9F);
        player.displayClientMessage(Component.translatable(nextOn ? "message.sre.door_mode.flashlight_on"
                        : "message.sre.door_mode.flashlight_off")
                .withStyle(nextOn ? ChatFormatting.YELLOW : ChatFormatting.GRAY), true);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slotId, boolean isSelected) {
        if (level.isClientSide || !(entity instanceof ServerPlayer sp)) {
            return;
        }
        if (!isTurnedOn(stack)) {
            return;
        }
        boolean held = isSelected || sp.getOffhandItem() == stack;
        if (!held) {
            return;
        }
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(level);
        if (!game.isRunning() || !(game.getGameMode() instanceof SREDoorGameMode) || !GameUtils.isPlayerAliveAndSurvival(sp)) {
            return;
        }
        if (level.getGameTime() % 20L == 0L) {
            int nextBattery = Math.max(0, getBattery(stack) - 20);
            updateState(stack, nextBattery > 0, nextBattery);
            if (nextBattery > 0) {
                sp.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 240, 0, true, false, false));
            } else {
                sp.displayClientMessage(Component.translatable("message.sre.door_mode.flashlight_empty")
                        .withStyle(ChatFormatting.RED), true);
            }
        }
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return getBattery(stack) < MAX_BATTERY_TICKS;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        return Math.round(13.0F * getBattery(stack) / (float) MAX_BATTERY_TICKS);
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return 0xFFE88A;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        int sec = Math.max(0, getBattery(stack) / 20);
        tooltip.add(Component.translatable("tooltip.sre.door_flashlight", sec).withStyle(ChatFormatting.GRAY));
    }
}
