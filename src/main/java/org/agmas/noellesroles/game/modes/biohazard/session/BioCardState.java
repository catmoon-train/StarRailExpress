package org.agmas.noellesroles.game.modes.biohazard.session;

import org.agmas.noellesroles.game.modes.biohazard.roguelike.BiohazardCardId;

import java.util.EnumMap;
import java.util.List;
import java.util.UUID;

import static org.agmas.noellesroles.game.modes.biohazard.roguelike.BiohazardCardId.*;

/** 每名玩家独立结算。复活清连招但保留冷却，转阵营时整体替换。 */
final class BioCardState {
    private final EnumMap<BiohazardCardId, Long> readyAt = new EnumMap<>(BiohazardCardId.class);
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
