package io.wifi.starrailexpress.game.modes.funny;

import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import net.minecraft.world.effect.MobEffects;
import org.agmas.harpymodloader.commands.RoleCountManager;
import org.agmas.harpymodloader.Harpymodloader;
import org.agmas.harpymodloader.modded_murder.ForcedRolePlanner;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.util.SRENetworkMessageUtils;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.SREGameRoundEndComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SRERoleWorldComponent;
import io.wifi.starrailexpress.cca.gamemode.CustomRoleGameModeTeamsPlayerComponent;
import io.wifi.starrailexpress.api.RoleDisplayDisguise;
import io.wifi.starrailexpress.cca.gamemode.CustomRoleGameModeWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.GameUtils.WinStatus;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.harpymodloader.modded_murder.PlayerRoleWeightManager;
import org.agmas.noellesroles.game.roles.killer.navigator.NavigatorRole;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.utils.RoleUtils;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;

import java.util.*;

/**
 * 黑暗自选模式
 * 己方阵营	对方阵营	己方胜利条件(不影响对方)
 * 好人	好人	随好人获胜
 * 好人	狼人	随狼人获胜
 * 好人	中立	随该中立获胜
 * 狼人	好人	随狼人获胜
 * 狼人	狼人	随狼人获胜
 * 狼人	中立	两人独立获胜
 * 中立	好人	自己原有的获胜条件
 * 中立	狼人	自己原有的获胜条件
 * 中立	中立	自己原有的获胜条件
 * --
 * 阵营解释
 * 好人		同谋杀模式中的好人阵营
 * 狼人		所有狼人和狼人方中立均为狼人阵营
 * 中立		所有独立胜利的中立（同谋杀模式）
 * --
 * 	名词解释
 * 	随好人获胜：当时间结束或没有好人之外的阵营的玩家时，好人获胜，与谋杀模式好人胜利条件相同
 * 	随狼人获胜：没有好人阵营玩家存活时，狼人获胜，与谋杀模式好人条件相同
 * 	随该中立获胜：仅对方获胜
 * 	两人独立胜利：由于该胜利条件仅影响自己，因此实际己方获胜条件为对方与自己两人至少有一个存活到最后且没有其他人存活或胜利时获胜
 * 	自己原有的获胜条件：与谋杀模式原中立职业相同的获胜条件
 */
public class SREDarkRoleGameMode extends SRECustomRoleGameMode {
    private final Map<UUID, String> names = new LinkedHashMap<>();
    private final Map<UUID, UUID> targets = new HashMap<>();
    private final Map<UUID, SRERole> assigned = new HashMap<>();
    private final Set<UUID> winners = new HashSet<>();
    private final List<SRERole> pool = new ArrayList<>();
    private final List<UUID> targetPool = new ArrayList<>();
    private final List<UUID> pickOrder = new ArrayList<>();
    private final BitSet takenSlots = new BitSet();
    private final BitSet revealedSlots = new BitSet();
    private boolean pickingTargets;
    private boolean offersDirty;
    private long selectionStart;
    private long phaseDeadline;
    private int groupCount;
    private int groupSizeTicks;
    private int groupIndex;
    private int groupStart;
    private int groupEnd;

    public SREDarkRoleGameMode(ResourceLocation id) {
        super(id);
    }

    /**
     * 黑暗自选：职业要等抢选阶段结束才落定，修饰符必须放在职业确定之后再分配。
     *
     * <p>否则 {@code assignModifiers} 里的 {@code canAssignModifierToPlayer} 读到的还是占位职业
     * {@code CUSTOM_PENDING}，「仅限某职业 / 互斥 / 阵营白名单 / 绑定职业」这些判定
     * 对玩家真正的职业不会生效；绑定职业的修饰符也不会补发。
     * 时机与职业轮选模式的 {@code completeRoleSelection} 保持一致。
     */
    @Override
    protected boolean deferModifiersUntilRoleSelected() {
        return true;
    }

