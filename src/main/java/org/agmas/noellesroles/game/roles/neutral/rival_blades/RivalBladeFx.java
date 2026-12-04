package org.agmas.noellesroles.game.roles.neutral.rival_blades;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.packet.RivalBladeFxS2CPacket;

import java.util.UUID;

/**
 * 「对立双刀」对决演出与战斗反馈的服务端广播入口。
 *
 * <p>服务端这里只负责「发哪一个事件、发给谁、强度多少」，屏幕震动、边缘红闪、红字、黑屏与粒子形状
 * 全部交给客户端 {@code RivalBladesFxClient} 自行生成（一次事件一个包），避免为每个观众重复发粒子包。</p>
 */
public final class RivalBladeFx {
    private RivalBladeFx() {
    }

    /** 命中反馈的广播半径：对决不设观战距离限制，64 格内所有玩家都能看到刀光与震屏。 */
    private static final double BROADCAST_RANGE_SQR = 64.0D * 64.0D;

    /** 开局演出运镜各段时长（tick），与 {@link RivalBladesRole} 发出的轨道保持一致。 */
    public static final int INTRO_DURATION_TICKS = 214;
    /** 「战」字出现时刻（tick），以双方分别运镜的第一帧为 0。 */
    public static final int INTRO_TEXT_FIRST_TICK = 110;
    /** 「斗」字出现时刻（tick）。 */
    public static final int INTRO_TEXT_SECOND_TICK = 130;
    /** 「开」字出现时刻（tick）。 */
    public static final int INTRO_TEXT_THIRD_TICK = 150;
    /** 「始」字出现时刻（tick）。 */
    public static final int INTRO_TEXT_FOURTH_TICK = 170;
    /** 震屏 + 变黑 + 回到玩家视角的时刻（tick）。 */
    public static final int INTRO_SHAKE_TICK = 190;

    /** 命中 / 受击反馈。{@code attacker} 与 {@code victim} 都必须是在场玩家。 */
    public static void hit(
            ServerPlayer attacker, ServerPlayer victim, float strength, boolean shieldBroken) {
        if (attacker == null || victim == null) {
            return;
        }
        ServerLevel level = attacker.serverLevel();
        RivalBladeFxS2CPacket hit = RivalBladeFxS2CPacket.at(
                RivalBladeFxS2CPacket.EVENT_HIT, attacker.getUUID(),
                victim.getX(), victim.getY() + 1.0D, victim.getZ(), strength);
        RivalBladeFxS2CPacket hurt = RivalBladeFxS2CPacket.at(
                shieldBroken ? RivalBladeFxS2CPacket.EVENT_SHIELD_BREAK : RivalBladeFxS2CPacket.EVENT_HURT,
                attacker.getUUID(),
                victim.getX(), victim.getY() + 1.0D, victim.getZ(), strength);
        Vec3 center = victim.position();
        for (ServerPlayer viewer : level.players()) {
            if (viewer.distanceToSqr(center) > BROADCAST_RANGE_SQR) {
                continue;
            }
            // 命中/受击是「打出的人」和「挨打的人」各自的主观反馈，其它观众不需要屏幕抖动。
            if (viewer.getUUID().equals(attacker.getUUID())) {
                ServerPlayNetworking.send(viewer, hit);
            } else if (viewer.getUUID().equals(victim.getUUID())) {
                ServerPlayNetworking.send(viewer, hurt);
            }
        }
    }

    /** 振刀（格挡 / 拼刀 / 拼刀结算）：全场近距离观众一起震屏 + 火花定格。 */
    public static void parry(ServerLevel level, Vec3 origin, UUID actorId, float strength) {
        if (level == null) {
            return;
        }
        RivalBladeFxS2CPacket packet = RivalBladeFxS2CPacket.at(
                RivalBladeFxS2CPacket.EVENT_PARRY, actorId == null ? ZERO_UUID : actorId,
                origin.x, origin.y, origin.z, strength);
        for (ServerPlayer viewer : level.players()) {
            if (viewer.distanceToSqr(origin) <= BROADCAST_RANGE_SQR) {
                ServerPlayNetworking.send(viewer, packet);
            }
        }
    }

