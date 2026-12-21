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

package io.wifi.starrailexpress.network.original;

import io.wifi.starrailexpress.SRE;

import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.KillerKnifeDurability;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.index.TMMSounds;
import io.wifi.starrailexpress.event.ItemGameplayEvents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemCooldowns;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;

import org.agmas.noellesroles.content.entity.PuppeteerBodyEntity;
import org.agmas.noellesroles.game.roles.special.variant_loose_end.VariantLooseEndRole;
import org.agmas.noellesroles.content.item.ThrowingKnife;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.TraitorAndModifiers;
import org.agmas.noellesroles.role.touhou.THMiscRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.NotNull;

public record KnifeStabPayload(int target) implements CustomPacketPayload {
    public static final Type<KnifeStabPayload> ID = new Type<>(SRE.id("knifestab"));
    public static final StreamCodec<FriendlyByteBuf, KnifeStabPayload> CODEC = StreamCodec.composite(ByteBufCodecs.INT,
            KnifeStabPayload::target, KnifeStabPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }

    public static class Receiver implements ServerPlayNetworking.PlayPayloadHandler<KnifeStabPayload> {
        @Override
        public void receive(@NotNull KnifeStabPayload payload, ServerPlayNetworking.@NotNull Context context) {
            stab(context.player(), payload.target());
        }

