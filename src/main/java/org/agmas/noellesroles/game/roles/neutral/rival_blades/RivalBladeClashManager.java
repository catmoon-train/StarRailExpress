package org.agmas.noellesroles.game.roles.neutral.rival_blades;

import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.init.NRSounds;
import org.agmas.noellesroles.packet.RivalBladeClashInputC2SPacket;
import org.agmas.noellesroles.packet.RivalBladeClashStateS2CPacket;
import org.agmas.noellesroles.packet.RivalBladeCombatFxS2CPacket;
import org.agmas.noellesroles.role_data.neutral.RivalBladesRoleData;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 「对立双刀」拼刀 AB 角力管理器：
 * 双方在格挡瞬间或同时出刀交锋时锁定兵器进入角力，
 * 提示依次出现 A（左键）与 B（右键），按对推进角力条并可连击加速；
 * 结束时胜方斩退败方并造成高额虚拟伤害与僵直。
 */
public final class RivalBladeClashManager {
    private RivalBladeClashManager() {
    }

    public static final class ClashSession {
        public final UUID playerA;
        public final UUID playerB;
        public final long startGameTime;
        public final long endGameTime;
        /** -100..+100，正值偏向 A，负值偏向 B */
        public int gauge;
        public int expectedA;
        public int expectedB;
        public int streakA;
        public int streakB;
        public long lastInputTickA = -10L;
        public long lastInputTickB = -10L;
        /** 已经结算并摘出 ACTIVE，防止死亡回调重入导致重复结算。 */
        boolean resolved;

        ClashSession(UUID playerA, UUID playerB, long startGameTime, int initialGauge) {
            this.playerA = playerA;
            this.playerB = playerB;
            this.startGameTime = startGameTime;
            this.endGameTime = startGameTime + RivalBladesRules.CLASH_DURATION_TICKS;
            this.gauge = Mth.clamp(initialGauge, -85, 85);
            this.expectedA = ThreadLocalRandom.current().nextInt(2);
            this.expectedB = ThreadLocalRandom.current().nextInt(2);
        }

        boolean involves(UUID id) {
            return playerA.equals(id) || playerB.equals(id);
        }
    }

    private static final List<ClashSession> ACTIVE = new ArrayList<>();

    public static boolean isInClash(@Nullable UUID playerId) {
        if (playerId == null) {
            return false;
        }
        for (ClashSession s : ACTIVE) {
            if (s.involves(playerId)) {
                return true;
            }
        }
        return false;
    }

    public static boolean startClash(ServerPlayer a, ServerPlayer b, int initialGaugeFavorA) {
        if (a == null || b == null || a == b || a.serverLevel() != b.serverLevel()) {
            return false;
        }
        if (isInClash(a.getUUID()) || isInClash(b.getUUID())) {
            return false;
        }
        RivalBladesRoleData dataA = RoleData.getNullable(RivalBladesRoleData.class, a);
        RivalBladesRoleData dataB = RoleData.getNullable(RivalBladesRoleData.class, b);
        if (dataA == null || dataB == null) {
            return false;
        }
        long now = a.level().getGameTime();
        if (now < dataA.clashCooldownUntil || now < dataB.clashCooldownUntil) {
            return false;
        }

        // 必须在清空 parryUntil 之前记录「谁架住了这一刀」：下面立刻会把它清零。
        boolean aWasParrying = dataA.parryUntil > 0L;
        boolean bWasParrying = dataB.parryUntil > 0L;
        a.stopUsingItem();
        b.stopUsingItem();
        dataA.parryUntil = 0L;
        dataB.parryUntil = 0L;
        dataA.inClash = true;
        dataB.inClash = true;
        dataA.lastCombatGameTime = now;
        dataB.lastCombatGameTime = now;
        dataA.outOfCombatTicks = 0;
        dataB.outOfCombatTicks = 0;

        ClashSession session = new ClashSession(a.getUUID(), b.getUUID(), now, initialGaugeFavorA);
        ACTIVE.add(session);

        Vec3 mid = a.position().add(b.position()).scale(0.5).add(0.0, 1.0, 0.0);
        RivalBladeCombat.broadcastCombatFx(a.serverLevel(), a.getUUID(),
                RivalBladeCombatFxS2CPacket.FX_CLASH_SPARK, RivalBladesRules.COLOR_GOLD,
                mid, a.getLookAngle(), 0.75F);
        a.serverLevel().playSound(null, mid.x, mid.y, mid.z,
                NRSounds.KATANA_PARRY_1, SoundSource.PLAYERS, 1.3F, 1.0F);
        a.serverLevel().playSound(null, mid.x, mid.y, mid.z,
                SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.7F, 1.4F);
        // 只让「架住这一刀」的一方震屏。命中格挡时 a 是出刀方、b 是格挡方；
        // 双方同时挥刀对劈时没有格挡方，以初始角力倾向判断谁被压制。
        if (bWasParrying) {
            RivalBladeFx.parryTo(b, mid, 0.85F);
        } else if (aWasParrying) {
            RivalBladeFx.parryTo(a, mid, 0.85F);
        } else {
            RivalBladeFx.parryTo(initialGaugeFavorA <= 0 ? b : a, mid, 0.6F);
        }

        syncClashHud(a, b, session, now);
        RivalBladesRole.syncAll(a.serverLevel());
        return true;
    }

