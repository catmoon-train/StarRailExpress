/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package org.agmas.noellesroles.role_data.neutral;

import io.wifi.starrailexpress.api.data.RoleDataContext;
import io.wifi.starrailexpress.api.impl.SimpleRoleData;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.event.OnGiveKillerBalance;
import io.wifi.starrailexpress.event.TargetingEvents;
import net.minecraft.core.HolderLookup.Provider;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;

import java.util.List;

public class EchoListenerRoleData extends SimpleRoleData {
    private static final EntityDataAccessor<Byte> SHARED_FLAGS = new EntityDataAccessor<>(0,
            EntityDataSerializers.BYTE);
    private static final byte GLOWING_FLAG = 0x40;
    private static final int INCOME_INTERVAL = 5 * 20;
    /** 声波射程（格） */
    private static final double SONIC_WAVE_RANGE = 24.0;
    /** 射线与受击盒判定的容差，与近战/准星拾取一致 */
    private static final double SONIC_WAVE_HITBOX_TOLERANCE = 0.25;
    private static final int RESPAWN_DELAY = 60 * 20;
    private int incomeTicks;
    /**
     * 复活时刻，基准是 {@link GameUtils#getTicksFromGameStart(ServerLevel)}（局内时钟）。
     * <p>
     * 该时钟在会议（时间冻结）/ 时停期间不递增，所以倒计时会被一起冻住；
     * 旧写法用每 tick 自减的 {@code respawnTicks--}，时钟冻结期间照样倒计时，
     * 于是循声者会在开会期间原地复活。-1 表示尚未排定。
     * </p>
     */
    private long respawnAtTick = -1L;

    static {
        OnGiveKillerBalance.EVENT.register((victim, killer,
                reason) -> SREGameWorldComponent.KEY.get(victim.level()).isRole(victim, ModRoles.ECHO_LISTENER)
                        ? -(GameConstants.getMoneyPerKill() / 2)
                        : 0);
    }

    public EchoListenerRoleData(RoleDataContext context) {
        super(context);
    }

    @Override
    public boolean shouldSyncWith(ServerPlayer player) {
        return this.player == player;
    }

    @Override
    public void serverTick() {
        if (!(player instanceof ServerPlayer listener))
            return;
        // 职业自检：本组件的所有被动特性（自动复活、被动收入、盲视、循声定位、恐惧蔓延）
        // 都只应在玩家仍是循声者时生效。职业被改变后若本实例仍被 tick（例如旧 RoleData 残留），
        // 这些特性会错误地作用在新职业玩家身上。
        if (!SREGameWorldComponent.KEY.get(listener.level()).isRole(listener, ModRoles.ECHO_LISTENER)) {
            return;
        }
        if (player.isCreative()) {
            return;
        }
        if (!player.hasEffect(ModEffects.BLIND_VISION) || player.level().getGameTime() % 40 == 0) {
            listener.addEffect(new MobEffectInstance(ModEffects.BLIND_VISION, 60, 0, false, false, false));
        }
        // The effect drives the existing sound-reactive blind-vision shader.

        if (!GameUtils.isPlayerAliveAndSurvival(listener)) {
            long now = GameUtils.getTicksFromGameStart(listener.level());
            // 未排定，或整局重开把局内时钟归零（残值落到了很远的将来）：重新排定
            if (respawnAtTick < 0L || respawnAtTick > now + RESPAWN_DELAY) {
                respawnAtTick = now + RESPAWN_DELAY;
            }
            // 会议（时间冻结）/ 时停期间 now 不递增，倒计时自然停住，
            // 不会在会上把循声者复活出来。
            if (now >= respawnAtTick) {
                GameUtils.revivePlayerToItsRoom(listener);
                respawnAtTick = -1L;
                listener.displayClientMessage(Component.translatable("message.noellesroles.echo_listener.respawned"),
                        true);
            }
            return;
        }
        respawnAtTick = -1L;

        if (++incomeTicks >= INCOME_INTERVAL) {
            incomeTicks = 0;
            SREPlayerShopComponent.KEY.get(listener).addToBalance(5);
        }

        if (listener.tickCount % 5 == 0) {
            revealNoisyPlayers(listener);
            spreadFear(listener);
        }
    }

    private void revealNoisyPlayers(ServerPlayer listener) {
        for (ServerPlayer target : listener.serverLevel().players()) {
            if (target == listener || !GameUtils.isPlayerAliveAndSurvival(target))
                continue;
            boolean noisy = target.getDeltaMovement().horizontalDistanceSqr() > 0.0025
                    || target.fallDistance > 0.1f || target.swinging;
            byte flags = target.getEntityData().get(SHARED_FLAGS);
            byte visibleFlags = noisy ? (byte) (flags | GLOWING_FLAG) : flags;
            listener.connection.send(new ClientboundSetEntityDataPacket(target.getId(),
                    List.of(new SynchedEntityData.DataValue<>(SHARED_FLAGS.id(), SHARED_FLAGS.serializer(),
                            visibleFlags))));
        }
    }

