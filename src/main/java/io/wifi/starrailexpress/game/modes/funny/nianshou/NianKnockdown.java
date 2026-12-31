package io.wifi.starrailexpress.game.modes.funny.nianshou;

import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Pose;
import org.agmas.noellesroles.init.ModEffects;

import static io.wifi.starrailexpress.game.modes.funny.nianshou.NianShouRules.TRIP_TICKS;

/** 复用特码头的趴倒姿势和缓慢 IV，不触发番茄的提示、声音或职业逻辑。 */
final class NianKnockdown {
    private long until;
    private MobEffectInstance prone, slow;

    void hit(ServerPlayer player, long now) {
        until = now + TRIP_TICKS;
        prone = apply(player, ModEffects.SWIM_POSE, 0, TRIP_TICKS, prone);
        slow = apply(player, MobEffects.MOVEMENT_SLOWDOWN, 3, TRIP_TICKS, slow);
        player.setPose(Pose.SWIMMING);
    }

    private static MobEffectInstance apply(ServerPlayer player, Holder<MobEffect> type, int amplifier,
                                           int duration, MobEffectInstance owned) {
        var effect = new MobEffectInstance(type, duration, amplifier, false, false, true);
        player.addEffect(effect);
        return player.getEffect(type) == effect ? effect : owned;
    }

    /** 原版药水在对局暂停时仍可能倒计时，按局内时钟补足剩余时间。 */
    boolean tick(ServerPlayer player, long now) {
        if (now >= until) {
            clear(player);
            return false;
        }
        int left = (int) (until - now);
        if (needsRefresh(player, prone, left)) prone = apply(player, ModEffects.SWIM_POSE, 0, left, prone);
        if (needsRefresh(player, slow, left)) slow = apply(player, MobEffects.MOVEMENT_SLOWDOWN, 3, left, slow);
        return true;
    }

    private static boolean needsRefresh(ServerPlayer player, MobEffectInstance effect, int left) {
        if (effect == null) return false;
        var current = player.getEffect(effect.getEffect());
        return current == null || (current == effect && current.getDuration() <= left - 5);
    }

    void clear(ServerPlayer player) {
        removeOwned(player, prone, 0);
        removeOwned(player, slow, 3);
    }

    private static void removeOwned(ServerPlayer player, MobEffectInstance effect, int amplifier) {
        if (effect != null && player.getEffect(effect.getEffect()) == effect && effect.getAmplifier() == amplifier
                && !effect.isInfiniteDuration() && effect.getDuration() <= TRIP_TICKS) {
            player.removeEffect(effect.getEffect());
        }
    }
}