    public static void handleInput(ServerPlayer player, int input) {
        if (player == null || (input != RivalBladeClashInputC2SPacket.INPUT_A
                && input != RivalBladeClashInputC2SPacket.INPUT_B)) {
            return;
        }
        ClashSession session = findSession(player.getUUID());
        if (session == null) {
            return;
        }
        ServerLevel level = player.serverLevel();
        long now = level.getGameTime();
        boolean isA = session.playerA.equals(player.getUUID());
        long lastTick = isA ? session.lastInputTickA : session.lastInputTickB;
        if (now - lastTick < 2L) {
            return;
        }
        if (isA) {
            session.lastInputTickA = now;
        } else {
            session.lastInputTickB = now;
        }

        int expected = isA ? session.expectedA : session.expectedB;
        if (input == expected) {
            int streak = isA ? ++session.streakA : ++session.streakB;
            int delta = 11 + Math.min(streak, 4);
            session.gauge = Mth.clamp(session.gauge + (isA ? delta : -delta), -100, 100);
            int nextPrompt = ThreadLocalRandom.current().nextBoolean()
                    ? RivalBladeClashInputC2SPacket.INPUT_A : RivalBladeClashInputC2SPacket.INPUT_B;
            if (isA) {
                session.expectedA = nextPrompt;
            } else {
                session.expectedB = nextPrompt;
            }
            float pitch = 1.0F + Math.min(streak, 6) * 0.09F;
            level.playSound(null, player.getX(), player.getY() + 1.0, player.getZ(),
                    NRSounds.KATANA_PARRY_2, SoundSource.PLAYERS, 1.0F, pitch);
            ServerPlayer other = level.getServer().getPlayerList()
                    .getPlayer(isA ? session.playerB : session.playerA);
            if (other != null) {
                Vec3 mid = player.position().add(other.position()).scale(0.5).add(0.0, 1.05, 0.0);
                RivalBladeCombat.broadcastCombatFx(level, player.getUUID(),
                        RivalBladeCombatFxS2CPacket.FX_CLASH_SPARK,
                        isA ? RivalBladesRules.COLOR_CRIMSON : RivalBladesRules.COLOR_AZURE,
                        mid, player.getLookAngle(), 0.35F);
            }
        } else {
            if (isA) {
                session.streakA = 0;
                session.gauge = Mth.clamp(session.gauge - 4, -100, 100);
            } else {
                session.streakB = 0;
                session.gauge = Mth.clamp(session.gauge + 4, -100, 100);
            }
            level.playSound(null, player.getX(), player.getY() + 1.0, player.getZ(),
                    SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 0.7F, 0.65F);
        }

        ServerPlayer pA = level.getServer().getPlayerList().getPlayer(session.playerA);
        ServerPlayer pB = level.getServer().getPlayerList().getPlayer(session.playerB);
        if (Math.abs(session.gauge) >= 100) {
            finishAndRemove(level, session, pA, pB, now);
        } else if (pA != null && pB != null) {
            syncClashHud(pA, pB, session, now);
        }
    }

