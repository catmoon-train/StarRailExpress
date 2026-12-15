package org.agmas.noellesroles.game.modes.biohazard.session;

import io.wifi.starrailexpress.cca.SREArmorPlayerComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.modes.biohazard.BiohazardRules;
import org.agmas.noellesroles.game.modes.biohazard.content.BioGunItem;
import org.agmas.noellesroles.game.modes.biohazard.session.BiohazardSession.PlayerState;
import org.agmas.noellesroles.game.roles.killer.dream.DreamHealthComponent;

import java.util.function.Consumer;

import static org.agmas.noellesroles.game.modes.biohazard.roguelike.BiohazardCardId.*;

/** 仅在对局事件中执行，伤害增减交回原有的护盾、击杀和助攻结算。 */
final class BioCardEffects {
    private final BiohazardSession session;

    BioCardEffects(BiohazardSession session) {
        this.session = session;
    }

    private void nearby(ServerPlayer center, int radius, boolean infected, Consumer<ServerPlayer> effect) {
        for (ServerPlayer other : center.serverLevel().players()) {
            if (other == center || center.distanceToSqr(other) > radius * radius) continue;
            PlayerState st = session.state(other.getUUID());
            if (st != null && st.faction.isInfected() == infected && !st.permanentlyDead && st.respawnAtTick == 0
                    && st.cocoonUntilTick == 0 && GameUtils.isPlayerAliveAndSurvival(other)) effect.accept(other);
        }
    }

    private static void impulse(ServerPlayer player, Vec3 direction, double force, double lift) {
        Vec3 v = direction.multiply(1, 0, 1).normalize().scale(force);
        player.setDeltaMovement(v.x, lift, v.z);
        player.hurtMarked = true;
    }

    void task(ServerPlayer player, PlayerState st) {
        if (st.ownedCards.contains(H_RELAY)) nearby(player, 8, false, ally -> session.addDraftCharge(ally, 20));
        if (st.ownedCards.contains(H_TRIAGE)) {
            nearby(player, 6, false, BioCardEffects::firstAid);
            firstAid(player);
        }
    }

    private static void firstAid(ServerPlayer player) {
        if (SREArmorPlayerComponent.KEY.get(player).getAllArmorCount() != 0) return;
        DreamHealthComponent hp = DreamHealthComponent.KEY.get(player);
        if (hp.currentHealth() > 0 && hp.currentHealth() < hp.effectiveMaxHealth()) {
            hp.setHealth(Math.min(hp.effectiveMaxHealth(), hp.currentHealth() + 12));
        }
    }

    void converted(ServerPlayer victim, PlayerState st) {
        if (st.ownedCards.contains(H_BEQUEST)) {
            nearby(victim, 8, false, ally -> SREPlayerShopComponent.KEY.get(ally).addToBalance(35));
        }
    }

    void onDeath(ServerPlayer victim, PlayerState st, ServerPlayer killer, boolean melee) {
        if (!melee && st.ownedCards.contains(Z_DEATH_CRY)) {
            nearby(victim, 8, true, ally -> session.addRage(ally, 25));
        }
        if (melee && killer != null && session.hasCard(killer.getUUID(), H_RALLY)) {
            nearby(killer, 6, false, ally -> session.grantTemporaryShield(ally, 1, 240));
        }
    }

    void leap(ServerPlayer player, PlayerState st, long now) {
        if (st.ownedCards.contains(Z_INK)) st.cards.leap(now);
        if (st.ownedCards.contains(Z_UPDRAFT)) {
            nearby(player, 6, true, ally -> ally.addEffect(new MobEffectInstance(MobEffects.JUMP, 60, 1, false, false, true)));
        }
    }

