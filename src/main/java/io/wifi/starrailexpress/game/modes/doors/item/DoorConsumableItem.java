package io.wifi.starrailexpress.game.modes.doors.item;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.modes.doors.DoorSanityHandler;
import io.wifi.starrailexpress.game.modes.doors.SREDoorGameMode;
import io.wifi.starrailexpress.game.modes.doors.killer.DoorKillerRoles;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * Door 模式消费品：镇静药剂 / 强效维他命 / 医疗绷带。
 */
public class DoorConsumableItem extends Item {
    public enum Kind {
        SANITY_PILL,
        VITAMINS,
        BANDAGE
    }

    private final Kind kind;

    public DoorConsumableItem(Kind kind, Properties properties) {
        super(properties);
        this.kind = kind;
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
        if (!(player instanceof ServerPlayer sp)) {
            return InteractionResultHolder.pass(stack);
        }

        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(level);
        if (!game.isRunning() || !(game.getGameMode() instanceof SREDoorGameMode)) {
            return InteractionResultHolder.pass(stack);
        }
        if (!GameUtils.isPlayerAliveAndSurvival(sp)) {
            return InteractionResultHolder.fail(stack);
        }

        switch (kind) {
            case SANITY_PILL -> {
                SREPlayerMoodComponent mood = SREPlayerMoodComponent.KEY.get(sp);
                mood.addMood(0.35f);
                mood.sync();
                sp.getCooldowns().addCooldown(this, 40);
                level.playSound(null, sp.blockPosition(), SoundEvents.GENERIC_EAT, SoundSource.PLAYERS, 0.9F, 1.1F);
                sp.displayClientMessage(Component.translatable("message.sre.door_mode.use.sanity_pill")
                        .withStyle(ChatFormatting.AQUA), true);
            }
            case VITAMINS -> {
                SREPlayerMoodComponent mood = SREPlayerMoodComponent.KEY.get(sp);
                mood.addMood(0.30f);
                mood.sync();
                sp.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 160, 1, false, true, true));
                DoorSanityHandler.grantVitaminBoost(sp.getUUID(), level.getGameTime() + 160L);
                sp.getCooldowns().addCooldown(this, 100);
                level.playSound(null, sp.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.0F, 1.25F);
                sp.displayClientMessage(Component.translatable("message.sre.door_mode.use.vitamins")
                        .withStyle(ChatFormatting.GOLD), true);
            }
            case BANDAGE -> {
                if (sp.getHealth() >= sp.getMaxHealth() - 0.1f) {
                    sp.displayClientMessage(Component.translatable("message.sre.door_mode.use.bandage_full")
                            .withStyle(ChatFormatting.YELLOW), true);
                    return InteractionResultHolder.fail(stack);
                }
                sp.heal(6.0f);
                sp.getCooldowns().addCooldown(this, 40);
                level.playSound(null, sp.blockPosition(), SoundEvents.WOOL_PLACE, SoundSource.PLAYERS, 0.9F, 1.15F);
                sp.displayClientMessage(Component.translatable("message.sre.door_mode.use.bandage")
                        .withStyle(ChatFormatting.GREEN), true);
            }
        }

        if (!sp.isCreative()) {
            stack.shrink(1);
        }
        return InteractionResultHolder.consume(stack);
    }

    /**
     * 战地互助包扎：持医疗绷带右键受伤好人队友，消耗 1 个绷带为其回 8 HP，双方各恢复 +15% SAN，施救者获 15 金。
     */
    public static InteractionResult tryBandageTeammate(ServerPlayer healer, ServerPlayer target, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND || healer == null || target == null || healer == target) {
            return InteractionResult.PASS;
        }
        ItemStack stack = healer.getMainHandItem();
        if (!stack.is(DoorItems.DOOR_BANDAGE) || healer.getCooldowns().isOnCooldown(DoorItems.DOOR_BANDAGE)) {
            return InteractionResult.PASS;
        }
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(healer.level());
        if (!game.isRunning() || !(game.getGameMode() instanceof SREDoorGameMode)) {
            return InteractionResult.PASS;
        }
        if (!GameUtils.isPlayerAliveAndSurvival(healer) || !GameUtils.isPlayerAliveAndSurvival(target)
                || DoorKillerRoles.isDoorKiller(game.getRole(healer))
                || DoorKillerRoles.isDoorKiller(game.getRole(target))) {
            return InteractionResult.PASS;
        }
        if (target.getHealth() >= target.getMaxHealth() - 0.5f) {
            healer.displayClientMessage(Component.translatable("message.sre.door_mode.use.bandage_ally_full",
                    target.getName()).withStyle(ChatFormatting.YELLOW), true);
            return InteractionResult.CONSUME;
        }

        if (!healer.isCreative()) {
            stack.shrink(1);
        }
        target.heal(8.0f);
        healer.getCooldowns().addCooldown(DoorItems.DOOR_BANDAGE, 40);
        SREPlayerMoodComponent hm = SREPlayerMoodComponent.KEY.get(healer);
        hm.addMood(0.15f);
        hm.sync();
        SREPlayerMoodComponent tm = SREPlayerMoodComponent.KEY.get(target);
        tm.addMood(0.15f);
        tm.sync();
        SREPlayerShopComponent.KEY.get(healer).addToBalance(15);

        ServerLevel level = healer.serverLevel();
        level.playSound(null, target.blockPosition(), SoundEvents.WOOL_PLACE, SoundSource.PLAYERS, 1.0F, 1.25F);
        level.sendParticles(ParticleTypes.HEART, target.getX(), target.getY() + 1.2, target.getZ(), 8, 0.3, 0.4, 0.3, 0.02);
        healer.displayClientMessage(Component.translatable("message.sre.door_mode.use.bandage_ally_healer",
                target.getName()).withStyle(ChatFormatting.GREEN), true);
        target.displayClientMessage(Component.translatable("message.sre.door_mode.use.bandage_ally_target",
                healer.getName()).withStyle(ChatFormatting.AQUA), true);
        return InteractionResult.CONSUME;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        String key = switch (kind) {
            case SANITY_PILL -> "tooltip.sre.door_sanity_pill";
            case VITAMINS -> "tooltip.sre.door_vitamins";
            case BANDAGE -> "tooltip.sre.door_bandage";
        };
        tooltip.add(Component.translatable(key).withStyle(ChatFormatting.GRAY));
    }
}
