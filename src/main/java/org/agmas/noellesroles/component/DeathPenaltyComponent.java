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

package org.agmas.noellesroles.component;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.util.SRENBTUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import pro.fazeclan.river.stupid_express.modifier.refugee.cca.RefugeeComponent;

import org.agmas.noellesroles.api.time.TimeRewindPlayback;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.game.penalty.SpectatorTeleportRules;
import org.agmas.noellesroles.role.ModRoles;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;

import java.util.UUID;

public class DeathPenaltyComponent implements RoleComponent, ServerTickingComponent, ClientTickingComponent {
    private final Player player;

    // 客户端+服务端
    public long penaltyExpiry = 0;

    // 仅服务端
    public UUID limitCameraUUID = null;
    public boolean morePenalty = true;
    /**
     * 整局死亡惩罚（仅服务端）：本局未参与游戏的玩家会被强制施加死亡惩罚，
     * 且不因复活、阴谋家/无我死亡、计时到期等任何情况解除，只在游戏结束或重新参与后清除。
     * <p>
     * 不写入同步 NBT；客户端通过同步下来的 {@code penaltyExpiry = -1} 判定为「无限期惩罚」。
     */
    public boolean stickyPenalty = false;

    /**
     * 亡命徒时刻临时旁观者专用死亡惩罚（仅服务端、不写入 NBT）。
     *
     * <p>阿蒙 / 轮盘恶魔 / 对立双刃 / 新宿决战 / 南方大蟑螂等职业在亡命徒时刻开启时会被直接切到旁观，
     * 未经过真正死亡流程。这里给它们叠加一条无法被常规路径解除的死亡惩罚：复活回房、计时到期、
     * 阴谋家 / 无我 / 无妄死亡、整局惩罚开关、{@link #init()} / {@link #clear()} 等均不能移除，
     * 只有亡命徒时刻结束时由 {@code LooseEndSpectatorRules} 显式调用
     * {@link #setLooseEndSpectatorPenalty(boolean)} 解除。</p>
     */
    public boolean looseEndSpectatorPenalty = false;

    /**
     * 仅服务端：整局死亡惩罚生效前，「常规死亡惩罚」的快照。
     *
     * <p>整局死亡惩罚是<b>叠加</b>在常规惩罚之上的，而不是替换它：
     * 旁观者（已死亡）本身带有一条死亡惩罚（镜头 / 位置 / 禁言限制），
     * 如果整局惩罚把这条限制清掉，玩家用指令切换「参与 / 不参与」就会把死亡惩罚直接解除掉。
     *
     * <p>解除整局惩罚时按这份快照还原，旁观者的死亡惩罚才能继续生效。
     */
    private boolean regularSnapshotValid = false;
    private long regularExpiry = 0;
    private Vec3 regularPos = null;
    private UUID regularCamera = null;
    private boolean regularChatHidden = false;
    private boolean regularMorePenalty = true;

    /**
     * 刷新「常规死亡惩罚」快照：记录当前限制与常规期限。
     *
     * <p>整局惩罚期间常规惩罚仍可能被更新（例如旁观者再次死亡时补发惩罚），
     * 快照必须跟着更新，否则解除整局惩罚会还原出一条过期的惩罚。
     *
     * @param regularExpiry 常规惩罚的期限（绝对 tick，负数表示无限）
     */
    private void refreshRegularSnapshot(long regularExpiry) {
        this.regularSnapshotValid = true;
        this.regularExpiry = regularExpiry;
        this.regularPos = this.limitPos;
        this.regularCamera = this.limitCameraUUID;
        this.regularChatHidden = this.chatHidden;
        this.regularMorePenalty = this.morePenalty;
    }

    // 客户端+服务端
    public Vec3 limitPos = null;

    // 客户端
    public boolean chatEnabled = true;
    public boolean spectatorTeleportBlocked;

    /** 服务端：由职业惩罚显式隐藏聊天栏，不依赖镜头/位置限制。 */
    private boolean chatHidden = false;

    public static ComponentKey<DeathPenaltyComponent> KEY = ModComponents.DEATH_PENALTY;

    public void clearAll() {
        this.init();
    }

