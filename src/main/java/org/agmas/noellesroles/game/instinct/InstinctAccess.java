package org.agmas.noellesroles.game.instinct;

import io.wifi.starrailexpress.api.SREGameModes;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.cca.SREGameTimeComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.noellesroles.component.DeathPenaltyComponent;
import org.agmas.noellesroles.content.block.scene.FogZoneBlock;
import org.agmas.noellesroles.game.dragon.DragonData;
import org.agmas.noellesroles.game.modes.biohazard.role.BiohazardRoles;
import org.agmas.noellesroles.game.modes.breach.BreachMode;
import org.agmas.noellesroles.game.modifier.NRModifiers;
import org.agmas.noellesroles.game.roles.neutral.monokuma.MonokumaEventHandler;
import org.agmas.noellesroles.game.roles.neutral.pelican.PelicanManager;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role.touhou.THRedHouseRoles;
import org.agmas.noellesroles.role.vigilante.DictatorRole;
import org.agmas.noellesroles.role_data.innocence.TomatoHeadRoleData;
import org.agmas.noellesroles.role_data.killer.MaChenXuRoleData;
import org.agmas.noellesroles.role_data.killer.ManipulatorRoleData;
import org.agmas.noellesroles.role_data.neutral.Agent47RoleData;
import org.agmas.noellesroles.role_data.neutral.AmonRoleData;
import org.agmas.noellesroles.role_data.neutral.PelicanRoleData;
import org.agmas.noellesroles.role_data.neutral.PhantomSpiritRoleData;
import org.agmas.noellesroles.role_data.special.BetterVigilanteRoleData;
import pro.fazeclan.river.stupid_express.constants.SERoles;

/** 发包前用真实玩家校验权限和隐匿状态。远端只有坐标，不能依赖客户端还原目标身上的效果。 */
final class InstinctAccess {
    private InstinctAccess() {}

    static boolean canReceive(SREGameWorldComponent game, ServerPlayer viewer) {
        var level = viewer.serverLevel();
        if (!viewer.isAlive() || viewer.hasEffect(ModEffects.NO_INSTINCT) || viewer.hasEffect(ModEffects.EERIE_DOMAIN)
                || PelicanManager.isStashed(viewer) || !level.hasChunkAt(viewer.blockPosition())
                || level.getBlockState(viewer.blockPosition()).getBlock() instanceof FogZoneBlock
                || level.getBlockState(BlockPos.containing(viewer.getEyePosition())).getBlock() instanceof FogZoneBlock) return false;
        for (var player : level.players()) {
            if (!game.isRole(player, ModRoles.MANIPULATOR)) continue;
            var data = RoleData.getNullable(ManipulatorRoleData.class, player);
            if (data != null && data.isControlling && viewer.getUUID().equals(data.target)) return false;
        }
        if (GameUtils.isPlayerSpectatingOrCreative(viewer)) {
            return !(game.getGameMode() instanceof BreachMode) && !DeathPenaltyComponent.hasPenalty(viewer);
        }
        if (!GameUtils.isPlayerAliveAndSurvival(viewer) || (DragonData.isDragon(viewer) && !DragonData.unlocked(viewer))) return false;
        var role = game.getRole(viewer);
        if (role == null) return false;
        if (game.isRole(viewer, ModRoles.BETTER_VIGILANTE)) {
            var data = RoleData.getNullable(BetterVigilanteRoleData.class, viewer);
            if (data != null && data.lastStandActivated) return true;
        }
        return role.canUseInstinct(viewer)
                && (!role.getToggledOnInstinctType().isNone() || role == ModRoles.AMON || role == ModRoles.AGENT47)
                && !game.isRole(viewer, ModRoles.CUCKOO) && !game.isRole(viewer, ModRoles.BARBARIAN);
    }