    int claw(ServerPlayer attacker, ServerPlayer target, boolean combo, boolean sweep) {
        PlayerState st = session.state(attacker.getUUID());
        if (st == null || st.ownedCards.isEmpty()) return 0;
        var cards = st.ownedCards;
        long now = attacker.level().getGameTime();
        int bonus = st.cards.discharge();
        if (combo && cards.contains(Z_SUNDER)) {
            int layers = SREArmorPlayerComponent.KEY.get(target).getAllArmorCount();
            if (layers > 0) bonus += BiohazardRules.VIRTUAL_HP_PER_SHIELD;
        }
        Vec3 toAttacker = attacker.position().subtract(target.position());
        if (cards.contains(Z_BLINDSIDE) && target.getViewVector(1).dot(toAttacker.normalize()) < -0.5) bonus += 5;
        if (cards.contains(Z_HOOK) && toAttacker.lengthSqr() > 4 && st.cards.trigger(Z_HOOK, now, 6)) {
            impulse(target, toAttacker, 0.55, 0.12);
        }
        if (cards.contains(Z_HARVEST) && sweep && st.cards.trigger(Z_HARVEST, now, 3)) {
            SREPlayerShopComponent.KEY.get(attacker).addToBalance(15);
        }
        if (st.cards.consumeInk(now)) target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 30, 0, false, false, true));
        if (cards.contains(Z_FRENZY) && DreamHealthComponent.KEY.get(attacker).currentHealth() * 3 <= st.maxVirtualHp) {
            st.nextClawTick = Math.max(now + 1, st.nextClawTick - 3);
        }
        return bonus;
    }

    int hitInfected(ServerPlayer attacker, ServerPlayer victim, PlayerState vst, ResourceLocation reason, boolean headshot, long now) {
        PlayerState st = session.state(attacker.getUUID());
        if (st == null || !st.faction.isHumanAligned()) return 0;
        var cards = st.ownedCards;
        if (GameConstants.DeathReasons.GRENADE.equals(reason) && cards.contains(H_FLASHBANG)) {
            victim.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 40, 0, false, false, true));
        }
        if (GameConstants.DeathReasons.KNIFE.equals(reason)) {
            if (cards.contains(H_VAULT) && attacker.isShiftKeyDown() && st.cards.trigger(H_VAULT, now, 5)) {
                impulse(attacker, attacker.position().subtract(victim.position()), 0.8, 0.4);
            }
            return cards.contains(H_QUICKDRAW) && st.cards.consumeQuickdraw(victim.getUUID(), now) ? 25 : 0;
        }
        if (!GameConstants.DeathReasons.GUN_SHOT.equals(reason)) return 0;
        int bonus = vst.cards.receiveShot(attacker.getUUID(), now, cards.contains(H_CROSSFIRE), vst.ownedCards.contains(Z_STATIC));
        ItemStack held = attacker.getMainHandItem();
        if (held.getItem() instanceof BioGunItem gun) {
            var spec = gun.spec();
            int ammo = BioGunItem.getAmmo(held, spec);
            bonus += st.cards.gunHit(cards, victim.getUUID(), now, !spec.hasInfiniteClip() && ammo == 0);
            if (headshot && cards.contains(H_DEADEYE) && !spec.hasInfiniteClip() && ammo < spec.magSize
                    && st.cards.trigger(H_DEADEYE, now, 1)) BioGunItem.setAmmo(held, spec, ammo + 1);
        }
        return bonus;
    }

    void survived(ServerPlayer victim, PlayerState st, ServerPlayer attacker, ResourceLocation reason,
                  int before, BiohazardRules.DamageResolution result, boolean melee, long now) {
        var cards = st.ownedCards;
        if (!st.faction.isInfected()) {
            if (result.shieldsBroken() == 0) return;
            if (cards.contains(H_RECYCLER)) SREPlayerShopComponent.KEY.get(victim).addToBalance(12 * result.shieldsBroken());
            if (cards.contains(H_REPULSOR) && st.cards.trigger(H_REPULSOR, now, 8)) {
                nearby(victim, 4, true, foe -> impulse(foe, foe.position().subtract(victim.position()), 0.9, 0.3));
            }
            return;
        }
        if (cards.contains(Z_MOULT) && before * 2 > st.maxVirtualHp && result.newHp() * 2 <= st.maxVirtualHp
                && st.cards.trigger(Z_MOULT, now, 20)) {
            victim.removeEffect(MobEffects.BLINDNESS);
            victim.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
            victim.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 40, 0, false, false, true));
        }
        if (melee && attacker != null && cards.contains(Z_QUILLS) && st.cards.trigger(Z_QUILLS, now, 5)) {
            impulse(attacker, attacker.position().subtract(victim.position()), 0.65, 0.2);
        }
        if (cards.contains(Z_CONVERTER) && GameConstants.DeathReasons.GUN_SHOT.equals(reason)
                && st.cards.trigger(Z_CONVERTER, now, 3)) session.addDraftCharge(victim, 10);
    }
}
