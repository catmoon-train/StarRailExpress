/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package org.agmas.noellesroles.content.item;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.cca.C4BackComponent;
import org.agmas.noellesroles.content.entity.MechanicalBirdEntity;
import org.agmas.noellesroles.content.entity.PuppeteerBodyEntity;
import org.agmas.noellesroles.game.c4.C4Detonation;
import org.agmas.noellesroles.init.ModEffects;
import org.jetbrains.annotations.NotNull;

import io.wifi.starrailexpress.game.GameUtils;

public class C4Item extends Item {
    public C4Item(Properties properties) {
        super(properties);
    }

    @Override
    public @NotNull InteractionResult interactLivingEntity(@NotNull ItemStack stack, @NotNull Player player,
            @NotNull LivingEntity entity, @NotNull InteractionHand hand) {
        if (entity.hasEffect(ModEffects.SAFE_TIME))
            return InteractionResult.PASS;
        if (player.hasEffect(ModEffects.SAFE_TIME))
            return InteractionResult.PASS;
        if (entity instanceof MechanicalBirdEntity bird) {
            if (player.level().isClientSide)
                return InteractionResult.SUCCESS;
            return C4Detonation.plantOnBird(stack, player, bird)
                    ? InteractionResult.CONSUME
                    : InteractionResult.FAIL;
        }
        if (entity instanceof PuppeteerBodyEntity body) {
            // 玩家傀儡（傀儡师 / 渡鸦 / 灵界行者留下的本体）：C4 可以贴在傀儡身上，
            // 爆炸摧毁傀儡本体时按本体死亡规则击杀其主人。
            if (body.isRemoved() || !body.isAlive() || body.isCloneSubstitute())
                return InteractionResult.PASS;
            if (player.level().isClientSide)
                return InteractionResult.SUCCESS;
            return C4Detonation.plantOnPuppet(stack, player, body)
                    ? InteractionResult.CONSUME
                    : InteractionResult.FAIL;
        }
        if (!(entity instanceof Player target))
            return InteractionResult.PASS;
        if (target == player)
            return InteractionResult.PASS;
        // 灵魂离体（灵体）状态的灵界行者不能黏上 C4。
        if (!C4Detonation.canPlayerCarryC4(target))
            return InteractionResult.PASS;
        if (player.level().isClientSide)
            return InteractionResult.SUCCESS;

        return plantOnPlayer(stack, player, target);
    }

    @Override
    public @NotNull InteractionResultHolder<ItemStack> use(@NotNull Level level, @NotNull Player player,
            @NotNull InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.hasEffect(ModEffects.SAFE_TIME))
            return InteractionResultHolder.pass(stack);
        if (stack.isEmpty())
            return InteractionResultHolder.pass(stack);

        Player targetedPlayer = findTargetedPlayer(player);
        if (targetedPlayer != null) {
            if (targetedPlayer.hasEffect(ModEffects.SAFE_TIME))
                return InteractionResultHolder.pass(stack);
            if (!level.isClientSide) {
                plantOnPlayer(stack, player, targetedPlayer);
            }
            return InteractionResultHolder.success(stack);
        }

        MechanicalBirdEntity targetedBird = findTargetedBird(player);
        if (targetedBird != null) {
            if (!level.isClientSide) {
                C4Detonation.plantOnBird(stack, player, targetedBird);
            }
            return InteractionResultHolder.success(stack);
        }

        PuppeteerBodyEntity targetedPuppet = findTargetedPuppet(player);
        if (targetedPuppet != null) {
            if (!level.isClientSide) {
                C4Detonation.plantOnPuppet(stack, player, targetedPuppet);
            }
            return InteractionResultHolder.success(stack);
        }

