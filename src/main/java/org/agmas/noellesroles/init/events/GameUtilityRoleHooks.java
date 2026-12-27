package org.agmas.noellesroles.init.events;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.event.AllowSpectatorPlayerInAreas;
import io.wifi.starrailexpress.event.GameUtilityEvents;
import io.wifi.starrailexpress.event.GameplayExtensionEvents;
import io.wifi.starrailexpress.game.GameConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.roles.innocence.fool.TarotAssemblyManager;
import org.agmas.noellesroles.game.roles.killer.manipulator.InControlCCA;
import org.agmas.noellesroles.game.roles.killer.warlock.WarlockDomainManager;
import org.agmas.noellesroles.game.roles.neutral.rival_blades.RivalBladesArena;
import org.agmas.noellesroles.game.roles.neutral.roulette_devil.RouletteDevilSessions;
import org.agmas.noellesroles.game.roles.shinjuku.ShinjukuDuel;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role_data.innocence.AdventurerRoleData;
import org.agmas.noellesroles.role_data.killer.ExecutionerRoleData;
import org.agmas.noellesroles.role_data.neutral.MercenaryRoleData;

import org.agmas.noellesroles.utils.ReplayEventLog;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** 原 GameUtils 职业注入的统一事件接线；按原配置顺序保留尝试击杀的副作用和取消行为。 */
public final class GameUtilityRoleHooks {
    private static boolean registered;
    private static final int MESSAGE_COOLDOWN_TICKS = 70;
    private static final Map<UUID, Map<ResourceLocation, Integer>> playerMessageCooldowns = new HashMap<>();
    private static final Set<ResourceLocation> DOMAIN_IMMUNE = Set.of(
            GameConstants.DeathReasons.FELL_OUT_OF_TRAIN,
            GameConstants.DeathReasons.CANNOT_SWIM,
            GameConstants.DeathReasons.LAVA,
            GameConstants.DeathReasons.DEATH_IN_DARKNESS);
    /** 魔术师可致死的枪击死因；零一五使用独立死因，其余枪械统一走左轮死因。 */
    private static final Set<ResourceLocation> MAGICIAN_GUN_DEATH_REASONS = Set.of(
            GameConstants.DeathReasons.REVOLVER,
            GameConstants.DeathReasons.ZERO_ONE_FIVE);

    private GameUtilityRoleHooks() {
    }

    /** 由游戏工具的初始化入口调用一次，不在对局或玩家实例上注册。 */
    public static void register() {
        if (registered) return;
        registered = true;
        AllowSpectatorPlayerInAreas.EVENT.register(GameUtilityRoleHooks::allowSpectatingInActiveDomain);
        GameUtilityEvents.BEFORE_INITIALIZE.register(PlayerResetHooks::beforeInitialize);
        GameUtilityEvents.AFTER_RESET.register(PlayerResetHooks::afterReset);
        GameUtilityEvents.BEFORE_KILL.register((victim, body, killer, reason, force) ->
                !(victim instanceof ServerPlayer player
                        && org.agmas.noellesroles.content.effects.TrueDreamManager.isImmersed(player)));
        GameUtilityEvents.BEFORE_KILL.register(GameUtilityRoleHooks::environmentalImmunity);
        // 冒险家环境免疫的入口级拦截：ALLOW_KILL_ENTRY 早于击杀 / 存活回放的写入，
        // 在这里挡下无玩家击杀者的环境致死，回放时间线不会被同一条环境击杀反复刷屏；仅对开启环境免疫的职业生效。
        GameplayExtensionEvents.ALLOW_KILL_ENTRY.register(GameUtilityRoleHooks::environmentalImmunityEntry);
        GameUtilityEvents.BEFORE_KILL.register(GameUtilityRoleHooks::executionerConfirm);
        GameUtilityEvents.BEFORE_KILL.register(GameUtilityRoleHooks::increaseMoney);
        GameUtilityEvents.BEFORE_KILL.register(GameUtilityRoleHooks::jesterJest);
        GameUtilityEvents.BEFORE_KILL.register((victim, body, killer, reason, force) ->
                !force || !InControlCCA.blockHazardDeathIfControlled(victim, reason));
        GameUtilityEvents.BEFORE_KILL.register(GameUtilityRoleHooks::mercenaryConfirm);
        GameUtilityEvents.BEFORE_KILL.register(GameUtilityRoleHooks::magicianGunOnly);
        GameUtilityEvents.BEFORE_KILL.register((victim, body, killer, reason, force) ->
                reason == null || victim == null || !DOMAIN_IMMUNE.contains(reason)
                        || !WarlockDomainManager.isInDomain(victim.getUUID()));
    }

