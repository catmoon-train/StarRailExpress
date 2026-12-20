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
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.event.AllowShootRevolverDrop;
import io.wifi.starrailexpress.event.IsShootBackFire;
import io.wifi.starrailexpress.event.OnRevolverUsed;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.SREDataComponentTypes;
import io.wifi.starrailexpress.util.HorseDamageUtil;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.index.TMMSounds;
import io.wifi.starrailexpress.index.tag.TMMItemTags;
import io.wifi.starrailexpress.network.PacketTracker;
import io.wifi.starrailexpress.util.BrokenGunDropUtils;
import io.wifi.starrailexpress.util.SREItemUtils;
import io.wifi.starrailexpress.util.Scheduler;
import io.wifi.starrailexpress.util.TrueFalseResult;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.game.roles.neutral.rival_blades.RivalBladesRules;

import org.agmas.noellesroles.content.entity.PuppeteerBodyEntity;
import org.agmas.noellesroles.content.entity.UndeadEntity;
import org.agmas.noellesroles.content.item.SheriffRevolverItem;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.vehicle.VehicleGunfire;
import org.jetbrains.annotations.NotNull;

public record GunShootPayload(int target) implements CustomPacketPayload {
    public static final Type<GunShootPayload> ID = new Type<>(SRE.id("gunshoot"));
    public static final StreamCodec<FriendlyByteBuf, GunShootPayload> CODEC = StreamCodec.composite(ByteBufCodecs.INT,
            GunShootPayload::target, GunShootPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }

    public static class Receiver implements ServerPlayNetworking.PlayPayloadHandler<GunShootPayload> {
        @Override
        public void receive(@NotNull GunShootPayload payload, ServerPlayNetworking.@NotNull Context context) {
            shoot(context.player(), payload.target());
        }

