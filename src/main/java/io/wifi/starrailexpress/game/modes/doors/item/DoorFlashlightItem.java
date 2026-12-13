package io.wifi.starrailexpress.game.modes.doors.item;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.modes.doors.SREDoorGameMode;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * 安神手电筒：
 * - 开启后投射真实 10 格动态锥形光束并抵消自身及 5.5 格内同行队友的黑房 SAN 流失
 * - 开启时潜行右键可消耗 18% 电量释放「聚光强闪」，短暂致盲减速前方现身恶灵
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

    /**
     * 被 Rush 近距折返咆哮冲击时，手电筒受震熄灭并进入 2 秒过载冷却。
     */
    public static void temporarilyFlickerOff(ServerPlayer player) {
        boolean affected = false;
        for (InteractionHand h : InteractionHand.values()) {
            ItemStack s = player.getItemInHand(h);
            if (isTurnedOn(s)) {
                updateState(s, false, getBattery(s));
                affected = true;
            }
        }
        if (affected) {
            player.getCooldowns().addCooldown(DoorItems.DOOR_FLASHLIGHT, 40);
            player.playNotifySound(SoundEvents.REDSTONE_TORCH_BURNOUT, SoundSource.HOSTILE, 0.7F, 1.3F);
            player.displayClientMessage(Component.translatable("message.sre.door_mode.flashlight_disrupted")
                    .withStyle(ChatFormatting.YELLOW), true);
        }
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.getCooldowns().isOnCooldown(this)) {
            return InteractionResultHolder.fail(stack);
        }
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

        int glareCost = MAX_BATTERY_TICKS * 18 / 100;
        if (player.isShiftKeyDown() && isTurnedOn(stack) && battery >= glareCost
                && level instanceof ServerLevel serverLevel && player instanceof ServerPlayer sp) {
            SREGameWorldComponent game = SREGameWorldComponent.KEY.get(serverLevel);
            if (game.isRunning() && game.getGameMode() instanceof SREDoorGameMode doorMode) {
                int remain = Math.max(0, battery - glareCost);
                updateState(stack, remain > 0, remain);
                sp.getCooldowns().addCooldown(this, 240);
                Vec3 front = sp.getEyePosition().add(sp.getViewVector(1.0F).scale(2.2));
                serverLevel.sendParticles(ParticleTypes.FLASH, front.x, front.y, front.z, 1, 0, 0, 0, 0);
                serverLevel.sendParticles(ParticleTypes.END_ROD, front.x, front.y, front.z, 14, 0.35, 0.35, 0.35, 0.08);
                serverLevel.playSound(null, sp.blockPosition(), SoundEvents.FIREWORK_ROCKET_TWINKLE, SoundSource.PLAYERS, 1.0F, 1.5F);
                int hit = doorMode.getKillerDirector().glareStunKillersInCone(serverLevel, sp, 8.5);
                sp.displayClientMessage(Component.translatable(hit > 0
                                ? "message.sre.door_mode.flashlight_glare_hit"
                                : "message.sre.door_mode.flashlight_glare_miss", hit)
                        .withStyle(hit > 0 ? ChatFormatting.AQUA : ChatFormatting.YELLOW), true);
                return InteractionResultHolder.consume(stack);
            }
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
            if (nextBattery <= 0) {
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
