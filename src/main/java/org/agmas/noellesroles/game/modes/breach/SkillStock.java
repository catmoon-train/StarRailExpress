package org.agmas.noellesroles.game.modes.breach;

import net.minecraft.resources.ResourceLocation;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** 每个参赛者一份；角色在选角结束时确定，客户端只能指定槽位。 */
public final class SkillStock {
    public static final ResourceLocation FX_ID = ResourceLocation.fromNamespaceAndPath("noellesroles", "breach_skill");
    public static final int EXTRA_SMOKE_COST = 200, REFILL_TICKS = 40 * 20;
    public enum Skill {
        DASH, SCAN, FREEZE, HEAL, SPRINT, DOME(0, 2), PLATE, SILENCE, TRAP, CURTAIN(0, 2),
        UPDRAFT(150, 2), TAILWIND(250, 1),
        SONAR(200, 2), JAM(200, 1),
        SHELL(200, 1), CHILL(150, 2),
        SEED(200, 2), CLEANSE(250, 1),
        SLIDE(200, 2), ARC(250, 1),
        FADE(150, 1), ECLIPSE(250, 1),
        FORTIFY(200, 1), REPEL(150, 2),
        PING(150, 2), RESET(300, 1),
        SNARE(150, 2), THREAD(250, 1),
        PULL(200, 1), ORBIT(250, 1);

        public final int cost, limit;
        public final String key;
        Skill() { this(0, 1); }
        public boolean smoke() { return this == DOME || this == CURTAIN; }
        public int price() { return smoke() ? EXTRA_SMOKE_COST : cost; }

        /** 范围判定和客户端预警共用；零表示自身技能，烟幕单独用实际轮廓。 */
        public int radius() {
            return switch (this) {
                case SCAN -> 18;
                case JAM, PING, HEAL, CLEANSE -> 10;
                case RESET -> 9;
                case PLATE, SNARE -> 8;
                case TAILWIND, SONAR -> 7;
                case SILENCE, CHILL, ECLIPSE, FREEZE, PULL, REPEL, ORBIT -> 6;
                case SEED -> 5;
                case TRAP, THREAD, ARC -> 4;
                default -> 0;
            };
        }

        public int aimRange() {
            return switch (this) {
                case SONAR -> 30;
                case SILENCE -> 26;
                case FREEZE -> 23;
                case SEED, PULL -> 22;
                case SNARE, THREAD, ORBIT -> 16;
                case FORTIFY, TRAP, ARC -> 14;
                default -> 0;
            };
        }

        /** 瞄准装备需要二次确认；烟幕使用独立地图，近身技能直接释放。 */
        public int prepareTicks() {
            return switch (this) {
                case FORTIFY, THREAD -> 6;
                case TRAP, SNARE, SEED -> 5;
                case FREEZE, SONAR, SILENCE, ARC, PULL, ORBIT -> 4;
                default -> 0;
            };
        }

        public int cooldownTicks() {
            return switch (this) {
                case DASH, UPDRAFT, SLIDE, SPRINT -> 15;
                case SEED, SNARE, TRAP, FORTIFY, THREAD -> 50;
                case DOME, CURTAIN -> 12;
                case FREEZE, SONAR, SILENCE, PING, SCAN, PULL, ORBIT, ECLIPSE -> 35;
                default -> 25;
            };
        }

        /** 手部施法动作与短锁步；范围伤害、治疗与装置放置共用。 */
        public int castTicks() {
            return switch (this) {
                case FREEZE, SONAR, SILENCE, ECLIPSE, PULL -> 9;
                case TRAP, SNARE, THREAD, FORTIFY, SEED -> 7;
                case HEAL, CLEANSE, PLATE, REPEL, RESET, JAM, SCAN -> 5;
                default -> 4;
            };
        }

        int windup() {
            return switch (this) {
                case FREEZE, ECLIPSE -> 8;
                case SILENCE, SONAR -> 10;
                default -> 0;
            };
        }

        Skill(int cost, int limit) {
            this.cost = cost;
            this.limit = limit;
            this.key = "breach.skill." + name().toLowerCase(Locale.ROOT);
        }
    }

