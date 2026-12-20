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

import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.ModDataComponentTypes;
import org.agmas.noellesroles.content.entity.WheelchairEntity;
import org.agmas.noellesroles.init.ModEntities;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.wheelchair.WheelchairLockItem;

import java.util.Objects;

public class WheelchairItem extends Item {
   public WheelchairItem() {
      super(new Item.Properties().stacksTo(1).durability(90));
   }

   public static boolean canPlaceWheelchairAtPlayer(Player player) {
      Level level = player.level();
      // 轮椅碰撞箱尺寸（与玩家站立尺寸一致）
      double width = 1;
      double height = 1.6;
      double depth = 1;

      // 计算轮椅底部中心点：玩家脚部位置（player.getY() 即为脚部Y）
      double centerX = player.getX();
      double footY = player.getY();
      double centerZ = player.getZ();

      // 构建轮椅碰撞箱
      AABB wheelchairBox = new AABB(
            centerX - width / 2.0,
            footY,
            centerZ - depth / 2.0,
            centerX + width / 2.0,
            footY + height,
            centerZ + depth / 2.0);

      // 检测是否与任何方块碰撞（忽略玩家自身）
      return level.noCollision(null, wheelchairBox);
   }

   public InteractionResult useOn(UseOnContext useOnContext) {
      Level level = useOnContext.getLevel();
      var player = useOnContext.getPlayer();
      if (player == null || player.getCooldowns().isOnCooldown(ModItems.WHEELCHAIR)) {
         return InteractionResult.PASS;
      }
      // 禁止右键交互（交互封印）：有该药水效果的玩家不允许放置轮椅。
      if (player.hasEffect(ModEffects.INTERACT_BANED)) {
         return InteractionResult.CONSUME;
      }
      if (!(level instanceof ServerLevel serverLevel)) {
         return InteractionResult.SUCCESS;
      } else {
         ItemStack itemStack = useOnContext.getItemInHand();
         var lockId = itemStack.get(ModDataComponentTypes.WHEELCHAIR_LOCK);
         if (!WheelchairLockItem.requireAccess(player, lockId)) return InteractionResult.FAIL;

         WheelchairEntity wheelchair;
         Vec3 eventPos;
         if (player instanceof ServerPlayer serverPlayer
               && serverPlayer.gameMode.getGameModeForPlayer() == GameType.ADVENTURE
               && GameUtils.isGameRunning(serverPlayer)) {
            wheelchair = ModEntities.WHEELCHAIR.create(serverLevel);
            if (wheelchair == null) return InteractionResult.FAIL;
            wheelchair.moveTo(player.getX(), player.getY(), player.getZ(), player.getYRot(), 0);
            // 玩家与轮椅共享生成位置，只检查轮椅碰撞箱是否与方块重叠。
            if (level.getBlockCollisions(wheelchair, wheelchair.getBoundingBox()).iterator().hasNext()) {
               return InteractionResult.FAIL;
            }
            if (!serverLevel.addFreshEntity(wheelchair)) return InteractionResult.FAIL;
            eventPos = wheelchair.position();
         } else {
            BlockPos blockPos = useOnContext.getClickedPos();
            Direction direction = useOnContext.getClickedFace();
            BlockState blockState = level.getBlockState(blockPos);
            BlockPos spawnPos = blockState.getCollisionShape(level, blockPos).isEmpty()
                  ? blockPos : blockPos.relative(direction);
            wheelchair = ModEntities.WHEELCHAIR.spawn(serverLevel, itemStack, player, spawnPos,
                  MobSpawnType.SPAWN_EGG, true, !Objects.equals(blockPos, spawnPos) && direction == Direction.UP);
            eventPos = Vec3.atCenterOf(blockPos);
         }
         player.getCooldowns().addCooldown(ModItems.WHEELCHAIR, 40);
         if (wheelchair != null) {
            wheelchair.setVehicleLock(lockId);
            wheelchair.setYRot(player.getYRot());

            wheelchair.durability = (itemStack.getMaxDamage() - itemStack.getDamageValue()) * 20;
            itemStack.consume(1, player);
            level.gameEvent(player, GameEvent.ENTITY_PLACE, eventPos);
         }

         return InteractionResult.CONSUME;

      }
   }

   public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand interactionHand) {

      ItemStack itemStack = player.getItemInHand(interactionHand);
      // 禁止右键交互（交互封印）：有该药水效果的玩家不允许放置 / 骑上轮椅。
      if (player.hasEffect(ModEffects.INTERACT_BANED)) {
         return InteractionResultHolder.fail(itemStack);
      }
      if (player.getCooldowns().isOnCooldown(ModItems.WHEELCHAIR)) {
         return InteractionResultHolder.pass(itemStack);
      }
      if (player.isShiftKeyDown()) { // 不准你潜行用
         return InteractionResultHolder.pass(itemStack);
      }
      if (player.getCooldowns().isOnCooldown(TMMBlocks.ACACIA_BRANCH.asItem())) {
         return InteractionResultHolder.pass(itemStack);
      }
      if (!canPlaceWheelchairAtPlayer(player)) {
         return InteractionResultHolder.fail(itemStack);
      }
      if (!itemStack.is(ModItems.WHEELCHAIR))
         return InteractionResultHolder.pass(itemStack);
      if (level.isClientSide)
         return InteractionResultHolder.success(itemStack);
      var lockId = itemStack.get(ModDataComponentTypes.WHEELCHAIR_LOCK);
      if (!WheelchairLockItem.requireAccess(player, lockId)) return InteractionResultHolder.fail(itemStack);
      EntityType<WheelchairEntity> entityType = ModEntities.WHEELCHAIR;
      player.getCooldowns().addCooldown(ModItems.WHEELCHAIR, 40);
      WheelchairEntity entity = entityType.create((ServerLevel) level);

      if (entity == null) {
         return InteractionResultHolder.pass(itemStack);
      } else {
         entity.setPos(player.getX(), player.getY(), player.getZ());
         entity.setYRot(player.getYRot());
         entity.setVehicleLock(lockId);
         entity.durability = (itemStack.getMaxDamage() - itemStack.getDamageValue()) * 20;
         level.addFreshEntity(entity);

         itemStack.consume(1, player);
         player.awardStat(Stats.ITEM_USED.get(this));
         level.gameEvent(player, GameEvent.ENTITY_PLACE, entity.position());
         player.stopRiding();
         // 禁止右键交互（交互封印）：有该药水效果的玩家不能骑上轮椅。
         if (!player.hasEffect(ModEffects.INTERACT_BANED))
            player.startRiding(entity);
         player.getCooldowns().addCooldown(TMMBlocks.ACACIA_BRANCH.asItem(), 10);

         return InteractionResultHolder.consume(itemStack);
      }
   }

   public static WheelchairEntity createEntity(EntityType<WheelchairEntity> entityType, ServerLevel level) {
      WheelchairEntity entity = entityType.create(level);
      if (entity == null) {
         return null;
      }
      return entity;
   }
}
