package org.agmas.noellesroles.game.roles.neutral.rival_blades.client;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.client.SREClient;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import io.wifi.starrailexpress.event.client.ClientGameplayEvents;
import io.wifi.starrailexpress.event.client.CommonInstinctEvents;
import io.wifi.starrailexpress.event.client.OnGameFinishedClient;
import io.wifi.starrailexpress.event.client.OnGameStartedClient;
import io.wifi.starrailexpress.event.client.RoleInstinctEvents;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.util.TrueFalseAndCustomResult;
import io.wifi.starrailexpress.util.TrueFalseResult;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.client.utils.InstinctManager;
import org.agmas.noellesroles.game.modes.rival_blades_tournament.RivalBladesTournamentGameMode;
import org.agmas.noellesroles.game.roles.neutral.rival_blades.RivalBladesRules;
import org.agmas.noellesroles.packet.RivalBladeClashStateS2CPacket;
import org.agmas.noellesroles.packet.RivalBladeCombatFxS2CPacket;
import org.agmas.noellesroles.packet.RivalBladesJiaoZhengGlowS2CPacket;
import org.agmas.noellesroles.packet.RivalBladesOpenFactionS2CPacket;
import org.agmas.noellesroles.packet.RivalBladesSyncS2CPacket;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role_data.neutral.RivalBladesRoleData;
import org.agmas.noellesroles.packet.RivalBladeFxS2CPacket;
import org.joml.Vector3f;

/**
 * 「对立双刀」客户端总控：网络同步、刀光特效、全程发光、本能透视控制与阵营抉择界面。
 */
public final class RivalBladesClient {
    private RivalBladesClient() {
    }

    private static boolean registered = false;

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;

        RivalBladesHud.register();
        RivalBladesMusic.register();
        RivalBladesFxClient.register();

        ClientPlayNetworking.registerGlobalReceiver(RivalBladeFxS2CPacket.ID,
                (payload, context) -> context.client().execute(() -> RivalBladesFxClient.apply(payload)));

        ClientTickEvents.END_CLIENT_TICK.register(RivalBladesFxClient::tick);

        // 演出层：黑幕、四字红字、屏幕边缘染色与决胜判词统一画在 HUD 之上
        HudRenderCallback.EVENT.register((graphics, deltaTick) ->
                RivalBladesFxClient.render(graphics, deltaTick.getGameTimeDeltaPartialTick(false)));

        // 开局 / 换局复位：清空缓存状态与残留的黑幕、胜负演出
        OnGameStartedClient.EVENT.register(() -> {
            RivalBladesClientState.clear();
            RivalBladesFxClient.reset();
        });

        // 对局结束复位：服务端会主动广播空同步包，这里再兜一层——
        // 万一同步包丢失或结算界面遮挡，也不会把战袍披风/拼刀 HUD 留在画面上。
        OnGameFinishedClient.EVENT.register(() -> {
            RivalBladesClientState.clear();
            RivalBladesFxClient.reset();
        });

        ClientPlayNetworking.registerGlobalReceiver(RivalBladesSyncS2CPacket.ID,
                (payload, context) -> context.client().execute(() -> RivalBladesClientState.applySync(payload)));

        ClientPlayNetworking.registerGlobalReceiver(RivalBladeClashStateS2CPacket.ID,
                (payload, context) -> context.client().execute(() -> RivalBladesClientState.applyClashState(payload)));

        ClientPlayNetworking.registerGlobalReceiver(RivalBladeCombatFxS2CPacket.ID,
                (payload, context) -> context.client().execute(() -> handleCombatFx(payload)));

        ClientPlayNetworking.registerGlobalReceiver(RivalBladesOpenFactionS2CPacket.ID,
                (payload, context) -> context.client().execute(() -> handleOpenFaction(payload)));

        // 「角争」发光仅由施法者本人客户端渲染
        ClientPlayNetworking.registerGlobalReceiver(RivalBladesJiaoZhengGlowS2CPacket.ID,
                (payload, context) -> context.client()
                        .execute(() -> RivalBladesClientState.applyJiaoZhengGlow(payload.durationTicks())));
        ClientTickEvents.END_CLIENT_TICK.register(client -> RivalBladesClientState.tickJiaoZhengGlow());

