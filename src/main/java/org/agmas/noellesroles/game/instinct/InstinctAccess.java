package org.agmas.noellesroles.game.instinct;

import io.wifi.starrailexpress.api.ExtendedPlayerSight;
import io.wifi.starrailexpress.api.SREGameModes;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.cca.SREGameTimeComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.modes.funny.nianshou.SRENianShouGameMode;
import io.wifi.starrailexpress.game.roles.SpecialGameModeRoles;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.noellesroles.component.DeathPenaltyComponent;
import org.agmas.noellesroles.component.GhostStateComponent;
import org.agmas.noellesroles.content.block.scene.FogZoneBlock;
import org.agmas.noellesroles.game.dragon.DragonData;
import org.agmas.noellesroles.game.modes.biohazard.role.BiohazardRoles;
import org.agmas.noellesroles.game.modes.breach.BreachMode;
import org.agmas.noellesroles.game.modifier.NRModifiers;
import org.agmas.noellesroles.game.roles.neutral.monokuma.MonokumaEventHandler;
import org.agmas.noellesroles.game.roles.neutral.pelican.PelicanManager;
import org.agmas.noellesroles.game.roles.neutral.roulette_devil.RouletteDevilRole;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role.touhou.THRedHouseRoles;
import org.agmas.noellesroles.role.vigilante.DictatorRole;
import org.agmas.noellesroles.role_data.innocence.TomatoHeadRoleData;
import org.agmas.noellesroles.role_data.killer.MaChenXuRoleData;
import org.agmas.noellesroles.role_data.killer.ManipulatorRoleData;
import org.agmas.noellesroles.role_data.killer.WraithAssassinRoleData;
import org.agmas.noellesroles.role_data.neutral.Agent47RoleData;
import org.agmas.noellesroles.role_data.neutral.AmonRoleData;
import org.agmas.noellesroles.role_data.neutral.PelicanRoleData;
import org.agmas.noellesroles.role_data.neutral.PhantomSpiritRoleData;
import org.agmas.noellesroles.role_data.special.BetterVigilanteRoleData;
import org.agmas.noellesroles.role_data.neutral.DaywalkerRoleData;
import org.agmas.noellesroles.role_data.vigilante.GhostEyeDomain;
import pro.fazeclan.river.stupid_express.constants.SERoles;
import java.util.function.Function;

/** 发包前用真实玩家校验权限和隐匿状态。远端只有坐标，不能依赖客户端还原目标身上的效果。 */
public final class InstinctAccess {
    private InstinctAccess() {}

    private static boolean unrestricted(SREGameWorldComponent game, ServerPlayer viewer) {
        var level = viewer.serverLevel();
        // 诡域内只看同域的原版跟踪实体，不申请域外远视或直觉坐标。
        if (GhostEyeDomain.contains(viewer)) return false;
        if (!viewer.isAlive() || viewer.hasEffect(ModEffects.NO_INSTINCT) || viewer.hasEffect(ModEffects.EERIE_DOMAIN)
                || PelicanManager.isStashed(viewer) || !level.hasChunkAt(viewer.blockPosition())
                || level.getBlockState(viewer.blockPosition()).getBlock() instanceof FogZoneBlock
                || level.getBlockState(BlockPos.containing(viewer.getEyePosition())).getBlock() instanceof FogZoneBlock) return false;
        for (var player : level.players()) {
            if (!game.isRole(player, ModRoles.MANIPULATOR)) continue;
            var data = RoleData.getNullable(ManipulatorRoleData.class, player);
            if (data != null && data.isControlling && viewer.getUUID().equals(data.target)) return false;
        }
        return true;
    }

    static boolean canReceive(SREGameWorldComponent game, ServerPlayer viewer) {
        if (!unrestricted(game, viewer)) return false;
        if (GameUtils.isPlayerSpectatingOrCreative(viewer)) {
            return !(game.getGameMode() instanceof BreachMode) && !DeathPenaltyComponent.hasPenalty(viewer);
        }
        if (!GameUtils.isPlayerAliveAndSurvival(viewer) || (DragonData.isDragon(viewer) && !DragonData.unlocked(viewer))) return false;
        var role = game.getRole(viewer);
        if (role == null) return false;
        if (game.getGameMode() instanceof SRENianShouGameMode && role == SpecialGameModeRoles.NIAN_HUNTER) {
            return !viewer.hasEffect(ModEffects.SAFE_TIME);
        }
        if (game.isRole(viewer, ModRoles.BETTER_VIGILANTE)) {
            var data = RoleData.getNullable(BetterVigilanteRoleData.class, viewer);
            if (data != null && data.lastStandActivated) return true;
        }
        return role.canUseInstinct(viewer)
                && (!role.getToggledOnInstinctType().isNone() || role == ModRoles.AMON || role == ModRoles.AGENT47)
                && !game.isRole(viewer, ModRoles.CUCKOO) && !game.isRole(viewer, ModRoles.BARBARIAN);
    }

