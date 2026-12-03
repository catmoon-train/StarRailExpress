package io.wifi.starrailexpress.game.modes.funny;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.SREGameRoundEndComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SRERoleWorldComponent;
import io.wifi.starrailexpress.cca.gamemode.CustomRoleGameModeTeamsPlayerComponent;
import io.wifi.starrailexpress.cca.gamemode.CustomRoleGameModeWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.GameUtils.WinStatus;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.agmas.harpymodloader.modded_murder.PlayerRoleWeightManager;
import org.agmas.noellesroles.utils.RoleUtils;

import java.util.*;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * 黑暗自选模式
 * 己方阵营	对方阵营	己方胜利条件(不影响对方)
 * 好人	好人	随好人获胜
 * 好人	狼人	两人独立获胜
 * 好人	中立	随该中立获胜
 * 狼人	好人	两人独立获胜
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
    private final Map<UUID, Integer> teams = new HashMap<>();
    private final Map<UUID, UUID> targets = new HashMap<>();
    private final Map<UUID, SRERole> assigned = new HashMap<>();
    private final Set<UUID> winners = new HashSet<>();
    private final List<SRERole> pool = new ArrayList<>();
    private final Set<UUID> shown = new HashSet<>();

    public SREDarkRoleGameMode(ResourceLocation id) {
        super(id);
    }

    @Override
    public void getRolesAndAssignTeams(ServerLevel world, SREGameWorldComponent game, ArrayList<ServerPlayer> players) {
        super.getRolesAndAssignTeams(world, game, players);
        names.clear();
        teams.clear();
        targets.clear();
        assigned.clear();
        winners.clear();
        shown.clear();
        pool.clear();
        pool.addAll(CustomRoleGameModeWorldComponent.KEY.get(world).getRoles());
        // 名额不足时和阳光自选一样补平民。开局就补齐，抢选期间只从池里扣。
        while (pool.size() < players.size()) pool.add(TMMRoles.CIVILIAN);
        for (ServerPlayer player : players) {
            names.put(player.getUUID(), player.getGameProfile().getName());
            teams.put(player.getUUID(), CustomRoleGameModeTeamsPlayerComponent.KEY.get(player).getTeam());
        }
    }

    private List<UUID> availableTargets(UUID chooser) {
        List<UUID> free = new ArrayList<>(names.keySet());
        free.removeAll(targets.values());
        if (free.size() == 2) {
            // 倒数第二个人选完，还得给最后一人留一个不是自己的目标。
            UUID last = names.keySet().stream().filter(id -> !id.equals(chooser) && !targets.containsKey(id))
                    .findFirst().orElseThrow();
            if (free.contains(last)) free.retainAll(List.of(last));
        }
        free.remove(chooser);
        return free;
    }

    private List<SRERole> availableRoles(UUID target) {
        int team = teams.get(target);
        return pool.stream().filter(r ->
                PlayerRoleWeightManager.getRoleType(r) == team)
                .distinct().toList();
    }

    private void assign(ServerLevel world, UUID target, SRERole role) {
        pool.remove(role);
        assigned.put(target, role);
        if (world.getPlayerByUUID(target) instanceof ServerPlayer player) {
            CustomRoleGameModeWorldComponent.KEY.get(world).changeRoleButNoEvents(player, role);
        } else {
            SRERoleWorldComponent.KEY.get(world).addRole(target, role, false);
        }
    }

    @Override
    public void tickServerGameLoop(ServerLevel world, SREGameWorldComponent game) {
        if (roleSelectTimeout >= 0) {
            long left = roleSelectTimeout - world.getGameTime();
            if (left <= selectionTick / 2 && targets.size() < names.size()) {
                for (UUID chooser : names.keySet()) {
                    if (targets.containsKey(chooser)) continue;
                    var options = availableTargets(chooser);
                    targets.put(chooser, options.get(world.random.nextInt(options.size())));
                }
                shown.clear();
            }
            boolean pickingTargets = targets.size() < names.size();
            for (UUID chooser : names.keySet()) {
                UUID target = targets.get(chooser);
                if (pickingTargets && target != null || !pickingTargets && assigned.containsKey(target)) continue;
                if (left <= 0) {
                    var options = availableRoles(target);
                    assign(world, target, options.get(world.random.nextInt(options.size())));
                    continue;
                }
                if (!(world.getPlayerByUUID(chooser) instanceof ServerPlayer player) || !shown.add(chooser)) continue;
                if (pickingTargets) {
                    offer(player, Component.translatable("gui.sre.dark_pick.target"), availableTargets(chooser),
                            id -> Component.literal(names.get(id)), id -> {
                                if (targets.containsKey(chooser) || !availableTargets(chooser).contains(id)) return;
                                targets.put(chooser, id);
                                if (targets.size() == names.size()) shown.clear();
                            });
                } else {
                    offer(player, Component.translatable("gui.sre.dark_pick.role", names.get(target)), availableRoles(target),
                            RoleUtils::getRoleOrModifierNameWithColor, role -> {
                                if (assigned.containsKey(target) || !availableRoles(target).contains(role)) return;
                                assign(world, target, role);
                            });
                }
            }
            if (left <= 0) announceGoals(world);
        }
        super.tickServerGameLoop(world, game);
    }

    // 用原版容器同步候选项，点击只在服务端扣名额。窗口关闭后由超时补选。
    private <T> void offer(ServerPlayer player, Component title, List<T> available, Function<T, Component> label,
            Consumer<T> pick) {
        List<T> shuffled = new ArrayList<>(available);
        Collections.shuffle(shuffled);
        var choices = shuffled.subList(0, Math.min(3, shuffled.size()));
        SimpleContainer icons = new SimpleContainer(9);
        for (int i = 0; i < choices.size(); i++) {
            ItemStack icon = new ItemStack(Items.PAPER);
            icon.set(DataComponents.CUSTOM_NAME, label.apply(choices.get(i)));
            icons.setItem(i, icon);
        }
        player.openMenu(new SimpleMenuProvider((id, inventory, owner) ->
                new ChestMenu(MenuType.GENERIC_9x1, id, inventory, icons, 1) {
                    @Override
                    public void clicked(int slot, int button, ClickType type, Player who) {
                        if (roleSelectTimeout < 0 || type != ClickType.PICKUP || slot < 0 || slot >= choices.size()) return;
                        pick.accept(choices.get(slot));
                        player.closeContainer();
                        shown.remove(player.getUUID());
                    }
                }, title));
    }

    private void announceGoals(ServerLevel world) {
        for (ServerPlayer player : world.players()) {
            UUID chooser = player.getUUID();
            UUID target = targets.get(chooser);
            if (target == null) continue;
            SRERole own = assigned.get(chooser);
            SRERole other = assigned.get(target);
            String goal;
            if (neutral(own)) goal = "original";
            else if (pairVictory(chooser)) goal = "pair";
            else if (neutral(other)) goal = "neutral";
            else goal = own.winWithKiller() ? "killer" : "innocent";
            player.sendSystemMessage(Component.translatable("gui.sre.dark_pick.goal." + goal,
                    names.get(target), RoleUtils.getRoleOrModifierNameWithColor(other)));
        }
    }

    private static boolean neutral(SRERole role) {
        return !role.winWithInnocent() && !role.winWithKiller();
    }

    private boolean pairVictory(UUID chooser) {
        SRERole own = assigned.get(chooser);
        SRERole other = assigned.get(targets.get(chooser));
        return own.winWithKiller() && !other.winWithKiller() || own.winWithInnocent() && other.winWithKiller();
    }

    @Override
    public WinStatus allowGameEnd(ServerLevel world, WinStatus status, boolean loose, SREGameWorldComponent game) {
        if (roleSelectTimeout >= 0) return WinStatus.NONE;
        WinStatus result = super.allowGameEnd(world, status, loose, game);
        if (result != WinStatus.NOT_MODIFY || assigned.size() != names.size()) return result;
        if (status != WinStatus.NONE && status != WinStatus.KILLERS && status != WinStatus.PASSENGERS
                && status != WinStatus.TIME) return result;

        List<UUID> alive = world.players().stream().filter(GameUtils::isPlayerAliveAndSurvival)
                .map(Player::getUUID).limit(3).toList();
        Set<UUID> ordinaryWinners = new HashSet<>();
        if (status != WinStatus.NONE) {
            // 部分中立（如佣兵）能跟随普通结局。先用拟议结果询问职业，避免把这类胜利吞掉。
            var proposed = new SREGameRoundEndComponent(world) {
                @Override
                public WinStatus getWinStatus() {
                    return status;
                }
            };
            ordinaryWinners = ordinaryWinners(world, proposed, game);
        }
        if (!ordinaryWinners.isEmpty()) return result;
        Set<UUID> independentWinners = pairWinners(alive, ordinaryWinners);
        if (independentWinners.isEmpty()) return status == WinStatus.TIME ? result : WinStatus.NONE;
        var end = SREGameRoundEndComponent.KEY.get(world);
        end.CustomWinnerID = "dark_role_pick";
        end.CustomWinnerColor = 0xB391E8;
        end.CustomWinnerPlayers.addAll(independentWinners);
        return WinStatus.CUSTOM;
    }

    private boolean factionWinner(UUID chooser, WinStatus status) {
        SRERole own = assigned.get(chooser);
        SRERole other = assigned.get(targets.get(chooser));
        return (status == WinStatus.TIME || status == WinStatus.PASSENGERS) && own.winWithInnocent() && other.winWithInnocent()
                || status == WinStatus.KILLERS && own.winWithKiller() && other.winWithKiller();
    }

    private Set<UUID> pairWinners(List<UUID> alive, Set<UUID> ordinaryWinners) {
        Set<UUID> result = new HashSet<>();
        if (alive.isEmpty() || alive.size() > 2) return result;
        // A 选 B 只改 A 的胜负。即使两人一起活到最后，也不能顺手把 B 加进赢家。
        for (UUID chooser : names.keySet()) {
            if (!pairVictory(chooser)) continue;
            Set<UUID> pair = Set.of(chooser, targets.get(chooser));
            if (pair.containsAll(alive) && pair.containsAll(ordinaryWinners)) result.add(chooser);
        }
        return result;
    }

    private Set<UUID> ordinaryWinners(ServerLevel world, SREGameRoundEndComponent end, SREGameWorldComponent game) {
        Set<UUID> result = new HashSet<>();
        for (ServerPlayer player : world.players()) {
            UUID id = player.getUUID();
            if (!assigned.containsKey(id)) continue;
            if (neutral(assigned.get(id))) {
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
        // 有些中立职业会直接 stopGame。这里冻结胜者，战绩和结算画面都读同一份结果。
        super.stopGame(world);
        winners.clear();
        var end = SREGameRoundEndComponent.KEY.get(world);
        if (assigned.size() != names.size() || end.getWinStatus() == WinStatus.NONE) return;
        Set<UUID> ordinary = ordinaryWinners(world, end, SREGameWorldComponent.KEY.get(world));
        List<UUID> alive = world.players().stream().filter(GameUtils::isPlayerAliveAndSurvival)
                .map(Player::getUUID).toList();
        winners.addAll(ordinary);
        winners.addAll(pairWinners(alive, ordinary));
    }

    @Override
    public boolean isPlayerWinning(ServerLevel world, ServerPlayer player, SRERole role,
            SREGameRoundEndComponent end, SREGameWorldComponent game) {
        return winners.contains(player.getUUID());
    }
}
