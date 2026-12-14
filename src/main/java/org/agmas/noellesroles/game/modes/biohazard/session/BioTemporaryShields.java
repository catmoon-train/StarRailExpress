package org.agmas.noellesroles.game.modes.biohazard.session;

import org.agmas.noellesroles.game.modes.biohazard.BiohazardRules;

import java.util.Map;
import java.util.TreeMap;

import static org.agmas.noellesroles.game.modes.biohazard.BiohazardRules.VIRTUAL_HP_PER_SHIELD;

/** 与组件的到期批次一一对应。不能用总血量反推层数：本体和不同批次都可能已受损。 */
final class BioTemporaryShields {
    private final TreeMap<Long, Integer> hpByExpiry = new TreeMap<>();
    private int remainingHp;

    void add(long expiry, int layers) {
        int hp = layers * VIRTUAL_HP_PER_SHIELD;
        hpByExpiry.merge(expiry, hp, Integer::sum);
        remainingHp += hp;
    }

    boolean isEmpty() {
        return hpByExpiry.isEmpty();
    }

    /** 先将外部治疗中超出常驻上限的部分还给受损的临时层，再移除组件已清掉的层。 */
    int reconcile(Map<Long, Integer> timedArmor, int currentHp, int permanentMax) {
        int healing = Math.max(0, currentHp - permanentMax - remainingHp);
        int expiredHp = 0;
        var it = hpByExpiry.entrySet().iterator();
        while (it.hasNext()) {
            var entry = it.next();
            int hp = entry.getValue();
            int capacity = Math.ceilDiv(hp, VIRTUAL_HP_PER_SHIELD) * VIRTUAL_HP_PER_SHIELD;
            int restored = Math.min(healing, capacity - hp);
            healing -= restored;
            int kept = Math.min(hp + restored, timedArmor.getOrDefault(entry.getKey(), 0) * VIRTUAL_HP_PER_SHIELD);
            expiredHp += hp + restored - kept;
            remainingHp += kept - hp;
            if (kept == 0) it.remove();
            else if (kept != hp) entry.setValue(kept);
        }
        return expiredHp;
    }

    /** 与 triggerAndRemoveArmor 一样从最早到期的层开始扣，溢出伤害才交给普通护盾和本体。 */
    BiohazardRules.DamageResolution damage(int currentHp, int baseHp, int shields, int damage) {
        int absorbed = Math.min(remainingHp, Math.max(0, damage));
        int left = absorbed;
        int broken = 0;
        while (left > 0) {
            var first = hpByExpiry.firstEntry();
            int hp = first.getValue();
            int spent = Math.min(left, hp);
            left -= spent;
            broken += Math.ceilDiv(hp, VIRTUAL_HP_PER_SHIELD) - Math.ceilDiv(hp - spent, VIRTUAL_HP_PER_SHIELD);
            if (hp == spent) hpByExpiry.pollFirstEntry();
            else hpByExpiry.put(first.getKey(), hp - spent);
        }
        remainingHp -= absorbed;
        if (damage <= absorbed) {
            return new BiohazardRules.DamageResolution(currentHp - absorbed, shields - broken, broken, false);
        }
        var rest = BiohazardRules.resolveVirtualDamage(currentHp - absorbed, baseHp, shields - broken, damage - absorbed);
        return new BiohazardRules.DamageResolution(rest.newHp(), rest.shieldsAfter(), broken + rest.shieldsBroken(), rest.died());
    }
}