    static boolean hasSight(SREGameWorldComponent game, Player viewer) {
        var role = game.getRole(viewer);
        return role != null && ExtendedPlayerSight.isRegistered(role.identifier())
                && viewer.isAlive() && !viewer.isSpectator() && !viewer.isCreative()
                && GameUtils.isPlayerAliveAndSurvival(viewer) && !viewer.hasEffect(MobEffects.BLINDNESS)
                && !viewer.hasEffect(MobEffects.DARKNESS);
    }

    static boolean canReceiveSight(SREGameWorldComponent game, ServerPlayer viewer) {
        return hasSight(game, viewer) && unrestricted(game, viewer) && viewer.getCamera() == viewer;
    }

    /** 未跟踪玩家所在的区块客户端可能完全没有，遮挡必须由服务端判断。 */
    static boolean visible(ServerPlayer viewer, ServerPlayer target) {
        if (hiddenFromViewer(viewer, target)) return false;
        var from = viewer.getEyePosition();
        var to = target.getBoundingBox().getCenter();
        var ray = new ClipContext(from, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, viewer);
        var level = viewer.serverLevel();
        // 仅遍历射线穿过的区块。路径上没有区块数据就视为遮挡，绝不因远视加载区块。
        return clearSight(from, to, pos -> {
            var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
            if (chunk == null) return null;
            var state = chunk.getBlockState(pos);
            return ray.getBlockShape(state, level, pos);
        });
    }

    static boolean clearSight(Vec3 from, Vec3 to, Function<BlockPos, VoxelShape> visualShape) {
        return BlockGetter.traverseBlocks(from, to, visualShape, (shapes, pos) -> {
            var shape = shapes.apply(pos);
            if (shape == null) return Boolean.FALSE;
            return shape.isEmpty() || shape.clip(from, to, pos) == null ? null : Boolean.FALSE;
        }, shapes -> Boolean.TRUE);
    }

    /** 位置快照不携带药水或组件；两条远距通道都必须在真实目标上先检查，补画时再复核。 */
    public static boolean hiddenFromRange(SREGameWorldComponent game, Player target) {
        return target.isInvisible() || target.hasEffect(MobEffects.INVISIBILITY)
                || target.hasEffect(ModEffects.GHOST_STATE) || GhostStateComponent.KEY.get(target).isGhostState()
                || target.hasEffect(ModEffects.INSTINCT_CONCEAL)
                // 幽灵亡命徒以隐身时长作为生命，续期和跟踪切换期间不能依赖药水标志。
                || game.isRole(target, SpecialGameModeRoles.GHOST_LOOSE_END);
    }

    private static boolean hiddenFromViewer(ServerPlayer viewer, ServerPlayer target) {
        return !target.broadcastToPlayer(viewer) || target.isInvisibleTo(viewer)
                || (RouletteDevilRole.isDevil(target) && !RouletteDevilRole.canSee(viewer, target))
                || (target.hasEffect(ModEffects.WRAITH_DIMENSION) && !target.hasEffect(ModEffects.WRAITH_MANIFEST)
                        && !WraithAssassinRoleData.canPerceiveWraith(viewer));
    }

    /** 仅限制直觉，不把免疫直觉的普通可见玩家变成隐身玩家。 */
    public static boolean hiddenFromInstinct(SREGameWorldComponent game, Player viewer, Player target) {
        var other = game.getRole(target);
        if (other == null) return true;
        if (GameUtils.isPlayerSpectatingOrCreative(viewer)) return false;
        if (other == ModRoles.GHOST || other == ModRoles.CANDLE_BEARER || other == ModRoles.PRANKSTER
                || other == ModRoles.GAMBLER || (other == ModRoles.DAYWALKER
                && viewer.distanceToSqr(target) > DaywalkerRoleData.XRAY_RANGE * DaywalkerRoleData.XRAY_RANGE)) return true;
        return other.getToggledOnBeSeenInstinctType().getTrueInstinct(viewer, target, game.getRole(viewer), other).isNone();
    }

    static boolean isTarget(SREGameWorldComponent game, ServerPlayer target) {
        return !GhostEyeDomain.contains(target) && target.isAlive() && !target.isSpectator() && !target.isCreative()
                && game.getRole(target) != null
                && !hiddenFromRange(game, target) && !PelicanManager.isStashed(target)
                && !MonokumaEventHandler.isMonokumaBearForm(target);
    }

    static boolean canSee(SREGameWorldComponent game, ServerPlayer viewer, ServerPlayer target) {
        var role = game.getRole(viewer);
        var other = game.getRole(target);
        boolean infected = other == BiohazardRoles.BIO_INFECTED || other == BiohazardRoles.BIO_TERMINATOR;
        if (infected && (role == BiohazardRoles.BIO_HUMAN || role == BiohazardRoles.BIO_GHOST_HUNTER)) return false;
        if (hiddenFromViewer(viewer, target) || hiddenFromInstinct(game, viewer, target)) return false;
        if (GameUtils.isPlayerSpectatingOrCreative(viewer)) return true;
        if (game.getGameMode() instanceof SRENianShouGameMode hunt) return hunt.canTrack(viewer, target);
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