    @Override
    protected void assignModifiersForRound(ServerLevel world, SREGameWorldComponent game, List<ServerPlayer> players) {
        super.assignModifiersForRound(world, game, players);
        var modifiers = WorldModifierComponent.KEY.get(world);
        for (ServerPlayer player : players) {
            if (!modifiers.isModifier(player, SEModifiers.UNYIELDING)) continue;
            modifiers.removeModifier(player.getUUID(), SEModifiers.UNYIELDING, false);

            // 中立职业分到不屈时会获得二级体力提升，移除词条时也要清掉这个效果。
            var boost = player.getEffect(ModEffects.STAMINA_BOOST);
            if (boost != null && boost.getAmplifier() == 1 && boost.getDuration() == 10_000_000) {
                player.removeEffect(ModEffects.STAMINA_BOOST);
                if (modifiers.isModifier(player, SEModifiers.VIGOROUS)) {
                    player.addEffect(new MobEffectInstance(ModEffects.STAMINA_BOOST, boost.getDuration(), 0,
                            false, false, false));
                }
            }
        }
        modifiers.syncNow();
    }

    @Override
    protected int getSelectionTicks(int playerCount) {
        groupCount = playerCount < 2 ? 0 : Math.min(DarkPickMenu.MAX_GROUPS, playerCount);
        groupSizeTicks = Math.max(20, (int) (3 * SREConfig.instance().roleRotationPerPlayerPerRoleTime * 20));
        return groupCount == 0 ? 0 : 2 * (groupCount * groupSizeTicks + 60);
    }

    @Override
    public void getRolesAndAssignTeams(ServerLevel world, SREGameWorldComponent game, ArrayList<ServerPlayer> players) {
        int count = players.size();
        CustomRoleGameModeWorldComponent.KEY.get(world).clearAndSync();
        names.clear();
        targets.clear();
        assigned.clear();
        winners.clear();
        pool.clear();
        targetPool.clear();
        selectionStart = world.getGameTime();

        // 强制职业解析：与谋杀模式一致（展开绑定生成链、按 occupiedRoleCount 扣减阵营名额、
        // 剔除互斥职业、safe 校验），黑暗自选模式不再忽略 /forceRole。
        Map<UUID, SRERole> applicableForcedRoles = new LinkedHashMap<>();
        for (var entry : Harpymodloader.FORCED_MODDED_ROLE.entrySet()) {
            if (players.stream().noneMatch(p -> p.getUUID().equals(entry.getKey())))
                continue;
            SRERole role = entry.getValue();
            if (role != null)
                applicableForcedRoles.put(entry.getKey(), role);
        }
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(world);
        ForcedRolePlanner.ForcedSet forcedSet = ForcedRolePlanner.resolve(applicableForcedRoles,
                areas != null ? areas.mapName : null,
                areas != null ? areas.areasSettings : null,
                count);
        for (SRERole dropped : forcedSet.dropped()) {
            SRE.LOGGER.warn("[ForceRole] 强制职业 {} 在本局地图/条件下不满足，已忽略（safe 模式）",
                    dropped.identifier().toString());
        }
        int killerCount = Math.max(0, RoleCountManager.getKillerCount(count) - forcedSet.killerSlots());
        int vigilanteCount = Math.max(0, RoleCountManager.getVigilanteCount(count) - forcedSet.vigilanteSlots());
        int neutralsCount = Math.max(0, RoleCountManager.getNeutralCount(count) - forcedSet.neutralSlots());

        for (var instance : getAllRoles(killerCount, vigilanteCount, neutralsCount, count,
                forcedSet.memberCount(), forcedSet, players)) {
            if (instance.role() != null && !forcedSet.isVoided(instance.role())) pool.add(instance.role());
        }
        // 强制主职业直接落位（safe 作废的除外）；这些玩家不参与「互指目标 / 互抽职业」的抽选。
        Map<UUID, SRERole> forcedAssigned = new LinkedHashMap<>();
        for (var entry : forcedSet.applied().entrySet()) {
            SRERole role = entry.getValue();
            if (role == null || forcedSet.isVoided(role)) continue;
            if (players.stream().noneMatch(p -> p.getUUID().equals(entry.getKey()))) continue;
            forcedAssigned.put(entry.getKey(), role);
        }
        for (ServerPlayer player : players) {
            UUID id = player.getUUID();
            var component = CustomRoleGameModeTeamsPlayerComponent.KEY.get(player);
            component.setTeamAndSync(0);
            if (component.getDarkGoal() != null) component.setDarkGoal(null);
            if (!forcedAssigned.containsKey(id)) {
                names.put(id, player.getGameProfile().getName());
            }
        }
        assigned.putAll(forcedAssigned);
        while (pool.size() < names.size()) pool.add(TMMRoles.CIVILIAN);
        Collections.shuffle(pool);

        if (names.size() < 2) {
            // 剩余可抽选玩家不足 2 人：无法进行互指目标抽选，直接把剩余角色分给剩下的人并结束选角。
            for (UUID id : names.keySet()) {
                SRERole fallback = pool.isEmpty() ? TMMRoles.CIVILIAN : pool.remove(0);
                assigned.put(id, fallback);
            }
            names.clear();
            targetPool.clear();
            groupCount = 0;
            applyRoles(world);
            roleSelectTimeout = Math.min(roleSelectTimeout, world.getGameTime() + 1);
            return;
        }
        groupCount = Math.min(DarkPickMenu.MAX_GROUPS, names.size());
        targetPool.addAll(names.keySet());
        Collections.shuffle(targetPool);
        if (groupCount > 0) beginRound(true, selectionStart, world);
    }

