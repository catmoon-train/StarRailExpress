package org.agmas.noellesroles.packet;

import io.wifi.starrailexpress.anticheat.ClickAntiCheat;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.event.AllowShootRevolverDrop;
import io.wifi.starrailexpress.event.IsShootBackFire;
import io.wifi.starrailexpress.event.ItemGameplayEvents;
import io.wifi.starrailexpress.event.OnRevolverUsed;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.index.TMMSounds;
import io.wifi.starrailexpress.index.tag.TMMItemTags;
import io.wifi.starrailexpress.network.PacketTracker;
import io.wifi.starrailexpress.network.original.GunDropPayload;
import io.wifi.starrailexpress.network.original.ShootMuzzleS2CPayload;
import io.wifi.starrailexpress.traindummy.TrainDummyCombat;
import io.wifi.starrailexpress.traindummy.TrainDummyEntity;
import io.wifi.starrailexpress.training.TrainingRules;
import io.wifi.starrailexpress.util.BrokenGunDropUtils;
import io.wifi.starrailexpress.util.HorseDamageUtil;
import io.wifi.starrailexpress.util.SREItemUtils;
import io.wifi.starrailexpress.util.Scheduler;
import io.wifi.starrailexpress.util.TrueFalseResult;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.content.effects.StatusAilmentHandler;
import org.agmas.noellesroles.content.entity.PuppeteerBodyEntity;
import org.agmas.noellesroles.content.entity.UndeadEntity;
import org.agmas.noellesroles.game.roles.neutral.rival_blades.RivalBladesRules;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role_data.killer.SpellbreakerRoleData;
import org.agmas.noellesroles.vehicle.VehicleGunfire;
import org.jetbrains.annotations.NotNull;

