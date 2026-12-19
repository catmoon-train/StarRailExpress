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

package org.agmas.noellesroles.utils;
import io.wifi.utils.SreI18n;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.util.ParticleFx;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import org.agmas.noellesroles.content.entity.WheelchairEntity;

import java.util.ArrayList;
import java.util.List;
import org.agmas.noellesroles.game.modes.ChairWheelRaceGame;

/**
 * 轮椅模式特殊方块效果处理器
 * 
 * 功能：
 * - 绿宝石块：轮椅加速
 * - 煤炭块：轮椅减速
 * - 铁块：修复轮椅耐久
 * - 红石块：瘫痪轮椅 3 秒
 */
public class WheelchairEffectBlockHandler {

    /**
     * 检查并应用特殊方块效果
     * 
     * @param wheelchair 轮椅实体
     * @param player     控制轮椅的玩家
     */
    public static void checkAndApplyEffects(WheelchairEntity wheelchair, Player player) {
        if (wheelchair.level() instanceof ServerLevel serverLevel) {
            // 垂直方向 ±3 格内的方块均参与检测（与 ChairWheelRaceGame 终点判定保持一致）
            List<BlockPos> checkPositions = new ArrayList<>();
            if (player != null) {
                BlockPos playerBase = player.getOnPos();
                for (int dy = -3; dy <= 3; dy++) {
                    checkPositions.add(playerBase.above(dy));
                }
            }
            BlockPos entityPos = wheelchair.blockPosition();
            for (int dy = -3; dy <= 3; dy++) {
                checkPositions.add(entityPos.above(dy));
            }

            // 只有在轮椅比赛模式（ChairWheelRaceGame）运行时才生效
            var gameC = SREGameWorldComponent.KEY.get(serverLevel);
            if (!(gameC.getGameMode() instanceof ChairWheelRaceGame) || !gameC.isRunning())
                return;

            for (BlockPos pos : checkPositions) {
                if (serverLevel.getBlockState(pos).is(Blocks.EMERALD_BLOCK)) {
                    applyEmeraldBlockEffect(wheelchair, player, serverLevel);
                    return;
                }
                if (serverLevel.getBlockState(pos).is(Blocks.COAL_BLOCK)) {
                    applyCoalBlockEffect(wheelchair, player, serverLevel);
                    return;
                }
                if (serverLevel.getBlockState(pos).is(Blocks.IRON_BLOCK)) {
                    applyIronBlockEffect(wheelchair, player, serverLevel);
                    return;
                }
                if (serverLevel.getBlockState(pos).is(Blocks.REDSTONE_BLOCK)) {
                    applyRedstoneBlockEffect(wheelchair, player, serverLevel);
                    return;
                }
            }
        }
    }

    /**
     * 绿宝石块效果：加速轮椅
     */
    private static void applyEmeraldBlockEffect(WheelchairEntity wheelchair, Player player, ServerLevel serverLevel) {
        // 1 秒内只生效一次
        boolean applied = wheelchair.tryBoostWithCooldown(20);
        if (!applied)
            return;

        // 发送粒子效果（一个包）
        ParticleFx.burst(serverLevel, ParticleTypes.TOTEM_OF_UNDYING,
                wheelchair.getX() + 0.5, wheelchair.getY() + 1.0, wheelchair.getZ() + 0.5,
                10, 0.5, 1.0, 0.5, 0.0);

        // 播放音效
        serverLevel.playSound(null, wheelchair.blockPosition(),
                SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 1.0F, 1.5F);

        // 发送消息
        if (player != null) {
            player.displayClientMessage(
                    Component.translatable("sre.auto.68a1d035aba0")
                            .withStyle(net.minecraft.ChatFormatting.GREEN, net.minecraft.ChatFormatting.BOLD),
                    true);
        }
    }

    /**
     * 煤炭块效果：减速轮椅
     */
    private static void applyCoalBlockEffect(WheelchairEntity wheelchair, Player player, ServerLevel serverLevel) {
        if (wheelchair.isBoosting()) {
            wheelchair.stopBoost();
        }
        // 应用明显的减速效果：持续 4 秒，速度减半
        wheelchair.applySlow(80, 0.5f);

        // 发送粒子效果（一个包）
        ParticleFx.burst(serverLevel, ParticleTypes.SMOKE,
                wheelchair.getX() + 0.5, wheelchair.getY() + 0.5, wheelchair.getZ() + 0.5,
                5, 0.5, 0.1, 0.5, 0.0);

        // 播放音效
        serverLevel.playSound(null, wheelchair.blockPosition(),
                SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 1.0F, 0.8F);

        // 发送消息
        player.displayClientMessage(
                Component.translatable("sre.auto.84c800f8541e")
                        .withStyle(net.minecraft.ChatFormatting.GRAY),
                true);
    }

    /**
     * 铁块效果：修复轮椅耐久
     */
    private static void applyIronBlockEffect(WheelchairEntity wheelchair, Player player, ServerLevel serverLevel) {
        if (!wheelchair.usesDurability()) return;
        int previousDurability = wheelchair.durability;
        wheelchair.durability = Math.min(wheelchair.durability + 20 * 20, 60 * 20);

        if (previousDurability < 60) {
            // 发送粒子效果（一个包）
            ParticleFx.burst(serverLevel, ParticleTypes.HEART,
                    wheelchair.getX() + 0.5, wheelchair.getY() + 1.5, wheelchair.getZ() + 0.5,
                    8, 0.5, 0.5, 0.5, 0.0);

            // 播放音效
            serverLevel.playSound(null, wheelchair.blockPosition(),
                    SoundEvents.ANVIL_USE, SoundSource.PLAYERS, 1.0F, 1.2F);

            // 发送消息
            player.displayClientMessage(
                    Component.translatable("sre.auto.bb98dd26f26e").append(String.valueOf(previousDurability)).append(" → ").append(String.valueOf(wheelchair.durability / 20)).append("/60")
                            .withStyle(net.minecraft.ChatFormatting.WHITE),
                    true);
        }
    }

    /**
     * 红石块效果：瘫痪轮椅 3 秒
     */
    private static void applyRedstoneBlockEffect(WheelchairEntity wheelchair, Player player, ServerLevel serverLevel) {
        // 仅每 5 秒触发一次红石瘫痪
        boolean applied = wheelchair.tryApplyRedstoneStun(60, 100); // 60 ticks stun, 100 ticks cooldown (5s)
        if (!applied) {
            // 冷却中，不重复触发
            return;
        }

        // 停止所有加速效果
        wheelchair.stopBoost();

        // 发送粒子效果（一个包）
        ParticleFx.burst(serverLevel, ParticleTypes.ANGRY_VILLAGER,
                wheelchair.getX() + 0.5, wheelchair.getY() + 1.5, wheelchair.getZ() + 0.5,
                15, 0.5, 0.5, 0.5, 0.0);

        // 播放音效
        serverLevel.playSound(null, wheelchair.blockPosition(),
                SoundEvents.VILLAGER_NO, SoundSource.PLAYERS, 1.0F, 0.8F);

        // 发送消息
        player.displayClientMessage(
                Component.translatable("sre.auto.0bf75c57a387")
                        .withStyle(net.minecraft.ChatFormatting.RED, net.minecraft.ChatFormatting.BOLD),
                true);
    }
}
