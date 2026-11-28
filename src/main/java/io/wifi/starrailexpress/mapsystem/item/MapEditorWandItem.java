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

package io.wifi.starrailexpress.mapsystem.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * 3D 地图编辑杖（管理员地图构建与点位/任务/方块编辑工具）。
 *
 * <p>
 * 交互约定：
 * <ul>
 *   <li><b>右键</b>：打开 3D 地图编辑工作台（若正在拖拽 3D 手柄则取消拖拽；在方块选区模式下设置 Pos2）；</li>
 *   <li><b>潜行 + 右键</b>：循环切换工具模式（移动 / 缩放 / 旋转 / 任务点 / 方块选区 / 自由建方块）；</li>
 *   <li><b>左键</b>：拾取/拖拽 3D 点位与轴向手柄（选区模式下设置 Pos1，任务画笔模式下放置任务点）；</li>
 *   <li><b>切到其他物品/方块</b>：完全放行原版创造模式方块建造与破坏，同时保留 3D 辅助线框。</li>
 * </ul>
 */
public final class MapEditorWandItem extends Item {
    /** 客户端静态回调（由 MapEditorClient.initialize 注入，避免服务端加载客户端类）。 */
    public static Runnable onRightClickClient;
    public static Runnable onShiftRightClickClient;

    public MapEditorWandItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        if (player == null) return InteractionResult.PASS;
        Level level = context.getLevel();
        if (level.isClientSide) {
            if (player.isShiftKeyDown()) {
                if (onShiftRightClickClient != null) onShiftRightClickClient.run();
                return InteractionResult.SUCCESS;
            }
            // 非潜行点击方块由 MapEditorClient 的 UseBlockCallback 区分选区/工作台
            return InteractionResult.PASS;
        }
        return InteractionResult.CONSUME;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide) {
            if (player.isShiftKeyDown()) {
                if (onShiftRightClickClient != null) onShiftRightClickClient.run();
            } else {
                if (onRightClickClient != null) onRightClickClient.run();
            }
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.starrailexpress.map_editor_wand.desc1").withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable("item.starrailexpress.map_editor_wand.desc2").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.starrailexpress.map_editor_wand.desc3").withStyle(ChatFormatting.DARK_AQUA));
        super.appendHoverText(stack, context, tooltip, flag);
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }
}
