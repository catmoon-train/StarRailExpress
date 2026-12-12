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

import io.wifi.starrailexpress.util.AdventureUsable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.content.entity.PortableCameraEntity;
import org.agmas.noellesroles.init.ModEntities;

import java.util.List;

public class PortableCameraItem extends Item implements AdventureUsable {
    public PortableCameraItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> list, TooltipFlag flag) {
        list.add(Component.translatable(getDescriptionId() + ".tooltip").withStyle(ChatFormatting.GRAY));
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        if (player == null) {
            return InteractionResult.PASS;
        }
        Level level = context.getLevel();
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }

        Direction face = context.getClickedFace();
        Vec3 click = context.getClickLocation();
        float yaw;
        float pitch;
        Vec3 pos;
        if (face.getAxis().isHorizontal()) {
            yaw = face.toYRot();
            pitch = 0.0F;
            pos = new Vec3(click.x + face.getStepX() * 0.22D, click.y - 0.18D, click.z + face.getStepZ() * 0.22D);
        } else if (face == Direction.DOWN) {
            yaw = player.getYRot();
            pitch = 15.0F;
            pos = new Vec3(click.x, click.y - 0.38D, click.z);
        } else {
            yaw = player.getYRot();
            pitch = 0.0F;
            pos = new Vec3(click.x, click.y + 0.02D, click.z);
        }

        PortableCameraEntity camera = ModEntities.PORTABLE_CAMERA.create(level);
        if (camera != null) {
            camera.setPos(pos.x, pos.y, pos.z);
            camera.setup(player.getUUID(), yaw, pitch, face);
            level.addFreshEntity(camera);
            camera.pinChunkIfNeeded();
            if (!player.isCreative()) {
                context.getItemInHand().shrink(1);
            }
            level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.STONE_PLACE, SoundSource.BLOCKS, 0.8F, 1.2F);
            player.displayClientMessage(
                    Component.translatable("message.noellesroles.guard.portable_camera_placed")
                            .withStyle(ChatFormatting.GREEN),
                    true);
        }
        return InteractionResult.CONSUME;
    }
}
