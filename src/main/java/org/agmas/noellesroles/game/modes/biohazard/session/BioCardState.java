package org.agmas.noellesroles.game.modes.biohazard.session;

import org.agmas.noellesroles.game.modes.biohazard.roguelike.BiohazardCardId;

import java.util.EnumMap;
import java.util.List;
import java.util.UUID;

import static org.agmas.noellesroles.game.modes.biohazard.roguelike.BiohazardCardId.*;

/** 每名玩家独立结算。复活清连招但保留冷却，转阵营时整体替换。 */
final class BioCardState {
    private final EnumMap<BiohazardCardId, Long> readyAt = new EnumMap<>(BiohazardCardId.class);
    private UUID focus, riposte, cut;
    private long focusTick = -1, riposteUntil, cutUntil;
    private int streak;
    private UUID lastTarget;
    private UUID lastShooter;
    private long targetUntil, crossfireUntil;
    private long lastStaticTick = -1;
    private int staticStacks;
    private long inkUntil, unboundUntil;
    int rerolls;

    boolean trigger(BiohazardCardId card, long now, int seconds) {
        if (now < readyAt.getOrDefault(card, 0L)) return false;
        readyAt.put(card, now + seconds * 20L);
        return true;
    }

    void respawn(long now, boolean unbound) {
        lastTarget = lastShooter = null;
        focus = riposte = cut = null;
        focusTick = -1;
        streak = 0;
        staticStacks = 0;
        inkUntil = 0;
        unboundUntil = unbound ? now + 80 : 0;
    }

    boolean resistsSlow(long now) {
        return now < unboundUntil;
    }

    void leap(long now) {
        inkUntil = now + 40;
    }

    boolean consumeInk(long now) {
        if (now >= inkUntil) return false;
        inkUntil = 0;
        return true;
    }

    // 每刻只计一次，避免霰弹或贯穿瞬间叠满。
    boolean focused(UUID target, long now) {
        if (now == focusTick) return false;
        streak = target.equals(focus) && now - focusTick < 30 ? streak + 1 : 1;
        focus = target;
        focusTick = now;
        if (streak < 3) return false;
        streak = 0;
        return true;
    }

    void challenge(UUID attacker, long now) {
        riposte = attacker;
        riposteUntil = now + 40;
    }

    boolean counter(UUID target, long now) {
        if (now >= riposteUntil || !target.equals(riposte)) return false;
        riposte = null;
        return true;
    }

    void markCut(UUID target, long now) {
        cut = target;
        cutUntil = now + 60;
    }

    boolean followUp(UUID target, long now) {
        if (now >= cutUntil || !target.equals(cut)) return false;
        cut = null;
        return true;
    }

    int gunHit(List<BiohazardCardId> cards, UUID target, long now, boolean emptyClip) {
        int bonus = 0;
        if (cards.contains(H_SWITCHBACK) && now < targetUntil && !target.equals(lastTarget)
                && trigger(H_SWITCHBACK, now, 1)) bonus += 8;
        if (cards.contains(H_LAST_ROUND) && emptyClip && trigger(H_LAST_ROUND, now, 2)) bonus += 18;
        lastTarget = target;
        targetUntil = now + 40;
        return bonus;
    }

    boolean consumeQuickdraw(UUID target, long now) {
        if (now >= targetUntil || !target.equals(lastTarget)) return false;
        targetUntil = 0;
        return true;
    }

    /** 记录在受击者一侧；同一射手的多颗弹丸不能互相触发。 */
    int receiveShot(UUID shooter, long now, boolean crossfire, boolean chargeStatic) {
        boolean assist = crossfire && now < crossfireUntil && !shooter.equals(lastShooter)
                && trigger(H_CROSSFIRE, now, 1);
        lastShooter = shooter;
        crossfireUntil = now + 20;
        if (chargeStatic && lastStaticTick != now) {
            lastStaticTick = now;
            staticStacks = Math.min(5, staticStacks + 1);
        }
        return assist ? 14 : 0;
    }

    int discharge() {
        if (staticStacks < 5) return 0;
        staticStacks = 0;
        return 7;
    }

    int surviveRanged(int hp, int damage, long now) {
        return hp > 0 && damage >= hp && trigger(Z_DEFIANCE, now, 60) ? hp - 1 : damage;
    }
}
