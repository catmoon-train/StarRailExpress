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

package org.agmas.noellesroles.role_data.neutral;

import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.api.data.RoleDataContext;
import io.wifi.starrailexpress.api.impl.SimpleRoleData;
import io.wifi.starrailexpress.cca.PlayerBodyEntityComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.event.AfterShieldAllowPlayerDeath;
import io.wifi.starrailexpress.event.OnPlayerKilledPlayer;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.GameUtils.WinStatus;
import io.wifi.starrailexpress.index.TMMEntities;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.util.SREItemUtils;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.ModNBTUtils;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import java.util.OptionalInt;
import java.util.UUID;

public class WayfarerRoleData extends SimpleRoleData {



    /** 组件键 - 用于从玩家获取此组件 */


    // ==================== 状态变量 ====================


    /** 当前阶段（1、2、3） */
    public int phase = 0;

    public Vec3 pos;

    /** 凶手 */
    public UUID killer;

    /**
     * 死亡原因
     * 存储只存Path
     */
    public ResourceLocation deathReason;

    public WayfarerRoleData(RoleDataContext context) {
        super(context);
    }

    @Override
    public boolean shouldSyncWith(ServerPlayer player) {
        return this.player == player;
    }

    /**
     * 重置组件状态
     * 在游戏开始时或角色分配时调用
     */
    @Override
    public void init() {
        this.phase = 0;
        this.killer = null;
        this.deathReason = null;
        this.pos = null;
        this.sync();
    }

    @Override
    public void clear() {
        this.init();
    }

    /**
     * 同步到客户端
     */

    // ==================== Tick 处理 ====================

    @Override
    public void serverTick() {
        // 检查玩家是否存活
        if (!GameUtils.isPlayerAliveAndSurvival(player))
            return;
        var level = this.player.level();
        if (!SREGameWorldComponent.KEY.get(level).isRole(this.player, ModRoles.WAYFARER))
            return;
        if (this.phase == 1) {
            if (level.getGameTime() % 20 == 0) {
                if (this.killer != null) {
                    var killerP = level.getPlayerByUUID(this.killer);
                    if (killerP == null || this.deathReason == null
                            || !GameUtils.isPlayerAliveAndSurvival(killerP)) {
                        this.stopFindKiller_KillerDead();
                    }
                }
            }
        } else if (this.phase == 3) {
            if (player.isSleeping()) {
                this.finishAndWin();
                return;
            }
        }
    }

    // ==================== NBT 序列化 ====================

    private void finishAndWin() {
        this.phase = 4;
        if (this.player instanceof ServerPlayer sp) {
            RoleUtils.customWinnerWin(sp.serverLevel(), WinStatus.CUSTOM, "wayfarer",
                    OptionalInt.of(ModRoles.WAYFARER.getColor()));
        }
        this.sync();
    }

    private void stopFindKiller_KillerDead() {
        var gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
        if (!gameWorldComponent.isSkillAvailable) {
            player.displayClientMessage(
                    Component.translatable("message.tip.skill_disabled").withStyle(ChatFormatting.RED), true);
            return;
        }
        this.phase = 0;
        this.killer = null;
        this.deathReason = null;

        SREItemUtils.clearItem(player, TMMItems.KNIFE);
        SREItemUtils.clearItem(player, ModItems.FAKE_KNIFE);
        SREItemUtils.clearItem(player, ModItems.FAKE_REVOLVER);

        RoleUtils.insertStackInFreeSlot(player, ModItems.FAKE_KNIFE.getDefaultInstance());
        RoleUtils.insertStackInFreeSlot(player, ModItems.FAKE_REVOLVER.getDefaultInstance());
        player.displayClientMessage(
                Component.translatable("message.noellesroles.wayfarer.killer_died").withStyle(ChatFormatting.RED),
                true);
        this.sync();
    }