    private static boolean allowSpectatingInActiveDomain(Player player) {
        if (!(player instanceof ServerPlayer spectator) || !spectator.isSpectator()) return false;
        ServerLevel level = spectator.serverLevel();
        if (isInActiveSpectatorDomain(level, spectator.position())) return true;

        Entity camera = spectator.getCamera();
        return camera != spectator && camera.level() == level && camera.isAlive()
                && level.getEntity(camera.getId()) == camera
                && isInActiveSpectatorDomain(level, camera.position());
    }

    private static boolean isInActiveSpectatorDomain(ServerLevel level, Vec3 pos) {
        return RivalBladesArena.contains(level, pos)
                || RouletteDevilSessions.containsActiveRoom(level, pos)
                || WarlockDomainManager.containsActiveDomain(level, pos)
                || TarotAssemblyManager.containsActiveMeeting(level, pos)
                || ShinjukuDuel.containsActive(level, pos);
    }

    /**
     * 魔术师：只有枪击死因能致人死亡。
     *
     * <p>非枪击死因（刀 / 手雷 / 飞斧 / 陷阱 / 其它职业能力等）照常命中、照常产生伤害与音效，
     * 但不会让目标进入死亡流程；强制死亡（{@code force}，如虚空、巫毒、代码处决）、列车碾压
     * 和误杀平民惩罚死亡不受此限制。判定放在 {@code BEFORE_KILL}，比 {@code allowDeath} /
     * {@code AllowPlayerDeathWithKiller} 更早，且不会因命中时切换手持物而改变结果。</p>
     */
    private static boolean magicianGunOnly(Player victim, boolean spawnBody, Player killer,
            ResourceLocation reason, boolean force) {
        if (force || victim == null || killer == null || victim == killer || victim.level() == null) return true;
        if (GameConstants.DeathReasons.FELL_OUT_OF_TRAIN.equals(reason)
                || GameConstants.DeathReasons.SHOT_INNOCENT.equals(reason)) return true;
        var game = SREGameWorldComponent.KEY.get(victim.level());
        if (game == null || !game.isRole(killer, ModRoles.MAGICIAN)) return true;
        if (MAGICIAN_GUN_DEATH_REASONS.contains(reason)) return true;
        killer.displayClientMessage(Component.translatable("message.magician.revolver_only")
                .withStyle(net.minecraft.ChatFormatting.DARK_RED), true);
        return false;
    }

    private static boolean environmentalImmunity(Player victim, boolean spawnBody, Player killer,
            ResourceLocation reason, boolean force) {
        // 激光轰击装置刻意走非强制击杀（护盾 / 复活等玩法规则照常生效），但它和机关方块一样属于场景环境危害，
        // 因此「无击杀者的激光穿透」也纳入冒险家的环境免疫拦截范围。
        boolean sceneHazard = force
                || (killer == null && GameConstants.DeathReasons.LASER_PENETRATE.equals(reason));
        if (!sceneHazard || !AdventurerRoleData.isEnvironmentalDeath(reason)
                || !(victim instanceof ServerPlayer sp)) return true;
        if (!hasEnvironmentalImmunity(sp, reason)) return true;
        notifyEnvironmentalImmunity(sp, reason);
        return false;
    }

    /**
     * 冒险家环境免疫的入口级拦截：{@code ALLOW_KILL_ENTRY} 早于击杀 / 存活回放的写入，
     * 在这里挡下环境致死，回放时间线不会被「被击杀 / 成功存活」条目反复刷屏。
     *
     * <p>只拦没有玩家击杀者的环境致死（机关、激光、溺水等）以及强制死亡时的场景危害；
     * 有玩家击杀者的同名死因（枪械、手雷、职业技能等）照常结算，判定口径与
     * {@link #environmentalImmunity} 保持一致。仅对开启了环境免疫的职业（冒险家）生效。</p>
     */
    private static boolean environmentalImmunityEntry(Player victim, boolean spawnBody, Player killer,
            ResourceLocation reason, boolean force) {
        if (!force && killer != null) return true;
        if (!AdventurerRoleData.isEnvironmentalDeath(reason)) return true;
        if (!(victim instanceof ServerPlayer sp)) return true;
        if (!hasEnvironmentalImmunity(sp, reason)) return true;
        notifyEnvironmentalImmunity(sp, reason);
        return false;
    }

    /** 该玩家当前职业是否免疫这次环境致死（只有开启环境免疫的职业，即冒险家，才会命中）。 */
    private static boolean hasEnvironmentalImmunity(ServerPlayer sp, ResourceLocation reason) {
        if (!AdventurerRoleData.isEnvironmentalDeath(reason)) return false;
        var game = SREGameWorldComponent.KEY.get(sp.level());
        if (game == null) return false;
        SRERole role = game.getRole(sp);
        return role != null && role.hasEnvironmentalImmunity();
    }

