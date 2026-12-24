package org.agmas.noellesroles.game.penalty;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.custommodifier.CustomModifierRuntime;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.component.DeathPenaltyComponent;
import org.agmas.noellesroles.component.DefibrillatorComponent;
import org.agmas.noellesroles.content.effects.DreamLoopManager;
import org.agmas.noellesroles.game.command_block.CommandBlockDirector;
import org.agmas.noellesroles.game.dragon.DragonData;
import org.agmas.noellesroles.game.fake_steve.FakeSteveDirector;
import org.agmas.noellesroles.game.halloween.HalloweenCombat;
import org.agmas.noellesroles.game.halloween.pumpkin.PumpkinSpiritHandler;
import org.agmas.noellesroles.game.modes.biohazard.session.BiohazardSessions;
import org.agmas.noellesroles.game.modes.breach.BreachMode;
import org.agmas.noellesroles.game.modifier.refugee.LooseEndSpectatorRules;
import org.agmas.noellesroles.game.roles.killer.ma_chen_xu.SackGhostItems;
import org.agmas.noellesroles.game.roles.neutral.pelican.PelicanManager;
import org.agmas.noellesroles.game.roles.vigilante.returnvigilante.ReturnVigilantePlayerComponent;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role.bouns.BounsRoles;
import org.agmas.noellesroles.role_data.killer.NiaoshoushouRoleData;
import org.agmas.noellesroles.role_data.neutral.BeeFamilyRoleData;
import org.agmas.noellesroles.role_data.neutral.CockroachRoleData;
import org.agmas.noellesroles.role_data.neutral.DoomedSinnerRoleData;
import org.agmas.noellesroles.role_data.neutral.MonokumaRoleData;
import pro.fazeclan.river.stupid_express.constants.SERoles;
import pro.fazeclan.river.stupid_express.modifier.refugee.cca.RefugeeComponent;

/** 只限制原版旁观者菜单，不干涉技能附魂、选房复生或服务端回溯。 */
public final class SpectatorTeleportRules {
    private SpectatorTeleportRules() {}

    public static boolean blocked(ServerPlayer player) {
        if (!player.isSpectator()) return false;
        if (PelicanManager.isStashed(player)) return true;
        var game = SREGameWorldComponent.KEY.get(player.level());
        if (!game.isRunning()) return false;
        var penalty = DeathPenaltyComponent.KEY.get(player);
        if (penalty.isRewinding() || penalty.limitCameraUUID != null || penalty.limitPos != null) return true;

        // 亡命徒时刻前已经死亡的普通观众没有存活快照，不能只看全局时刻开关。
        var refugee = RefugeeComponent.KEY.get(player.level());
        if (LooseEndSpectatorRules.isTemporarilySuspended(player)
                || ((refugee.isAnyRevivals || refugee.isPendingRestore) && refugee.players_stats.containsKey(player.getUUID()))) return true;
        if (ReturnVigilantePlayerComponent.isTrulyDead(player) || SREAbilityPlayerComponent.KEY.get(player).hasExited()) return false;
        if (DoomedSinnerRoleData.canStillReviveByOwnRules(player)) return true;
        if (SackGhostItems.isFinalDeath(player)) return false;
        if (ReturnVigilantePlayerComponent.KEY.get(player).shouldHoldStickyPenalty()
                || ReturnVigilantePlayerComponent.isPendingNormalRevive(player)
                || refugee.awaitingRevival(player.getUUID()) || DreamLoopManager.active(player)
                || CustomModifierRuntime.hasPendingRevival(player.getUUID())
                || HalloweenCombat.hasPendingRevival(player) || FakeSteveDirector.hasPendingRevival(player)
                || org.agmas.noellesroles.game.roles.shinjuku.ShinjukuDuel.awaitingSelfRevival(player)) return true;

        if (game.getGameMode() instanceof BreachMode) return BreachMode.awaitingNextRound(player);
        var bio = BiohazardSessions.active(player.serverLevel());
        if (bio != null) {
            var state = bio.state(player.getUUID());
            return state != null && !state.permanentlyDead && state.respawnAtTick > 0;
        }
        SRERole role = game.getRole(player);
        if (role == null) return false;
        if (penalty.hasPenalty() || role == ModRoles.ECHO_LISTENER || PumpkinSpiritHandler.isSpirit(player)
                || CommandBlockDirector.awaitingRevival(player, role)) return true;
        var cockroach = RoleData.getNullable(CockroachRoleData.class, player);
        if (cockroach != null && cockroach.egg.pendingRevival()) return true;
        var bird = RoleData.getNullable(NiaoshoushouRoleData.class, player);
        if (bird != null && bird.canReviveWithFamily()) return true;
        return canBeBroughtBack(player, role, game);
    }

    private static boolean canBeBroughtBack(ServerPlayer player, SRERole role, SREGameWorldComponent game) {
        boolean canRaiseBody = false;
        for (ServerPlayer other : player.serverLevel().players()) {
            if (other.isSpectator() || !GameUtils.isPlayerAliveAndSurvival(other)) continue;
            SRERole helper = game.getRole(other);
            if (helper == null) continue;
            if (role == ModRoles.EVIL_DRAGON && helper == ModRoles.DRAGON_BOY && DragonData.hasFallenMate(other)) return true;
            if ((role == ModRoles.ANATMAN && helper == ModRoles.ASATYA)
                    || (role == ModRoles.ASATYA && helper == ModRoles.ANATMAN)) return true;
            if (helper == BounsRoles.BEE_QUEEN) {
                var bee = RoleData.getNullable(BeeFamilyRoleData.class, other);
                if (bee != null && player.getUUID().equals(bee.markTarget)) return true;
            }
            if (helper == ModRoles.MONOKUMA) {
                var bear = RoleData.getNullable(MonokumaRoleData.class, other);
                if (bear != null && bear.frenzyVictims.stream().anyMatch(v -> player.getUUID().equals(v.uuid()))) return true;
            }
            canRaiseBody |= helper == SERoles.NECROMANCER || helper == BounsRoles.CAT_NECROMANCER
                    || helper == ModRoles.MUSTARD || helper == ModRoles.SKELETON || helper == BounsRoles.BEE_QUEEN;
        }
        if (!canRaiseBody) return false;
        var body = DefibrillatorComponent.findPlayerBodyEntity(player);
        return body != null && !body.isNonInteractable() && !body.getComponent().isFakeBody;
    }
}
