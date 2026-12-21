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
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import org.agmas.noellesroles.vehicle.VehicleEntity;

import java.util.List;

/**
 * 油桶（民警 / 空军商店道具）。
 *
 * <p>
 * 一次性消耗品：右键载具直接为它加 {@link #LITRES} 升燃油，加油条件与加油柱一致
 * （车辆停稳、未起火、油箱未满），实际结算走 {@link VehicleEntity#refuel(float)}。
 * 载具侧的点击入口在 {@code VehicleEntity#interactAt}。
 */
public class FuelCanItem extends Item {

    /** 单次加油量（升）。 */
    public static final float LITRES = 50.0F;

    public FuelCanItem(Properties properties) {
        super(properties);
    }

    /**
     * 右键载具：加 {@link #LITRES} 升油并消耗这一桶。
     *
     * @param player 加油的玩家（服务端）
     * @param car    被右键的载具
     * @param stack  手持的油桶
     * @return 交互结果；失败时不消耗油桶
     */
    public static InteractionResult refuel(ServerPlayer player, VehicleEntity car, ItemStack stack) {
        if (!(stack.getItem() instanceof FuelCanItem)) {
            return InteractionResult.PASS;
        }
        if (!car.isAlive() || car.fuse() > 0) {
            return InteractionResult.PASS;
        }
        if (!car.canRefuel()) {
            player.displayClientMessage(
                    Component.translatable("item.noellesroles.fuel_can.not_ready").withStyle(ChatFormatting.RED),
                    true);
            return InteractionResult.FAIL;
        }
        float added = car.refuel(LITRES);
        if (added <= 0.0F) {
            player.displayClientMessage(
                    Component.translatable("item.noellesroles.fuel_can.failed").withStyle(ChatFormatting.RED),
                    true);
            return InteractionResult.FAIL;
        }
        player.displayClientMessage(Component.translatable("item.noellesroles.fuel_can.filled",
                String.format("%.0f", added), String.format("%.0f", car.fuel()),
                String.format("%.0f", car.capacity())).withStyle(ChatFormatting.GOLD), true);
        stack.consume(1, player);
        return InteractionResult.SUCCESS;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable(getDescriptionId() + ".tooltip").withStyle(ChatFormatting.GRAY));
        super.appendHoverText(stack, context, tooltip, flag);
    }
}