        if (!level.isClientSide) {
            ItemStack thrownStack = stack.copyWithCount(1);
            Vec3 eye = player.getEyePosition();
            Vec3 direction = player.getViewVector(1.0F).normalize();
            Vec3 velocity = direction.scale(0.85D).add(0.0D, 0.12D, 0.0D);
            Vec3 spawnPos = eye.add(direction.scale(0.5D));
            ItemEntity entity = new ItemEntity(level, spawnPos.x, spawnPos.y - 0.2D, spawnPos.z,
                    thrownStack, velocity.x, velocity.y, velocity.z);
            entity.setThrower(player);
            entity.setPickUpDelay(32767);
            entity.setUnlimitedLifetime();
            level.addFreshEntity(entity);
            C4Detonation.registerThrownCharge(entity, player.getUUID());
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.EGG_THROW, SoundSource.PLAYERS, 0.55F, 0.75F);
            if (!player.getAbilities().instabuild) {
                stack.shrink(1);
            }
        }

        return InteractionResultHolder.success(stack);
    }

    private static InteractionResult plantOnPlayer(ItemStack stack, Player user, Player target) {
        if (!(user instanceof ServerPlayer serverUser))
            return InteractionResult.PASS;
        if (!(serverUser.level() instanceof ServerLevel level))
            return InteractionResult.PASS;

        C4BackComponent comp = C4BackComponent.KEY.getNullable(level);
        if (comp == null)
            return InteractionResult.FAIL;

        if (comp.hasC4(target.getUUID())) {
            user.displayClientMessage(Component.translatable("c4.already_on_player"), true);
            return InteractionResult.CONSUME;
        }

        if (!comp.addC4(target.getUUID(), user.getUUID()))
            return InteractionResult.FAIL;

        if (!user.getAbilities().instabuild) {
            stack.shrink(1);
        }

        level.playSound(null, target.getX(), target.getY(), target.getZ(),
                SoundEvents.TRIPWIRE_CLICK_ON, SoundSource.PLAYERS, 0.8F, 1.2F);

        user.displayClientMessage(Component.translatable("c4.placed_on_player", target.getName().getString()), true);
        target.displayClientMessage(Component.translatable("c4.you_have_c4"), true);

        return InteractionResult.CONSUME;
    }

    private static Player findTargetedPlayer(Player user) {
        double range = Math.max(3.0D, user.entityInteractionRange());
        Vec3 start = user.getEyePosition();
        Vec3 direction = user.getViewVector(1.0F).normalize();
        Vec3 end = start.add(direction.scale(range));
        AABB searchBox = user.getBoundingBox().expandTowards(direction.scale(range)).inflate(1.0D);

        HitResult hit = user.pick(range, 0.0F, false);
        if (hit.getType() == HitResult.Type.ENTITY) {
            EntityHitResult entityHit = (EntityHitResult) hit;
            if (entityHit.getEntity() instanceof Player target && canPlantOnEntity(user, target)) {
                if (GameUtils.isPlayerAliveAndSurvival(target))
                    return target;
            }
        }
        return null;
    }

    private static MechanicalBirdEntity findTargetedBird(Player user) {
        double range = Math.max(4.0D, user.entityInteractionRange());
        Vec3 start = user.getEyePosition();
        Vec3 direction = user.getViewVector(1.0F).normalize();
        Vec3 end = start.add(direction.scale(range));
        AABB searchBox = user.getBoundingBox().expandTowards(direction.scale(range)).inflate(1.0D);
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(user, start, end, searchBox,
                entity -> entity instanceof MechanicalBirdEntity bird && bird.isAlive() && !bird.isRemoved(),
                range * range);
        if (hit == null || !(hit.getEntity() instanceof MechanicalBirdEntity bird)) {
            return null;
        }
        HitResult blockHit = user.pick(range, 0.0F, false);
        if (blockHit.getType() == HitResult.Type.BLOCK
                && start.distanceToSqr(blockHit.getLocation()) + 0.05D < start.distanceToSqr(hit.getLocation())) {
            return null;
        }
        return bird;
    }

    /**
     * 右键时视线指向的玩家傀儡（傀儡师 / 渡鸦 / 灵界行者留下的本体）。
     * 克隆替身 / 布袋鬼本体复用同一实体类型，但不是玩家傀儡本体，不作为贴附目标。
     */
    private static PuppeteerBodyEntity findTargetedPuppet(Player user) {
        double range = Math.max(4.0D, user.entityInteractionRange());
        Vec3 start = user.getEyePosition();
        Vec3 direction = user.getViewVector(1.0F).normalize();
        Vec3 end = start.add(direction.scale(range));
        AABB searchBox = user.getBoundingBox().expandTowards(direction.scale(range)).inflate(1.0D);
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(user, start, end, searchBox,
                entity -> entity instanceof PuppeteerBodyEntity body && body.isAlive() && !body.isRemoved()
                        && !body.isCloneSubstitute(),
                range * range);
        if (hit == null || !(hit.getEntity() instanceof PuppeteerBodyEntity body)) {
            return null;
        }
        HitResult blockHit = user.pick(range, 0.0F, false);
        if (blockHit.getType() == HitResult.Type.BLOCK
                && start.distanceToSqr(blockHit.getLocation()) + 0.05D < start.distanceToSqr(hit.getLocation())) {
            return null;
        }
        return body;
    }

    private static boolean canPlantOnEntity(Player user, Entity entity) {
        return entity instanceof Player target
                && target != user
                && C4Detonation.canPlayerCarryC4(target);
    }
}
