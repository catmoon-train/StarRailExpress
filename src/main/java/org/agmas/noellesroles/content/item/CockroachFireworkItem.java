package org.agmas.noellesroles.content.item;

import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.agmas.noellesroles.game.roles.neutral.cockroach.CockroachRole;
import org.agmas.noellesroles.init.ModItems;

/** 蟑螂专用烟花：致盲周围敌人后为自己提供鞘翅推进。 */
public final class CockroachFireworkItem extends Item {
    public static final int PRICE = 15;
    private static final double BLAST_RADIUS = 4.0D;

    public CockroachFireworkItem(Properties properties) { super(properties); }

    public static ItemStack createStack() { return new ItemStack(ModItems.COCKROACH_FIREWORK); }

    @Override
    public Component getName(ItemStack stack) {
        return Component.translatable("item.noellesroles.cockroach_firework");
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, net.minecraft.world.entity.player.Player user,
            InteractionHand hand) {
        ItemStack stack = user.getItemInHand(hand);
        if (!(user instanceof ServerPlayer player) || level.isClientSide || !CockroachRole.isCockroach(player)) {
            return InteractionResultHolder.pass(stack);
        }
        if (!GameUtils.isPlayerAliveAndSurvival(player)) return InteractionResultHolder.fail(stack);
        AABB area = player.getBoundingBox().inflate(BLAST_RADIUS);
        for (ServerPlayer target : player.serverLevel().getEntitiesOfClass(ServerPlayer.class, area,
                other -> other != player && GameUtils.isPlayerAliveAndSurvival(other)
                        && other.distanceToSqr(player) <= BLAST_RADIUS * BLAST_RADIUS)) {
            target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 40, 0, false, false, true));
            target.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 40, 0, false, false, true));
        }
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 60, 1, false, false, true));
        player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.FIREWORK_ROCKET_LAUNCH,
                SoundSource.PLAYERS, 1.0F, 1.0F);
        if (player.isFallFlying()) {
            ItemStack rocket = new ItemStack(net.minecraft.world.item.Items.FIREWORK_ROCKET);
            player.serverLevel().addFreshEntity(new FireworkRocketEntity(player.serverLevel(), rocket, player));
        } else {
            var look = player.getLookAngle();
            player.push(look.x * 0.55D, 0.18D, look.z * 0.55D);
            player.hurtMarked = true;
        }
        stack.shrink(1);
        return InteractionResultHolder.sidedSuccess(stack, false);
    }
}