        /** 网络玩家与训练假人共享的服务端枪击入口。 */
        public static void shoot(ServerPlayer player, int targetId) {
            if (!io.wifi.starrailexpress.event.ItemGameplayEvents.ALLOW_GUN_FIRE.invoker().allow(player, targetId)) return;
            if (io.wifi.starrailexpress.anticheat.ClickAntiCheat.isLocked(player)) {
                return;
            }
            ItemStack mainHandStack = player.getMainHandItem();
            if (org.agmas.noellesroles.role_data.killer.SpellbreakerRoleData.blocksRoleItem(player, mainHandStack)) return;
            if (player.isSpectator()) {
                return;
            }
            if (player.hasEffect(ModEffects.USED_BANED)
                    || org.agmas.noellesroles.content.effects.StatusAilmentHandler.isIntellectLocked(player)) {
                return;
            }
            if (isItemOnCooldown(player, mainHandStack.getItem()))
                return;

            if (mainHandStack.is(ModItems.SHERIFF_REVOLVER)) {
                if (!SheriffRevolverItem.isLoaded(mainHandStack)) {
                    return;
                }
                if (!player.isCreative()) {
                    SheriffRevolverItem.markEmpty(mainHandStack);
                }
            }
            player.level().playSound(null, player.getX(), player.getEyeY(), player.getZ(),
                    TMMSounds.ITEM_REVOLVER_CLICK, SoundSource.PLAYERS, 0.5f,
                    1f + player.getRandom().nextFloat() * .1f - .05f);

            // cancel if derringer has been shot
            Boolean isUsed = mainHandStack.getOrDefault(SREDataComponentTypes.USED, false);
            boolean isDerringerWeapon = org.agmas.noellesroles.content.item.DesperadoGunItem
                    .isDerringerWeapon(mainHandStack);
            if (isDerringerWeapon) {
                if (isUsed == null) {
                    isUsed = false;
                }
                if (isUsed) {
                    return;
                }

                if (!player.isCreative()) {
                    mainHandStack.set(SREDataComponentTypes.USED, true);
                }
            }
            SREGameWorldComponent game = SREGameWorldComponent.KEY.get(player.level());
            var shot = VehicleGunfire.handgun(player, player.serverLevel().getEntity(targetId));
            Entity hitEntity = shot.target();
            // 亡灵被枪械命中即消散；不触发打中玩家的惩罚和常规冷却。
            boolean killedUndead = UndeadEntity.destroyByGun(hitEntity, player, 30.0D);
            if (killedUndead) {
                // 亡灵已消散，后续按「没打中任何实体」处理。
                hitEntity = null;
            }
            if (hitEntity != null && !io.wifi.starrailexpress.training.TrainingRules.canInteract(player, hitEntity)) return;
            if (mainHandStack.is(TMMItemTags.GUNS)
                    && hitEntity instanceof io.wifi.starrailexpress.traindummy.TrainDummyEntity dummy
                    && dummy.canReceiveHits()
                    && dummy.distanceToSqr(player) < 30 * 30) {
                ResourceLocation dummyReason = isDerringerWeapon ? GameConstants.DeathReasons.DERRINGER
                        : GameConstants.DeathReasons.REVOLVER;
                if (mainHandStack.is(ModItems.EXECUTIONER_GUN)) {
                    dummyReason = GameConstants.DeathReasons.EXECUTE;
                }
                io.wifi.starrailexpress.traindummy.TrainDummyCombat.applyLethal(dummy, player, dummyReason);
                return;
            }
            if (mainHandStack.is(TMMItemTags.GUNS)
                    && hitEntity instanceof net.exmo.sre.npc.entity.SreNpcEntity npc
                    && npc.canReceiveHits()
                    && npc.distanceToSqr(player) < 30 * 30) {
                ResourceLocation npcReason = isDerringerWeapon ? GameConstants.DeathReasons.DERRINGER
                        : GameConstants.DeathReasons.REVOLVER;
                if (mainHandStack.is(ModItems.EXECUTIONER_GUN)) {
                    npcReason = GameConstants.DeathReasons.EXECUTE;
                }
                npc.killByWeapon(player, npcReason);
                return;
            }
            if (mainHandStack.is(TMMItemTags.GUNS)
                    && hitEntity instanceof ServerPlayer target
                    && target.distanceToSqr(player) < 30 * 30) {
                Item revolver = TMMItems.REVOLVER;
                boolean isDerringer = isDerringerWeapon;
                ResourceLocation deathReason = isDerringer ? GameConstants.DeathReasons.DERRINGER
                        : GameConstants.DeathReasons.REVOLVER;
                if (mainHandStack.is(ModItems.EXECUTIONER_GUN)) {
                    deathReason = GameConstants.DeathReasons.EXECUTE;
                }

                boolean backfire = false;
                final var role = game.getRole(player);
                if (role != null) {
                    if (!role.onGunHit(player, target)) {
                        return;
                    }
                }
                backfire = IsShootBackFire.EVENT.invoker().isShootBackFire(player, target);
                boolean shouldDropRevolver = game.isInnocent(target) && !player.isCreative()
                        && mainHandStack.is(TMMItemTags.GUNS) && !isDerringerWeapon
                        && !RivalBladesRules.keepsGunAfterShooting(player);
                var dropresult = AllowShootRevolverDrop.EVENT.invoker().allowDrop(player, target);
                if (dropresult.equals(TrueFalseResult.FALSE)) {
                    shouldDropRevolver = false;
                } else if (dropresult.equals(TrueFalseResult.TRUE)) {
                    shouldDropRevolver = true;
                }
                boolean shouldDropBrokenKillerGun = !io.wifi.starrailexpress.training.TrainingRules.suppressFriendlyPenalty(player)
                        && !dropresult.equals(TrueFalseResult.FALSE)
                        && BrokenGunDropUtils.shouldBreakKillerGunOnGunKill(game, player, target, mainHandStack);
                if (io.wifi.starrailexpress.training.TrainingRules.suppressFriendlyPenalty(player)) {
                    shouldDropRevolver = false;
                }
                if (backfire) {
                    GameUtils.killPlayer(player, true, null, GameConstants.DeathReasons.BACKFIRE);
                } else if (shouldDropRevolver || shouldDropBrokenKillerGun) {
                    {
                        Scheduler.schedule(() -> {
                            {
                                boolean flag = false;
                                if (player.getMainHandItem().is(TMMItemTags.GUNS)) {
                                    player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                                    flag = true;
                                } else if (SREItemUtils.clearItem(player, TMMItems.REVOLVER, 1) >= 1) {
                                    flag = true;
                                } else if (SREItemUtils.clearItem(player, ModItems.BANDIT_REVOLVER, 1) >= 1) {
                                    flag = true;
                                }

                                if (flag) {
                                    ItemEntity item = shouldDropBrokenKillerGun
                                            ? BrokenGunDropUtils.dropBrokenGun(player, false)
                                            : player.drop(revolver.getDefaultInstance(), false, false);
                                    if (item != null) {
                                        if (!shouldDropBrokenKillerGun) {
                                            item.setPickUpDelay(10);
                                        }
                                        item.setThrower(player);
                                    }
                                    PacketTracker.sendToClient(player, new GunDropPayload());
                                    SREPlayerMoodComponent.KEY.get(player).setMood(0);
                                }
                            }
                        }, 1);
                    }
                }

                if (!backfire) {
                    // if (!isGodfather(player)) {
                    // mainHandStack.set(SREDataComponentTypes.USED, false);
                    // }
                    // 德林加不在这里补充
                    GameUtils.killPlayer(target, true, player, deathReason);
                }
                OnRevolverUsed.EVENT.invoker().onPlayerShoot(player, target);

            } else if (hitEntity instanceof PuppeteerBodyEntity bodyEntity) {
                // 检查目标是否是傀儡本体实体
                if (bodyEntity.distanceTo(player) > 65.0)
                    return;
                if (!(bodyEntity.getOwner() instanceof ServerPlayer target))
                    return;
                // 播放枪声
                player.level().playSound(null, player.getX(), player.getEyeY(), player.getZ(),
                        TMMSounds.ITEM_REVOLVER_CLICK, SoundSource.PLAYERS, 0.5f,
                        1f + player.getRandom().nextFloat() * .1f - .05f);

                Item revolver = TMMItems.REVOLVER;

                boolean backfire = false;
                final var role = game.getRole(player);
                if (role != null) {
                    if (!role.onGunHit(player, target)) {
                        return;
                    }
                }
                backfire = IsShootBackFire.EVENT.invoker().isShootBackFire(player, target);
                boolean shouldDropRevolver = game.isInnocent(target) && !player.isCreative()
                        && mainHandStack.is(TMMItemTags.GUNS) && !isDerringerWeapon
                        && !RivalBladesRules.keepsGunAfterShooting(player);
                var dropresult = AllowShootRevolverDrop.EVENT.invoker().allowDrop(player, target);
                if (dropresult.equals(TrueFalseResult.FALSE)) {
                    shouldDropRevolver = false;
                } else if (dropresult.equals(TrueFalseResult.TRUE)) {
                    shouldDropRevolver = true;
                }
                boolean shouldDropBrokenKillerGun = !io.wifi.starrailexpress.training.TrainingRules.suppressFriendlyPenalty(player)
                        && !dropresult.equals(TrueFalseResult.FALSE)
                        && BrokenGunDropUtils.shouldBreakKillerGunOnGunKill(game, player, target, mainHandStack);
                if (io.wifi.starrailexpress.training.TrainingRules.suppressFriendlyPenalty(player)) {
                    shouldDropRevolver = false;
                }
                if (backfire) {
                    GameUtils.killPlayer(player, true, null, GameConstants.DeathReasons.BACKFIRE);
                } else if (shouldDropRevolver || shouldDropBrokenKillerGun) {
                    {
                        Scheduler.schedule(() -> {
                            {
                                boolean flag = false;
                                if (player.getMainHandItem().is(TMMItemTags.GUNS)) {
                                    player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                                    flag = true;
                                } else if (SREItemUtils.clearItem(player, TMMItems.REVOLVER, 1) >= 1) {
                                    flag = true;
                                } else if (SREItemUtils.clearItem(player, ModItems.BANDIT_REVOLVER, 1) >= 1) {
                                    flag = true;
                                }

                                if (flag) {
                                    ItemEntity item = shouldDropBrokenKillerGun
                                            ? BrokenGunDropUtils.dropBrokenGun(player, false)
                                            : player.drop(revolver.getDefaultInstance(), false, false);
                                    if (item != null) {
                                        if (!shouldDropBrokenKillerGun) {
                                            item.setPickUpDelay(10);
                                        }
                                        item.setThrower(player);
                                    }
                                    PacketTracker.sendToClient(player, new GunDropPayload());
                                    SREPlayerMoodComponent.KEY.get(player).setMood(0);
                                }
                            }
                        }, 1);
                    }
                }

                if (!backfire) {
                    // if (!isGodfather(player)) {
                    // mainHandStack.set(SREDataComponentTypes.USED, false);
                    // }
                    // 德林加不在这里补充

                    // 对傀儡本体造成致命伤害
                bodyEntity.playerHurt(player);
                }
                OnRevolverUsed.EVENT.invoker().onPlayerShoot(player, target);
            } else {
                OnRevolverUsed.EVENT.invoker().onPlayerShoot(player, null);
                shot.damageHandgun(player, mainHandStack);
                // 通用马匹伤害处理
                HorseDamageUtil.tryDamageHorse(hitEntity, player, 8.0F, 30.0);
            }

            player.level().playSound(null, player.getX(), player.getEyeY(), player.getZ(),
                    TMMSounds.ITEM_REVOLVER_SHOOT, SoundSource.PLAYERS, 3f,
                    0.7f + player.getRandom().nextFloat() * .1f - .05f);

            for (ServerPlayer tracking : PlayerLookup.tracking(player))
                PacketTracker.sendToClient(tracking, new ShootMuzzleS2CPayload(player.getId()));
            PacketTracker.sendToClient(player, new ShootMuzzleS2CPayload(player.getId()));
            if (!killedUndead && !player.isCreative() && mainHandStack.is(TMMItemTags.COOLDOWN_GUNS)) {
                // 冷却被外部接管（例如对立双刃的切枪规则）时，这里不再写入原版长冷却。
                if (!isItemOnCooldown(player, mainHandStack.getItem())) {
                    int ticks = GameConstants.ITEM_COOLDOWNS.getOrDefault(mainHandStack.getItem(),
                            GameConstants.ITEM_COOLDOWNS.getOrDefault(TMMItems.REVOLVER, 0));
                    if (ticks > 0) {
                        player.getCooldowns().addCooldown(mainHandStack.getItem(), ticks);
                    }
                }
            }
            io.wifi.starrailexpress.event.ItemGameplayEvents.AFTER_WEAPON_FIRE
                    .invoker().afterFire(player, mainHandStack);
        }

        /**
         * 统一的「物品当前是否正在冷却」判定，先给事件监听器一次覆盖机会，
         * 没有任何监听器明确表态时才回落到原版的冷却表。
         */
        private static boolean isItemOnCooldown(ServerPlayer player, Item item) {
            var override = io.wifi.starrailexpress.event.ItemGameplayEvents.OVERRIDE_ITEM_COOLDOWN
                    .invoker().query(player, item);
            if (override == io.wifi.starrailexpress.util.TrueFalseResult.TRUE) {
                return true;
            }
            if (override == io.wifi.starrailexpress.util.TrueFalseResult.FALSE) {
                return false;
            }
            return player.getCooldowns().isOnCooldown(item);
        }
    }
}