    private List<Integer> availableTargetSlots(UUID chooser) {
        var free = availableSlots();
        if (free.size() == 2) {
            // 倒数第二个人选完，还得给最后一人留一个不是自己的目标。
            UUID last = names.keySet().stream().filter(id -> !id.equals(chooser) && !targets.containsKey(id))
                    .findFirst().orElseThrow();
            int lastSlot = targetPool.indexOf(last);
            if (free.contains(lastSlot)) return List.of(lastSlot);
        }
        free.remove(Integer.valueOf(targetPool.indexOf(chooser)));
        return free;
    }

    @Override
    public void gameStarted(ServerLevel world, SREGameWorldComponent game, ArrayList<ServerPlayer> players) {
        super.gameStarted(world, game, players);
        if (groupCount > 0) syncPickMenus(world);
    }

    @Override
    public void tickServerGameLoop(ServerLevel world, SREGameWorldComponent game) {
        if (roleSelectTimeout < 0 || groupCount == 0) {
            super.tickServerGameLoop(world, game);
            return;
        }

        long now = world.getGameTime();
        if (now >= phaseDeadline) {
            for (UUID chooser : pickOrder.subList(groupStart, groupEnd)) {
                if (hasPicked(chooser)) continue;
                var options = pickingTargets ? availableTargetSlots(chooser) : availableSlots();
                pickSlot(chooser, options.get(world.random.nextInt(options.size())));
            }
        }
        if (takenSlots.cardinality() == groupEnd) {
            advanceGroup(now, world);
            if (groupIndex >= groupCount && pickingTargets) beginRound(false, now, world);
        }
        if (groupIndex < groupCount) {
            syncPickMenus(world);
            roleSelectTimeout = Math.max(roleSelectTimeout, phaseDeadline + 20);
            super.tickServerGameLoop(world, game);
            return;
        }

        closePickMenus(world);
        applyRoles(world);
        selectionTick = (int) (now - selectionStart);
        roleSelectTimeout = now;
        super.tickServerGameLoop(world, game);
        announceGoals(world);
    }

    private void beginRound(boolean targetsRound, long now, ServerLevel world) {
        pickingTargets = targetsRound;
        pickOrder.clear();
        pickOrder.addAll(names.keySet());
        Collections.shuffle(pickOrder);
        takenSlots.clear();
        groupIndex = -1;
        groupEnd = 0;
        revealedSlots.clear();
        advanceGroup(now, world);
    }

    private void advanceGroup(long now, ServerLevel world) {
        groupIndex++;
        if (groupIndex >= groupCount) return;
        groupStart = groupEnd;
        int size = groupSize(groupIndex);
        groupEnd += size;
        int poolSize = pickingTargets ? targetPool.size() : pool.size();
        for (int i = 0; i < size; i++) {
            int slot = takenSlots.nextClearBit(revealedSlots.length());
            if (slot >= poolSize) break;
            revealedSlots.set(slot);
        }
        phaseDeadline = now + groupSizeTicks + (groupIndex == 0 ? 60 : 0);
        offersDirty = true;
        notifyTurnStart(world);
    }

