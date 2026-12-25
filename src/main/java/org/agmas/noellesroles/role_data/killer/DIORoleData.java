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

package org.agmas.noellesroles.role_data.killer;

import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.api.data.RoleDataContext;
import io.wifi.starrailexpress.api.impl.SimpleRoleData;
import io.wifi.starrailexpress.cca.PlayerBodyEntityComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.event.AllowPlayerDeath;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.game.motion.Gesture;
import org.agmas.noellesroles.game.motion.SkillMotion;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.content.effects.TimeStopEffect;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.AnatmanAsatyaCorpseGuard;
import org.jetbrains.annotations.NotNull;
import org.joml.Vector3f;

public class DIORoleData extends SimpleRoleData {

    /** 组件键 - 用于从玩家获取此组件 */


    // ==================== 常量定义 ====================

    /** 时间停止基础持续时间（10 秒 = 200 tick） */
    public static final int TIME_STOP_DURATION = 200;

    /** 每次成功释放时停后，下一次时长增加 0.5 秒 */
    public static final int TIME_STOP_DURATION_GROWTH = 10;

    /** 时间停止冷却时间（15 秒 = 300 tick） */
    public static final int TIME_STOP_COOLDOWN = 300;

    /** 解锁时间停止所需的吸食次数 */
    public static final int[] TIME_STOP_UNLOCK_THRESHOLDS = { 1, 4, 7, 10, 13, 16, 19, 22, 25, 28, 31, 34, 37, 40, 43,
            46, 49, 52, 55, 58, 61, 64, 67, 70, 73, 76, 79, 82, 85, 88, 91, 94, 97, 100, 103, 106, 109, 112, 115, 118,
            121, 124, 127, 130, 133, 136, 139, 142, 145, 148, 151, 154, 157 };

    /** 解锁"最后的狂欢"所需的吸食次数 */
    public static final int FINAL_CARNIVAL_THRESHOLD = 8;

    /** 临时生命基础持续时间（30 秒 = 600 tick） */
    public static final int TEMP_LIFE_BASE_DURATION = 600;

    /** 伤害免疫概率（50%） */
    public static final float DAMAGE_IMMUNITY_CHANCE = 0.5f;

    /** 速度加成比例（30%） */
    public static final float SPEED_BONUS_FINAL = 0.3f;

    /** 吸食后速度加成比例（40%） */
    public static final float SPEED_BONUS_FEED = 0.4f;

    /** 吸食后速度加成持续时间（5 秒 = 100 tick） */
    public static final int SPEED_BONUS_FEED_DURATION = 100;

    /** 每次吸食获得的金钱 */
    public static final int MONEY_PER_FEED = 30;

    /** 最大储存时间停止使用次数 */
    public static final int MAX_TIME_STOP_CHARGES = 5;

    // ==================== 状态变量 ====================


    /** 累计吸食尸体次数 */
    public int totalFeedCount = 0;

    /** 当前可用的时间停止使用次数 */
    public int timeStopCharges = 0;

    /** 时间停止冷却计时器（tick） */
    public int timeStopCooldown = 0;

    /** 已成功释放时停的次数（每次使下次时长 +0.5s） */
    public int timeStopUseCount = 0;

    /** "最后的狂欢"是否已解锁 */
    public boolean isFinalCarnivalUnlocked = false;

    /** "最后的狂欢"是否激活中 */
    public boolean isFinalCarnivalActive = false;

    /** 临时生命剩余时间（tick） */
    public int tempLifeRemaining = 0;

    /** 是否正在吸食尸体 */
    public boolean isFeeding = false;

    /** 吸食动作剩余时间（tick） */
    public int feedingRemaining = 0;

    /** 压路机购买与使用冷却独立计时，由服务器 tick 驱动，时停中仍推进。 */
    public int roadRollerBuyCooldown;
    public int roadRollerUseCooldown;
    public boolean roadRollerAttacking;