public record SilencedRevolverShootPayload(int target) implements CustomPacketPayload {
    public static final Type<SilencedRevolverShootPayload> ID = new Type<>(Noellesroles.id("silenced_revolver_shoot"));
    public static final StreamCodec<FriendlyByteBuf, SilencedRevolverShootPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.INT, SilencedRevolverShootPayload::target, SilencedRevolverShootPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }

    public static class Receiver implements ServerPlayNetworking.PlayPayloadHandler<SilencedRevolverShootPayload> {
        @Override
        public void receive(@NotNull SilencedRevolverShootPayload payload,
                ServerPlayNetworking.@NotNull Context context) {
            shoot(context.player(), payload.target());
        }

        public static void shoot(ServerPlayer player, int targetId) {
            if (!ItemGameplayEvents.ALLOW_GUN_FIRE.invoker().allow(player, targetId)) {
                return;
            }
            if (ClickAntiCheat.isLocked(player)) {
                return;
            }
            ItemStack mainHandStack = player.getMainHandItem();
            if (!mainHandStack.is(ModItems.SILENCED_REVOLVER)) {
                return;
            }
            if (SpellbreakerRoleData.blocksRoleItem(player, mainHandStack)) {
                return;
            }
            if (player.isSpectator()) {
                return;
            }
            if (player.hasEffect(ModEffects.USED_BANED) || StatusAilmentHandler.isIntellectLocked(player)) {
                return;
            }
            if (isItemOnCooldown(player, mainHandStack.getItem())) {
                return;
            }

            player.level().playSound(null, player.getX(), player.getEyeY(), player.getZ(),
                    TMMSounds.ITEM_REVOLVER_CLICK, SoundSource.PLAYERS, 0.35f,
                    1.25f + player.getRandom().nextFloat() * .1f - .05f);

            SREGameWorldComponent game = SREGameWorldComponent.KEY.get(player.level());
            var shot = VehicleGunfire.handgun(player, player.serverLevel().getEntity(targetId));
            Entity hitEntity = shot.target();
            boolean killedUndead = UndeadEntity.destroyByGun(hitEntity, player, 30.0D);
            if (killedUndead) {
                hitEntity = null;
            }
            if (hitEntity != null && !TrainingRules.canInteract(player, hitEntity)) {
                return;
            }
            if (mainHandStack.is(TMMItemTags.GUNS)
                    && hitEntity instanceof TrainDummyEntity dummy
                    && dummy.canReceiveHits()
                    && dummy.distanceToSqr(player) < 30 * 30) {
                TrainDummyCombat.applyLethal(dummy, player, GameConstants.DeathReasons.REVOLVER);
                return;
            }
            if (mainHandStack.is(TMMItemTags.GUNS)
                    && hitEntity instanceof ServerPlayer target
                    && target.distanceToSqr(player) < 30 * 30) {
                final var role = game.getRole(player);
                if (role != null && !role.onGunHit(player, target)) {
                    return;
                }
                boolean backfire = IsShootBackFire.EVENT.invoker().isShootBackFire(player, target);
                boolean shouldDropRevolver = game.isInnocent(target) && !player.isCreative()
                        && mainHandStack.is(TMMItemTags.GUNS)
                        && !RivalBladesRules.keepsGunAfterShooting(player);
                var dropResult = AllowShootRevolverDrop.EVENT.invoker().allowDrop(player, target);
                if (dropResult.equals(TrueFalseResult.FALSE)) {
                    shouldDropRevolver = false;
                } else if (dropResult.equals(TrueFalseResult.TRUE)) {
                    shouldDropRevolver = true;
                }
                boolean shouldDropBrokenKillerGun = !TrainingRules.suppressFriendlyPenalty(player)
                        && !dropResult.equals(TrueFalseResult.FALSE)
                        && BrokenGunDropUtils.shouldBreakKillerGunOnGunKill(game, player, target, mainHandStack);
                if (TrainingRules.suppressFriendlyPenalty(player)) {
                    shouldDropRevolver = false;
                }
                if (backfire) {
                    GameUtils.killPlayer(player, true, null, GameConstants.DeathReasons.BACKFIRE);
                } else if (shouldDropRevolver || shouldDropBrokenKillerGun) {
                    scheduleGunDrop(player, shouldDropBrokenKillerGun);
                }

                if (!backfire) {
                    GameUtils.killPlayer(target, true, player, GameConstants.DeathReasons.REVOLVER);
                }
                OnRevolverUsed.EVENT.invoker().onPlayerShoot(player, target);
            } else if (hitEntity instanceof PuppeteerBodyEntity bodyEntity) {
                if (bodyEntity.distanceTo(player) > 65.0) {
                    return;
                }
                if (!(bodyEntity.getOwner() instanceof ServerPlayer target)) {
                    return;
                }
                final var role = game.getRole(player);
                if (role != null && !role.onGunHit(player, target)) {
                    return;
                }
                boolean backfire = IsShootBackFire.EVENT.invoker().isShootBackFire(player, target);
                boolean shouldDropRevolver = game.isInnocent(target) && !player.isCreative()
                        && mainHandStack.is(TMMItemTags.GUNS)
                        && !RivalBladesRules.keepsGunAfterShooting(player);
                var dropResult = AllowShootRevolverDrop.EVENT.invoker().allowDrop(player, target);
                if (dropResult.equals(TrueFalseResult.FALSE)) {
                    shouldDropRevolver = false;
                } else if (dropResult.equals(TrueFalseResult.TRUE)) {
                    shouldDropRevolver = true;
                }
                boolean shouldDropBrokenKillerGun = !TrainingRules.suppressFriendlyPenalty(player)
                        && !dropResult.equals(TrueFalseResult.FALSE)
                        && BrokenGunDropUtils.shouldBreakKillerGunOnGunKill(game, player, target, mainHandStack);
                if (TrainingRules.suppressFriendlyPenalty(player)) {
                    shouldDropRevolver = false;
                }
                if (backfire) {
                    GameUtils.killPlayer(player, true, null, GameConstants.DeathReasons.BACKFIRE);
                } else if (shouldDropRevolver || shouldDropBrokenKillerGun) {
                    scheduleGunDrop(player, shouldDropBrokenKillerGun);
                }

                if (!backfire) {
                    bodyEntity.playerHurt(player);
                }
                OnRevolverUsed.EVENT.invoker().onPlayerShoot(player, target);
            } else {
                OnRevolverUsed.EVENT.invoker().onPlayerShoot(player, null);
                shot.damage(player, VehicleGunfire.HANDGUN);
                HorseDamageUtil.tryDamageHorse(hitEntity, player, 8.0F, 30.0);
            }

            // 消音左轮：相比原版左轮(3.0f, 0.7f)，音量更小、音高更高
            player.level().playSound(null, player.getX(), player.getEyeY(), player.getZ(),
                    TMMSounds.ITEM_REVOLVER_SHOOT, SoundSource.PLAYERS, 0.6f,
                    1.65f + player.getRandom().nextFloat() * 0.1f - 0.05f);

            for (ServerPlayer tracking : PlayerLookup.tracking(player)) {
                PacketTracker.sendToClient(tracking, new ShootMuzzleS2CPayload(player.getId()));
            }
            PacketTracker.sendToClient(player, new ShootMuzzleS2CPayload(player.getId()));
            if (!killedUndead && !player.isCreative() && mainHandStack.is(TMMItemTags.COOLDOWN_GUNS)) {
                if (!isItemOnCooldown(player, mainHandStack.getItem())) {
                    int ticks = GameConstants.ITEM_COOLDOWNS.getOrDefault(mainHandStack.getItem(),
                            GameConstants.ITEM_COOLDOWNS.getOrDefault(TMMItems.REVOLVER, 0));
                    if (ticks > 0) {
                        player.getCooldowns().addCooldown(mainHandStack.getItem(), ticks);
                    }
                }
            }
            ItemGameplayEvents.AFTER_WEAPON_FIRE.invoker().afterFire(player, mainHandStack);
        }

        private static void scheduleGunDrop(ServerPlayer player, boolean shouldDropBrokenKillerGun) {
            Scheduler.schedule(() -> {
                boolean cleared = false;
                if (player.getMainHandItem().is(ModItems.SILENCED_REVOLVER)) {
                    player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                    cleared = true;
                } else if (SREItemUtils.clearItem(player, ModItems.SILENCED_REVOLVER, 1) >= 1) {
                    cleared = true;
                }
                if (cleared) {
                    ItemEntity item = shouldDropBrokenKillerGun
                            ? BrokenGunDropUtils.dropBrokenGun(player, false)
                            : player.drop(ModItems.SILENCED_REVOLVER.getDefaultInstance(), false, false);
                    if (item != null) {
                        if (!shouldDropBrokenKillerGun) {
                            item.setPickUpDelay(10);
                        }
                        item.setThrower(player);
                    }
                    PacketTracker.sendToClient(player, new GunDropPayload());
                    SREPlayerMoodComponent.KEY.get(player).setMood(0);
                }
            }, 1);
        }

        private static boolean isItemOnCooldown(ServerPlayer player, Item item) {
            var override = ItemGameplayEvents.OVERRIDE_ITEM_COOLDOWN.invoker().query(player, item);
            if (override == TrueFalseResult.TRUE) {
                return true;
            }
            if (override == TrueFalseResult.FALSE) {
                return false;
            }
            return player.getCooldowns().isOnCooldown(item);
        }
    }
}