    public static void tick(ServerLevel level) {
        if (ACTIVE.isEmpty()) {
            return;
        }
        long now = level.getGameTime();
        // 结算过程会触发死亡回调（cancelForPlayer），可能在遍历中途修改 ACTIVE，
        // 因此始终基于快照遍历，并按对象身份移除，避免 CME 与重复结算。
        for (ClashSession session : List.copyOf(ACTIVE)) {
            if (!ACTIVE.contains(session)) {
                continue;
            }
            ServerPlayer pA = level.getServer().getPlayerList().getPlayer(session.playerA);
            ServerPlayer pB = level.getServer().getPlayerList().getPlayer(session.playerB);
            if (pA == null || pB == null || pA.serverLevel() != level || pB.serverLevel() != level
                    || !GameUtils.isPlayerAliveAndSurvival(pA) || !GameUtils.isPlayerAliveAndSurvival(pB)
                    || !RivalBladesRole.isDueling(pA) || !RivalBladesRole.isDueling(pB)) {
                session.resolved = true;
                ACTIVE.remove(session);
                cleanupDisconnectedSession(level, session, pA, pB);
                continue;
            }

            // 保持双方相距 ~1.7 格互相对峙并产生轻微碰撞火花
            Vec3 delta = pB.position().subtract(pA.position());
            Vec3 horiz = new Vec3(delta.x, 0.0, delta.z);
            double dist = horiz.length();
            if (dist > 0.05) {
                Vec3 dir = horiz.normalize();
                double targetPull = (dist - 1.7) * 0.25;
                if (Math.abs(targetPull) > 0.01 && dist < 8.0) {
                    pA.setDeltaMovement(dir.scale(targetPull));
                    pB.setDeltaMovement(dir.scale(-targetPull));
                    pA.connection.send(new ClientboundSetEntityMotionPacket(pA));
                    pB.connection.send(new ClientboundSetEntityMotionPacket(pB));
                }
            }
            pA.fallDistance = 0F;
            pB.fallDistance = 0F;

            if (now % 4L == 0L) {
                Vec3 mid = pA.position().add(pB.position()).scale(0.5).add(0.0, 1.0, 0.0);
                RivalBladeCombat.broadcastCombatFx(level, pA.getUUID(),
                        RivalBladeCombatFxS2CPacket.FX_CLASH_SPARK, RivalBladesRules.COLOR_GOLD,
                        mid, pA.getLookAngle(), 0.25F);
            }
            syncClashHud(pA, pB, session, now);

            if (now >= session.endGameTime) {
                finishAndRemove(level, session, pA, pB, now);
            }
        }
    }

    public static void cancelForPlayer(@Nullable ServerPlayer player) {
        if (player == null) {
            return;
        }
        for (ClashSession session : List.copyOf(ACTIVE)) {
            if (session.involves(player.getUUID())) {
                session.resolved = true;
                ACTIVE.remove(session);
                ServerLevel level = player.serverLevel();
                ServerPlayer pA = level.getServer().getPlayerList().getPlayer(session.playerA);
                ServerPlayer pB = level.getServer().getPlayerList().getPlayer(session.playerB);
                cleanupDisconnectedSession(level, session, pA, pB);
            }
        }
    }

    public static void clearAll() {
        ACTIVE.clear();
    }

    /**
     * 先标记结算并从 ACTIVE 中摘除，再执行结算逻辑。
     * 结算内的虚拟伤害会造成死亡，死亡回调会调用 {@link #cancelForPlayer}，
     * 若此时列表里仍有该会话，就会出现重入修改（ConcurrentModificationException / 重复结算）。
     */
    private static void finishAndRemove(
            ServerLevel level, ClashSession session,
            @Nullable ServerPlayer pA, @Nullable ServerPlayer pB, long now) {
        if (session.resolved) {
            return;
        }
        session.resolved = true;
        ACTIVE.remove(session);
        finishSession(level, session, pA, pB, now);
    }