    /** 开局演出的时间基准信号，方便客户端在暂停/卡顿时仍与运镜大致对齐。 */
    public static void introCue(ServerPlayer player, int startTick) {
        ServerPlayNetworking.send(player, new RivalBladeFxS2CPacket(
                RivalBladeFxS2CPacket.EVENT_INTRO_CUE, player.getUUID(),
                0.0D, 0.0D, 0.0D, 0.0D, 0.0D, 0.0D, startTick, INTRO_DURATION_TICKS));
    }

    /**
     * 决胜瞬间的全场定格演出：死者爆发死亡粒子、胜者放出礼花环与光柱。
     *
     * <p>粒子在这里用「一次调用发 N 颗」的批量接口，绝不逐颗循环发包。</p>
     */
    public static void victory(
            ServerLevel level, ServerPlayer winner, Vec3 loserPos, int winnerColor) {
        if (level == null || winner == null) {
            return;
        }
        // 死者的死亡粒子：先爆一口暗色烟，再向内坍缩一层灵魂粒子
        level.sendParticles(ParticleTypes.SOUL, loserPos.x, loserPos.y + 0.9D, loserPos.z,
                48, 0.45D, 0.9D, 0.45D, 0.045D);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, loserPos.x, loserPos.y + 0.8D, loserPos.z,
                28, 0.5D, 0.8D, 0.5D, 0.02D);
        level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, loserPos.x, loserPos.y + 0.9D, loserPos.z,
                32, 0.35D, 0.75D, 0.35D, 0.03D);

        // 胜者身边的礼花：彩色爆炸粒子 + 光柱
        Vec3 up = winner.position().add(0.0D, 2.0D, 0.0D);
        int steps = 18;
        for (int i = 0; i < steps; i++) {
            double angle = Math.PI * 2.0D * i / steps;
            double radius = 1.35D;
            level.sendParticles(ParticleTypes.FIREWORK,
                    up.x + Math.cos(angle) * radius, up.y + 0.15D, up.z + Math.sin(angle) * radius,
                    3, 0.1D, 0.25D, 0.1D, 0.06D);
            level.sendParticles(ParticleTypes.END_ROD,
                    up.x + Math.cos(angle) * radius * 0.6D, up.y + 0.9D,
                    up.z + Math.sin(angle) * radius * 0.6D,
                    1, 0.02D, 0.35D, 0.02D, 0.02D);
        }
        level.sendParticles(ParticleTypes.FLAME, winner.getX(), winner.getY() + 0.2D, winner.getZ(),
                36, 0.5D, 0.15D, 0.5D, 0.02D);
        level.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, winner.getX(), winner.getY() + 1.2D, winner.getZ(),
                40, 0.6D, 0.9D, 0.6D, 0.12D);

        // 全场（含远处观众）都能听到的胜利声光
        level.playSound(null, winner.getX(), winner.getY() + 1.0D, winner.getZ(),
                SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.MASTER, 1.6F, 0.85F);
        level.playSound(null, winner.getX(), winner.getY() + 1.0D, winner.getZ(),
                SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, SoundSource.MASTER, 1.2F, 1.0F);
        level.playSound(null, winner.getX(), winner.getY() + 1.0D, winner.getZ(),
                SoundEvents.WITHER_SPAWN, SoundSource.MASTER, 0.55F, 1.25F);

        // 定格：所有观众（含观战）都收到一次胜负事件，用于中央大字与最终黑场
        RivalBladeFxS2CPacket victory = new RivalBladeFxS2CPacket(
                RivalBladeFxS2CPacket.EVENT_VICTORY, winner.getUUID(),
                loserPos.x, loserPos.y + 1.0D, loserPos.z,
                winner.getX(), winner.getY() + 1.6D, winner.getZ(),
                1.0F, winnerColor);
        RivalBladeFxS2CPacket fireworks = RivalBladeFxS2CPacket.at(
                RivalBladeFxS2CPacket.EVENT_WINNER_FIREWORK, winner.getUUID(),
                winner.getX(), winner.getY() + 1.0D, winner.getZ(), 1.0F);
        for (ServerPlayer viewer : level.players()) {
            ServerPlayNetworking.send(viewer, victory);
            ServerPlayNetworking.send(viewer, fireworks);
        }
    }

    private static final UUID ZERO_UUID = new UUID(0L, 0L);
}