    /**
     * 构造函数
     */
    public DIORoleData(RoleDataContext context) {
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
        this.totalFeedCount = 0;
        this.timeStopCharges = 0;
        this.timeStopUseCount = 0;

        this.timeStopCooldown = 0;

        this.isFinalCarnivalUnlocked = false;
        this.isFinalCarnivalActive = false;
        this.tempLifeRemaining = 0;
        this.isFeeding = false;
        this.feedingRemaining = 0;
        this.roadRollerBuyCooldown = 0;
        this.roadRollerUseCooldown = 0;
        this.roadRollerAttacking = false;

        this.sync();
    }

    @Override
    public void clear() {
        this.totalFeedCount = 0;
        this.timeStopCharges = 0;
        this.timeStopUseCount = 0;

        this.timeStopCooldown = 0;

        this.isFinalCarnivalUnlocked = false;
        this.isFinalCarnivalActive = false;
        this.tempLifeRemaining = 0;
        this.isFeeding = false;
        this.feedingRemaining = 0;
        this.roadRollerBuyCooldown = 0;
        this.roadRollerUseCooldown = 0;
        this.roadRollerAttacking = false;

        this.sync();
    }

    /**
     * 完全清除组件状态（游戏结束时调用）
     */
    public void clearAll() {
        clear();
    }

    /**
     * 检查是否可以放置陷阱
     */
    public boolean canUseTimeStop() {
        return timeStopCharges > 0 && timeStopCooldown <= 0;
    }

    /**
     * 获取当前时间停止使用次数
     */
    public int getTimeStopCharges() {
        return timeStopCharges;
    }

    /**
     * 获取总吸食次数
     */
    public int getTotalFeedCount() {
        return totalFeedCount;
    }

    /**
     * 检查"最后的狂欢"是否已解锁
     */
    public boolean hasFinalCarnival() {
        return isFinalCarnivalUnlocked;
    }

    static {
        AllowPlayerDeath.EVENT.register((player, resourceLocation) -> {
            if (SREGameWorldComponent.KEY.get(player.level()).isRole(player, ModRoles.DIO)) {
                DIORoleData dio = RoleData.getNullable(DIORoleData.class, player);
                if (dio == null)
                    return true;

                // 如果"最后的狂欢"已激活，直接去世
                if (dio.isFinalCarnivalActive) {
                    return true;
                }

                // 如果未激活但已解锁，且受到致命伤害，激活"最后的狂欢"
                if (!dio.isFinalCarnivalActive && dio.hasFinalCarnival()) {
                    dio.activateFinalCarnival();
                    return false; // 阻止死亡
                }
            }
            return true;
        });
    }

    /**
     * 尝试使用时间停止
     * 
     * @return 是否成功使用
     */
    public boolean tryActivateTimeStop() {
        if (!(player instanceof ServerPlayer serverPlayer))
            return false;

        if (timeStopCooldown > 0 || player.getCooldowns().isOnCooldown(Items.CLOCK)) {
            player.displayClientMessage(Component.translatable(
                    "tip.noellesroles.cooldown", timeStopCooldown / 20)
                    .withStyle(ChatFormatting.RED), true);
        }
        if (player.hasEffect(ModEffects.TIME_STOP))
            return false;

        if (!canUseTimeStop()) {
            player.displayClientMessage(Component.translatable(
                    "message.noellesroles.dio.no_charges", timeStopCooldown / 20)
                    .withStyle(ChatFormatting.RED), true);
            return false;
        }

        if (!canUseTimeStop())
            return false;

        int duration = TIME_STOP_DURATION + this.timeStopUseCount * TIME_STOP_DURATION_GROWTH;
        if (!TimeStopEffect.tryTriggerStart(serverPlayer, duration,
                Component.translatable("message.noellesroles.time_stop.the_world").withStyle(ChatFormatting.GOLD,
                        ChatFormatting.BOLD))) {
            return false;
        }
        // 消耗一次使用次数，并让下一次时停再延长 0.5s
        this.timeStopCharges--;
        this.timeStopUseCount++;
        SkillMotion.play(serverPlayer, Gesture.STOP_TIME);

        this.timeStopCooldown = TIME_STOP_COOLDOWN;

        // 播放音效
        Level world = player.level();
        world.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 1.0f, 1.0f);