    private static void finishSession(
            ServerLevel level, ClashSession session,
            @Nullable ServerPlayer pA, @Nullable ServerPlayer pB, long now) {
        cleanupFlags(pA, pB, now);
        if (pA == null || pB == null) {
            return;
        }
        Vec3 mid = pA.position().add(pB.position()).scale(0.5).add(0.0, 1.0, 0.0);
        if (Math.abs(session.gauge) < 8) {
            // 平局震开
            Vec3 away = pB.position().subtract(pA.position());
            Vec3 dir = new Vec3(away.x, 0.0, away.z);
            dir = dir.lengthSqr() > 1e-4 ? dir.normalize() : pA.getLookAngle().multiply(1, 0, 1).normalize();
            applyKnockback(pA, dir.scale(-0.9));
            applyKnockback(pB, dir.scale(0.9));
            RivalBladeCombat.broadcastCombatFx(level, pA.getUUID(),
                    RivalBladeCombatFxS2CPacket.FX_CLASH_FINISH, RivalBladesRules.COLOR_GOLD,
                    mid, dir, 0.9F);
            level.playSound(null, mid.x, mid.y, mid.z,
                    SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 1.2F, 1.1F);
            // 拼刀平局：双方同时被震开，因此两人各自震一下，旁观者不波及
            RivalBladeFx.parryTo(pA, mid, 0.95F);
            RivalBladeFx.parryTo(pB, mid, 0.95F);

            pA.displayClientMessage(Component.translatable("message.noellesroles.rival_blades.clash_tie")
                    .withStyle(ChatFormatting.YELLOW), true);
            pB.displayClientMessage(Component.translatable("message.noellesroles.rival_blades.clash_tie")
                    .withStyle(ChatFormatting.YELLOW), true);
        } else {
            boolean aWon = session.gauge > 0;
            ServerPlayer winner = aWon ? pA : pB;
            ServerPlayer loser = aWon ? pB : pA;
            Vec3 push = loser.position().subtract(winner.position());
            Vec3 dir = new Vec3(push.x, 0.0, push.z);
            dir = dir.lengthSqr() > 1e-4 ? dir.normalize() : winner.getLookAngle().multiply(1, 0, 1).normalize();

            applyKnockback(loser, dir.scale(1.35));
            applyKnockback(winner, dir.scale(-0.35));

            RivalBladesRoleData loserData = RoleData.getNullable(RivalBladesRoleData.class, loser);
            if (loserData != null) {
                int stagger = RivalBladesRules.scaledStaggerTicks(
                        RivalBladesRules.CLASH_STAGGER_TICKS, loserData.unlockedTier);
                loserData.staggerUntil = now + stagger;
                loserData.sync();
            }

            RivalBladesRoleData winnerData = RoleData.getNullable(RivalBladesRoleData.class, winner);
            int winColor = winnerData != null && winnerData.side == 1
                    ? RivalBladesRules.COLOR_AZURE : RivalBladesRules.COLOR_CRIMSON;
            RivalBladeCombat.broadcastCombatFx(level, winner.getUUID(),
                    RivalBladeCombatFxS2CPacket.FX_CLASH_FINISH, winColor, mid, dir, 1.3F);
            level.playSound(null, mid.x, mid.y, mid.z,
                    SoundEvents.WITHER_BREAK_BLOCK, SoundSource.PLAYERS, 1.0F, 1.3F);
            level.playSound(null, mid.x, mid.y, mid.z,
                    NRSounds.KATANA_PARRY_1, SoundSource.PLAYERS, 1.3F, 0.85F);
            // 拼刀结算：只有胜方享受这记「斩退宿敌」的强力震屏，败方是被弹开的一方
            RivalBladeFx.parryTo(winner, mid, 1.0F);

            winner.displayClientMessage(Component.translatable("message.noellesroles.rival_blades.clash_win")
                    .withStyle(ChatFormatting.GOLD), true);
            loser.displayClientMessage(Component.translatable("message.noellesroles.rival_blades.clash_lose")
                    .withStyle(ChatFormatting.RED), true);

            RivalBladeCombat.applyRivalVirtualDamage(loser, winner,
                    RivalBladesRules.CLASH_WIN_DAMAGE, RivalBladeCombat.DEATH_REASON_LONGBLADE);
        }
        RivalBladesRole.syncAll(level);
    }

    private static void cleanupDisconnectedSession(
            ServerLevel level, ClashSession session, @Nullable ServerPlayer pA, @Nullable ServerPlayer pB) {
        cleanupFlags(pA, pB, level.getGameTime());
        RivalBladesRole.syncAll(level);
    }

    private static void cleanupFlags(@Nullable ServerPlayer pA, @Nullable ServerPlayer pB, long now) {
        for (ServerPlayer sp : new ServerPlayer[]{pA, pB}) {
            if (sp == null) {
                continue;
            }
            RivalBladesRoleData d = RoleData.getNullable(RivalBladesRoleData.class, sp);
            if (d != null) {
                d.inClash = false;
                d.clashCooldownUntil = now + RivalBladesRules.CLASH_COOLDOWN_TICKS;
                d.sync();
            }
            ServerPlayNetworking.send(sp, new RivalBladeClashStateS2CPacket(
                    false, 0, 0, RivalBladesRules.CLASH_DURATION_TICKS, 0, 0, "", 0));
        }
    }

    private static void applyKnockback(ServerPlayer target, Vec3 horizPush) {
        target.setDeltaMovement(horizPush.x, 0.34D, horizPush.z);
        target.hurtMarked = true;
        target.connection.send(new ClientboundSetEntityMotionPacket(target));
    }

    private static void syncClashHud(ServerPlayer pA, ServerPlayer pB, ClashSession session, long now) {
        int remain = (int) Math.max(0L, session.endGameTime - now);
        RivalBladesRoleData dA = RoleData.getNullable(RivalBladesRoleData.class, pA);
        RivalBladesRoleData dB = RoleData.getNullable(RivalBladesRoleData.class, pB);
        int sideA = dA != null ? dA.side : 0;
        int sideB = dB != null ? dB.side : 1;
        ServerPlayNetworking.send(pA, new RivalBladeClashStateS2CPacket(
                true, session.gauge, remain, RivalBladesRules.CLASH_DURATION_TICKS,
                session.expectedA, session.streakA, pB.getName().getString(), sideA));
        ServerPlayNetworking.send(pB, new RivalBladeClashStateS2CPacket(
                true, -session.gauge, remain, RivalBladesRules.CLASH_DURATION_TICKS,
                session.expectedB, session.streakB, pA.getName().getString(), sideB));
    }

    @Nullable
    private static ClashSession findSession(UUID playerId) {
        for (ClashSession s : ACTIVE) {
            if (s.involves(playerId)) {
                return s;
            }
        }
        return null;
    }
}
