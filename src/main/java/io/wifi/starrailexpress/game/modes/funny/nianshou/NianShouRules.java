package io.wifi.starrailexpress.game.modes.funny.nianshou;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.IntSupplier;

/** 本局只记录阵营、技能和淘汰状态。生命值只存在玩家的虚拟血量组件中。 */
final class NianShouRules {
    static final int HUNTER_HEALTH = 30;
    static final int FUSE = 15, WINDUP = 20, DASH = 8, STUN = 40, IMMUNITY = 80;
    static final int GLOW_INTERVAL = 400, GLOW_DURATION = 80;
    static final double FIRECRACKER_RADIUS = 5, BASH_RANGE = 2.5;
    static final int CLAW_WINDUP = 5, ROAR_WINDUP = 8;
    static final int ROAR_RADIUS = 6, ROAR_DOOR_COOLDOWN = 60 * 20;
    static final int ROAR_SPRINT = 2 * 20, TRIP_TICKS = 3 * 20;

    enum Skill {
        CLAW(true, NianBeastDamage.CLAW, 24), CHARGE(true, NianBeastDamage.CHARGE, 160),
        ROAR(true, NianBeastDamage.ROAR, 240),
        SHOT(false, 0, 0), FIRECRACKER(false, 0, 40), BASH(false, 2, 24);

        final boolean beast;
        final int damage, cooldown;

        Skill(boolean beast, int damage, int cooldown) {
            this.beast = beast;
            this.damage = damage;
            this.cooldown = cooldown;
        }
    }

    enum Phase { IDLE, CHARGE, DASH, STUN }
    enum Outcome { PLAYING, DEFEATED, ELIMINATED, SURVIVED, EMPTY }

    private static final class Fighter {
        final EnumMap<Skill, Long> ready = new EnumMap<>(Skill.class);
        final Set<UUID> dashHits = new HashSet<>();
        boolean eliminated, retired;
        final Runnable onZero = () -> eliminated = true;
        long nextInput, dashStart = -DASH, stunEnd = -IMMUNITY;
        Skill pendingStrike;
        long strikeAt, doorsReadyAt, sprintEnd;
    }

    final List<UUID> beasts;
    private final List<UUID> hunters;
    final int maxBeastHealth, hunterHealth;
    private final Map<UUID, Fighter> fighters = new HashMap<>();

    NianShouRules(List<UUID> draw) {
        this(draw, NianSettings.DEFAULT);
    }

    /** 传入服务器打乱过的开局名单；退赛、死亡都不重新分配或改变血量上限。 */
    NianShouRules(List<UUID> draw, NianSettings settings) {
        if (draw.size() < 2 || new HashSet<>(draw).size() != draw.size()) {
            throw new IllegalArgumentException("年兽讨伐需要至少两名不同的参赛者");
        }
        var teams = settings.resolve(draw.size());
        beasts = List.copyOf(draw.subList(0, teams.beasts()));
        hunters = List.copyOf(draw.subList(teams.beasts(), draw.size()));
        maxBeastHealth = teams.beastHealth();
        hunterHealth = teams.hunterHealth();
        for (UUID id : draw) fighters.put(id, new Fighter());
    }

    boolean isBeast(UUID id) { return beasts.contains(id); }

    /** 开局名单不缩减；淘汰与退赛只从存活数扣除，不改变分母。 */
    boolean lastHunters() {
        int threshold = Math.ceilDiv(hunters.size(), 5);
        int remaining = 0;
        for (UUID id : hunters) {
            if (active(id) && ++remaining > threshold) return false;
        }
        return remaining > 0;
    }

    static boolean revealBeasts(long combatTicks, boolean lastHunters) {
        return combatTicks >= 0 && (lastHunters || combatTicks >= GLOW_INTERVAL
                && combatTicks % GLOW_INTERVAL < GLOW_DURATION);
    }

    boolean active(UUID id) {
        Fighter fighter = fighters.get(id);
        return fighter != null && !fighter.eliminated && !fighter.retired;
    }

    Runnable onZero(UUID id) { return fighters.get(id).onZero; }

    void retire(UUID id) {
        Fighter fighter = fighters.get(id);
        if (fighter != null) fighter.retired = true;
    }

    /** 队伍胜利包括在战斗中被淘汰的队员，不包括中途退赛者和局外旁观者。 */
    boolean won(UUID id, Outcome outcome) {
        Fighter fighter = fighters.get(id);
        if (fighter == null || fighter.retired) return false;
        return switch (outcome) {
            case DEFEATED -> !isBeast(id);
            case SURVIVED, ELIMINATED -> isBeast(id);
            default -> false;
        };
    }

    Phase phase(UUID beast, long now) {
        Fighter fighter = fighters.get(beast);
        if (now < fighter.stunEnd) return Phase.STUN;
        if (now < fighter.dashStart) return Phase.CHARGE;
        return now < fighter.dashStart + DASH ? Phase.DASH : Phase.IDLE;
    }

    void cancelDash(UUID id) { fighters.get(id).dashStart = -DASH; }

    boolean startle(UUID id, long now) {
        if (!isBeast(id) || !active(id) || now < fighters.get(id).stunEnd + IMMUNITY) return false;
        cancelDash(id);
        Fighter actor = fighters.get(id);
        actor.pendingStrike = null;
        actor.sprintEnd = 0;
        actor.stunEnd = now + STUN;
        return true;
    }