    public void check() {
        // 亡命徒临时旁观惩罚：生效期间不接受任何自动解除条件，只在时刻结束时解除
        if (this.looseEndSpectatorPenalty) {
            if (isLooseEndMomentActive()) {
                // 实时锁死为无限期，任何其它逻辑改过期限也立即纠正回来
                this.penaltyExpiry = -1;
                this.morePenalty = true;
                return;
            }
            this.looseEndSpectatorPenalty = false;
            this.init();
            return;
        }
        // 整局死亡惩罚：不接受任何自动解除条件
        if (this.stickyPenalty) {
            return;
        }
        if (!this.hasPenalty()) {
            return;
        } else {
            if (GameUtils.isPlayerAliveAndSurvival(this.player)) {
                this.init();
                return;
            }
            if (this.penaltyExpiry < 0) {
                SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
                if (this.penaltyExpiry != -2) {
                    if (limitPos != null) {
                        return;
                    }
                    if (limitCameraUUID != null) {
                        Level level = this.player.level();
                        if (level instanceof ServerLevel serverLevel) {
                            Entity cameraEntity = serverLevel.getEntity(limitCameraUUID);
                            if (cameraEntity != null && cameraEntity.isAlive()
                                    && !(cameraEntity instanceof ServerPlayer)) {
                                return;
                            }
                            if (cameraEntity instanceof ServerPlayer cameraPlayer
                                    && GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(cameraPlayer)) {
                                return;
                            }
                        }
                    }
                }

                if (RefugeeComponent.KEY.get(player.level()).isAnyRevivals) {
                    // 亡命徒时刻卡住不处理death penalty。
                    return;
                }
                
                // boolean INSANE_alive = false;
                boolean CONSPIRATOR_alive = false;
                for (Player p : player.level().players()) {
                    if (GameUtils.isPlayerAliveAndSurvival(p)
                            && (gameWorldComponent.isRole(p, ModRoles.CONSPIRATOR)
                                    // 无我或无妄存活时，与阴谋家一样维持死亡惩罚
                                    || gameWorldComponent.isRole(p, ModRoles.ANATMAN)
                                    || gameWorldComponent.isRole(p, ModRoles.ASATYA))) {
                        CONSPIRATOR_alive = true;
                    }
                    if (CONSPIRATOR_alive) {
                        if (this.penaltyExpiry == -2) {
                            this.penaltyExpiry = -1;
                            this.limitCameraUUID = null;
                            this.limitPos = null;
                            // 无我 / 无妄 存活时不能说「由于阴谋家存活」，否则玩家会以为惩罚没生效
                            String limitMessageKey = GameUtils.spectatorsDeathPenaltyMessageKey(player);
                            player.sendSystemMessage(
                                    Component.translatable(limitMessageKey)
                                            .withStyle(ChatFormatting.RED));
                            player.displayClientMessage(
                                    Component.translatable(limitMessageKey)
                                            .withStyle(ChatFormatting.RED),
                                    true);
                            if (player.hasPermissions(2)) {
                                player.sendSystemMessage(
                                        Component.translatable("message.noellesroles.admin.free_cam_hint")
                                                .withStyle(ChatFormatting.YELLOW));
                            }
                            sync();
                        }
                        return;
                    }
                }
                player.displayClientMessage(
                        Component.translatable("message.noellesroles.penalty.unlimit").withStyle(ChatFormatting.GREEN),
                        true);
                player.sendSystemMessage(
                        Component.translatable("message.noellesroles.penalty.unlimit").withStyle(ChatFormatting.GREEN));
                this.init();
                return;
            } else {
                if (SRE.getTicksFromGameStart() >= this.penaltyExpiry) {
                    player.displayClientMessage(Component.translatable("message.noellesroles.penalty.unlimit")
                            .withStyle(ChatFormatting.GREEN), true);
                    player.sendSystemMessage(Component.translatable("message.noellesroles.penalty.unlimit")
                            .withStyle(ChatFormatting.GREEN));
                    this.init();
                    return;
                }
            }
        }
    }

    public DeathPenaltyComponent(Player player) {
        this.player = player;
    }

    @Override
    public Player getPlayer() {
        return player;
    }