    /**
     * 「轮到自己」提示音：新一组开始抽选时，给这一组还没选的玩家各播一次
     * 与职业轮选 / 志愿海选一致的 VILLAGER_YES。
     */
    private void notifyTurnStart(ServerLevel world) {
        if (world == null) return;
        for (UUID chooser : pickOrder.subList(groupStart, groupEnd)) {
            if (hasPicked(chooser)) continue;
            if (world.getPlayerByUUID(chooser) instanceof ServerPlayer player) {
                RoleUtils.playSound(player, SoundEvents.VILLAGER_YES, SoundSource.MASTER, 1.0f, 1.0f);
            }
        }
    }

    private int groupSize(int index) {
        return pickOrder.size() / groupCount + (index < pickOrder.size() % groupCount ? 1 : 0);
    }

    private boolean hasPicked(UUID chooser) {
        return pickingTargets ? targets.containsKey(chooser) : assigned.containsKey(targets.get(chooser));
    }

    private List<Integer> availableSlots() {
        int size = pickingTargets ? targetPool.size() : pool.size();
        List<Integer> options = new ArrayList<>();
        for (int slot = takenSlots.nextClearBit(0); slot < size; slot = takenSlots.nextClearBit(slot + 1)) {
            options.add(slot);
        }
        return options;
    }

    private void syncPickMenus(ServerLevel world) {
        List<DarkPickMenu.Group> groups = new ArrayList<>(groupCount);
        for (int group = 0, first = 0; group < groupCount; group++) {
            int size = groupSize(group);
            int picked = (int) pickOrder.subList(first, first + size).stream().filter(this::hasPicked).count();
            groups.add(new DarkPickMenu.Group(size, picked));
            first += size;
        }
        int first = 0;
        for (int group = 0; group < groupCount; group++) {
            int end = first + groupSize(group);
            for (UUID chooser : pickOrder.subList(first, end)) {
                if (!(world.getPlayerByUUID(chooser) instanceof ServerPlayer player)) continue;
                if (player.containerMenu instanceof DarkPickMenu menu) {
                    if (offersDirty) menu.sync(player, buildOffer(chooser, group, groups));
                } else {
                    DarkPickMenu.open(player, buildOffer(chooser, group, groups), slot -> submitChoice(chooser, slot));
                }
            }
            first = end;
        }
        offersDirty = false;
    }

    private DarkPickMenu.Offer buildOffer(UUID chooser, int group, List<DarkPickMenu.Group> groups) {
        boolean picked = hasPicked(chooser);
        var turn = new DarkPickMenu.Turn(groupIndex + (pickingTargets ? 0 : DarkPickMenu.MAX_GROUPS),
                group, picked, phaseDeadline);
        List<Integer> options = group == groupIndex && !picked
                ? (pickingTargets ? availableTargetSlots(chooser) : availableSlots()) : List.of();
        int size = pickingTargets ? targetPool.size() : pool.size();
        var choices = new ArrayList<DarkPickMenu.Choice>(size);
        for (int slot = 0; slot < size; slot++) {
            choices.add(new DarkPickMenu.Choice(slotLabel(slot), takenSlots.get(slot), options.contains(slot)));
        }
        Component instruction = pickingTargets && !picked ? Component.translatable("gui.sre.dark_pick.target")
                : Component.translatable(pickingTargets ? "gui.sre.dark_pick.target_selected" : "gui.sre.dark_pick.role",
                        names.get(targets.get(chooser)));
        return new DarkPickMenu.Offer(choices, groups, turn, instruction);
    }

    private void submitChoice(UUID chooser, int slot) {
        if (hasPicked(chooser) || takenSlots.get(slot)
                || !pickOrder.subList(groupStart, groupEnd).contains(chooser)) return;
        if (!pickingTargets || availableTargetSlots(chooser).contains(slot)) pickSlot(chooser, slot);
    }