    @Override
    public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putInt("phase", this.phase);
        ModNBTUtils.writePos(tag, "pos", pos);
        if (this.deathReason != null) {
            tag.putString("death_reason", this.deathReason.toString());
        }
        if (this.killer != null) {
            tag.putUUID("killer", this.killer);
        }
    }

    @Override
    public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.phase = tag.contains("phase") ? tag.getInt("phase") : 0;
        this.pos = ModNBTUtils.readPos(tag, "pos", null);
        this.deathReason = tag.contains("death_reason") ? ResourceLocation.tryParse(tag.getString("death_reason"))
                : null;
        if (tag.contains("killer")) {
            this.killer = tag.hasUUID("killer") ? tag.getUUID("killer") : null;
        } else {
            this.killer = null;
        }
    }

    @Override
    public void clientTick() {
    }

    public static void registerEvents() {
        AfterShieldAllowPlayerDeath.EVENT.register((victim, deathReason) -> {
            SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(victim.level());
            if (gameWorldComponent.isRole(victim, ModRoles.WAYFARER)) {
                SREItemUtils.clearItem(victim, TMMItems.KNIFE);
                var wayC = RoleData.getNullable(WayfarerRoleData.class, victim);
                if (wayC == null)
                    return true;
                if (wayC.phase == 2) {
                    if (deathReason.getPath().equals(wayC.deathReason.getPath())) {
                        wayC.startPhaseThree(deathReason);
                        return false;
                    } else {
                        victim.displayClientMessage(
                                Component.translatable("message.noellesroles.wayfarer.phase.2.failed")
                                        .withStyle(ChatFormatting.RED),
                                true);
                        return true;
                    }
                }
            }
            return true;
        });
        OnPlayerKilledPlayer.EVENT.register((victim, killer, reason) -> {
            if (killer == null)
                return;
            SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(victim.level());
            if (gameWorldComponent.isRole(killer, ModRoles.WAYFARER)) {
                SREItemUtils.clearItem(killer, TMMItems.KNIFE);
                var wayC = RoleData.getNullable(WayfarerRoleData.class, killer);
                if (!RoleData.isAttached(wayC))
                    return;
                if (wayC.phase == 1) {
                    if (victim.getUUID().equals(wayC.killer)) {
                        wayC.startPhaseTwo();
                        return;
                    } else {
                        wayC.init();
                        GameUtils.killPlayer(killer, true, null, Noellesroles.id("wayfarer_error"));
                        return;
                    }
                }
            }
        });
        UseEntityCallback.EVENT.register((player, level, interactionHand, entity, entityHitResult) -> {
            if (!(entity instanceof PlayerBodyEntity be))
                return net.minecraft.world.InteractionResult.PASS;
            SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(level);
            if (gameWorldComponent.isRole(player, ModRoles.WAYFARER)) {

                var wayC = RoleData.getNullable(WayfarerRoleData.class, player);
                if (!RoleData.isAttached(wayC))
                    return InteractionResult.PASS;
                if (wayC.phase != 0) {
                    return InteractionResult.PASS;
                }
                if (!gameWorldComponent.isSkillAvailable) {
                    player.displayClientMessage(
                            Component.translatable("message.tip.skill_disabled").withStyle(ChatFormatting.RED), true);
                    return InteractionResult.PASS;
                }
                if (level.isClientSide)
                    return InteractionResult.SUCCESS;

                // 检查是否是葬仪伪造的尸体，不能与伪造的尸体交互
                // 待复活尸体不能被旅人读取信息
                if (org.agmas.noellesroles.utils.AnatmanAsatyaCorpseGuard.denyInteraction(be, player)) {
                    return InteractionResult.FAIL;
                }
                PlayerBodyEntityComponent bodyDeathReasonComponent = (PlayerBodyEntityComponent) PlayerBodyEntityComponent.KEY
                        .get(be);
                if (bodyDeathReasonComponent.isFakeBody) {
                    player.displayClientMessage(
                            Component.translatable("message.noellesroles.wayfarer.cannot_interact_fake_body")
                                    .withStyle(ChatFormatting.RED),
                            true);
                    return InteractionResult.FAIL;
                }

                Player targetVictim = level.getPlayerByUUID(be.getPlayerUuid());
                UUID killerUid = be.getKillerUuid();
                Player targetKiller = null;
                if (killerUid != null) {
                    targetKiller = level.getPlayerByUUID(killerUid);
                }

                // bodyDeathReasonComponent
                if (targetKiller == null || !GameUtils.isPlayerAliveAndSurvival(targetKiller)) {
                    player.displayClientMessage(
                            Component.translatable("message.noellesroles.wayfarer.select.killer_died")
                                    .withStyle(ChatFormatting.RED),
                            true);
                    return InteractionResult.FAIL;
                }
                wayC.startFindKiller(be, targetVictim, targetKiller, bodyDeathReasonComponent);
                return InteractionResult.SUCCESS;

            }
            return InteractionResult.PASS;
        });

    }

    public void startPhaseThree(ResourceLocation trueDeathReason) {
        var gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
        if (!gameWorldComponent.isSkillAvailable) {
            player.displayClientMessage(
                    Component.translatable("message.tip.skill_disabled").withStyle(ChatFormatting.RED), true);
            return;
        }
        this.phase = 3;
        this.killer = null;
        this.deathReason = null;
        // 播放音效：2阶段进3阶段用末地传送门开启的音效
        player.level().playSound(null, player.blockPosition(),
                SoundEvents.END_PORTAL_SPAWN, SoundSource.MASTER, 3.0F, 1.0F);
        // 隐身并且不动
        this.player.addEffect(new MobEffectInstance(
                MobEffects.INVISIBILITY,
                100, // 持续时间（tick）
                1, // 等级（0 = 速度 I）
                false, // ambient（环境效果，如信标）
                false, // showParticles（显示粒子）
                true // showIcon（显示图标）
        ));
        this.player.addEffect(new MobEffectInstance(
                MobEffects.MOVEMENT_SLOWDOWN,
                100, // 持续时间（tick）
                10, // 等级（0 = 速度 I）
                false, // ambient（环境效果，如信标）
                false, // showParticles（显示粒子）
                true // showIcon（显示图标）
        ));
        SREItemUtils.clearItem(player, TMMItems.KNIFE);
        SREItemUtils.clearItem(player, ModItems.FAKE_KNIFE);
        SREItemUtils.clearItem(player, ModItems.FAKE_REVOLVER);

        RoleUtils.insertStackInFreeSlot(player, ModItems.FAKE_KNIFE.getDefaultInstance());
        RoleUtils.insertStackInFreeSlot(player, ModItems.FAKE_REVOLVER.getDefaultInstance());
        player.displayClientMessage(
                Component.translatable("message.noellesroles.wayfarer.phase.2.finish").withStyle(ChatFormatting.GOLD),
                true);
        // 生成尸体
        PlayerBodyEntity body = TMMEntities.PLAYER_BODY.create(this.player.level());
        if (body != null) {
            body.setPlayerUuid(player.getUUID());
            Vec3 spawnPos = player.position().add(player.getLookAngle().normalize().scale(1.0));
            body.moveTo(spawnPos.x(), player.getY(), spawnPos.z(), player.getYHeadRot(), 0.0F);
            body.setYRot(player.getYHeadRot());
            body.setYHeadRot(player.getYHeadRot());
            player.level().addFreshEntity(body);

            PlayerBodyEntityComponent component = PlayerBodyEntityComponent.KEY.get(body);
            component.setOwnerName(player.getScoreboardName(),false);
            component.setDeathReason(trueDeathReason.toString(), false); // 不同步
            component.playerRole = ModRoles.WAYFARER_ID; // 直接赋值，不触发同步
            component.sync(); // 最终统一同步
        }
        // 传送
        this.player.teleportTo(this.pos.x, this.pos.y, this.pos.z);
        this.sync();
    }

    public void startPhaseTwo() {
        var gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
        if (!gameWorldComponent.isSkillAvailable) {
            player.displayClientMessage(
                    Component.translatable("message.tip.skill_disabled").withStyle(ChatFormatting.RED), true);
            return;
        }
        this.phase = 2;
        this.killer = null;
        // 播放音效：1阶段进2阶段用信标激活的声音
        // player.level().playSound(null, player.blockPosition(),
        // SoundEvents.BEACON_ACTIVATE, SoundSource.MASTER, 1.0F, 1.0F);

        SREItemUtils.clearItem(player, TMMItems.KNIFE);
        SREItemUtils.clearItem(player, ModItems.FAKE_KNIFE);
        SREItemUtils.clearItem(player, ModItems.FAKE_REVOLVER);

        RoleUtils.insertStackInFreeSlot(player, ModItems.FAKE_KNIFE.getDefaultInstance());
        RoleUtils.insertStackInFreeSlot(player, ModItems.FAKE_REVOLVER.getDefaultInstance());
        player.displayClientMessage(
                Component.translatable("message.noellesroles.wayfarer.phase.1.finish").withStyle(ChatFormatting.GOLD),
                true);
        this.sync();
    }

    public void startFindKiller(PlayerBodyEntity be, @Nullable Player targetVictim, @NotNull Player targetKiller,
            PlayerBodyEntityComponent bodyDeathReasonComponent) {
        var gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
        if (!gameWorldComponent.isSkillAvailable) {
            player.displayClientMessage(
                    Component.translatable("message.tip.skill_disabled").withStyle(ChatFormatting.RED), true);
            return;
        }
        boolean hasKey = false;
        boolean hasInited = SREItemUtils.countItem(this.player, TMMItems.KEY) > 0;
        if (!hasInited) {
            if (targetVictim != null) {
                for (var item : targetVictim.getInventory().items) {
                    if (item.is(TMMItems.KEY)) {
                        hasKey = true;
                        RoleUtils.insertStackInFreeSlot(player, item.copy());
                        break;
                    }
                }
            }
            if (!hasKey) {
                // 钥匙能不能开门只看 LORE 首行：SmallDoorBlock 用「手上钥匙 LORE 首行 == 门 keyName」
                // 判定是否是对应房间的钥匙，开局发的钥匙正是「Room N」。
                // 之前这里造了带 LORE 的 itemStack，却把没有 LORE 的默认钥匙发给了玩家，
                // 于是第三阶段拿到的钥匙打不开任何房间门。
                ItemStack roomKey = createRoomKey(be.getPlayerUuid());
                if (!roomKey.isEmpty()) {
                    RoleUtils.insertStackInFreeSlot(player, roomKey);
                }
            }
            var item = TMMItems.INIT_ITEMS.LETTER.getDefaultInstance();
            if (player instanceof ServerPlayer sp) {
                if (targetVictim != null) {
                    if (targetVictim instanceof ServerPlayer targetServerVictim)
                        TMMItems.INIT_ITEMS.LETTER_UpdateItemFunc.accept(item, targetServerVictim);
                } else {
                    TMMItems.INIT_ITEMS.LETTER_UpdateItemFunc.accept(item, sp);
                }
            }
            RoleUtils.insertStackInFreeSlot(player, item);
        }
        this.pos = be.position();
        SREItemUtils.clearItem(player, ModItems.FAKE_KNIFE);
        SREItemUtils.clearItem(player, ModItems.FAKE_REVOLVER);
        SREItemUtils.clearItem(player, TMMItems.KNIFE);

        RoleUtils.insertStackInFreeSlot(player, TMMItems.KNIFE.getDefaultInstance());
        this.phase = 1;
        this.killer = targetKiller.getUUID();
        // 播放音效：0阶段进1阶段用潮涌核心激活的声音
        // player.level().playSound(null, player.blockPosition(),
        // SoundEvents.CONDUIT_ACTIVATE, SoundSource.MASTER, 1.0F, 1.0F);
        this.player.displayClientMessage(Component.translatable("", targetKiller.getName()), true);
        this.deathReason = ResourceLocation.tryParse(be.getDeathReason());
        this.sync();
    }

    /**
     * 按死亡玩家的房间号构造房间钥匙。
     *
     * <p>解锁判定是钥匙 LORE 首行字符串与门上的 {@code keyName} 全等，因此这里必须写成与开局
     * 发钥匙时一致的「Room N」。没有房间映射（中途加入、非房间玩法等）时不发钥匙，
     * 避免给出一把开不了任何门的空钥匙。</p>
     */
    private static ItemStack createRoomKey(@Nullable UUID victimUuid) {
        if (victimUuid == null) {
            return ItemStack.EMPTY;
        }
        Integer roomNumber = GameUtils.roomToPlayer.get(victimUuid);
        if (roomNumber == null || roomNumber <= 0) {
            return ItemStack.EMPTY;
        }
        ItemStack key = new ItemStack(TMMItems.KEY);
        key.set(DataComponents.LORE, new ItemLore(Component.literal("Room " + roomNumber)
                .toFlatList(net.minecraft.network.chat.Style.EMPTY.withItalic(false).withColor(0xFF8C00))));
        return key;
    }
}