    /**
     * 开始死亡惩罚限制，并且有玩家视角限制。设置durationticks为负数可以让玩家一直受限（需要手动取消）。
     * </p>
     * 仅服务端有效。
     */
    public void setPenaltyWithPositionLimit(long durationTicks, Vec3 pos, boolean morePenalty) {
        if (!(player instanceof ServerPlayer sp)) {
            return;
        }
        if (this.looseEndSpectatorPenalty) {
            // 亡命徒临时旁观惩罚不可被任何其它惩罚覆写
            this.penaltyExpiry = -1;
            this.morePenalty = true;
            sync();
            return;
        }
        long expiry = durationTicks < 0 ? -1 : SRE.getTicksFromGameStart() + durationTicks;
        if (pos != null) {
            this.limitPos = pos;
            sp.teleportTo(pos.x, pos.y, pos.z);
        }
        this.limitCameraUUID = null;
        this.morePenalty = morePenalty;
        if (this.stickyPenalty) {
            // 整局惩罚期间：常规惩罚的限制照旧生效，期限由整局惩罚接管为无限；
            // 常规期限记进快照，解除整局惩罚时还原。
            this.penaltyExpiry = -1;
            refreshRegularSnapshot(expiry);
        } else {
            this.penaltyExpiry = expiry;
        }
        sync();
    }

    public void sync() {
        if (player instanceof ServerPlayer sp) spectatorTeleportBlocked = SpectatorTeleportRules.blocked(sp);
        ModComponents.DEATH_PENALTY.sync(player);
    }

    /**
     * 开始死亡惩罚限制，并且有玩家视角限制。设置durationticks为负数可以让玩家被限制到被观察对象死亡。
     * </p>
     * 仅服务端有效。
     */
    public void setPenaltyWithCameraLimit(long durationTicks, Entity cameraEntity, boolean morePenalty) {
        if (!(player instanceof ServerPlayer sp)) {
            return;
        }
        if (this.looseEndSpectatorPenalty) {
            // 亡命徒临时旁观惩罚不可被任何其它惩罚覆写
            this.penaltyExpiry = -1;
            this.morePenalty = true;
            sync();
            return;
        }
        long expiry = durationTicks < 0 ? -1 : SRE.getTicksFromGameStart() + durationTicks;
        if (cameraEntity != null) {
            this.limitCameraUUID = cameraEntity.getUUID();
            sp.setCamera(cameraEntity);
        }
        this.limitPos = null;
        this.morePenalty = morePenalty;
        if (this.stickyPenalty) {
            // 同上：整局惩罚只接管期限，不吃掉镜头限制。
            this.penaltyExpiry = -1;
            refreshRegularSnapshot(expiry);
        } else {
            this.penaltyExpiry = expiry;
        }
        sync();
    }

    public void setPenalty(long durationTicks, boolean morePenalty) {
        if (this.looseEndSpectatorPenalty) {
            // 亡命徒临时旁观惩罚不可被任何其它惩罚覆写
            this.penaltyExpiry = -1;
            this.morePenalty = true;
            sync();
            return;
        }
        this.morePenalty = morePenalty;
        long expiry = durationTicks < 0 ? -1 : SRE.getTicksFromGameStart() + durationTicks;
        if (this.stickyPenalty) {
            // 同上：整局惩罚只接管期限。
            this.penaltyExpiry = -1;
            refreshRegularSnapshot(expiry);
        } else {
            this.penaltyExpiry = expiry;
        }
        sync();
    }

    /**
     * 设置 / 取消「亡命徒时刻临时旁观死亡惩罚」。
     *
     * <p>开启后惩罚为无限期（{@code penaltyExpiry = -1}），且不会被复活、计时到期、
     * 阴谋家 / 无我 / 无妄死亡、整局死亡惩罚、{@link #init()} / {@link #clear()} 等
     * 任何常规路径解除；只有本方法显式传入 {@code false} 才会回到正常逻辑。</p>
     *
     * <p>仅服务端有效。</p>
     *
     * @param active true = 施加临时旁观死亡惩罚，false = 亡命徒时刻结束时解除
     */
    public void setLooseEndSpectatorPenalty(boolean active) {
        if (player.level().isClientSide) {
            return;
        }
        if (active) {
            this.looseEndSpectatorPenalty = true;
            this.penaltyExpiry = -1;
            this.morePenalty = true;
            this.chatEnabled = true;
            sync();
        } else {
            if (!this.looseEndSpectatorPenalty) {
                return;
            }
            this.looseEndSpectatorPenalty = false;
            this.init();
        }
    }