    /** 仅成功结算的震吼加速，既不等待开门冷却，也不要求击中讨伐者。 */
    void finishRoar(UUID id, long now) {
        if (now >= 0 && active(id) && isBeast(id) && phase(id, now) == Phase.IDLE) {
            fighters.get(id).sprintEnd = now + ROAR_SPRINT;
        }
    }

    NianMovement movement(UUID id, long now) {
        if (now < 0 || !active(id) || !isBeast(id)) return NianMovement.NORMAL;
        return switch (phase(id, now)) {
            case CHARGE, DASH -> NianMovement.ROOTED;
            case STUN -> NianMovement.STARTLED;
            case IDLE -> now < fighters.get(id).sprintEnd ? NianMovement.SPRINT : NianMovement.NORMAL;
        };
    }

    /** 到达接触帧才消费待判伤动作，之后的子弹不能撤回已经结算的伤害。 */
    Skill takeStrike(UUID id, long now) {
        Fighter actor = fighters.get(id);
        if (!active(id) || actor.pendingStrike == null || now < actor.strikeAt) return null;
        Skill skill = actor.pendingStrike;
        actor.pendingStrike = null;
        return skill;
    }

    record DoorResult(int opened, int remainingSeconds) {}

    /** 震吼接触帧才查门。只在实际打开门扇后按局内时钟计时，不影响攻击冷却。 */
    DoorResult roarDoors(UUID id, long now, IntSupplier open) {
        if (now < 0 || !active(id) || !isBeast(id)) return new DoorResult(0, 0);
        Fighter actor = fighters.get(id);
        long remaining = actor.doorsReadyAt - now;
        if (remaining > 0) return new DoorResult(0, Math.ceilDiv((int) remaining, 20));
        int opened = open.getAsInt();
        if (opened > 0) actor.doorsReadyAt = now + ROAR_DOOR_COOLDOWN;
        return new DoorResult(opened, 0);
    }

    /** 仅在确认实弹扣血后取消目标的本次招式；保留原冷却，不增加眩晕或免控时间。 */
    boolean interrupt(UUID id, Skill incoming, long now) {
        if (incoming != Skill.SHOT || now < 0 || !active(id) || !isBeast(id)) return false;
        Fighter actor = fighters.get(id);
        if (actor.pendingStrike != null) {
            actor.pendingStrike = null;
            return true;
        }
        Phase phase = phase(id, now);
        if (phase != Phase.CHARGE && phase != Phase.DASH) return false;
        cancelDash(id);
        return true;
    }

    /** 负数为拒绝（含同次输入重复包），正数为剩余冷却，零为成功释放。 */
    int use(UUID id, Skill skill, long now, int cooldown) {
        Fighter actor = fighters.get(id);
        if (!active(id) || skill.beast != isBeast(id) || now < actor.nextInput || cooldown <= 0
                || actor.pendingStrike != null || (skill.beast && phase(id, now) != Phase.IDLE)) return -1;
        // 同一把枪共用出手间隔，打完最后一发或刚拾取弹药都不能绕过冷却。
        Skill key = skill == Skill.BASH ? Skill.SHOT : skill;
        long remaining = actor.ready.getOrDefault(key, 0L) - now;
        actor.nextInput = now + (remaining > 0 ? Math.min(4, remaining) : 4);
        if (remaining > 0) return (int) remaining;
        actor.ready.put(key, now + cooldown);
        if (skill == Skill.CHARGE) {
            actor.dashStart = now + WINDUP;
            actor.dashHits.clear();
        } else if (skill == Skill.CLAW || skill == Skill.ROAR) {
            actor.pendingStrike = skill;
            actor.strikeAt = now + (skill == Skill.CLAW ? CLAW_WINDUP : ROAR_WINDUP);
        }
        return 0;
    }

    boolean allowHit(UUID source, UUID target, Skill skill, long now) {
        if (now < 0 || !active(source) || !active(target) || skill == Skill.FIRECRACKER
                || skill.beast != isBeast(source) || skill.beast == isBeast(target)) return false;
        if (skill == Skill.CHARGE) {
            return phase(source, now) == Phase.DASH && fighters.get(source).dashHits.add(target);
        }
        return !skill.beast || phase(source, now) == Phase.IDLE;
    }

    Outcome outcome(boolean timeUp) {
        boolean huntersAlive = false, beastsAlive = false;
        for (UUID id : fighters.keySet()) {
            if (!active(id)) continue;
            if (isBeast(id)) beastsAlive = true;
            else huntersAlive = true;
            if (huntersAlive && beastsAlive) return timeUp ? Outcome.SURVIVED : Outcome.PLAYING;
        }
        if (beastsAlive) return Outcome.ELIMINATED;
        return huntersAlive ? Outcome.DEFEATED : Outcome.EMPTY;
    }

    static boolean inClaw(Vec3 facing, Vec3 offset) {
        return offset.lengthSqr() <= 3.5 * 3.5 && facing.dot(offset) >= 0.5 * offset.horizontalDistance();
    }

    /** 射线终点已经被首个实体方块截短；伪装只改变外观，不改变玩家本体的碰撞箱。 */
    static Optional<Vec3> shotHit(Vec3 origin, Vec3 end, Vec3 feet) {
        AABB body = new AABB(-0.625, 0, -0.625, 0.625, 1.75, 0.625).move(feet);
        return body.contains(origin) ? Optional.of(origin) : body.clip(origin, end);
    }
}
