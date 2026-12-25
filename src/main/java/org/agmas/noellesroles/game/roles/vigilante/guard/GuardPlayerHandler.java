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

package org.agmas.noellesroles.game.roles.vigilante.guard;

import io.wifi.starrailexpress.api.RoleSkill;
import io.wifi.starrailexpress.api.RoleSkill.RoleSkillContext;
import io.wifi.starrailexpress.cca.SRERoleWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.game.motion.Gesture;
import org.agmas.noellesroles.game.motion.SkillMotion;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import org.agmas.noellesroles.content.entity.PortableCameraEntity;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;

public class GuardPlayerHandler {

    public static void register() {
        RoleSkill.register(ModRoles.GUARD, GuardPlayerHandler::useSkill);
        AttackEntityCallback.EVENT.register(GuardPlayerHandler::onAttackEntity);
    }

    private static InteractionResult onAttackEntity(Player player, Level level, InteractionHand hand, Entity entity,
            EntityHitResult hitResult) {
        if (level.isClientSide) {
            // 客户端必须放行，才能向服务端发送 ServerboundInteractPacket
            return InteractionResult.PASS;
        }
        if (!(entity instanceof PortableCameraEntity camera)) {
            return InteractionResult.PASS;
        }
        if (player.isSpectator()) {
            return InteractionResult.PASS;
        }
        boolean canRetrieve = player.isCreative()
                || (GameUtils.isPlayerAliveAndSurvival(player)
                        && SRERoleWorldComponent.KEY.get(level).isRole(player, ModRoles.GUARD));
        if (!canRetrieve) {
            return InteractionResult.PASS;
        }
        if (camera.isRemoved()) {
            return InteractionResult.SUCCESS;
        }
        if (!RoleUtils.insertStackInFreeSlot(player, ModItems.PORTABLE_CAMERA.getDefaultInstance())) {
            player.displayClientMessage(
                    Component.translatable("message.noellesroles.guard.portable_camera_inventory_full")
                            .withStyle(ChatFormatting.RED),
                    true);
            return InteractionResult.FAIL;
        }
        level.playSound(null, camera.getX(), camera.getY(), camera.getZ(),
                SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.8F, 1.0F);
        camera.discard();
        player.displayClientMessage(
                Component.translatable("message.noellesroles.guard.portable_camera_retrieved")
                        .withStyle(ChatFormatting.GREEN),
                true);
        return InteractionResult.SUCCESS;
    }

    public static void useSkill(RoleSkillContext context) {
        ServerPlayer player = context.player();
        if (player.level().isClientSide) return;

        ItemStack off = player.getOffhandItem();
        if (off != null && off.is(ModItems.RIOT_SHIELD)) {
            ItemStack copy = off.copy();
            boolean inserted = RoleUtils.insertStackInFreeSlot(player, copy);
            player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            SkillMotion.play(player, Gesture.GRAB);
            if (!inserted) {
                // 无法插入则直接丢出世界
                ItemEntity ent = new ItemEntity(player.level(), player.getX(), player.getY(), player.getZ(), copy);
                player.level().addFreshEntity(ent);
            }
            return;
        }

        // 主手优先
        ItemStack main = player.getMainHandItem();
        if (main != null && main.is(ModItems.RIOT_SHIELD)) {
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            player.setItemInHand(InteractionHand.OFF_HAND, main);
            SkillMotion.play(player, Gesture.GUARD);
            return;
        }

        // 从背包中寻找一个防暴盾并放到副手
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack s = player.getInventory().getItem(i);
            if (s != null && s.is(ModItems.RIOT_SHIELD)) {
                ItemStack one = s.copy();
                one.setCount(1);
                s.shrink(1);
                if (s.isEmpty()) player.getInventory().setItem(i, ItemStack.EMPTY);
                player.setItemInHand(InteractionHand.OFF_HAND, one);
                SkillMotion.play(player, Gesture.GUARD);
                return;
            }
        }
    }
}