    static boolean isTarget(SREGameWorldComponent game, ServerPlayer target) {
        return target.isAlive() && !target.isSpectator() && !target.isCreative() && game.getRole(target) != null
                && !target.hasEffect(ModEffects.INSTINCT_CONCEAL) && !PelicanManager.isStashed(target)
                && !MonokumaEventHandler.isMonokumaBearForm(target);
    }

    static boolean canSee(SREGameWorldComponent game, ServerPlayer viewer, ServerPlayer target) {
        var role = game.getRole(viewer);
        var other = game.getRole(target);
        boolean infected = other == BiohazardRoles.BIO_INFECTED || other == BiohazardRoles.BIO_TERMINATOR;
        if (infected && (role == BiohazardRoles.BIO_HUMAN || role == BiohazardRoles.BIO_GHOST_HUNTER)) return false;
        if (target.isInvisible() && (infected || other == BiohazardRoles.BIO_HUMAN
                || other == BiohazardRoles.BIO_GHOST_HUNTER || other == ModRoles.SALTED_FISH)) return false;
        if (GameUtils.isPlayerSpectatingOrCreative(viewer)) return true;
        if (other.getToggledOnBeSeenInstinctType().isNone() || other == ModRoles.GHOST || other == ModRoles.CANDLE_BEARER
                || other == ModRoles.PRANKSTER || other == ModRoles.GAMBLER) return false;
        if (game.getGameMode().identifier.equals(SREGameModes.HIDE_AND_SEEK_MODE.identifier)) {
            return viewer.hasEffect(MobEffects.GLOWING) || (game.isKillerTeam(target)
                    && (game.isKillerTeam(viewer) || viewer.hasEffect(ModEffects.SAFE_TIME)));
        }
        if (game.isKillerTeam(viewer)) {
            if (other == ModRoles.MERCENARY || target.hasEffect(ModEffects.NOSTALGIST_BACKWORLD)
                    || TomatoHeadRoleData.isTomatoForm(target)
                    || (other == ModRoles.PHANTOM_SPIRIT && !PhantomSpiritRoleData.isRidingPlayer(target))
                    || (other == THRedHouseRoles.FURANDORU && SREGameTimeComponent.KEY.get(viewer.level()).getTime()
                            >= GameConstants.getFurandoruSafeLine())) return false;
            if (role == ModRoles.BANDIT || role == ModRoles.MA_CHEN_XU) {
                boolean ally = game.isKillerTeam(target) || (other == ModRoles.CONDUCTOR
                        && WorldModifierComponent.KEY.get(viewer.level()).isModifier(target, NRModifiers.LOST_WAY));
                if (role == ModRoles.BANDIT && viewer.distanceToSqr(target) >= 100) return ally && other != ModRoles.LOST_KILLER;
                var data = RoleData.getNullable(MaChenXuRoleData.class, viewer);
                if (data != null && data.otherworldActive && !ally) return false;
            }
        }
        if (role == ModRoles.AGENT47) {
            var data = RoleData.getNullable(Agent47RoleData.class, viewer);
            return data != null && data.isExplicitTarget(target.getUUID());
        }
        if (role == ModRoles.AMON) {
            var data = RoleData.getNullable(AmonRoleData.class, viewer);
            return data != null && data.isServerMarked(target.getUUID());
        }
        double distance = viewer.distanceToSqr(target);
        if (role == ModRoles.CANDLE_BEARER || role == SERoles.ARSONIST) return distance <= 40 * 40;
        if (role == ModRoles.DOOMED_SINNER || role == ModRoles.NURSE) return distance <= 30 * 30;
        if (role == ModRoles.RECORDER || role == ModRoles.LEAD_ACTOR) return distance <= 20 * 20;
        if (role == ModRoles.PELICAN) return distance <= PelicanRoleData.INSTINCT_RANGE * PelicanRoleData.INSTINCT_RANGE;
        if (role == ModRoles.DICTATOR) return distance <= DictatorRole.INSTINCT_RANGE_SQR;
        return true;
    }
}