    /** 当前是否处于亡命徒时刻临时旁观死亡惩罚中。 */
    public boolean hasLooseEndSpectatorPenalty() {
        return this.looseEndSpectatorPenalty;
    }

    /**
     * 设置 / 取消「整局死亡惩罚」。
     * <p>
     * 开启后惩罚不限时（客户端收到 {@code penaltyExpiry = -1}），且不会被复活、计时到期、
     * 阴谋家/无我死亡等任何常规条件解除；只有本方法显式传入 {@code false} 才恢复常规逻辑。
     * 仅服务端有效。
     *
     * @param sticky true = 施加整局惩罚，false = 解除并回到正常状态
     */
    public void setStickyPenalty(boolean sticky) {
        if (player.level().isClientSide) {
            return;
        }
        if (this.looseEndSpectatorPenalty) {
            // 亡命徒临时旁观惩罚生效期间不接受整局惩罚的覆盖 / 清除
            return;
        }
        if (sticky) {
            if (this.stickyPenalty) {
                return;
            }
            this.stickyPenalty = true;
            this.penaltyExpiry = -1;
            this.morePenalty = true;
            this.limitPos = null;
            this.limitCameraUUID = null;
            this.chatEnabled = true;
            sync();
        } else {
            if (!this.stickyPenalty) {
                return;
            }
            this.stickyPenalty = false;
            this.init();
        }
    }

    /**
     * 设置 / 取消「整局死亡惩罚」，但<b>保留玩家原有的常规死亡惩罚</b>。
     *
     * <p>与 {@link #setStickyPenalty(boolean)} 的区别：整局惩罚是叠加在常规惩罚之上的，
     * 施加时不清空镜头 / 位置 / 禁言限制，解除时按快照把常规惩罚还原回来，而不是直接清空。
     *
     * <p>「未参与本局游戏」用的就是这一套：旁观者（已死亡）本来带着一条死亡惩罚，
     * 如果整局惩罚把限制清掉，玩家用 {@code /tmm:participate} 切换参与 / 不参与状态时，
     * 死亡惩罚就会被「结束」——这不符合预期，所以这里必须保留并还原。
     *
     * <p>仅服务端有效。
     *
     * @param sticky true = 施加整局惩罚，false = 解除并还原常规惩罚
     */
    public void setStickyPenaltyKeepingRegular(boolean sticky) {
        if (player.level().isClientSide) {
            return;
        }
        if (this.looseEndSpectatorPenalty) {
            // 亡命徒临时旁观惩罚生效期间不接受整局惩罚的覆盖 / 清除
            return;
        }
        if (sticky) {
            if (this.stickyPenalty) {
                return;
            }
            // 快照常规惩罚：解除整局惩罚时按它还原。
            refreshRegularSnapshot(this.penaltyExpiry);
            this.stickyPenalty = true;
            this.penaltyExpiry = -1;
            this.morePenalty = true;
            // 刻意不清空 limitPos / limitCameraUUID / chatHidden：
            // 旁观者的死亡惩罚限制要继续生效，不能因为切换参与状态被抹掉。
            sync();
            return;
        }
        if (!this.stickyPenalty) {
            return;
        }
        this.stickyPenalty = false;
        if (!this.regularSnapshotValid) {
            // 没有快照（例如整局惩罚是别处施加的）：退回旧行为，直接清空。
            this.init();
            return;
        }
        this.regularSnapshotValid = false;
        this.penaltyExpiry = this.regularExpiry;
        this.limitPos = this.regularPos;
        this.limitCameraUUID = this.regularCamera;
        this.chatHidden = this.regularChatHidden;
        this.morePenalty = this.regularMorePenalty;
        // 还原后没有镜头限制时，把镜头还回自己，避免停在别人的视角上。
        if (this.limitCameraUUID == null && player instanceof ServerPlayer sp) {
            sp.setCamera(sp);
        }
        sync();
    }