    private void spreadFear(ServerPlayer listener) {
        for (ServerPlayer target : listener.serverLevel().players()) {
            if (target == listener || !GameUtils.isPlayerAliveAndSurvival(target))
                continue;
            double distance = target.distanceTo(listener);
            if (distance > 16.0)
                continue;
            int amplifier = distance <= 5.0 ? 1 : 0;
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 15, amplifier, false, false, false));
            target.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 40, 0, false, false, false));
            SREPlayerMoodComponent.KEY.get(target).addMood(distance <= 5.0 ? -0.0004f : -0.0002f);
        }
    }

    public boolean useSonicWave(@Nullable ServerPlayer clientTarget) {
        if (!(player instanceof ServerPlayer listener) || !GameUtils.isPlayerAliveAndSurvival(listener))
            return false;
        if (!SREGameWorldComponent.KEY.get(listener.level()).isRole(listener, ModRoles.ECHO_LISTENER))
            return false;
        SREPlayerShopComponent shop = SREPlayerShopComponent.KEY.get(listener);
        if (shop.balance < 50) {
            listener.displayClientMessage(Component.translatable("message.noellesroles.echo_listener.no_money", 50),
                    true);
            return false;
        }
        ServerPlayer best = resolveAimedTarget(listener, clientTarget);
        if (best == null) {
            listener.displayClientMessage(Component.translatable("message.noellesroles.echo_listener.no_target"), true);
            return false;
        }
        shop.addToBalance(-50);
        int duration = 12 * 20;
        best.addEffect(new MobEffectInstance(MobEffects.GLOWING, duration, 0, false, false, true));
        best.addEffect(new MobEffectInstance(ModEffects.SKILL_BANED, duration, 0, false, false, true));
        best.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, duration, 1, false, false, true));
        ServerLevel level = listener.serverLevel();
        level.playSound(null, listener.blockPosition(), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 1.2f, 1.0f);
        return true;
    }

    /**
     * 解析声波瞄准的玩家：优先用客户端准星直接选中的目标（鼠标真正指着的人），
     * 拿不到时再沿玩家视线做一次射线判定兜底。
     *
     * <p>判定必须打「受击盒」：玩家瞄的是对方的身体（胸口/脚），不是对方的眼睛。
     * 旧实现拿「自己的视线」与「自己眼睛→对方眼睛」的夹角做 {@code dot >= 0.985} 判定，
     * 近距离下瞄准身体时这个夹角远大于阈值，于是明明准星在玩家身上却报「声波方向上没有玩家」。
     * 这里的做法与 {@code BioHumanSkills#aimed}、教父招募
     * （{@code GKeyRoleSkill#findRecruitTarget}）一致。</p>
     */
    private ServerPlayer resolveAimedTarget(ServerPlayer listener, @Nullable ServerPlayer clientTarget) {
        if (isSonicWaveCandidate(listener, clientTarget)) {
            return clientTarget;
        }
        ServerLevel level = listener.serverLevel();
        Vec3 start = listener.getEyePosition();
        Vec3 end = start.add(listener.getLookAngle().scale(SONIC_WAVE_RANGE));
        // 视线被实心方块挡住时，遮挡点之后的玩家不算被瞄准
        double limitSq = SONIC_WAVE_RANGE * SONIC_WAVE_RANGE;
        BlockHitResult blockHit = level.clip(
                new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, listener));
        if (blockHit.getType() == HitResult.Type.BLOCK) {
            limitSq = Math.min(limitSq, start.distanceToSqr(blockHit.getLocation()));
        }
        ServerPlayer best = null;
        double bestSq = limitSq;
        for (ServerPlayer target : level.players()) {
            if (!isSonicWaveCandidate(listener, target))
                continue;
            AABB box = target.getBoundingBox().inflate(SONIC_WAVE_HITBOX_TOLERANCE);
            double hitSq;
            if (box.contains(start)) {
                hitSq = 0.0;
            } else {
                var hit = box.clip(start, end);
                if (hit.isEmpty())
                    continue;
                hitSq = start.distanceToSqr(hit.get());
            }
            if (hitSq >= bestSq)
                continue;
            best = target;
            bestSq = hitSq;
        }
        return best;
    }

    /**
     * 声波可命中的候选：存活、非自己、在射程内，且未被技能目标门禁否决
     * （例如持有技能目标免疫效果的玩家不该被声波选中）。门禁只否决候选本身，
     * 不会吞掉射线后方的其它候选。
     */
    private static boolean isSonicWaveCandidate(ServerPlayer listener, @Nullable ServerPlayer target) {
        return target != null && target != listener
                && GameUtils.isPlayerAliveAndSurvival(target)
                && target.distanceToSqr(listener) <= SONIC_WAVE_RANGE * SONIC_WAVE_RANGE
                && TargetingEvents.ALLOW_SKILL_TARGET.invoker().allow(listener, target);
    }

    /** 不传输内容 */
    @Override
    public void writeToSyncNbt(CompoundTag tag, Provider registryLookup) {
    }

    /** 不传输内容 */
    @Override
    public void readFromSyncNbt(CompoundTag tag, Provider registryLookup) {
    }
}