        // 本能覆盖：存活对决期间无法透视任何人；胜出后只有跟随杀手阵营才解锁本能。
        // 阵亡后本地 RoleData 仍停留在 DUELING，必须放行才能走通用的旁观者本能逻辑。
        ClientGameplayEvents.INSTINCT_OVERRIDE.register(player -> {
            if (SREClient.gameComponent == null || !SREClient.gameComponent.isRole(player, ModRoles.RIVAL_BLADES)) {
                return TrueFalseResult.PASS;
            }
            if (!GameUtils.isPlayerAliveAndSurvival(player)) {
                return TrueFalseResult.PASS;
            }
            if (RivalBladesClientState.isDueling(player.getUUID())) {
                return TrueFalseResult.FALSE;
            }
            RivalBladesRoleData data = RoleData.getNullable(RivalBladesRoleData.class, player);
            if (data != null) {
                if (data.phase == RivalBladesRoleData.Phase.DUELING
                        || data.chosenFaction != RivalBladesRoleData.ChosenFaction.KILLER) {
                    return TrueFalseResult.FALSE;
                }
                return TrueFalseResult.PASS;
            }
            // 本地 RoleData 尚未同步时退回同步包里的阵营字段，避免短暂误开本能
            var entry = RivalBladesClientState.getEntry(player.getUUID());
            if (entry != null && (entry.phaseOrdinal() == RivalBladesRoleData.Phase.DUELING.ordinal()
                    || entry.chosenFactionOrdinal() != RivalBladesRoleData.ChosenFaction.KILLER.ordinal())) {
                return TrueFalseResult.FALSE;
            }
            return TrueFalseResult.PASS;
        });

        // 双方在对决期间全程以赤红/苍蓝边框向所有存活玩家与旁观者高亮发光；
        // 锦标赛模式下：存活玩家仅能透视/高亮自己当前的目标（未同步完或候选时一律不高亮任何人）
        CommonInstinctEvents.ALIVE_COMMON_BEFORE_EVENT.register((self, target, instinctEnabled) -> {
            RivalBladesRoleData selfData = RoleData.getNullable(RivalBladesRoleData.class, self);
            boolean isTournamentMode = (selfData != null && selfData.tournament)
                    || (SREClient.gameComponent != null
                            && SREClient.gameComponent.getGameMode() instanceof RivalBladesTournamentGameMode);
            if (isTournamentMode) {
                if (target instanceof Player tp) {
                    if (selfData != null && !selfData.tournamentCandidate
                            && selfData.rivalUuid != null && tp.getUUID().equals(selfData.rivalUuid)) {
                        return TrueFalseAndCustomResult.custom(RivalBladesRules.COLOR_CRIMSON);
                    }
                    return TrueFalseAndCustomResult.disallow();
                }
                return TrueFalseAndCustomResult.pass();
            }
            if (target instanceof Player tp && RivalBladesClientState.isDueling(tp.getUUID())) {
                var e = RivalBladesClientState.getEntry(tp.getUUID());
                if (e != null) {
                    return TrueFalseAndCustomResult.custom(
                            e.side() == 1 ? RivalBladesRules.COLOR_AZURE : RivalBladesRules.COLOR_CRIMSON);
                }
            }
            return TrueFalseAndCustomResult.pass();
        });

        CommonInstinctEvents.ALIVE_COMMON_BEFORE_EVENT.register((self, target, instinctEnabled) -> {
            if (RivalBladesClientState.isJiaoZhengGlowActive() && target instanceof Player tp
                    && tp != self && tp.isAlive() && !tp.isSpectator()) {
                return TrueFalseAndCustomResult.custom(RivalBladesRules.COLOR_GOLD);
            }
            return TrueFalseAndCustomResult.pass();
        });

        CommonInstinctEvents.SPECTATOR_COMMON_EVENT.register((self, target, instinctEnabled) -> {
            if (target instanceof Player tp && RivalBladesClientState.isDueling(tp.getUUID())) {
                var e = RivalBladesClientState.getEntry(tp.getUUID());
                if (e != null) {
                    return TrueFalseAndCustomResult.custom(
                            e.side() == 1 ? RivalBladesRules.COLOR_AZURE : RivalBladesRules.COLOR_CRIMSON);
                }
            }
            return TrueFalseAndCustomResult.pass();
        });

        // 击败宿敌后的观察者透视：只有选择杀手阵营才拥有杀手直觉
        RoleInstinctEvents.OBSERVER_HIGHLIGHT_EVENT.register(ModRoles.RIVAL_BLADES_ID,
                (client, self, target, hasInstinct) -> {
                    if (!hasInstinct || SREClient.gameComponent == null) {
                        return TrueFalseAndCustomResult.pass();
                    }
                    RivalBladesRoleData data = RoleData.getNullable(RivalBladesRoleData.class, self);
                    if (data == null || data.phase == RivalBladesRoleData.Phase.DUELING) {
                        return TrueFalseAndCustomResult.disallow();
                    }
                    if (data.chosenFaction == RivalBladesRoleData.ChosenFaction.KILLER) {
                        SRERole selfRole = SREClient.gameComponent.getRole(self);
                        SRERole targetRole = target instanceof Player tp
                                ? SREClient.gameComponent.getRole(tp) : null;
                        return InstinctManager.getDefaultKillerAliveInstinct(self, target, selfRole, targetRole);
                    }
                    return TrueFalseAndCustomResult.disallow();
                });

