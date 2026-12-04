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

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import org.agmas.noellesroles.game.train.TrainModelStore;
import org.agmas.noellesroles.packet.TrainPackets;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 列车模型框选器：右键两个角选中一个长方体，蹲下右键把范围内的方块保存成 nbt 模型。
 *
 * <p>选区存在物品自己的 {@code CUSTOM_DATA} 组件里，因此掉落后重新拾取仍然保留；
 * 服务端在每次变更时把一个边框包同步给该玩家，客户端只画一个线框，不生成任何实体。
 */
public class TrainModelSelectorItem extends Item {
    private static final String CORNER_A = "TrainCornerA";
    private static final String CORNER_B = "TrainCornerB";

    public TrainModelSelectorItem(Properties settings) {
        super(settings.stacksTo(1));
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        if (level.isClientSide) {
            return InteractionResult.PASS;
        }
        Player player = context.getPlayer();
        if (player == null || !(level instanceof ServerLevel serverLevel)) {
            return InteractionResult.PASS;
        }
        if (!player.isCreative()) {
            player.displayClientMessage(Component.translatable("message.noellesroles.train.selector.creative_only")
                    .withStyle(ChatFormatting.RED), true);
            return InteractionResult.PASS;
        }

        ItemStack stack = context.getItemInHand();
        BlockPos first = readCorner(stack, CORNER_A);
        BlockPos second = readCorner(stack, CORNER_B);

        if (player.isShiftKeyDown()) {
            if (first == null || second == null) {
                player.displayClientMessage(Component.translatable("message.noellesroles.train.selector.need_two")
                        .withStyle(ChatFormatting.YELLOW), true);
                return InteractionResult.SUCCESS;
            }
            String id = TrainModelStore.save(serverLevel, first, second);
            if (id == null) {
                player.displayClientMessage(Component.translatable("message.noellesroles.train.selector.save_failed")
                        .withStyle(ChatFormatting.RED), true);
            } else {
                player.displayClientMessage(Component.translatable("message.noellesroles.train.selector.saved", id)
                        .withStyle(ChatFormatting.GREEN), false);
            }
            writeCorner(stack, CORNER_A, null);
            writeCorner(stack, CORNER_B, null);
            syncSelection(player, null, null);
            return InteractionResult.SUCCESS;
        }

        if (first == null || second != null) {
            first = context.getClickedPos().immutable();
            second = null;
        } else {
            second = context.getClickedPos().immutable();
        }
        writeCorner(stack, CORNER_A, first);
        writeCorner(stack, CORNER_B, second);

        if (second == null) {
            player.displayClientMessage(Component.translatable("message.noellesroles.train.selector.first")
                    .withStyle(ChatFormatting.AQUA), true);
            syncSelection(player, first, first);
        } else {
            AABB box = new AABB(first).minmax(new AABB(second));
            BlockPos min = BlockPos.containing(box.minX, box.minY, box.minZ);
            BlockPos max = BlockPos.containing(box.maxX, box.maxY, box.maxZ);
            player.displayClientMessage(Component.translatable("message.noellesroles.train.selector.second",
                    max.getX() - min.getX() + 1, max.getY() - min.getY() + 1, max.getZ() - min.getZ() + 1)
                    .withStyle(ChatFormatting.GREEN), true);
            syncSelection(player, min, max);
        }
        return InteractionResult.SUCCESS;
    }

    private static void syncSelection(Player player, @Nullable BlockPos min, @Nullable BlockPos max) {
        if (player instanceof ServerPlayer serverPlayer) {
            ServerPlayNetworking.send(serverPlayer, new TrainPackets.SelectionS2C(min, max));
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable(getDescriptionId() + ".tooltip.1").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable(getDescriptionId() + ".tooltip.2").withStyle(ChatFormatting.GRAY));
        BlockPos first = readCorner(stack, CORNER_A);
        BlockPos second = readCorner(stack, CORNER_B);
        tooltip.add(Component.translatable(getDescriptionId() + ".progress",
                first == null ? "-" : first.toShortString(),
                second == null ? "-" : second.toShortString()).withStyle(ChatFormatting.DARK_AQUA));
        super.appendHoverText(stack, context, tooltip, flag);
    }

    private static @Nullable BlockPos readCorner(ItemStack stack, String key) {
        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA,
                CustomData.EMPTY).copyTag();
        return NbtUtils.readBlockPos(tag, key).orElse(null);
    }

    private static void writeCorner(ItemStack stack, String key, @Nullable BlockPos pos) {
        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA,
                CustomData.EMPTY).copyTag();
        if (pos == null) {
            tag.remove(key);
        } else {
            tag.put(key, NbtUtils.writeBlockPos(pos));
        }
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }
}