    private final int[] charges = new int[3];
    // 只记录本轮付费次数，免费、继承和自动恢复的次数不计入。
    private final int[] paid = new int[3];
    private List<Skill> kit = List.of();
    private int nextCast;
    private final int[] readyAt = new int[3];
    record Equipped(int slot, int hand, int token, int ready, int expires, Skill skill) {}
    private Equipped equipped;

    Equipped equipped() { return equipped; }
    void cancel() { equipped = null; }
    boolean available(int slot, int tick) {
        return slot >= 0 && slot < kit.size() && charges[slot] > 0 && tick >= Math.max(nextCast, readyAt[slot]);
    }
    int[] cooldowns(int tick) {
        int[] left = new int[3];
        for (int i = 0; i < left.length; i++) left[i] = Math.max(0, readyAt[i] - tick);
        return left;
    }
    boolean prepare(int slot, int hand, int tick, int token) {
        if (!available(slot, tick)) return false;
        Skill skill = kit.get(slot);
        if (skill.prepareTicks() == 0) return false;
        equipped = new Equipped(slot, hand, token, tick + skill.prepareTicks(), tick + 400, skill);
        return true;
    }
    void validateHand(int hand, int tick, boolean blocked) {
        if (equipped != null && (blocked || tick >= equipped.expires || hand != equipped.hand)) cancel();
    }
    Skill deploy(int token, int hand, int tick, java.util.function.Predicate<Skill> cast) {
        validateHand(hand, tick, false);
        if (equipped == null || equipped.token != token || tick < equipped.ready) return null;
        return use(equipped.slot, tick, cast);
    }
    private boolean boughtSmoke;
    private int refill;
    // 与 Operator.field / fieldTicks 配对，同一个角色只有一种需要持续推进的技能。
    Skill fieldSkill;

    boolean canAim(int tick) {
        return available(0, tick) && kit.getFirst().smoke();
    }

    void tickSmoke() {
        if (refill <= 0 || --refill > 0) return;
        charges[0]++;
        if (charges[0] < kit.getFirst().limit) refill = REFILL_TICKS;
    }

    int refillTicks() { return refill; }

    void beginRound(List<Skill> skills, boolean reset) {
        if (reset || !skills.equals(kit)) {
            Arrays.fill(charges, 0);
            boughtSmoke = false;
        }
        kit = skills;
        Arrays.fill(paid, 0);
        charges[0] = boughtSmoke ? 2 : 1;
        refill = 0;
        nextCast = 0;
        Arrays.fill(readyAt, 0);
        cancel();
        fieldSkill = null;
    }

    /** 返回扣款后的余额；无效请求不改变库存或余额。 */
    int purchase(int slot, int cash) {
        if (slot < 0 || slot >= kit.size()) return cash;
        Skill skill = kit.get(slot);
        if (skill.price() == 0 || cash < skill.price() || charges[slot] >= skill.limit) return cash;
        if (skill.smoke()) {
            if (boughtSmoke || refill != 0 || charges[slot] != 1) return cash;
            boughtSmoke = true;
        }
        charges[slot]++;
        paid[slot]++;
        return cash - skill.price();
    }

    int refund(int slot, int cash) {
        if (slot < 0 || slot >= kit.size() || paid[slot] <= 0 || charges[slot] <= 0) return cash;
        Skill skill = kit.get(slot);
        if (skill.smoke()) boughtSmoke = false;
        paid[slot]--;
        charges[slot]--;
        return cash + skill.price();
    }

    Skill use(int slot, int tick, java.util.function.Predicate<Skill> cast) {
        if (!available(slot, tick)) return null;
        Skill skill = kit.get(slot);
        if (!cast.test(skill)) return null;
        charges[slot]--;
        if (paid[slot] > 0) paid[slot]--;
        if (skill.smoke()) {
            if (charges[0] == 0) boughtSmoke = false;
            if (refill == 0) refill = REFILL_TICKS;
        }
        cancel();
        readyAt[slot] = tick + skill.cooldownTicks();
        nextCast = tick + Math.max(5, skill.castTicks());
        return skill;
    }

    int[] snapshot() { return charges.clone(); }
    int[] refundable() { return paid.clone(); }
}
