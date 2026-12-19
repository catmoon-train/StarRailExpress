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

    private static boolean bare(ServerPlayer p) {
        return SREArmorPlayerComponent.KEY.get(p).getAllArmorCount() == 0;
    }

    private static void cleanse(ServerPlayer p) {
        p.removeEffect(MobEffects.BLINDNESS);
        p.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
    }

    private static void refill(ServerPlayer p, int rounds) {
        ItemStack held = p.getMainHandItem();
        if (held.getItem() instanceof BioGunItem gun && !gun.spec().hasInfiniteClip()) {
            var spec = gun.spec();
            BioGunItem.setAmmo(held, spec, Math.min(spec.magSize, BioGunItem.getAmmo(held, spec) + rounds));
        }
    }

    private static void speed(ServerPlayer p, int ticks) {
        p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, ticks, 1, false, false, true));
    }

    private static void outline(ServerPlayer p, int ticks) {
        p.addEffect(new MobEffectInstance(MobEffects.GLOWING, ticks, 0, false, false, true));
    }

    private static boolean behind(ServerPlayer attacker, ServerPlayer target) {
        return target.getViewVector(1).dot(attacker.position().subtract(target.position()).normalize()) < -0.5;
    }

    private static void firstAid(ServerPlayer player) {
        if (SREArmorPlayerComponent.KEY.get(player).getAllArmorCount() != 0) return;
        DreamHealthComponent hp = DreamHealthComponent.KEY.get(player);
        if (hp.currentHealth() > 0 && hp.currentHealth() < hp.effectiveMaxHealth()) {
            hp.setHealth(Math.min(hp.effectiveMaxHealth(), hp.currentHealth() + 12));
        }
    }

    void converted(ServerPlayer victim, PlayerState st) {
        if (st.ownedCards.contains(H_TRIBUTE)) nearby(victim, 10, false, p -> session.addDraftCharge(p, 30));
        if (st.ownedCards.contains(H_REFUGE)) nearby(victim, 8, false, p -> session.grantTemporaryShield(p, 1, 400));
        if (st.ownedCards.contains(H_FROSTWILL)) nearby(victim, 6, true, p ->
                p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 80, 2, false, false, true)));
        if (st.ownedCards.contains(H_BEQUEST)) {
            nearby(victim, 8, false, ally -> SREPlayerShopComponent.KEY.get(ally).addToBalance(35));
        }
    }

    void onDeath(ServerPlayer victim, PlayerState st, ServerPlayer killer, boolean melee) {
        if (!melee && st.ownedCards.contains(Z_DEATH_CRY)) {
            nearby(victim, 8, true, ally -> session.addRage(ally, 25));
        }
        if (killer == null) return;
        PlayerState k = session.state(killer.getUUID());
        if (k == null || !k.faction.isHumanAligned()) return;
        var cards = k.ownedCards;
        long now = killer.level().getGameTime();
        if (!melee) {
            if (cards.contains(H_RESUPPLY) && k.cards.trigger(H_RESUPPLY, now, 6)) nearby(killer, 6, false, p -> refill(p, 3));
            if (cards.contains(H_BANDAGE) && bare(killer) && k.cards.trigger(H_BANDAGE, now, 8)) firstAid(killer);
            return;
        }
        if (cards.contains(H_SPOILS)) nearby(killer, 8, false, p -> SREPlayerShopComponent.KEY.get(p).addToBalance(15));
        if (cards.contains(H_ENCORE) && k.cards.trigger(H_ENCORE, now, 30)) k.cards.rerolls++;
        if (cards.contains(H_HORN)) nearby(killer, 8, false, p -> speed(p, 80));
        if (cards.contains(H_FEAR)) nearby(victim, 5, true, p ->
                p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 40, 0, false, false, true)));
        if (cards.contains(H_RALLY)) {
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
        if (GameConstants.DeathReasons.GRENADE.equals(reason)) {
            if (cards.contains(H_NET)) {
                outline(victim, 120);
                victim.removeEffect(MobEffects.MOVEMENT_SPEED);
            }
            if (cards.contains(H_BLASTPACK) && st.cards.trigger(H_BLASTPACK, now, 10)) {
                nearby(attacker, 6, false, p -> refill(p, 4));
            }
            if (cards.contains(H_BEACON) && st.cards.trigger(H_BEACON, now, 8)) {
                cleanse(attacker);
                nearby(attacker, 5, false, BioCardEffects::cleanse);
            }
        }
        if (GameConstants.DeathReasons.GRENADE.equals(reason) && cards.contains(H_FLASHBANG)) {
            victim.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 40, 0, false, false, true));
        }
        if (GameConstants.DeathReasons.KNIFE.equals(reason)) {
            if (cards.contains(H_VAULT) && attacker.isShiftKeyDown() && st.cards.trigger(H_VAULT, now, 5)) {
                impulse(attacker, attacker.position().subtract(victim.position()), 0.8, 0.4);
            }
            int bonus = cards.contains(H_QUICKDRAW) && st.cards.consumeQuickdraw(victim.getUUID(), now) ? 25 : 0;
            if (cards.contains(H_CUT)) st.cards.markCut(victim.getUUID(), now);
            if (cards.contains(H_RIPOSTE) && st.cards.counter(victim.getUUID(), now)) bonus += 30;
            if (cards.contains(H_LEECH) && bare(attacker) && st.cards.trigger(H_LEECH, now, 5)) {
                DreamHealthComponent.KEY.get(attacker).restore(10);
            }
            if (cards.contains(H_PLUNGE) && attacker.fallDistance > 0 && st.cards.trigger(H_PLUNGE, now, 2)) bonus += 14;
            if (cards.contains(H_VEIL) && behind(attacker, victim) && st.cards.trigger(H_VEIL, now, 8)) {
                attacker.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 40, 0, false, false, true));
            }
            if (cards.contains(H_LAUNCH) && attacker.isSprinting() && st.cards.trigger(H_LAUNCH, now, 5)) {
                impulse(victim, victim.position().subtract(attacker.position()), 0.2, 0.65);
            }
            if (cards.contains(H_SIPHON) && (vst.terminator || vst.evolved) && st.cards.trigger(H_SIPHON, now, 6)) {
                session.addDraftCharge(attacker, 20);
            }
            if (cards.contains(H_CLEANBLADE)) cleanse(attacker);
            if (cards.contains(H_RING) && st.cards.trigger(H_RING, now, 7)) {
                nearby(victim, 4, true, p -> impulse(p, p.position().subtract(victim.position()), 0.8, 0.25));
            }
            if (cards.contains(H_FINISHER) && DreamHealthComponent.KEY.get(victim).currentHealth() * 4 <= vst.maxVirtualHp) bonus += 18;
            return bonus;
        }
        if (!GameConstants.DeathReasons.GUN_SHOT.equals(reason)) return 0;
        int bonus = vst.cards.receiveShot(attacker.getUUID(), now, cards.contains(H_CROSSFIRE), vst.ownedCards.contains(Z_STATIC));
        if (cards.contains(H_FOCUS) && st.cards.focused(victim.getUUID(), now)) bonus += 12;
        if (cards.contains(H_CUT) && st.cards.followUp(victim.getUUID(), now)) bonus += 20;
        if (cards.contains(H_FLAK) && !victim.onGround() && st.cards.trigger(H_FLAK, now, 1)) bonus += 10;
        if (cards.contains(H_FLARE) && st.cards.trigger(H_FLARE, now, 5)) outline(victim, 60);
        if (cards.contains(H_CHASE) && victim.isSprinting() && st.cards.trigger(H_CHASE, now, 6)) speed(attacker, 40);
        if (cards.contains(H_SHATTER) && victim.hasEffect(MobEffects.MOVEMENT_SLOWDOWN) && st.cards.trigger(H_SHATTER, now, 3)) {
            victim.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
            bonus += 16;
        }
        if (cards.contains(H_AMBUSH) && behind(attacker, victim) && st.cards.trigger(H_AMBUSH, now, 2)) bonus += 9;
        if (cards.contains(H_HUNTER) && vst.terminator && st.cards.trigger(H_HUNTER, now, 5)) session.addDraftCharge(attacker, 12);
        if (cards.contains(H_BACKBLAST) && !attacker.isShiftKeyDown() && attacker.distanceToSqr(victim) <= 9
                && st.cards.trigger(H_BACKBLAST, now, 6)) {
            impulse(attacker, attacker.position().subtract(victim.position()), 0.75, 0.32);
        }
        if (headshot) {
            if (cards.contains(H_SPOTTER) && st.cards.trigger(H_SPOTTER, now, 8)) nearby(victim, 5, true, p -> outline(p, 80));
            if (cards.contains(H_PAYDAY) && attacker.isShiftKeyDown() && st.cards.trigger(H_PAYDAY, now, 4)) {
                SREPlayerShopComponent.KEY.get(attacker).addToBalance(8);
            }
            if (cards.contains(H_MEDSHOT) && st.cards.trigger(H_MEDSHOT, now, 6)) nearby(attacker, 6, false, BioCardEffects::firstAid);
            if (cards.contains(H_BLACKOUT) && attacker.distanceToSqr(victim) > 144 && st.cards.trigger(H_BLACKOUT, now, 7)) {
                victim.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 30, 0, false, false, true));
            }
        }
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
            if (melee && attacker != null) {
                if (cards.contains(H_RIPOSTE)) st.cards.challenge(attacker.getUUID(), now);
                if (cards.contains(H_MIST) && st.cards.trigger(H_MIST, now, 8)) {
                    attacker.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 20, 0, false, false, true));
                }
                if (cards.contains(H_ESCAPE) && victim.isShiftKeyDown() && st.cards.trigger(H_ESCAPE, now, 6)) {
                    impulse(victim, victim.position().subtract(attacker.position()), 0.85, 0.35);
                }
            }
            if (cards.contains(H_SECONDWIND) && result.newHp() <= 30 && st.cards.trigger(H_SECONDWIND, now, 25)) {
                DreamHealthComponent.KEY.get(victim).restore(18);
            }
            if (cards.contains(H_SPRING) && result.shieldsAfter() == 0 && st.cards.trigger(H_SPRING, now, 6)) {
                victim.addEffect(new MobEffectInstance(MobEffects.JUMP, 60, 1, false, false, true));
            }
            if (result.shieldsBroken() == 0) return;
            if (cards.contains(H_CAPACITOR)) session.addDraftCharge(victim, 10 * result.shieldsBroken());
            if (cards.contains(H_SIREN)) nearby(victim, 8, true, p -> outline(p, 80));
            if (cards.contains(H_RELAYWALL) && result.shieldsAfter() == 0 && st.cards.trigger(H_RELAYWALL, now, 20)) {
                nearby(victim, 5, false, p -> {
                    if (bare(p)) session.grantTemporaryShield(p, 1, 240);
                });
            }
            if (cards.contains(H_RESCUE) && st.cards.trigger(H_RESCUE, now, 8)) {
                nearby(victim, 6, false, p -> {
                    p.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
                    speed(p, 40);
                });
            }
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
