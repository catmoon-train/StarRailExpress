package org.agmas.noellesroles.game.modes.breach;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** 每个参赛者一份；角色在选角结束时确定，客户端只能指定槽位。 */
public final class SkillStock {
    public enum Skill {
        DASH, SCAN, FREEZE, HEAL, SPRINT, DOME, PLATE, SILENCE, TRAP, CURTAIN,
        UPDRAFT(150, 2), TAILWIND(250, 1),
        SONAR(200, 2), JAM(200, 1),
        SHELL(200, 1), CHILL(150, 2),
        SEED(200, 2), CLEANSE(250, 1),
        SLIDE(200, 2), ARC(250, 1),
        FADE(150, 1), ECLIPSE(250, 1),
        FORTIFY(250, 1), REPEL(150, 2),
        PING(150, 2), RESET(300, 1),
        SNARE(200, 1), THREAD(200, 1),
        PULL(200, 1), ORBIT(250, 1);

        public final int cost, limit;
        public final String key;
        Skill() { this(0, 1); }
        Skill(int cost, int limit) {
            this.cost = cost;
            this.limit = limit;
            this.key = "breach.skill." + name().toLowerCase(Locale.ROOT);
        }
    }

    private final int[] charges = new int[3];
    private List<Skill> kit = List.of();
    private int nextCast;

    void beginRound(List<Skill> skills, boolean reset) {
        if (reset || !skills.equals(kit)) Arrays.fill(charges, 0);
        kit = skills;
        charges[0] = 1;
        nextCast = 0;
    }

    /** 返回扣款后的余额；无效请求不改变库存或余额。 */
    int purchase(int slot, int cash) {
        if (slot <= 0 || slot >= kit.size()) return cash;
        Skill skill = kit.get(slot);
        if (cash < skill.cost || charges[slot] >= skill.limit) return cash;
        charges[slot]++;
        return cash - skill.cost;
    }

    Skill use(int slot, int tick, java.util.function.Predicate<Skill> cast) {
        if (slot < 0 || slot >= kit.size() || charges[slot] == 0 || tick < nextCast) return null;
        Skill skill = kit.get(slot);
        if (!cast.test(skill)) return null;
        charges[slot]--;
        nextCast = tick + 5;
        return skill;
    }

    int[] snapshot() { return charges.clone(); }
}