    /**
     * 提示本次环境致死已被免疫。保留旧逻辑：冷却随拦截次数推进，而不是擅自改成 tick 计时，
     * 避免持续性危害（如喷火装置、雾区）的提示刷屏。
     */
    private static void notifyEnvironmentalImmunity(ServerPlayer sp, ResourceLocation reason) {
        var cooldowns = playerMessageCooldowns.computeIfAbsent(sp.getUUID(), k -> new HashMap<>());
        if (!cooldowns.containsKey(reason)) {
            cooldowns.put(reason, MESSAGE_COOLDOWN_TICKS);
            sp.displayClientMessage(Component.translatable("message.noellesroles.adventurer.immunity")
                    .withStyle(net.minecraft.ChatFormatting.GREEN), true);
        }
        cooldowns.replaceAll((k, v) -> Math.max(0, v - 1));
        cooldowns.values().removeIf(v -> v <= 0);
    }

    private static boolean executionerConfirm(Player victim, boolean spawnBody, Player killer,
            ResourceLocation reason, boolean force) {
        var world = victim.level();
        if (world == null || killer == null) return true;
        var game = SREGameWorldComponent.KEY.get(world);
        if (game == null) return true;
        if (game.isRole(killer, ModRoles.EXECUTIONER)) {
            var data = RoleData.getNullable(ExecutionerRoleData.class, killer);
            if (data != null && data.target != null && data.target.equals(victim.getUUID())) {
                data.assignRandomTarget();
                data.sync();
            }
        }
        if (force) return true;
        var role = game.getRole(killer);
        if (role == null) return true;
        if (victim != null && role.getIdentifier().equals(ModRoles.EXECUTIONER_ID)) {
            if (ExecutionerRoleData.isInFrenzy(killer)) return true;
            var data = RoleData.getNullable(ExecutionerRoleData.class, killer);
            if (data != null && data.target != null && !data.target.equals(victim.getUUID())) return false;
        }
        return true;
    }

    private static boolean increaseMoney(Player victim, boolean spawnBody, Player killer,
            ResourceLocation reason, boolean force) {
        if (killer != null) {
            var game = SREGameWorldComponent.KEY.get(victim.level());
            if (game.isRole(victim, ModRoles.CONDUCTOR) && !game.isInnocent(killer)) {
                SREPlayerShopComponent.KEY.get(killer).addToBalance(100);
            }
        }
        return true;
    }

    /**
     * 小丑被好人击杀时改为进入狂暴。
     *
     * <p>这里是狂暴的<b>真正触发点</b>：{@code BEFORE_KILL} 早于 {@code allowDeath} /
     * {@code AllowPlayerDeathWithKiller}，返回 {@code false} 后整条死亡结算链直接终止，
     * {@code NRDeathEvents} 里那份 {@code AllowPlayerDeathWithKiller} 分支不会再执行。
     * 所以回放记录必须写在这里，否则游戏里狂暴正常生效、回放时间线却什么都没有。</p>
     */
    private static boolean jesterJest(Player victim, boolean spawnBody, Player killer,
            ResourceLocation reason, boolean force) {
        if (killer != null && !force) {
            var game = SREGameWorldComponent.KEY.get(victim.level());
            if (game.isRole(victim, ModRoles.JESTER) && !game.isRole(killer, ModRoles.JESTER)
                    && game.isInnocent(killer)) {
                var psycho = SREPlayerPsychoComponent.KEY.get(victim);
                if (psycho.getPsychoTicks() <= 0) {
                    // 回放记录：先记录再切换狂暴状态，解析玩家显示文本失败时回退为纯名字，避免事件丢失。
                    ReplayEventLog.recordPlayers("replay.event.jester.berserk", killer, victim);
                    psycho.startPsycho_time(GameConstants.getInTicks(0, 45), 0, true);
                    SREGameWorldComponent.getInstance(victim).refreshPsychoCount(true);
                    return false;
                }
            }
        }
        return true;
    }

    private static boolean mercenaryConfirm(Player victim, boolean spawnBody, Player killer,
            ResourceLocation reason, boolean force) {
        if (killer == null || victim == null || victim.level() == null) return true;
        var game = SREGameWorldComponent.KEY.get(victim.level());
        if (game == null || !game.isRole(killer, ModRoles.MERCENARY)) return true;
        var mercenary = RoleData.getNullable(MercenaryRoleData.class, killer);
        if (mercenary == null) return true;
        boolean isContractTarget = mercenary.isContractTarget(victim);
        boolean isForcedTarget = mercenary.isForcedTarget(victim);
        boolean canKillAnyone = killer instanceof ServerPlayer sk
                && org.agmas.noellesroles.game.roles.neutral.leader.LeaderFollowerEffects
                        .mercenaryCanKillAnyone(sk, victim);
        if (!isContractTarget && !isForcedTarget && !canKillAnyone) {
            killer.displayClientMessage(Component.translatable("message.noellesroles.mercenary.invalid_target"), true);
            return false;
        }
        return true;
    }
}
