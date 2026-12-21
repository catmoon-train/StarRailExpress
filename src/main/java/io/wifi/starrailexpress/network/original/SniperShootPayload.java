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
import io.wifi.starrailexpress.content.item.SniperRifleItem;
import io.wifi.starrailexpress.event.AllowShootRevolverDrop;
import io.wifi.starrailexpress.event.IsShootBackFire;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.index.TMMSounds;
import io.wifi.starrailexpress.network.PacketTracker;
import io.wifi.starrailexpress.util.HorseDamageUtil;
import io.wifi.starrailexpress.util.SREItemUtils;
import io.wifi.starrailexpress.util.Scheduler;
import io.wifi.starrailexpress.util.TrueFalseResult;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.content.block.scene.TrainTargetBlock;
import org.agmas.noellesroles.content.entity.UndeadEntity;
import org.agmas.noellesroles.vehicle.VehicleGunfire;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public record SniperShootPayload(Action action, int targetOrShooterId, @Nullable BlockPos hitBlockPos)
        implements CustomPacketPayload {
    public static final Type<SniperShootPayload> TYPE = new Type<>(SRE.id("sniper_shoot"));
    public static final StreamCodec<FriendlyByteBuf, SniperShootPayload> STREAM_CODEC = StreamCodec.ofMember(
            SniperShootPayload::write,
            SniperShootPayload::new);

    public SniperShootPayload(Action action, int targetOrShooterId) {
        this(action, targetOrShooterId, null);
    }

    private SniperShootPayload(FriendlyByteBuf buf) {
        this(
                buf.readEnum(Action.class),
                buf.readInt(),
                buf.readBoolean() ? buf.readBlockPos() : null);
    }

    private void write(FriendlyByteBuf buf) {
        buf.writeEnum(action);
        buf.writeInt(targetOrShooterId);
        buf.writeBoolean(hitBlockPos != null);
        if (hitBlockPos != null) {
            buf.writeBlockPos(hitBlockPos);
        }
    }

    public enum Action {
        SHOOT,
        RELOAD,
        INSTALL_SCOPE,
        UNINSTALL_SCOPE,
        /** 独立按键：由服务端按当前倍镜状态决定装填还是卸载。 */
        TOGGLE_SCOPE
    }

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static class Receiver implements ServerPlayNetworking.PlayPayloadHandler<SniperShootPayload> {
        @Override
        public void receive(@NotNull SniperShootPayload payload, ServerPlayNetworking.@NotNull Context context) {
            ServerPlayer player = context.player();
            if (io.wifi.starrailexpress.anticheat.ClickAntiCheat.isLocked(player)) {
                return;
            }
            // 旁观者模式下禁止使用狙击枪（射击/装弹/装卸倍镜）
            if (player.isSpectator()) {
                return;
            }
            ItemStack mainHandStack = player.getMainHandItem();

            if (!mainHandStack.is(TMMItems.SNIPER_RIFLE))
                return;
            // 独立按键只发「切换」语义：装填还是卸载以服务端权威数据为准，避免客户端状态不同步时装反。
            Action action = payload.action();
            if (action == Action.SHOOT && !io.wifi.starrailexpress.event.ItemGameplayEvents.ALLOW_GUN_FIRE.invoker()
                    .allow(player, payload.targetOrShooterId())) return;
            if (action == Action.TOGGLE_SCOPE) {
                action = SniperRifleItem.hasScopeAttached(mainHandStack)
                        ? Action.UNINSTALL_SCOPE : Action.INSTALL_SCOPE;
            }
            switch (action) {
                case TOGGLE_SCOPE -> {
                    // 上面已规范化成 INSTALL/UNINSTALL，这里只是让 switch 覆盖全部枚举值。
                }
                case SHOOT -> {
                    if (player.getCooldowns().isOnCooldown(mainHandStack.getItem()))
                        return;
                    if (SniperRifleItem.getAmmoCount(mainHandStack) <= 0)
                        return;

                    // 先取目标，才能判断这一枪是不是只打掉了亡灵。
                    var shot = VehicleGunfire.resolve(player, player.serverLevel().getEntity(payload.targetOrShooterId()),
                            200.0D, true);
                    Entity hitEntity = shot.target();
                    boolean killedUndead = UndeadEntity.destroyByGun(hitEntity, player, 200.0D);

                    if (killedUndead) {
                        // 打掉亡灵不算「打中人」：清掉冷却（含客户端本地预测写入的光圈），可以接着开枪。
                        player.getCooldowns().removeCooldown(mainHandStack.getItem());
                    } else if (!player.isCreative()) {
                        player.getCooldowns().addCooldown(mainHandStack.getItem(),
                                GameConstants.ITEM_COOLDOWNS.getOrDefault(mainHandStack.getItem(), 0));
                    }
                    SniperRifleItem.consumeAmmo(mainHandStack);

                    // 同步修改后的弹药数量回客户端，防止客户端和服务端 DataComponent 不一致
                    player.inventoryMenu.broadcastChanges();

                    player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                            TMMSounds.ITEM_SNIPER_RIFLE_SHOOT, SoundSource.MASTER, 10f,
                            1f + player.getRandom().nextFloat() * .1f - .05f);

                    for (ServerPlayer tracking : PlayerLookup.tracking(player))
                        PacketTracker.sendToClient(tracking, new ShootMuzzleS2CPayload(player.getId()));

                    // 处理方块命中（列车标靶）
                    if (shot.point() == null && payload.hitBlockPos() != null && player.serverLevel() != null
                            && player.serverLevel().getBlockState(payload.hitBlockPos())
                                    .getBlock() instanceof TrainTargetBlock) {
                        TrainTargetBlock.onHit(player.serverLevel(), payload.hitBlockPos());
                    }

                    // 处理实体命中
                    if (org.agmas.noellesroles.game.command_block.CommandBlockCracks.isCrack(hitEntity)
                            && player.distanceTo(hitEntity) <= 200.0D) {
                        org.agmas.noellesroles.game.command_block.CommandBlockCracks.tryShatterWithWeapon(player, hitEntity);
                    }
                    if (hitEntity instanceof io.wifi.starrailexpress.traindummy.TrainDummyEntity dummy
                            && dummy.canReceiveHits() && dummy.distanceTo(player) < 200.0) {
                        if (player.distanceTo(dummy) >= 50.0) {
                            dummy.clearShields();
                        }
                        io.wifi.starrailexpress.traindummy.TrainDummyCombat.applyLethal(dummy, player,
                                GameConstants.DeathReasons.SNIPER_RIFLE);
                    } else if (hitEntity instanceof net.exmo.sre.npc.entity.SreNpcEntity npc
                            && npc.canReceiveHits() && npc.distanceTo(player) < 200.0) {
                        npc.killByWeapon(player, GameConstants.DeathReasons.SNIPER_RIFLE);
                    } else if (hitEntity instanceof Player target && target.distanceTo(player) < 200.0) {
                        var game = SREGameWorldComponent.KEY.get(player.level());

                        final var role = game.getRole(player);
                        if (role != null) {
                            if (!role.onGunHit(player, target)) {
                                return;
                            }
                        }

                        double distance = player.distanceTo(target);
                        boolean longRangeKill = distance >= 50.0;

                        if (longRangeKill) {
                            var bartenderComponent = io.wifi.starrailexpress.cca.SREArmorPlayerComponent.KEY
                                    .get(target);
                            if (bartenderComponent != null && bartenderComponent.getArmor() > 0) {
                                bartenderComponent.setArmor(0,true);
                                bartenderComponent.sync();
                                io.wifi.starrailexpress.event.OnShieldBroken.EVENT.invoker().onShieldBroken(target,
                                        player);
                            }
                        }
                        boolean backfire = false;
                        backfire = IsShootBackFire.EVENT.invoker().isShootBackFire(player, target);
                        boolean shouldDropRevolver = game.isInnocent(target) && !player.isCreative()
                                && mainHandStack.is(TMMItems.SNIPER_RIFLE);
                        var dropresult = AllowShootRevolverDrop.EVENT.invoker().allowDrop(player, target);
                        if (dropresult.equals(TrueFalseResult.FALSE)) {
                            shouldDropRevolver = false;
                        } else if (dropresult.equals(TrueFalseResult.TRUE)) {
                            shouldDropRevolver = true;
                        }
                        if (backfire) {
                            GameUtils.killPlayer(player, true, null, GameConstants.DeathReasons.SNIPER_RIFLE_BACKFIRE);
                        } else if (shouldDropRevolver) {
                            Scheduler.schedule(() -> {
                                {
                                    boolean flag = false;
                                    if (player.getMainHandItem().is(TMMItems.SNIPER_RIFLE)) {
                                        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                                        flag = true;
                                    } else if (SREItemUtils.clearItem(player, TMMItems.SNIPER_RIFLE, 1) >= 1) {
                                        flag = true;
                                    }

                                    if (flag) {
                                        ItemEntity item = player.drop(TMMItems.REVOLVER.getDefaultInstance(), false, false);
                                        if (item != null) {
                                             {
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
                        GameUtils.killPlayer(target, true, player, GameConstants.DeathReasons.SNIPER_RIFLE);
                    } else {
                        shot.damage(player, VehicleGunfire.SNIPER);
                        // 通用马匹伤害处理
                        HorseDamageUtil.tryDamageHorse(hitEntity, player, 20.0F, 200.0);
                    }
                }
                case RELOAD -> {
                    if (player.getCooldowns().isOnCooldown(mainHandStack.getItem()))
                        return;
                    if (SniperRifleItem.getAmmoCount(mainHandStack) >= SniperRifleItem.MAX_AMMO)
                        return;

                    // 检查是否有马格南子弹
                    boolean hasBullet = false;
                    for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
                        ItemStack invStack = player.getInventory().getItem(i);
                        if (invStack.is(TMMItems.MAGNUM_BULLET)) {
                            hasBullet = true;
                            invStack.shrink(1); // 消耗一颗子弹
                            break;
                        }
                    }
                    if (!hasBullet)
                        return;

                    // 装填子弹
                    int currentAmmo = SniperRifleItem.getAmmoCount(mainHandStack);
                    SniperRifleItem.setAmmoCount(mainHandStack, currentAmmo + 1);

                    // 同步修改后的弹药数量回客户端，防止客户端和服务端 DataComponent 不一致
                    player.inventoryMenu.broadcastChanges();

                    // 播放装填声音
                    player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                            TMMSounds.ITEM_SNIPER_RIFLE_RELOAD, SoundSource.PLAYERS, 0.5f, 1f);

                    // 设置冷却时间（6秒）
                    if (!player.isCreative())
                        player.getCooldowns().addCooldown(mainHandStack.getItem(), 120);
                }
                case INSTALL_SCOPE -> {
                    if (player.getCooldowns().isOnCooldown(mainHandStack.getItem()))
                        return;
                    if (SniperRifleItem.hasScopeAttached(mainHandStack))
                        return;

                    // 检查是否有倍镜
                    boolean hasScope = false;
                    for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
                        ItemStack invStack = player.getInventory().getItem(i);
                        if (invStack.is(TMMItems.SCOPE)) {
                            hasScope = true;
                            invStack.shrink(1); // 消耗一个倍镜
                            break;
                        }
                    }
                    if (!hasScope)
                        return;

                    // 安装倍镜
                    SniperRifleItem.setScopeAttached(mainHandStack, true);

                    // 发送倍镜状态更新给客户端
                    PacketTracker.sendToClient(player, new SniperScopeStateS2CPayload(true));

                    // 播放安装声音
                    player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                            TMMSounds.ITEM_SCOPE_ATTACH, SoundSource.PLAYERS, 0.5f, 1f);

                    // 设置冷却时间（1秒）
                    if (!player.isCreative())
                        player.getCooldowns().addCooldown(mainHandStack.getItem(), 20);
                }
                case UNINSTALL_SCOPE -> {
                    if (player.getCooldowns().isOnCooldown(mainHandStack.getItem()))
                        return;
                    if (!SniperRifleItem.hasScopeAttached(mainHandStack))
                        return;

                    // 卸载倍镜
                    SniperRifleItem.setScopeAttached(mainHandStack, false);

                    // 发送倍镜状态更新给客户端（这会通知客户端退出开镜状态）
                    PacketTracker.sendToClient(player, new SniperScopeStateS2CPayload(false));

                    // 给予倍镜物品
                    player.getInventory().add(TMMItems.SCOPE.getDefaultInstance());

                    // 播放卸载声音
                    player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                            TMMSounds.ITEM_SCOPE_DETACH, SoundSource.PLAYERS, 0.5f, 1f);

                    // 设置冷却时间（1秒）
                    if (!player.isCreative())
                        player.getCooldowns().addCooldown(mainHandStack.getItem(), 20);
                }
            }
        }
    }
}