        serverPlayer.displayClientMessage(
                Component.translatable("message.noellesroles.dio.time_stop_activate")
                        .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
                true);

        this.sync();
        return true;
    }

    /**
     * 吸食尸体（单独方法供外部调用）
     * 
     * @param corpse 尸体实体
     * @return 是否成功吸食
     */

    public boolean feedOnCorpse(Entity corpse) {
        if (corpse == null || !(corpse instanceof PlayerBodyEntity)
                || org.agmas.noellesroles.content.entity.DoomedSinnerBodyEntity.isDoomedSinnerBody(corpse))
            return false;
        if (!(player instanceof ServerPlayer serverPlayer))
            return false;
        // 待复活尸体（如无我/无妄的搭档仍存活时）不允许被吸食
        if (AnatmanAsatyaCorpseGuard.denyInteraction((PlayerBodyEntity) corpse, player))
            return false;

        // 检查距离
        double dist = player.distanceTo(corpse);
        if (dist > 3.0)
            return false;
        PlayerBodyEntityComponent bodyDeathReasonComponent = PlayerBodyEntityComponent.KEY.get(corpse);
        if (bodyDeathReasonComponent.vultured)
            return false;
        bodyDeathReasonComponent.vultured = true;
        SkillMotion.play(serverPlayer, Gesture.DEVOUR);
        bodyDeathReasonComponent.sync();
        // 开始吸食
        this.isFeeding = true;
        this.feedingRemaining = 60; // 1 秒（假设）

        Level world = player.level();

        // 播放音效
        world.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.GENERIC_EAT, SoundSource.PLAYERS, 1.0f, 0.8f);

        serverPlayer.displayClientMessage(
                Component.translatable("message.noellesroles.dio.feeding_start")
                        .withStyle(ChatFormatting.RED),
                true);

        this.sync();
        return true;
    }

    /**
     * 完成吸食动作
     */
    private void completeFeeding() {
        if (!(player instanceof ServerPlayer serverPlayer))
            return;

        // 增加吸食计数
        this.totalFeedCount++;

        // 检查是否解锁时间停止
        for (int threshold : TIME_STOP_UNLOCK_THRESHOLDS) {
            if (totalFeedCount == threshold && timeStopCharges < MAX_TIME_STOP_CHARGES) {
                this.timeStopCharges++;
                serverPlayer.displayClientMessage(
                        Component.translatable("message.noellesroles.dio.time_stop_unlocked", threshold)
                                .withStyle(ChatFormatting.GOLD),
                        true);
            }
        }

        // 检查是否解锁"最后的狂欢"
        if (totalFeedCount == FINAL_CARNIVAL_THRESHOLD) {
            this.isFinalCarnivalUnlocked = true;
            serverPlayer.displayClientMessage(
                    Component.translatable("message.noellesroles.dio.final_carnival_unlocked")
                            .withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD),
                    true);
        }

        SREPlayerShopComponent.KEY.get(player).addToBalance(MONEY_PER_FEED);

        // 给予速度加成
        player.addEffect(new MobEffectInstance(
                MobEffects.MOVEMENT_SPEED, SPEED_BONUS_FEED_DURATION, 1, false, false, true));

        // 播放音效
        Level world = player.level();
        world.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.PLAYER_BURP, SoundSource.PLAYERS, 1.0f, 1.0f);

        serverPlayer.displayClientMessage(
                Component.translatable("message.noellesroles.dio.feed_complete", MONEY_PER_FEED)
                        .withStyle(ChatFormatting.GREEN),
                true);

        this.isFeeding = false;
        this.feedingRemaining = 0;
        this.sync();
    }

    /**
     * 激活"最后的狂欢"
     */
    public void activateFinalCarnival() {
        if (!isFinalCarnivalUnlocked || isFinalCarnivalActive)
            return;
        if (!(player instanceof ServerPlayer serverPlayer))
            return;

        this.isFinalCarnivalActive = true;
        this.tempLifeRemaining = TEMP_LIFE_BASE_DURATION;

        // 给予生命恢复和速度加成
        player.addEffect(new MobEffectInstance(
                MobEffects.REGENERATION, 20 * 5, 1, false, false, true));
        player.addEffect(new MobEffectInstance(
                MobEffects.MOVEMENT_SPEED, 20 * 5, 1, false, false, true));

        serverPlayer.displayClientMessage(
                Component.translatable("message.noellesroles.dio.final_carnival_activate")
                        .withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD),
                true);

        serverPlayer.serverLevel().sendParticles(
                new DustParticleOptions(new Vector3f(1, 0, 0), 1f),
                player.getX(),
                player.getY(),
                player.getZ(),
                1,
                0.0, 0.0, 0.0,
                0.05 // 速度/扩散随蓄力变化
        );
        this.sync();
    }

    /**
     * 延长临时生命时间（当吸食更多尸体时）
     */
    public void extendTempLife() {
        if (!isFinalCarnivalActive)
            return;

        this.tempLifeRemaining += TEMP_LIFE_BASE_DURATION;

        // 刷新效果
        player.addEffect(new MobEffectInstance(
                MobEffects.REGENERATION, 20 * 5, 1, false, false, true));
        player.addEffect(new MobEffectInstance(
                MobEffects.MOVEMENT_SPEED, 20 * 5, 2, false, false, true));

        if (player instanceof ServerPlayer serverPlayer) {
            serverPlayer.displayClientMessage(
                    Component.translatable("message.noellesroles.dio.temp_life_extended")
                            .withStyle(ChatFormatting.GREEN),
                    true);
        }

        this.sync();
    }

    /**
     * 取消"最后的狂欢"（死亡时调用）
     */
    public void cancelFinalCarnival() {
        if (!isFinalCarnivalActive)
            return;

        this.isFinalCarnivalActive = false;
        this.tempLifeRemaining = 0;

        // 移除相关效果
        player.removeEffect(MobEffects.REGENERATION);
        player.removeEffect(MobEffects.MOVEMENT_SPEED);

        if (player instanceof ServerPlayer serverPlayer) {
            serverPlayer.displayClientMessage(
                    Component.translatable("message.noellesroles.dio.final_carnival_ended")
                            .withStyle(ChatFormatting.RED),
                    true);
        }
        this.clear();
        GameUtils.killPlayer(player, true, null, Noellesroles.id("dio_final_carnival_cancel"));
    }

    /**
     * 尝试免疫伤害（50% 概率）
     * 
     * @param amount 原始伤害值
     * @return 是否成功免疫
     */
    public boolean tryImmuneDamage(float amount) {
        if (!isFinalCarnivalActive)
            return false;

        if (player.level().random.nextFloat() < DAMAGE_IMMUNITY_CHANCE) {
            if (player instanceof ServerPlayer serverPlayer) {
                serverPlayer.displayClientMessage(
                        Component.translatable("message.noellesroles.dio.damage_immuned")
                                .withStyle(ChatFormatting.GOLD),
                        true);
            }
            return true;
        }
        return false;
    }

    /**
     * 同步到客户端
     */

    // ==================== Tick 处理 ====================

    private static int tickCounter = 0;

    /** 头顶任意非空气方块都能遮阳（含透明方块），屏障不计入遮挡。 */
    private boolean hasSunlightCover(Level level) {
        BlockPos.MutableBlockPos pos = BlockPos.containing(player.getX(), player.getEyeY(), player.getZ())
                .above().mutable();
        for (; pos.getY() < level.getMaxBuildHeight(); pos.move(0, 1, 0)) {
            var state = level.getBlockState(pos);
            if (!state.isAir() && !state.is(Blocks.BARRIER)) return true;
        }
        return false;
    }

    @Override
    public void serverTick() {
        if (getPlayer() == null)
            return;
        Level level = getPlayer().level();
        if (!SREGameWorldComponent.KEY.get(level).isRole(player, ModRoles.DIO)) {
            return;
        }
        if (!GameUtils.isPlayerAliveAndSurvival(player))
            return;
        if (level.isDay() && level.getGameTime() % 20 == 0 && !hasSunlightCover(level)) {
            if (getPlayer().getRemainingFireTicks() <= 0) {
                getPlayer().setRemainingFireTicks(30);
            }
        }
        tickCounter++;

        if (timeStopCooldown > 0) {
            timeStopCooldown--;
            if (timeStopCooldown % 200 == 0) {
                tickCounter = 0;
                sync();
            }
        } else {
            if (tickCounter % 200 == 0) { // 10s / 次
                sync();
            }
        }

        // 处理吸食动作
        if (isFeeding) {
            if (feedingRemaining > 0) {
                player.setPose(Pose.SWIMMING);
                feedingRemaining--;

                // 吸食期间无法移动（通过效果实现）
                if (feedingRemaining % 10 == 0) {
                    player.addEffect(new MobEffectInstance(
                            MobEffects.MOVEMENT_SLOWDOWN, 15, 255, false, false, false));
                }

                if (feedingRemaining == 0) {
                    completeFeeding();
                }
            } else {
                isFeeding = false;
                player.setPose(Pose.STANDING);
                sync();
            }
        }

        // 处理"最后的狂欢"
        if (isFinalCarnivalActive) {
            if (tempLifeRemaining > 0) {
                if (tempLifeRemaining % 60 == 0) {
                    // 给予生命恢复和速度加成
                    player.addEffect(new MobEffectInstance(
                            MobEffects.REGENERATION, 20 * 5, 1, false, false, true));
                    player.addEffect(new MobEffectInstance(
                            MobEffects.MOVEMENT_SPEED, 20 * 5, 2, false, false, true));
                }
                tempLifeRemaining--;

                if (tempLifeRemaining == 0) {
                    cancelFinalCarnival();
                }
            }
        }
    }

    // ==================== NBT 序列化 ====================

    @Override
    public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        var gameWorldComponent = SREGameWorldComponent.KEY.get(this.player.level());
        if (!gameWorldComponent.isRunning()) {
            return;
        }
        if (!gameWorldComponent.isRole(this.player, ModRoles.DIO)) {
            return;
        }
        tag.putInt("totalFeedCount", this.totalFeedCount);
        tag.putInt("timeStopCharges", this.timeStopCharges);
        tag.putInt("timeStopUseCount", this.timeStopUseCount);

        tag.putInt("timeStopCooldown", this.timeStopCooldown);

        tag.putBoolean("isFinalCarnivalUnlocked", this.isFinalCarnivalUnlocked);
        tag.putBoolean("isFinalCarnivalActive", this.isFinalCarnivalActive);
        tag.putInt("tempLifeRemaining", this.tempLifeRemaining);
        tag.putBoolean("isFeeding", this.isFeeding);
        tag.putInt("feedingRemaining", this.feedingRemaining);
        tag.putInt("roadRollerBuyCooldown", this.roadRollerBuyCooldown);
        tag.putInt("roadRollerUseCooldown", this.roadRollerUseCooldown);
        tag.putBoolean("roadRollerAttacking", this.roadRollerAttacking);

    }

    @Override
    public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.totalFeedCount = tag.contains("totalFeedCount") ? tag.getInt("totalFeedCount") : 0;
        this.timeStopCharges = tag.contains("timeStopCharges") ? tag.getInt("timeStopCharges") : 0;
        this.timeStopUseCount = tag.contains("timeStopUseCount") ? tag.getInt("timeStopUseCount") : 0;
        this.timeStopCooldown = tag.contains("timeStopCooldown") ? tag.getInt("timeStopCooldown") : 0;
        this.isFinalCarnivalUnlocked = tag.contains("isFinalCarnivalUnlocked")
                && tag.getBoolean("isFinalCarnivalUnlocked");
        this.isFinalCarnivalActive = tag.contains("isFinalCarnivalActive") && tag.getBoolean("isFinalCarnivalActive");
        this.tempLifeRemaining = tag.contains("tempLifeRemaining") ? tag.getInt("tempLifeRemaining") : 0;
        this.isFeeding = tag.contains("isFeeding") && tag.getBoolean("isFeeding");
        this.feedingRemaining = tag.contains("feedingRemaining") ? tag.getInt("feedingRemaining") : 0;
        this.roadRollerBuyCooldown = tag.getInt("roadRollerBuyCooldown");
        this.roadRollerUseCooldown = tag.getInt("roadRollerUseCooldown");
        this.roadRollerAttacking = tag.getBoolean("roadRollerAttacking");

    }

    @Override
    public void writeToRewindNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        // 回溯快照：绕过 writeToSyncNbt 的 isRunning/isRole 守卫，始终写入完整状态
        tag.putInt("totalFeedCount", this.totalFeedCount);
        tag.putInt("timeStopCharges", this.timeStopCharges);
        tag.putInt("timeStopUseCount", this.timeStopUseCount);
        tag.putInt("timeStopCooldown", this.timeStopCooldown);
        tag.putBoolean("isFinalCarnivalUnlocked", this.isFinalCarnivalUnlocked);
        tag.putBoolean("isFinalCarnivalActive", this.isFinalCarnivalActive);
        tag.putInt("tempLifeRemaining", this.tempLifeRemaining);
        tag.putBoolean("isFeeding", this.isFeeding);
        tag.putInt("feedingRemaining", this.feedingRemaining);
        tag.putInt("roadRollerBuyCooldown", this.roadRollerBuyCooldown);
        tag.putInt("roadRollerUseCooldown", this.roadRollerUseCooldown);
    }

    @Override
    public void readFromRewindNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        // 回溯恢复：纯回填字段，不触发 sync()
        this.totalFeedCount = tag.contains("totalFeedCount") ? tag.getInt("totalFeedCount") : 0;
        this.timeStopCharges = tag.contains("timeStopCharges") ? tag.getInt("timeStopCharges") : 0;
        this.timeStopUseCount = tag.contains("timeStopUseCount") ? tag.getInt("timeStopUseCount") : 0;
        this.timeStopCooldown = tag.contains("timeStopCooldown") ? tag.getInt("timeStopCooldown") : 0;
        this.isFinalCarnivalUnlocked = tag.contains("isFinalCarnivalUnlocked")
                && tag.getBoolean("isFinalCarnivalUnlocked");
        this.isFinalCarnivalActive = tag.contains("isFinalCarnivalActive") && tag.getBoolean("isFinalCarnivalActive");
        this.tempLifeRemaining = tag.contains("tempLifeRemaining") ? tag.getInt("tempLifeRemaining") : 0;
        this.isFeeding = tag.contains("isFeeding") && tag.getBoolean("isFeeding");
        this.feedingRemaining = tag.contains("feedingRemaining") ? tag.getInt("feedingRemaining") : 0;
        this.roadRollerBuyCooldown = tag.getInt("roadRollerBuyCooldown");
        this.roadRollerUseCooldown = tag.getInt("roadRollerUseCooldown");
        // 回溯不重放正在进行的下砸，统一由服务端流程安全取消。
        this.roadRollerAttacking = false;
    }

    @Override
    public void clientTick() {
        if (this.roadRollerBuyCooldown > 0) this.roadRollerBuyCooldown--;
        if (this.roadRollerUseCooldown > 0) this.roadRollerUseCooldown--;
        if (this.timeStopCooldown > 1) {
            this.timeStopCooldown--;
        }
        if (this.feedingRemaining > 1) {
            this.feedingRemaining--;
        }
        if (this.tempLifeRemaining > 1) {
            this.tempLifeRemaining--;
        }
    }


}