        /** 网络玩家与训练假人共享的服务端刀击入口。 */
        public static void stab(ServerPlayer player, int targetId) {
            if (!io.wifi.starrailexpress.event.ItemGameplayEvents.ALLOW_KNIFE_ATTACK.invoker().allow(player, targetId)) return;
            if (io.wifi.starrailexpress.anticheat.ClickAntiCheat.isLocked(player)) {
                return;
            }
            if (player.isSpectator()) {
                return;
            }
            if (player.hasEffect(ModEffects.USED_BANED)
                    || org.agmas.noellesroles.content.effects.StatusAilmentHandler.isIntellectLocked(player)) {
                return;
            }
            if (org.agmas.noellesroles.role_data.killer.SpellbreakerRoleData.blocksRoleItem(player, player.getMainHandItem())) return;
            Entity targetEntity = player.serverLevel().getEntity(targetId);
            if (targetEntity != null && !io.wifi.starrailexpress.training.TrainingRules.canInteract(player, targetEntity)) return;
            if (org.agmas.noellesroles.game.command_block.CommandBlockCracks.isCrack(targetEntity)) {
                ItemStack stack = player.getMainHandItem();
                var role = SREGameWorldComponent.KEY.get(player.level()).getRole(player);
                if (stack.getItem() instanceof io.wifi.starrailexpress.content.item.KnifeItem
                        && !player.getCooldowns().isOnCooldown(stack.getItem())
                        && player.distanceTo(targetEntity) <= 4.0D
                        && !io.wifi.starrailexpress.game.KillerKnifeDurability.isDepleted(stack)
                        && (role == null || role.onUseKnife(player))
                        && org.agmas.noellesroles.game.command_block.CommandBlockCracks.tryShatterWithWeapon(player, targetEntity)) {
                    applyKnifeCooldown(player.getCooldowns(), stack.getItem(), getKnifeCooldown(player), player, targetId);
                    player.swing(InteractionHand.MAIN_HAND);
                }
                return;
            }
            ServerPlayer target = null;
            if ((targetEntity instanceof ServerPlayer ts)) {
                target = ts;
            }

            if ((targetEntity instanceof PuppeteerBodyEntity bodyEntity)) {

                if (bodyEntity.distanceTo(player) > 4.0)
                    return;

                // 对傀儡本体造成致命伤害（20点以上确保击杀）
                bodyEntity.playerHurt(player);

                bodyEntity.playSound(TMMSounds.ITEM_KNIFE_STAB, 1.0f, 1.0f);
                player.swing(InteractionHand.MAIN_HAND);

                if (!player.isCreative()
                        && !SREGameWorldComponent.KEY.get(player.level()).isRole(player, TMMRoles.LOOSE_END)
                        && !VariantLooseEndRole.isVariant(player)) {
                    applyKnifeCooldown(player.getCooldowns(), TMMItems.KNIFE, getKnifeCooldown(player), player, targetId);
                }
                return;
            }
            if (targetEntity instanceof io.wifi.starrailexpress.traindummy.TrainDummyEntity dummy
                    && dummy.canReceiveHits()) {
                if (dummy.distanceTo(player) > 3.0) {
                    return;
                }
                ItemStack knifeStack = player.getMainHandItem();
                if (io.wifi.starrailexpress.game.KillerKnifeDurability.isDurabilityModeEnabled(player.level())
                        && io.wifi.starrailexpress.game.KillerKnifeDurability.isMarkedKnife(knifeStack)
                        && io.wifi.starrailexpress.game.KillerKnifeDurability.isDepleted(knifeStack)) {
                    return;
                }
                var knifeRole = SREGameWorldComponent.KEY.get(player.level()).getRole(player);
                if (knifeRole != null && !knifeRole.onUseKnife(player)) {
                    return;
                }
                ResourceLocation knifeReason = GameConstants.DeathReasons.KNIFE;
                if (knifeStack.getItem() instanceof ThrowingKnife) {
                    ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(knifeStack.getItem());
                    if (itemId != null) {
                        knifeReason = itemId;
                    }
                }
                io.wifi.starrailexpress.traindummy.TrainDummyCombat.applyLethal(dummy, player, knifeReason);
                dummy.playSound(TMMSounds.ITEM_KNIFE_STAB, 1.0f, 1.0f);
                player.swing(InteractionHand.MAIN_HAND);
                return;
            }
            if (targetEntity instanceof net.exmo.sre.npc.entity.SreNpcEntity npc
                    && npc.canReceiveHits()) {
                if (npc.distanceTo(player) > 3.0) {
                    return;
                }
                ItemStack knifeStack = player.getMainHandItem();
                if (io.wifi.starrailexpress.game.KillerKnifeDurability.isDurabilityModeEnabled(player.level())
                        && io.wifi.starrailexpress.game.KillerKnifeDurability.isMarkedKnife(knifeStack)
                        && io.wifi.starrailexpress.game.KillerKnifeDurability.isDepleted(knifeStack)) {
                    return;
                }
                var knifeRole = SREGameWorldComponent.KEY.get(player.level()).getRole(player);
                if (knifeRole != null && !knifeRole.onUseKnife(player)) {
                    return;
                }
                ResourceLocation knifeReason = GameConstants.DeathReasons.KNIFE;
                if (knifeStack.getItem() instanceof ThrowingKnife) {
                    ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(knifeStack.getItem());
                    if (itemId != null) {
                        knifeReason = itemId;
                    }
                }
                npc.killByWeapon(player, knifeReason);
                npc.playSound(TMMSounds.ITEM_KNIFE_STAB, 1.0f, 1.0f);
                player.swing(InteractionHand.MAIN_HAND);
                return;
            }
            // 载具：扣左轮等量耐久，并按三分之一写入刀冷却（规则统一在 VehicleCombat）。
            if (targetEntity instanceof org.agmas.noellesroles.vehicle.VehicleEntity vehicle) {
                org.agmas.noellesroles.vehicle.VehicleCombat.knifeStab(player, vehicle);
                return;
            }
            if (target == null)
                return;
            if (target.distanceTo(player) > 3.0)
                return;
            // 杀手刀有限耐久：耗尽的刀不可用（但不会消失），需要重新购买替换。
            // Killer knife limited durability: a depleted knife cannot be used (but is not
            // removed);
            // the killer must re-buy to replace it. Only applies to stamped knives in
            // murder modes.
            ItemStack knife = player.getMainHandItem();
            boolean durabilityKnife = KillerKnifeDurability.isDurabilityModeEnabled(player.level())
                    && KillerKnifeDurability.isMarkedKnife(knife);
            if (durabilityKnife && KillerKnifeDurability.isDepleted(knife)) {
                player.displayClientMessage(
                        Component.translatable("message.sre.knife.depleted").withStyle(ChatFormatting.DARK_RED), true);
                return;
            }
            SREGameWorldComponent game = SREGameWorldComponent.KEY.get(player.level());
            final var role = game.getRole(player);
            if (role != null) {
                if (!role.onUseKnifeHit(player, target)) {
                    return;
                }
            }
            // 飞刀：统一使用飞刀物品自身的死亡原因（其余刀具仍使用 KNIFE）
            ResourceLocation deathReason = GameConstants.DeathReasons.KNIFE;
            if (knife.getItem() instanceof ThrowingKnife) {
                ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(knife.getItem());
                if (itemId != null) {
                    deathReason = itemId;
                }
            }
            GameUtils.killPlayer(target, true, player, deathReason);
            target.playSound(TMMSounds.ITEM_KNIFE_STAB, 1.0f, 1.0f);
            // 成功捅人后消耗 1 点耐久；耗尽时提示重新购买。
            // Consume one durability after a successful stab; warn when it becomes
            // depleted.
            if (durabilityKnife && KillerKnifeDurability.consumeOne(knife, player)) {
                player.displayClientMessage(
                        Component.translatable("message.sre.knife.broken").withStyle(ChatFormatting.DARK_RED), true);
            }
            player.swing(InteractionHand.MAIN_HAND);
            var cooldowns = player.getCooldowns();
            if (!player.isCreative()
                    && !SREGameWorldComponent.KEY.get(player.level()).isRole(player, TMMRoles.LOOSE_END)
                    && !VariantLooseEndRole.isVariant(player)) {
                applyKnifeCooldown(cooldowns, TMMItems.KNIFE, getKnifeCooldown(player), player, targetId);
            }
        }

        /** 保留原 INVOKE 前的通知时点，冷却对象、物品与时长在监听器之前完成求值。 */
        private static void applyKnifeCooldown(ItemCooldowns cooldowns, Item item, int ticks,
                ServerPlayer player, int targetId) {
            ItemGameplayEvents.BEFORE_KNIFE_COOLDOWN.invoker().beforeCooldown(player, targetId);
            cooldowns.addCooldown(item, ticks);
        }
        private static int getKnifeCooldown(ServerPlayer player) {
            float modifier = 1f;
            if (RoleUtils.isPlayerTheJob(player, THMiscRoles.HOUJUU_NUE)) {
                modifier = 0.1667f;
            }
            // 绝境信徒：仅在真正触发（成为唯一杀手）后才减少刀冷却
            if (RoleUtils.isPlayerTheModifier(player, TraitorAndModifiers.DESPERATE_FAITH)
                    && TraitorAndModifiers.DESPERATE_FAITH_ACTIVATED.contains(player.getUUID())) {
                modifier *= 0.5f;
            }
            return (int) (GameConstants.ITEM_COOLDOWNS.getOrDefault(TMMItems.KNIFE, 600) * modifier);
        }
    }
}