    private Component slotLabel(int slot) {
        if (!revealedSlots.get(slot)) return Component.literal("???");
        if (pickingTargets) return Component.literal(names.get(targetPool.get(slot)));
        // 暗牌格子同样按展示替身显示：迷航者完全显示为船长，不当作隐藏职业显示成 ???
        SRERole role = RoleDisplayDisguise.display(pool.get(slot));
        if (role.isHiddenForRoleRotation()) return Component.literal("???");
        return RoleUtils.getRoleOrModifierNameWithColor(role).copy()
                .withStyle(style -> style.withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                        RoleUtils.plainIntroText(RoleUtils.getRoleDescription(role)))));
    }

    private void pickSlot(UUID chooser, int slot) {
        takenSlots.set(slot);
        offersDirty = true;
        if (pickingTargets) {
            targets.put(chooser, targetPool.get(slot));
        } else {
            assigned.put(targets.get(chooser), pool.get(slot));
        }
    }

    private void applyRoles(ServerLevel world) {
        List<UUID> aliveIds = world.getPlayers(GameUtils::isPlayerAliveAndSurvivalIgnoreShitSplit)
                .stream().map(Player::getUUID).toList();
        swapKillerFollowingGuards(assigned, targets, aliveIds, new Random(world.random.nextLong()));
        // 黑暗自选不由 OnGamePlayerRolesConfirm 派发职业，这里补上迷航者的潜伏落位：
        // 选到迷航者的玩家先以带「迷途」修饰符的船长身份潜伏（与随机模式一致）。
        // 放在互指目标 / 洗牌之后，只替换最终落位的职业，不影响洗牌时按原职业做的判定。
        NavigatorRole.applyLostWayDisguise(assigned);
        var roles = CustomRoleGameModeWorldComponent.KEY.get(world);
        for (var entry : assigned.entrySet()) {
            UUID target = entry.getKey();
            SRERole role = entry.getValue();
            if (world.getPlayerByUUID(target) instanceof ServerPlayer player) {
                CustomRoleGameModeTeamsPlayerComponent.KEY.get(player).setTeamAndSync(PlayerRoleWeightManager.getRoleType(role));
                roles.changeRoleButNoEvents(player, role);
                player.removeEffect(MobEffects.INVISIBILITY);
            } else {
                SRERoleWorldComponent.KEY.get(world).addRole(target, role, false);
            }
        }
    }

    static void swapKillerFollowingGuards(Map<UUID, SRERole> assigned, Map<UUID, UUID> targets,
            Collection<UUID> eligiblePlayers, Random random) {
        List<UUID> guards = new ArrayList<>();
        List<UUID> partners = new ArrayList<>();
        for (UUID id : eligiblePlayers) {
            SRERole role = assigned.get(id);
            SRERole targetRole = assigned.get(targets.get(id));
            if (role == null || targetRole == null) continue;
            if (role.isVigilanteTeam() && role.winWithInnocent() && followsKillerVictory(role, targetRole)) {
                guards.add(id);
            } else if (role.isInnocent() && !role.isVigilanteTeam() && followsInnocentVictory(role, targetRole)) {
                partners.add(id);
            }
        }
        if (guards.isEmpty() || partners.isEmpty()) return;

        // 仅在开局落定前就地互换身份，确保后续发放、播报提示与阵营统计保持一致。
        Collections.shuffle(guards, random);
        Collections.shuffle(partners, random);
        int pairCount = Math.min(guards.size(), partners.size());
        for (int i = 0; i < pairCount; i++) {
            UUID guard = guards.get(i);
            UUID partner = partners.get(i);
            SRERole guardRole = assigned.get(guard);
            SRERole partnerRole = assigned.get(partner);
            assigned.put(guard, partnerRole);
            assigned.put(partner, guardRole);
        }
    }

    private void closePickMenus(ServerLevel world) {
        for (ServerPlayer player : world.players()) {
            if (player.containerMenu instanceof DarkPickMenu) player.closeContainer();
        }
    }

    @Override
    public void finalizeGame(ServerLevel world, SREGameWorldComponent game) {
        closePickMenus(world);
        super.finalizeGame(world, game);
    }

    public static void clearFollowVictory(ServerPlayer player) {
        if (player == null) return;
        if (SREGameWorldComponent.KEY.get(player.serverLevel()).getGameMode() instanceof SREDarkRoleGameMode dark
                && dark.roleSelectTimeout < 0) {
            dark.targets.remove(player.getUUID());
            var comp = CustomRoleGameModeTeamsPlayerComponent.KEY.get(player);
            if (comp.getDarkGoal() != null) comp.setDarkGoal(null);
        }
    }

    public static boolean hasDropOnlyPenalty(Player player) {
        if (!GameUtils.isGameRunning(player)) return false;
        var game = SREGameWorldComponent.KEY.get(player.level());
        if (!(game.getGameMode() instanceof SREDarkRoleGameMode dark) || dark.roleSelectTimeout >= 0) return false;
        UUID id = player.getUUID();
        SRERole initialRole = dark.assigned.get(id);
        SRERole targetRole = dark.assigned.get(dark.targets.get(id));
        return initialRole != null && initialRole.winWithInnocent() && targetRole != null
                && (targetRole.winWithKiller() || neutral(targetRole));
    }

    public static boolean usesDropOnlyGunPenalty(Player shooter, Player victim) {
        if (shooter == victim || shooter.level() != victim.level()) return false;
        if (hasDropOnlyPenalty(shooter)) return true;
        if (!hasDropOnlyPenalty(victim)) return false;
        var role = SREGameWorldComponent.KEY.get(shooter.level()).getAllegianceRole(shooter);
        return role != null && role.winWithInnocent();
    }

    private void announceGoals(ServerLevel world) {
        for (ServerPlayer player : world.players()) {
            UUID chooser = player.getUUID();
            UUID target = targets.get(chooser);
            if (target == null) continue;
            var message = goalMessage(chooser);
            CustomRoleGameModeTeamsPlayerComponent.KEY.get(player).setDarkGoal(message);
            SRENetworkMessageUtils.sendBroadcast(player, message);
        }
    }

    private Component goalMessage(UUID chooser) {
        UUID target = targets.get(chooser);
        SRERole own = assigned.get(chooser);
        SRERole other = assigned.get(target);
        String goal;
        if (neutral(own)) goal = "original";
        else if (pairVictory(chooser)) goal = "pair";
        else if (neutral(other)) goal = "neutral";
        else goal = followsKillerVictory(own, other) ? "killer" : "innocent";
        // 目标职业与自身目标文案按展示替身显示（迷航者显示为船长），判定仍用真实职业
        SRERole shownOther = RoleDisplayDisguise.display(other);
        SRERole shownOwn = RoleDisplayDisguise.display(own);
        var message = Component.translatable("gui.sre.dark_pick.goal." + goal,
                names.get(target), RoleUtils.getRoleOrModifierNameWithColor(shownOther));
        if (neutral(own)) message.append(" ").append(shownOwn.getGoal());
        return message;
    }

    private static boolean neutral(SRERole role) {
        return !role.winWithInnocent() && !role.winWithKiller();
    }

    private boolean pairVictory(UUID chooser) {
        UUID target = targets.get(chooser);
        if (target == null) return false;
        SRERole own = assigned.get(chooser);
        SRERole other = assigned.get(target);
        return own != null && other != null && own.winWithKiller() && neutral(other);
    }

    private static boolean followsKillerVictory(SRERole own, SRERole other) {
        return own.winWithKiller() && !neutral(other) || own.winWithInnocent() && other.winWithKiller();
    }

    private static boolean followsInnocentVictory(SRERole own, SRERole other) {
        return own.winWithInnocent() && other.winWithInnocent();
    }

    @Override
    public WinStatus allowGameEnd(ServerLevel world, WinStatus status, boolean loose, SREGameWorldComponent game) {
        if (roleSelectTimeout >= 0) return WinStatus.NONE;
        WinStatus result = super.allowGameEnd(world, status, loose, game);
        if (assigned.size() != names.size()) return result;
        WinStatus proposedStatus = result == WinStatus.NOT_MODIFY ? status : result;
        if (proposedStatus == WinStatus.PASSENGERS || proposedStatus == WinStatus.TIME) return result;
        if (proposedStatus != WinStatus.KILLERS && proposedStatus != WinStatus.NONE) return result;
        if (result == WinStatus.NONE) return result; // 职业锁局仍由原来的事件处理。

        var alive = world.players().stream().filter(GameUtils::isPlayerAliveAndSurvival)
                .map(Player::getUUID).toList();
        if (proposedStatus == WinStatus.KILLERS) {
            // 独立狼死亡后，目标仍能替它达成条件。
            boolean pending = targets.entrySet().stream().anyMatch(entry -> pairVictory(entry.getKey())
                    && (alive.contains(entry.getKey()) || alive.contains(entry.getValue())));
            if (pending) {
                var pairs = pairWinners(alive, Set.of());
                return pairs.isEmpty() ? WinStatus.NONE : finishPairs(world, pairs);
            }
        }
        Set<UUID> ordinaryWinners = new HashSet<>();
        if (proposedStatus == WinStatus.KILLERS) {
            // 部分中立（如佣兵）能跟随普通结局。先用拟议结果询问职业，避免把这类胜利吞掉。
            var proposed = new SREGameRoundEndComponent(world) {
                @Override
                public WinStatus getWinStatus() {
                    return proposedStatus;
                }
            };
            ordinaryWinners = ordinaryWinners(world, proposed, game);
        }
        if (!ordinaryWinners.isEmpty()) return result;
        Set<UUID> independentWinners = pairWinners(alive, ordinaryWinners);
        if (independentWinners.isEmpty()) return WinStatus.NONE;
        return finishPairs(world, independentWinners);
    }

    private WinStatus finishPairs(ServerLevel world, Set<UUID> independentWinners) {
        var end = SREGameRoundEndComponent.KEY.get(world);
        end.CustomWinnerID = "dark_role_pick";
        end.CustomWinnerColor = 0xB391E8;
        end.CustomWinnerPlayers.addAll(independentWinners);
        return WinStatus.CUSTOM;
    }

    private boolean factionWinner(UUID chooser, WinStatus status) {
        UUID target = targets.get(chooser);
        if (target == null) return false;
        SRERole own = assigned.get(chooser);
        SRERole other = assigned.get(target);
        if (own == null || other == null) return false;
        return (status == WinStatus.TIME || status == WinStatus.PASSENGERS) && followsInnocentVictory(own, other)
                || status == WinStatus.KILLERS && followsKillerVictory(own, other);
    }

    private Set<UUID> pairWinners(List<UUID> alive, Set<UUID> ordinaryWinners) {
        Set<UUID> result = new HashSet<>();
        if (alive.isEmpty() || alive.size() > 2) return result;
        // A 选 B 只改 A 的胜负。即使两人一起活到最后，也不能顺手把 B 加进赢家。
        for (UUID chooser : names.keySet()) {
            if (!pairVictory(chooser)) continue;
            Set<UUID> pair = new HashSet<>(List.of(chooser, targets.get(chooser)));
            if (pair.containsAll(alive) && pair.containsAll(ordinaryWinners)) result.add(chooser);
        }
        return result;
    }

    private Set<UUID> ordinaryWinners(ServerLevel world, SREGameRoundEndComponent end, SREGameWorldComponent game) {
        Set<UUID> result = new HashSet<>();
        for (ServerPlayer player : world.players()) {
            UUID id = player.getUUID();
            if (!assigned.containsKey(id)) continue;
            if (!targets.containsKey(id) || neutral(assigned.get(id))) {
                if (super.isPlayerWinning(world, player, game.getRole(player), end, game)) result.add(id);
            } else if (factionWinner(id, end.getWinStatus())) {
                result.add(id);
            }
        }
        // 只看自己选中的中立，不能把同职业的另一个玩家获胜也算进来。
        for (var relation : targets.entrySet()) {
            if (assigned.get(relation.getKey()).winWithInnocent() && neutral(assigned.get(relation.getValue()))
                    && result.contains(relation.getValue())) result.add(relation.getKey());
        }
        return result;
    }

    @Override
    public void stopGame(ServerLevel world) {
        closePickMenus(world);
        // 有些中立职业会直接 stopGame。这里冻结胜者，战绩和结算画面都读同一份结果。
        super.stopGame(world);
        winners.clear();
        var end = SREGameRoundEndComponent.KEY.get(world);
        if (assigned.size() != names.size() || end.getWinStatus() == WinStatus.NONE) return;
        Set<UUID> ordinary = ordinaryWinners(world, end, SREGameWorldComponent.KEY.get(world));
        List<UUID> alive = world.players().stream().filter(GameUtils::isPlayerAliveAndSurvival)
                .map(Player::getUUID).toList();
        winners.addAll(ordinary);
        if (end.getWinStatus() != WinStatus.PASSENGERS && end.getWinStatus() != WinStatus.TIME) {
            winners.addAll(pairWinners(alive, ordinary));
        }
    }

    @Override
    public boolean isPlayerWinning(ServerLevel world, ServerPlayer player, SRERole role,
            SREGameRoundEndComponent end, SREGameWorldComponent game) {
        return winners.contains(player.getUUID());
    }
}