        // 若胜者选择了杀手阵营，杀手方本能也能像队友一样透视到该玩家
        RoleInstinctEvents.TARGET_HIGHLIGHT_EVENT.register(ModRoles.RIVAL_BLADES_ID,
                (client, self, target, hasInstinct) -> {
                    if (!hasInstinct || SREClient.gameComponent == null || !(target instanceof Player tp)) {
                        return TrueFalseAndCustomResult.pass();
                    }
                    var entry = RivalBladesClientState.getEntry(tp.getUUID());
                    SRERole selfRole = SREClient.gameComponent.getRole(self);
                    if (entry != null
                            && entry.chosenFactionOrdinal() == RivalBladesRoleData.ChosenFaction.KILLER.ordinal()
                            && selfRole != null && selfRole.isKillerTeam()) {
                        return TrueFalseAndCustomResult.custom(TMMRoles.KILLER.color());
                    }
                    return TrueFalseAndCustomResult.pass();
                });
    }

    private static void handleOpenFaction(RivalBladesOpenFactionS2CPacket packet) {
        RivalBladesClientState.lastCivCount = packet.civilianCount();
        RivalBladesClientState.lastKillerCount = packet.killerCount();
        RivalBladesClientState.lastNeutralCount = packet.neutralCount();
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof RivalBladesFactionScreen screen) {
            screen.updateCounts(packet.civilianCount(), packet.killerCount(), packet.neutralCount());
        } else if (packet.openScreen()) {
            mc.setScreen(new RivalBladesFactionScreen(
                    packet.civilianCount(), packet.killerCount(), packet.neutralCount()));
        }
    }

    private static void handleCombatFx(RivalBladeCombatFxS2CPacket pkt) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        int move = switch (pkt.fxType()) {
            case RivalBladeCombatFxS2CPacket.FX_UP_SLASH -> RivalBladesClientState.MOVE_UP_SLASH;
            case RivalBladeCombatFxS2CPacket.FX_THRUST -> RivalBladesClientState.MOVE_THRUST;
            case RivalBladeCombatFxS2CPacket.FX_CLEAVE -> RivalBladesClientState.MOVE_CLEAVE;
            case RivalBladeCombatFxS2CPacket.FX_HEAVY -> RivalBladesClientState.MOVE_HEAVY;
            default -> RivalBladesClientState.MOVE_SWEEP;
        };
        if (pkt.fxType() <= RivalBladeCombatFxS2CPacket.FX_HEAVY) {
            RivalBladesClientState.startSwing(pkt.actorId(), move, 240L);
        }
        if (pkt.shakeIntensity() > 0.01F && mc.player != null) {
            double distSq = mc.player.position().distanceToSqr(pkt.ox(), pkt.oy(), pkt.oz());
            if (distSq <= 64.0D) {
                RivalBladesClientState.triggerShake(pkt.shakeIntensity(), 200L);
            }
        }

        Vec3 origin = new Vec3(pkt.ox(), pkt.oy(), pkt.oz());
        Vec3 dir = new Vec3(pkt.dx(), pkt.dy(), pkt.dz());
        if (dir.lengthSqr() < 1e-5) {
            dir = new Vec3(0.0, 0.0, 1.0);
        } else {
            dir = dir.normalize();
        }
        Vec3 right = dir.cross(new Vec3(0, 1, 0));
        if (right.lengthSqr() < 1e-5) {
            right = new Vec3(1, 0, 0);
        } else {
            right = right.normalize();
        }
        Vec3 up = right.cross(dir).normalize();

        float r = ((pkt.colorRgb() >> 16) & 0xFF) / 255.0F;
        float g = ((pkt.colorRgb() >> 8) & 0xFF) / 255.0F;
        float b = (pkt.colorRgb() & 0xFF) / 255.0F;
        DustParticleOptions mainDust = new DustParticleOptions(new Vector3f(r, g, b), 1.45F);
        DustParticleOptions whiteDust = new DustParticleOptions(new Vector3f(1.0F, 1.0F, 1.0F), 1.20F);

        spawnWind(mc, pkt.fxType(), origin, dir, right, up);
        switch (pkt.fxType()) {
            case RivalBladeCombatFxS2CPacket.FX_SWEEP, RivalBladeCombatFxS2CPacket.FX_UP_SLASH -> {
                double tilt = pkt.fxType() == RivalBladeCombatFxS2CPacket.FX_UP_SLASH ? 0.65D : 0.06D;
                spawnSlashArc(mc, origin, dir, right, up, 1.75D, tilt, 28, mainDust, whiteDust);
                mc.level.addParticle(ParticleTypes.SWEEP_ATTACK, origin.x, origin.y, origin.z, 0, 0, 0);
            }
            case RivalBladeCombatFxS2CPacket.FX_CLEAVE -> {
                spawnSlashArc(mc, origin, dir, right, up, 1.95D, 1.35D, 32, mainDust, whiteDust);
                mc.level.addParticle(ParticleTypes.SWEEP_ATTACK, origin.x, origin.y, origin.z, 0, 0, 0);
                mc.level.addParticle(ParticleTypes.CRIT, origin.x, origin.y, origin.z, 0, 0.12, 0);
            }
            case RivalBladeCombatFxS2CPacket.FX_HEAVY -> {
                spawnSlashArc(mc, origin, dir, right, up, 2.65D, 0.25D, 36, mainDust, whiteDust);
                spawnSlashArc(mc, origin, dir, right, up, 2.35D, -0.55D, 28, mainDust, whiteDust);
                mc.level.addParticle(ParticleTypes.SWEEP_ATTACK, origin.x, origin.y, origin.z, 0, 0, 0);
                mc.level.addParticle(ParticleTypes.SONIC_BOOM, origin.x, origin.y, origin.z, 0, 0, 0);
            }
            case RivalBladeCombatFxS2CPacket.FX_THRUST -> {
                for (int i = 0; i < 22; i++) {
                    Vec3 p = origin.add(dir.scale(i * 0.20D));
                    mc.level.addParticle(whiteDust, p.x, p.y, p.z, 0, 0, 0);
                    double ang = i * 0.75D;
                    Vec3 ring = p.add(right.scale(Math.cos(ang) * 0.28D)).add(up.scale(Math.sin(ang) * 0.28D));
                    mc.level.addParticle(mainDust, ring.x, ring.y, ring.z, 0, 0, 0);
                    if (i % 3 == 0) {
                        mc.level.addParticle(ParticleTypes.END_ROD, p.x, p.y, p.z,
                                dir.x * 0.08, dir.y * 0.08, dir.z * 0.08);
                    }
                }
            }
            case RivalBladeCombatFxS2CPacket.FX_DODGE -> {
                // 服务端批准的翻滚：记录方向与时长，供模型整周前滚与镜头表现使用。
                RivalBladesClientState.startRoll(pkt.actorId(), (float) dir.x, (float) dir.z);
                for (int i = 0; i < 20; i++) {
                    double ox = (mc.level.random.nextDouble() - 0.5D) * 0.75D;
                    double oy = mc.level.random.nextDouble() * 1.45D;
                    double oz = (mc.level.random.nextDouble() - 0.5D) * 0.75D;
                    mc.level.addParticle(i % 2 == 0 ? whiteDust : mainDust,
                            origin.x + ox, origin.y + oy, origin.z + oz,
                            -dir.x * 0.08, 0.02, -dir.z * 0.08);
                    if (i % 3 == 0) {
                        mc.level.addParticle(ParticleTypes.END_ROD,
                                origin.x + ox, origin.y + oy, origin.z + oz, 0, 0.03, 0);
                    }
                }
                mc.level.addParticle(ParticleTypes.CLOUD, origin.x, origin.y + 0.4, origin.z, 0, 0.04, 0);
            }
            case RivalBladeCombatFxS2CPacket.FX_PARRY -> {
                for (int i = 0; i < 14; i++) {
                    double ang = (Math.PI * 2.0 * i) / 14.0;
                    Vec3 p = origin.add(right.scale(Math.cos(ang) * 0.50)).add(up.scale(Math.sin(ang) * 0.50));
                    mc.level.addParticle(whiteDust, p.x, p.y, p.z, 0, 0, 0);
                    if (i % 2 == 0) {
                        mc.level.addParticle(ParticleTypes.ELECTRIC_SPARK, p.x, p.y, p.z, 0, 0, 0);
                    }
                }
                mc.level.addParticle(ParticleTypes.END_ROD, origin.x, origin.y, origin.z, 0, 0.02, 0);
            }
            case RivalBladeCombatFxS2CPacket.FX_CLASH_SPARK, RivalBladeCombatFxS2CPacket.FX_CLASH_FINISH -> {
                int count = pkt.fxType() == RivalBladeCombatFxS2CPacket.FX_CLASH_FINISH ? 36 : 14;
                for (int i = 0; i < count; i++) {
                    double vx = (mc.level.random.nextDouble() - 0.5D) * 0.50D;
                    double vy = mc.level.random.nextDouble() * 0.38D;
                    double vz = (mc.level.random.nextDouble() - 0.5D) * 0.50D;
                    mc.level.addParticle(ParticleTypes.ELECTRIC_SPARK, origin.x, origin.y, origin.z, vx, vy, vz);
                    mc.level.addParticle(i % 2 == 0 ? whiteDust : mainDust,
                            origin.x + vx, origin.y + vy * 0.5, origin.z + vz, 0, 0, 0);
                }
                if (pkt.fxType() == RivalBladeCombatFxS2CPacket.FX_CLASH_FINISH) {
                    mc.level.addParticle(ParticleTypes.END_ROD, origin.x, origin.y, origin.z, 0, 0.08, 0);
                    mc.level.addParticle(ParticleTypes.CRIT, origin.x, origin.y, origin.z, 0, 0.1, 0);
                }
            }
        }
    }

    /** 复用招式包，沿斩线卷起气流。突刺向前收束，重击和拼刀决胜向外扩散。 */
    private static void spawnWind(Minecraft mc, int fx, Vec3 origin, Vec3 dir, Vec3 right, Vec3 up) {
        boolean burst = fx == RivalBladeCombatFxS2CPacket.FX_HEAVY || fx == RivalBladeCombatFxS2CPacket.FX_CLASH_FINISH;
        boolean thrust = fx == RivalBladeCombatFxS2CPacket.FX_THRUST;
        if (!burst && fx > RivalBladeCombatFxS2CPacket.FX_CLEAVE) return;
        int count = burst ? 12 : 6;
        for (int i = 0; i < count; i++) {
            double t = i / (double) count;
            double angle = t * Math.PI * 2;
            Vec3 radial = right.scale(Math.cos(angle)).add(up.scale(Math.sin(angle)));
            Vec3 pos;
            Vec3 velocity;
            if (burst || thrust) {
                pos = origin.add(radial.scale(burst ? 0.72 : 0.32)).add(dir.scale(thrust ? t * 1.8 : 0));
                velocity = burst ? radial.scale(0.28).add(dir.scale(0.09)) : dir.scale(0.32).add(radial.scale(-0.04));
            } else {
                Vec3 axis = fx == RivalBladeCombatFxS2CPacket.FX_CLEAVE ? up.reverse()
                        : fx == RivalBladeCombatFxS2CPacket.FX_UP_SLASH ? right.add(up).normalize() : right;
                double offset = (t - 0.42) * 2.4;
                pos = origin.add(axis.scale(offset)).add(dir.scale(0.65 - offset * offset * 0.3));
                velocity = axis.scale(0.12).add(dir.scale(0.10 - offset * 0.05));
            }
            mc.level.addParticle(ParticleTypes.CLOUD, pos.x, pos.y, pos.z, velocity.x, velocity.y, velocity.z);
        }
    }

    private static void spawnSlashArc(
            Minecraft mc, Vec3 origin, Vec3 dir, Vec3 right, Vec3 up,
            double radius, double tiltAngle, int points,
            DustParticleOptions mainDust, DustParticleOptions whiteDust) {
        if (mc.level == null) {
            return;
        }
        for (int i = 0; i < points; i++) {
            double t = -1.25D + 2.50D * ((double) i / Math.max(1, points - 1));
            Vec3 arcRight = right.scale(Math.sin(t) * radius);
            Vec3 arcFwd = dir.scale(Math.cos(t) * radius * 0.74D);
            Vec3 tilted = arcRight.scale(Math.cos(tiltAngle)).add(up.scale(Math.sin(t) * radius * Math.sin(tiltAngle)));
            Vec3 outerPos = origin.add(arcFwd).add(tilted);
            Vec3 innerPos = origin.add(arcFwd.scale(0.84D)).add(tilted.scale(0.84D));
            mc.level.addParticle(whiteDust, outerPos.x, outerPos.y, outerPos.z, 0, 0, 0);
            mc.level.addParticle(mainDust, innerPos.x, innerPos.y, innerPos.z, 0, 0, 0);
            if (i % 5 == 0) {
                mc.level.addParticle(ParticleTypes.END_ROD, outerPos.x, outerPos.y, outerPos.z,
                        dir.x * 0.04, 0.02, dir.z * 0.04);
            }
        }
    }
}
