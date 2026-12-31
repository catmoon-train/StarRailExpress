package io.wifi.starrailexpress.game.modes.funny.nianshou;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.network.PacketTracker;
import io.wifi.starrailexpress.network.packet.CustomParticleS2CPayload;
import io.wifi.starrailexpress.util.ParticleFx;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

import java.util.List;

import static io.wifi.starrailexpress.game.modes.funny.nianshou.NianShouRules.*;

/** 每只年兽独立维护动作。世界特效广播整段动作；发射、命中和受击分别只发给本人。 */
public final class NianCombatFx {
    /** 仅传表现类型，不让客户端依赖技能表或枚举顺序。 */
    public enum Impact {
        GENERIC(0), CLAW(1), SHOT(2);

        final int code;

        Impact(int code) { this.code = code; }

        static Impact of(Skill skill) {
            return switch (skill) {
                case CLAW -> CLAW;
                case SHOT -> SHOT;
                default -> GENERIC;
            };
        }

        public static Impact decode(float code) {
            if (code == CLAW.code) return CLAW;
            if (code == SHOT.code) return SHOT;
            return code == GENERIC.code ? GENERIC : null;
        }

        public boolean accepts(boolean beast, boolean incoming) {
            return switch (this) {
                case CLAW -> beast != incoming;
                case SHOT -> beast == incoming;
                case GENERIC -> !incoming;
            };
        }
    }

    private boolean left, dashConfirmed;
    private long chargeStart;
    private Vec3 previewOrigin;
    private int previewSteps;

    public static ResourceLocation id(String action) {
        return SRE.id("nianshou/" + action);
    }

    String nextClaw() {
        String action = left ? "claw_left" : "claw";
        left = !left;
        return action;
    }

    static void play(ServerPlayer beast, String action, Vec3 heading) {
        ParticleFx.sendCustom(beast.serverLevel(), id(action), beast.position(), 0, (float) heading.x, (float) heading.z, beast.getId());
    }

    void beginCharge(long now) {
        chargeStart = now;
        previewOrigin = null;
        dashConfirmed = false;
    }

    // 中途开关门或年兽被移动时只修正预警，不重播整个蓄力过程。
    void preview(ServerPlayer beast, Vec3 heading, long now, int steps) {
        Vec3 origin = beast.position();
        if (previewOrigin != null && steps == previewSteps && previewOrigin.distanceToSqr(origin) < .001) return;
        previewOrigin = origin;
        previewSteps = steps;
        ParticleFx.sendCustom(beast.serverLevel(), id("charge"), origin, WINDUP - (int) (now - chargeStart),
                (float) heading.x, (float) heading.z, beast.getId(), steps);
    }

    // 第一次成功位移才切换到随实体的余烬；之后的位置由原版实体同步提供。
    void moved(ServerPlayer beast, Vec3 heading) {
        if (previewOrigin == null) return;
        previewOrigin = null;
        ParticleFx.sendCustom(beast.serverLevel(), id("dash"), beast.position(), DASH,
                (float) heading.x, (float) heading.z, beast.getId());
    }

    static void stop(ServerPlayer beast) {
        ParticleFx.sendCustom(beast.serverLevel(), id("stop"), beast.position(), 0, beast.getId());
    }

    static void bash(ServerPlayer hunter) {
        ParticleFx.sendCustom(hunter.serverLevel(), id("bash"), hunter.position(), 0, hunter.getId());
    }

    /** 轻击只影响受击姿势的幅度，绝不发送取消动作指令。 */
    static void reaction(ServerPlayer beast, Skill incoming) {
        ParticleFx.sendCustom(beast.serverLevel(), id("reaction"), beast.position(), 0,
                beast.getId(), incoming == Skill.BASH ? .35f : 1f);
    }

    /** 不生成原版火箭或爆炸实体，避免命中特效再次造成范围伤害。 */
    static void firework(ServerLevel level, Vec3 at) {
        ParticleFx.sendCustom(level, id("firework"), at);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.FIREWORK_ROCKET_BLAST, SoundSource.PLAYERS, .85f, 1.02f);
    }

    boolean claimFeedback(Skill skill, boolean hit) {
        if (!hit) return false;
        if (skill != Skill.CHARGE) return true;
        if (dashConfirmed) return false;
        dashConfirmed = true;
        return true;
    }

    /** 仅实际扣弹后调用，打空也后坐，不代表命中。 */
    static void fired(ServerPlayer hunter) {
        personal(hunter, "fired", hunter.position(), hunter.getId());
    }

    /** 同一挥只给攻击者一次确认，沿用最近的实际接触点。 */
    static void confirm(ServerPlayer attacker, Vec3 contact, Skill skill) {
        personal(attacker, "hit", contact, attacker.getId(), Impact.of(skill).code);
    }

    /** 每个实际掉血的目标各收一次；只给来向，不同步隐藏攻击者的位置或距离。 */
    static void hurt(ServerPlayer source, ServerPlayer victim, Skill skill) {
        Impact impact = Impact.of(skill);
        if (impact == Impact.GENERIC || source == victim) return;
        Vec3 direction = incoming(source.position(), victim.position(), source.getYRot());
        personal(victim, "hurt", direction, victim.getId(), impact.code);
    }

    static Vec3 incoming(Vec3 source, Vec3 victim, float sourceYaw) {
        Vec3 offset = source.subtract(victim).multiply(1, 0, 1);
        return offset.lengthSqr() < 1e-8 ? Vec3.directionFromRotation(0, sourceYaw).scale(-1) : offset.normalize();
    }

    private static void personal(ServerPlayer target, String action, Vec3 at, float... params) {
        var entry = CustomParticleS2CPayload.Entry.at(id(action), at.x, at.y, at.z, 0, params);
        PacketTracker.sendToClient(target, new CustomParticleS2CPayload(List.of(entry)));
    }
}
