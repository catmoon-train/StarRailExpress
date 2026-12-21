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

package org.agmas.noellesroles.packet;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.index.TMMSounds;
import io.wifi.starrailexpress.index.tag.TMMItemTags;
import io.wifi.starrailexpress.network.original.GunDropPayload;
import io.wifi.starrailexpress.network.original.ShootMuzzleS2CPayload;
import io.wifi.starrailexpress.util.BrokenGunDropUtils;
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
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.content.entity.UndeadEntity;
import org.agmas.noellesroles.role_data.killer.ExecutionerRoleData;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.vehicle.VehicleGunfire;
import org.jetbrains.annotations.NotNull;

public record BanditRevolverShootPayload(int target) implements CustomPacketPayload {
    public static final Type<BanditRevolverShootPayload> ID = new Type<>(Noellesroles.id("banditgunshoot"));;
    public static final StreamCodec<FriendlyByteBuf, BanditRevolverShootPayload> CODEC;

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }

    static {
        CODEC = StreamCodec.composite(ByteBufCodecs.INT, BanditRevolverShootPayload::target,
                BanditRevolverShootPayload::new);
    }

    public static class Receiver implements ServerPlayNetworking.PlayPayloadHandler<BanditRevolverShootPayload> {
        @Override
        public void receive(@NotNull BanditRevolverShootPayload payload,
                ServerPlayNetworking.@NotNull Context context) {
            final var player = context.player();
            extracted(player, player.serverLevel().getEntity(payload.target()));
        }
    }

    public static void extracted(ServerPlayer player, Entity var6) {
        if (org.agmas.noellesroles.game.roles.innocence.decree.DecreeService.blocksGun(player)) return;
        if (!org.agmas.noellesroles.game.roles.killer.ma_chen_xu.SackGhostActions.allowAttack(player)) return;

        ItemStack mainHandStack = player.getMainHandItem();
        if (mainHandStack.is(TMMItemTags.GUNS)) {
            if (!player.getCooldowns().isOnCooldown(mainHandStack.getItem())) {
                player.level().playSound((Player) null, player.getX(), player.getEyeY(), player.getZ(),
                        TMMSounds.ITEM_REVOLVER_CLICK, SoundSource.PLAYERS, 0.5F,
                        1.0F + player.getRandom().nextFloat() * 0.1F - 0.05F);

                boolean killedUndead = false;
                var shot = VehicleGunfire.handgun(player, var6);
                if (mainHandStack.is(ModItems.BANDIT_REVOLVER)) shot.damage(player, VehicleGunfire.HANDGUN);
                var6 = shot.target();
                if (var6 instanceof Player) {
                    Player target = (Player) var6;
                    if ((double) target.distanceTo(player) < (double) 30) {
                        SREGameWorldComponent game = (SREGameWorldComponent) SREGameWorldComponent.KEY
                                .get(player.level());
                        boolean backfire = false;
                        boolean shouldDrop = false;
                        // 所有职业统一沿用刽子手的掉枪概率，狂暴期间免疫掉枪。
                        if (game.isInnocent(target) && !player.isCreative()
                                && !ExecutionerRoleData.isInFrenzy(player)) {
                            shouldDrop = player.getRandom().nextFloat() <= 0.2F;
                        }
                        // 狂暴期间也跳过损坏掉枪，避免绕过免掉枪效果。
                        boolean shouldDropBrokenKillerGun = !ExecutionerRoleData.isInFrenzy(player)
                                && BrokenGunDropUtils.shouldBreakKillerGunOnGunKill(game, player, target, mainHandStack);
                        if (shouldDrop || shouldDropBrokenKillerGun) {
                            {
                                if (player.getMainHandItem().is(TMMItemTags.GUNS)) {
                                    player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                                    ItemEntity item = shouldDropBrokenKillerGun
                                            ? BrokenGunDropUtils.dropBrokenGun(player, false)
                                            : player.drop(TMMItems.REVOLVER.getDefaultInstance(), false,
                                                    false);
                                    if (item != null) {
                                        if (!shouldDropBrokenKillerGun) {
                                            item.setPickUpDelay(10);
                                        }
                                        item.setThrower(player);
                                    }

                                    ServerPlayNetworking.send(player, new GunDropPayload());
                                }
                            }
                        }
                        if (!backfire) {
                            GameUtils.killPlayer(target, true, player, GameConstants.DeathReasons.REVOLVER);
                        }
                    }
                } else if (var6 instanceof UndeadEntity undead
                        && (double) undead.distanceTo(player) < (double) 30) {
                    // 强盗左轮走的独立射击包，同样需要能打掉亡灵，行为与左轮一致。
                    killedUndead = undead.shotByGun(player);
                }

                player.level().playSound((Player) null, player.getX(), player.getEyeY(), player.getZ(),
                        TMMSounds.ITEM_REVOLVER_SHOOT, SoundSource.PLAYERS, 5.0F,
                        0.7F + player.getRandom().nextFloat() * 0.1F - 0.05F);

                if (!killedUndead && !player.isCreative()) {
                    if (ExecutionerRoleData.isInFrenzy(player)) {
                        player.getCooldowns().addCooldown(ModItems.BANDIT_REVOLVER, 20 * 5);
                    }else{
                        player.getCooldowns().addCooldown(ModItems.BANDIT_REVOLVER, GameConstants.getRevolverDefaultTicks());
                    }
                }
                for (ServerPlayer tracking : PlayerLookup.tracking(player)) {
                    ServerPlayNetworking.send(tracking, new ShootMuzzleS2CPayload(player.getId()));
                }

                ServerPlayNetworking.send(player, new ShootMuzzleS2CPayload(player.getId()));

            }
        }
    }
}
