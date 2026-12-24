package org.agmas.noellesroles.game.roles.shinjuku;

import io.wifi.starrailexpress.api.data.RoleDataContext;
import io.wifi.starrailexpress.api.impl.SimpleRoleData;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

/** 只同步本人的回场形态与身份锁；换职不能刷新整场的死亡资格。 */
public final class ShinjukuData extends SimpleRoleData {
    boolean locked, evolved;
    int adaptation;
    long stepReady;
    private MobEffectInstance vision;

    public ShinjukuData(RoleDataContext ctx) { super(ctx); }

    public long stepRemaining() { return Math.max(0, stepReady - player.level().getGameTime()); }

    /** 两个职业从赋职到返车都有夜视；不接管其他来源的夜视。 */
    @Override public void serverTick() {
        if (!GameUtils.isPlayerAliveAndSurvival(player)) return;
        var current = player.getEffect(MobEffects.NIGHT_VISION);
        if (current != null && (current != vision || current.isInfiniteDuration() || current.getDuration() > 260)) return;
        var next = new MobEffectInstance(MobEffects.NIGHT_VISION, 320, 0, false, false, false);
        if (player.addEffect(next)) vision = player.getEffect(MobEffects.NIGHT_VISION);
    }

    @Override public void clear() {
        if (vision != null && player.getEffect(MobEffects.NIGHT_VISION) == vision && !vision.isInfiniteDuration()
                && vision.getDuration() <= 320 && vision.getAmplifier() == 0 && !vision.isVisible() && !vision.showIcon()) {
            player.removeEffect(MobEffects.NIGHT_VISION);
        }
        vision = null;
    }

    void update(boolean locked, boolean evolved, int adaptation) {
        if (this.locked == locked && this.evolved == evolved && this.adaptation == adaptation) return;
        this.locked = locked;
        this.evolved = evolved;
        this.adaptation = adaptation;
        sync();
    }

    @Override public void writeToSyncNbt(CompoundTag n, HolderLookup.Provider r) {
        n.putBoolean("Duel", locked);
        n.putBoolean("Evolved", evolved);
        n.putInt("Adaptation", adaptation);
        n.putLong("StepReady", stepReady);
    }

    @Override public void readFromSyncNbt(CompoundTag n, HolderLookup.Provider r) {
        locked = n.getBoolean("Duel");
        evolved = n.getBoolean("Evolved");
        adaptation = n.getInt("Adaptation");
        stepReady = n.getLong("StepReady");
    }
}
