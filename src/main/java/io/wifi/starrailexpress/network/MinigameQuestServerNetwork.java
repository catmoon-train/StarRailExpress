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

package io.wifi.starrailexpress.network;

import io.wifi.starrailexpress.content.block_entity.MinigameQuestBlockEntity;
import io.wifi.starrailexpress.util.EditorGuard;
import org.agmas.noellesroles.utils.ReplayEventLog;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.agmas.noellesroles.client.scene.SceneEventManager;
import pro.fazeclan.river.stupid_express.modifier.split_personality.cca.SplitPersonalityComponent;

/**
 * 小游戏任务点方块 — 服务端网络处理
 */
public class MinigameQuestServerNetwork {

    public static void register() {
        // 客户端保存配置
        ServerPlayNetworking.registerGlobalReceiver(MinigameQuestPayload.SaveConfig.TYPE,
                MinigameQuestServerNetwork::handleSaveConfig);
        // 客户端通知小游戏完成
        ServerPlayNetworking.registerGlobalReceiver(MinigameQuestPayload.CompleteGame.TYPE,
                MinigameQuestServerNetwork::handleCompleteGame);
    }

    private static void handleSaveConfig(MinigameQuestPayload.SaveConfig payload,
            ServerPlayNetworking.Context context) {
        ServerPlayer player = context.player();
        player.getServer().execute(() -> {
            // 配置保存必须校验权限与距离（这里原来完全没有校验）
            if (!EditorGuard.canEditAt(player, payload.pos())) {
                return;
            }
            BlockEntity be = player.level().getBlockEntity(payload.pos());
            if (be instanceof MinigameQuestBlockEntity questBe) {
                questBe.loadConfigFromTag(payload.data());
                questBe.sync();
            }
        });
    }

    /**
     * 小游戏完成 — 统一触发标识
     * 若为破坏任务触发点，则启动破坏任务而非发放代币。
     */
    private static void handleCompleteGame(MinigameQuestPayload.CompleteGame payload,
            ServerPlayNetworking.Context context) {
        ServerPlayer player = context.player();
        player.getServer().execute(() -> {
            ServerPlayer actor = SplitPersonalityComponent.resolveBodyActor(player);
            BlockPos pos = payload.pos();
            // 玩法交互不加权限，但必须在场（原来可以从任意距离上报完成）
            if (!EditorGuard.isNear(actor, pos)) {
                return;
            }
            BlockEntity be = actor.level().getBlockEntity(pos);
            if (be instanceof MinigameQuestBlockEntity questBe) {
                // 破坏任务触发点：启动破坏任务（含冷却检查）
                if (questBe.isSabotageTrigger() && actor.level() instanceof net.minecraft.server.level.ServerLevel level) {
                    var role = io.wifi.starrailexpress.cca.SREGameWorldComponent.KEY.get(level).getRole(actor);
                    if (role == null || (!role.isKiller() && !role.canUseSabotage())) {
                        return;
                    }
                    long now = level.getGameTime();
                    if (questBe.isSabotageOnCooldown(now)) {
                        player.displayClientMessage(
                                net.minecraft.network.chat.Component.translatable("message.sre.sabotage_cooldown"),
                                true);
                        return;
                    }
                    questBe.setLastSabotageTime(now);
                    SceneEventManager.startSabotage(level,
                            questBe.getSabotageDuration() * 20);
                    // 破坏任务开启：写入事件回放，记录开启者（小游戏任务点/镶板完成触发）。
                    ReplayEventLog.record("replay.event.sabotage.started", ReplayEventLog.player(actor));
                    level.playSound(null, pos, net.minecraft.sounds.SoundEvents.ELDER_GUARDIAN_CURSE,
                            net.minecraft.sounds.SoundSource.BLOCKS, 1.0F, 1.0F);
                    return;
                }

                // 统一完成标识：blockEvent(type=1, data=0)
                actor.level().blockEvent(pos, questBe.getBlockState().getBlock(), 1, 0);
                questBe.setChanged();
                // 完成反馈：在方块处显示庆祝粒子 + 音效
                if (actor.level() instanceof net.minecraft.server.level.ServerLevel level) {
                    double cx = pos.getX() + 0.5;
                    double cy = pos.getY() + 0.5;
                    double cz = pos.getZ() + 0.5;
                    level.sendParticles(net.minecraft.core.particles.ParticleTypes.HAPPY_VILLAGER,
                            cx, cy, cz, 24, 0.4, 0.5, 0.4, 0.0);
                    level.sendParticles(net.minecraft.core.particles.ParticleTypes.TOTEM_OF_UNDYING,
                            cx, cy + 0.3, cz, 18, 0.4, 0.5, 0.4, 0.15);
                    level.sendParticles(net.minecraft.core.particles.ParticleTypes.END_ROD,
                            cx, cy + 0.5, cz, 10, 0.3, 0.4, 0.3, 0.05);
                    level.playSound(null, pos, net.minecraft.sounds.SoundEvents.PLAYER_LEVELUP,
                            net.minecraft.sounds.SoundSource.BLOCKS, 0.8F, 1.2F);
                }
                // 小游戏任务系统：优先结算 Mood 小游戏任务，未命中再回退独立小游戏任务
                int tokenReward = io.wifi.starrailexpress.cca.SREPlayerMinigameTaskComponent
                        .getMinigameTokenReward(actor.level());
                boolean completedMoodMinigame = io.wifi.starrailexpress.cca.SREPlayerTaskComponent.KEY.get(actor)
                        .completeMinigameTask(actor, pos, tokenReward, questBe.getMinigameId());
                boolean completed = completedMoodMinigame;
                if (!completedMoodMinigame
                        && io.wifi.starrailexpress.cca.AreasWorldComponent.KEY.get(actor.level()).areasSettings.minigameQuestEnabled) {
                    completed = io.wifi.starrailexpress.cca.SREPlayerMinigameTaskComponent.KEY.get(actor)
                            .onMinigameBlockCompleted(actor, pos, tokenReward, questBe.getMinigameId());
                }
                // 任务点复用冷却只在「真正完成并结算成功」后开始。
                // 若在打开任务点时就进入冷却，玩家中途关闭小游戏界面（任务未完成）时
                // 任务点会被锁死，再也无法重新打开该界面，只能干等冷却结束。
                if (completed) {
                    io.wifi.starrailexpress.cca.SREPlayerMinigameTaskComponent.startBlockCooldownFor(actor, pos);
                }
            }
        });
    }

    /** 发送打开配置界面（服务端→客户端，只发纯数据） */
    public static void sendOpenConfig(ServerPlayer player, BlockPos pos, MinigameQuestBlockEntity entity) {
        CompoundTag data = new CompoundTag();
        data.putString("MinigameId", entity.getMinigameId());
        data.putInt("MarkerColor", entity.getMarkerColor());
        data.putBoolean("IsTaskMarker", entity.isTaskMarker());
        data.putBoolean("IsSabotageTrigger", entity.isSabotageTrigger());
        data.putInt("SabotageDuration", entity.getSabotageDuration());
        data.putInt("SabotageCooldown", entity.getSabotageCooldown());
        ServerPlayNetworking.send(player, new MinigameQuestPayload.OpenConfig(pos, data));
    }
}
