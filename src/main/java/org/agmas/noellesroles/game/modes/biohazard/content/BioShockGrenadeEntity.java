package org.agmas.noellesroles.game.modes.biohazard.content;

import io.wifi.starrailexpress.content.entity.no_water_influenced.NoHeavyWaterInfluencedThrowableItemProjectile;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import org.agmas.noellesroles.game.modes.biohazard.combat.BiohazardCombatService;
import org.agmas.noellesroles.game.modes.biohazard.session.BiohazardSession;
import org.agmas.noellesroles.game.modes.biohazard.session.BiohazardSessions;

/** 沿用燃烧弹的飞行与物品同步逻辑，只有投出时的那一局可以结算命中。 */
public final class BioShockGrenadeEntity extends NoHeavyWaterInfluencedThrowableItemProjectile {
    private static final int MAX_LIFETIME_TICKS = 200;
    private final BiohazardSession launchSession;
    private final long expiresAt;

    public BioShockGrenadeEntity(EntityType<? extends BioShockGrenadeEntity> type, Level level) {
        super(type, level);
        launchSession = level instanceof ServerLevel server ? BiohazardSessions.active(server) : null;
        expiresAt = level.getGameTime() + MAX_LIFETIME_TICKS;
    }

    @Override
    protected Item getDefaultItem() {
        return BiohazardItems.BIO_SHOCK_GRENADE;
    }

    @Override
    public void tick() {
        if (level() instanceof ServerLevel server && (server.getGameTime() >= expiresAt
                || launchSession == null || launchSession.isResultFrozen()
                || launchSession.phase() == BiohazardSession.Phase.ENDED
                || BiohazardSessions.active(server) != launchSession)) {
            discard();
            return;
        }
        super.tick();
    }

    @Override
    protected void onHit(HitResult hit) {
        if (!(level() instanceof ServerLevel server) || isRemoved() || hit.getType() == HitResult.Type.MISS) {
            return;
        }
        if (getOwner() instanceof ServerPlayer thrower && thrower.level() == server) {
            BiohazardCombatService.resolveShockGrenadeImpact(server, thrower, hit.getLocation());
        }
        discard();
    }
}