    /**
     * 职业惩罚专用：隐藏 / 恢复聊天栏，不改变镜头与位置限制。仅服务端有效。
     *
     * <p>客户端的 {@link #chatEnabled} 由同步 NBT 计算，这里只维护服务端意图。
     */
    public void setChatHidden(boolean hidden) {
        if (player.level().isClientSide) return;
        if (this.chatHidden == hidden) return;
        this.chatHidden = hidden;
        sync();
    }

    /** 亡命徒时刻是否仍在进行： RefugeeComponent 按维度各一份，必须全服判定。 */
    private boolean isLooseEndMomentActive() {
        if (!(this.player instanceof ServerPlayer sp)) {
            return RefugeeComponent.KEY.get(this.player.level()).isAnyRevivals;
        }
        var server = sp.getServer();
        if (server == null) {
            return RefugeeComponent.KEY.get(sp.level()).isAnyRevivals;
        }
        for (ServerLevel level : server.getAllLevels()) {
            if (RefugeeComponent.KEY.get(level).isAnyRevivals) {
                return true;
            }
        }
        return false;
    }

    public boolean hasStrictPenalty() {
        if (isRewinding())
            return true;
        if (this.looseEndSpectatorPenalty)
            return true;
        return this.hasPenalty() && (!chatEnabled || (this.limitCameraUUID != null || this.limitPos != null));
    }

    public boolean isRewinding() {

        if (player.hasEffect(ModEffects.TIME_REWIND_DAZE)) {
            return true;
        }
        if (player.hasEffect(ModEffects.TIME_REWIND_MARK)) {
            return true;
        }
        if (!player.level().isClientSide)
            if (TimeRewindPlayback.isActive(player.getUUID())) {
                return true;
            }
        return false;
    }

    public boolean hasPenalty() {
        // 亡命徒临时旁观死亡惩罚：始终视为有惩罚，只在时刻结束时解除
        if (this.looseEndSpectatorPenalty)
            return true;
        // 整局死亡惩罚：始终视为有惩罚，且不参与计时到期转换
        if (this.stickyPenalty)
            return true;
        if (isRewinding())
            return true;
        if (this.penaltyExpiry == 0)
            return false;
        if (this.penaltyExpiry < 0) {
            return true;
        }
        if (SRE.getTicksFromGameStart() >= this.penaltyExpiry && morePenalty) {
            this.penaltyExpiry = -2;
        }
        return true;
    }

    @Override
    public void init() {
        // 亡命徒临时旁观死亡惩罚不可被任何常规清除路径解除，只在时刻结束后显式解除
        if (this.looseEndSpectatorPenalty) {
            return;
        }
        // 整局死亡惩罚不能被任何常规清除路径解除（复活回房、游戏重置等）
        if (this.stickyPenalty) {
            return;
        }
        // 惩罚被清空，快照同时作废：否则之后解除整局惩罚会还原出一条早就该消失的旧惩罚。
        this.regularSnapshotValid = false;
        this.penaltyExpiry = 0;
        if (!player.level().isClientSide) {
            if (limitCameraUUID != null) {
                if (player instanceof ServerPlayer sp) {
                    sp.setCamera(sp);
                }
            }
        }
        this.limitPos = null;
        this.limitCameraUUID = null;
        this.chatHidden = false;
        if (this.player.hasEffect(ModEffects.MOVE_BANED)) {
            int duration = this.player.getEffect(ModEffects.MOVE_BANED).getDuration();
            if (duration >= 60 * 20 || duration == -1) {
                this.player.removeEffect(ModEffects.MOVE_BANED);
            }
        }
        if (this.player.hasEffect(ModEffects.USED_BANED)) {
            int duration = this.player.getEffect(ModEffects.USED_BANED).getDuration();
            if (duration >= 60 * 20 || duration == -1) {
                this.player.removeEffect(ModEffects.USED_BANED);
            }
        }
        sync();
    }

    @Override
    public void clear() {
        this.init();
    }

