package org.agmas.noellesroles.game.dragon;

import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.game.roles.killer.dream.DreamHealthComponent;

import java.util.function.Consumer;

/** 一次实际攻击只能进入一次补召窗口。到期时在原目标上继续结算，不能再次暂存。 */
public final class DragonDamage {
    record Hit(long tick, Consumer<ServerPlayer> apply) {}

    static boolean allowKill(Player victim, boolean body, Player killer, ResourceLocation reason, boolean forced) {
        if (forced || !(victim instanceof ServerPlayer sp)) return true;
        if (killer != victim && DragonData.isSmoke(killer)) return false;
        DragonData d = DragonData.of(sp);
        return d == null || !intercept(sp, d, target -> GameUtils.killPlayer(target, body, killer, reason));
    }

    public static boolean interceptVirtual(ServerPlayer victim, ServerPlayer attacker, int damage,
            ResourceLocation reason, boolean ignoreVirtual, boolean pierce, Runnable onZero) {
        if (attacker != victim && DragonData.isSmoke(attacker)) return true;
        DragonData d = DragonData.of(victim);
        return d != null && intercept(victim, d, target -> {
            var health = DreamHealthComponent.KEY.get(target);
            // 延迟死亡回调捕获原受害人，转移给龙时必须改走龙自己的死亡流程。
            if (onZero != null && target == victim) health.hurtDeferred(attacker, damage, reason, onZero);
            else health.hurt(attacker, damage, reason, ignoreVirtual, pierce);
        });
    }

    private static boolean intercept(ServerPlayer sp, DragonData d, Consumer<ServerPlayer> apply) {
        if (d.settling || !GameUtils.isPlayerAliveAndSurvival(sp)) return false;
        if (d.flying && d.shield != null && d.shield.absorb()) {
            ServerPlayer other = DragonData.partner(sp);
            d.sync();
            if (DragonData.isFlying(other)) {
                DragonData mate = DragonData.of(other);
                mate.sync();
                DragonBond.tell(other, "broken");
            }
            DragonBond.tell(sp, "broken");
            DragonBond.fx(sp, 3);
            return true;
        }
        if (d.flying || d.preparing() || d.pending != null || !DragonData.isBoy(sp)) return false;
        ServerPlayer dragon = DragonData.partner(sp);
        if (!DragonBond.available(sp, dragon)) return false;
        long now = sp.level().getGameTime();
        if (DragonRules.covers(d.summonedAt, now)) {
            d.summonedAt = -1;
            apply.accept(dragon);
            DragonBond.fx(dragon, 3);
            return true;
        }
        if (!SREAbilityPlayerComponent.KEY.get(sp).canUseSkill(DragonBond.SUMMON)) return false;
        d.pending = new Hit(now, apply);
        DragonBond.tell(sp, "react");
        return true;
    }

    static void resolve(ServerPlayer boy, ServerPlayer target, DragonData d) {
        Hit hit = d.pending;
        d.pending = null;
        if (hit == null || !GameUtils.isPlayerAliveAndSurvival(boy)) return;
        d.settling = true;
        try {
            hit.apply.accept(target);
        } finally {
            d.settling = false;
        }
    }
}