    @Override
    public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.penaltyExpiry = tag.getLong("penaltyExpiry");
        this.spectatorTeleportBlocked = tag.getBoolean("spectatorTeleportBlocked");
        if (tag.contains("chatEnabled")) {
            this.chatEnabled = tag.getBoolean("chatEnabled");
        } else {
            this.chatEnabled = true;
        }
        if (tag.contains("pos", CompoundTag.TAG_COMPOUND)) {
            this.limitPos = SRENBTUtils.tagToVec3(tag.getCompound("pos"));
        } else {
            this.limitPos = null;
        }
    }

    @Override
    public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putLong("penaltyExpiry", this.penaltyExpiry);
        if (spectatorTeleportBlocked) tag.putBoolean("spectatorTeleportBlocked", true);
        if (this.chatHidden || this.looseEndSpectatorPenalty || this.limitCameraUUID != null || this.limitPos != null) {
            tag.putBoolean("chatEnabled", false);
        }
        if (limitPos != null) {
            tag.put("pos", SRENBTUtils.vec3ToTag(limitPos));
        }
    }

    @Override
    public void serverTick() {
        // 复活队列、搭档或尸体变化不一定会触发死亡惩罚同步。错峰刷新，仅在变化时发包。
        if (player instanceof ServerPlayer sp && (sp.isSpectator() || spectatorTeleportBlocked)
                && (sp.tickCount + sp.getId()) % 10 == 0) {
            boolean blocked = SpectatorTeleportRules.blocked(sp);
            if (blocked != spectatorTeleportBlocked) {
                spectatorTeleportBlocked = blocked;
                KEY.sync(sp);
            }
        }
        if (isRewinding())
            return;

        if (!SREGameWorldComponent.KEY.get(this.player.level()).isRunning()) {
            // 游戏结束：整局 / 亡命徒临时旁观死亡惩罚也随之结束（本局限定，不跨局残留）
            if (this.looseEndSpectatorPenalty) {
                this.looseEndSpectatorPenalty = false;
            }
            if (this.stickyPenalty) {
                this.stickyPenalty = false;
                this.init();
                return;
            }
            if (this.hasPenalty()) {
                this.clear();
            }
            return;
        }
        this.check();
        if (player != null) {
            if (player instanceof ServerPlayer sp) {
                if (limitCameraUUID != null) {
                    Entity currentCamera = sp.getCamera();
                    if (currentCamera == null || !currentCamera.getUUID().equals(limitCameraUUID)) {
                        var target = sp.serverLevel().getEntity(limitCameraUUID);
                        boolean flag = target != null && target.isAlive();
                        // ()
                        if (target instanceof ServerPlayer cp && !GameUtils.isPlayerAliveAndSurvival(cp)) {
                            flag = false;
                        }
                        if (flag) {
                            sp.setCamera(target);
                        } else {
                            sp.setCamera(sp);
                        }
                    }
                }
                if (limitPos != null) {
                    if (player.level().getGameTime() % 20 == 0) {
                        if (player.distanceToSqr(limitPos) >= 2) {
                            player.teleportTo(limitPos.x, limitPos.y, limitPos.z);
                        }
                    }
                }
                if (limitPos != null || limitCameraUUID != null) {
                    if (!player.hasEffect(ModEffects.MOVE_BANED) || player.level().getGameTime() % 30 == 0) {
                        player.addEffect(new MobEffectInstance(
                                ModEffects.MOVE_BANED,
                                (int) (40), // 持续时间（tick）
                                0, // 等级（0 = 速度 I）
                                false, // ambient（环境效果，如信标）
                                true, // showParticles（显示粒子）
                                false // showIcon（显示图标）
                        ));
                        player.addEffect(new MobEffectInstance(
                                ModEffects.USED_BANED,
                                (int) (40), // 持续时间（tick）
                                0, // 等级（0 = 速度 I）
                                false, // ambient（环境效果，如信标）
                                true, // showParticles（显示粒子）
                                false // showIcon（显示图标）
                        ));
                    }

                }
            }
        }
    }

    @Override
    public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }

    @Override
    public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }

    @Override
    public void clientTick() {
        if (isRewinding())
            return;
        if (limitPos != null && limitCameraUUID == null) {
            if (player.distanceToSqr(limitPos) >= 1) {
                player.setPos(limitPos);
            }
        }
    }

    public static boolean hasStrictPenalty(Player p) {
        return KEY.get(p).hasStrictPenalty();
    }

    public static boolean hasPenalty(Player p) {
        return KEY.get(p).hasPenalty();
    }
}
