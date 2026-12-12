package io.wifi.starrailexpress.station;

import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.GameMode;
import io.wifi.starrailexpress.api.SREGameModes;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.AutoStartComponent;
import io.wifi.starrailexpress.cca.MapVotingComponent;
import io.wifi.starrailexpress.cca.ParticipationComponent;
import io.wifi.starrailexpress.cca.SREGameRoundEndComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerProgressionComponent;
import io.wifi.starrailexpress.content.command.MapVoteCommand;
import io.wifi.starrailexpress.content.vote.RolePoolVote;
import io.wifi.starrailexpress.content.vote.VoteManager;
import io.wifi.starrailexpress.content.vote.VoteSession;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.data.MapConfig;
import io.wifi.starrailexpress.game.data.ServerMapConfig;
import io.wifi.starrailexpress.game.voting.MapVotingManager;
import io.wifi.starrailexpress.roster.RoleRosterManager;
import io.wifi.starrailexpress.roster.RoleRosterState;
import io.wifi.starrailexpress.util.ItemSkinManager;
import io.wifi.starrailexpress.util.SRENetworkMessageUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;
import org.agmas.harpymodloader.modifiers.HMLModifiers;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public final class StationInfoService {

    public record DynamicScreenContent(String subtitle, List<String> lines) {
    }

    private static final String COCONUT_PROFILE_VALUE = "ewogICJ0aW1lc3RhbXAiIDogMTc5MDc1NDk1MjU4NiwKICAicHJvZmlsZUlkIiA6ICI2MmVmYTk3M2Y2MjY0MDkyYWVkZTU3ZmZiZTg0ZmYyYiIsCiAgInByb2ZpbGVOYW1lIiA6ICJNSEZfQ29jb251dEIiLAogICJzaWduYXR1cmVSZXF1aXJlZCIgOiB0cnVlLAogICJ0ZXh0dXJlcyIgOiB7CiAgICAiU0tJTiIgOiB7CiAgICAgICJ1cmwiIDogImh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvN2IzZmQ3ZDM3NWJkZTUxODI4YzZmNmVjODg4YjJlYTg2ZjIzZmEzNDhkYjdiZGRlMDNmN2UwMDdjM2MyNDAwYiIKICAgIH0KICB9Cn0=";
    private static final String COCONUT_PROFILE_SIG = "A6p3wVtiXwoxGRX587u1og2V9EPmjZroZVNhd6grdthXMPJjww/Qk6W2JYHYa+b1v2wP3vgds7Bx5EmcdN6wj8WQn9ectCw8npYvHbsHL1rd5SirlMepXDCSO8hda6A9FxNjNLl/QR8Aedy0Xfnbppe0RY2Y5B60gAKHqQbmdoB6lksAXPbyqjB/g7OyuUtFE+2pBgtQYUzuHANXWqz7z3/r7cO3ylySymPKQY/ZY0EMhWdqgeknXWqZhRH4voZzJ7zg0lua2bryq786LVmGOVdXKQtkx47eS1pjVauKgxIztweXG+pAQkP19q5olluqpIAfbint1wrtMxOdKkOH33ZGWm6dwrA/sPRvJ3SAjEemS/mmBupjXfuNkqZe46zEeZF5vweC51jxs1afbL17vNPHFEHg93kG8TgsZrYRpTk0oMsSw3atOKDlFo0XzYjy8L6F9llXezjy7YdIdUXA2cdKQzlWVtmladjBXvnWFTb7UAvoR8CFHihWHh5ZmclIyvkA7uCg95i+S30pPfm0JIqoviEcJtYUI1m2XXGbDE2MAeLmtpbgErbw9EY23UnQlYUnoDY8DvpsBcHWneeyJv/qzLjOcn32RMoAVXOfZ0eGYYonWY9Xg1g5rdTPn3efU3UAmBmTzIsaDti7ziAOBVZlbJ3HMMEsyFUBDQPjj1Y=";
    private static final UUID COCONUT_UUID = UUID.fromString("62efa973-f626-4092-aede-57ffbe84ff2b");

    private StationInfoService() {
    }

    public static DynamicScreenContent computeContent(ServerLevel level, String sourceKey) {
        return switch (sourceKey) {
            case "hub_overview" -> computeHubOverview(level);
            case "last_match" -> computeLastMatch(level);
            case "roster_summary" -> computeRosterSummary();
            case "map_catalog" -> computeMapCatalog(level);
            case "game_control" -> computeGameControl(level);
            default -> null;
        };
    }

    private static DynamicScreenContent computeHubOverview(ServerLevel level) {
        MinecraftServer server = level.getServer();
        ServerLevel overworld = server.overworld();
        ParticipationComponent part = ParticipationComponent.KEY.get(overworld);
        int online = server.getPlayerCount();
        int participating = part.getParticipatingOnlineCount();
        int spectating = Math.max(0, online - participating);

        MapVotingComponent voting = MapVotingComponent.KEY.get(overworld);
        String modePath = voting.getPresetGameMode();
        GameMode modeObj = resolveModeByPath(modePath);
        int minPlayers = modeObj != null ? modeObj.minPlayerCount : 2;
        String modeLabel = MapVoteCommand.getLocalizedGameModeName(modePath).getString();

        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(overworld);
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(overworld);
        String loadedMap = areas.mapDisplayName != null && !areas.mapDisplayName.isBlank()
                ? areas.mapDisplayName
                : (areas.mapName != null ? areas.mapName : "未装载");

        String statusLine;
        VoteSession voteSession = VoteManager.getCurrentSession();
        if (game.isRunning()) {
            statusLine = "当前状态: §a对局进行中 §7(" + loadedMap + ")";
        } else if (RolePoolVote.isRunning()) {
            statusLine = "当前状态: §d正在进行职业池投票";
        } else if (voteSession != null && !voteSession.isEnded()) {
            statusLine = "当前状态: §b正在进行模式/综合投票";
        } else if (voting.isVotingActive()) {
            int sec = Math.max(0, (voting.getVotingTimeLeft() + 19) / 20);
            statusLine = "当前状态: §e地图投票倒计时 " + sec + "s";
        } else {
            int diff = Math.max(0, minPlayers - participating);
            statusLine = diff == 0
                    ? "当前状态: §a人数已就绪，可右键启程水晶发车"
                    : "当前状态: §7待命 · 再需 " + diff + " 名参战玩家即可发车";
        }

        RoleRosterState roster = RoleRosterManager.getState();
        String rosterText = RoleRosterManager.isEnabled()
                ? "职业轮换: §a已启用 (" + roster.roleCounts.size() + "职/" + roster.modifierCounts.size() + "修)"
                : "职业轮换: §e全职业自由开放";

        AutoStartComponent autoStart = AutoStartComponent.KEY.get(overworld);
        String autoText = autoStart.isAutoStartActive()
                ? "自动开局: §a" + Math.max(0, (autoStart.getTime() + 19) / 20) + "s"
                : "自动开局: §7关闭";

        return new DynamicScreenContent(
                "✦ 实时调度中心 · LIVE DISPATCH ✦",
                List.of(
                        statusLine,
                        "在线人数: §f" + online + " §7| §a参战 " + participating + " §7| §e观战 " + spectating,
                        "预设模式: §b" + modeLabel + " §7(最低 " + minPlayers + " 人) · " + autoText,
                        rosterText,
                        "右键中央启程水晶发起「模式 → 地图」投票发车"
                ));
    }

    private static DynamicScreenContent computeLastMatch(ServerLevel level) {
        ServerLevel overworld = level.getServer().overworld();
        SREGameRoundEndComponent roundEnd = SREGameRoundEndComponent.KEY.get(overworld);
        GameUtils.WinStatus winStatus = roundEnd.getWinStatus();
        int totalPlayers = roundEnd.players.size();
        long winnersCount = roundEnd.players.stream().filter(SREGameRoundEndComponent.RoundEndData::hasWin).count();
        long aliveCount = roundEnd.players.stream().filter(d -> !d.wasDead()).count();

        String winLabel = switch (winStatus) {
            case PASSENGERS -> "§a乘客阵营胜利";
            case KILLERS -> "§c杀手阵营胜利";
            case TIME -> "§e时间耗尽 · 乘客胜利";
            case LOOSE_END -> "§6松散结局";
            case GAMBLER -> "§5赌徒胜利";
            case RECORDER -> "§b记录者胜利";
            case NIAN_SHOU -> "§c年兽胜利";
            case LOVERS -> "§d恋人胜利";
            case CUSTOM, CUSTOM_COMPONENT -> roundEnd.CustomWinnerTitle != null
                    ? roundEnd.CustomWinnerTitle.getString() : "§d特殊阵营胜利";
            case NO_PLAYER, NOT_MODIFY, NONE -> "§7暂无上局结算记录";
        };

        List<String> topWinners = new ArrayList<>();
        for (SREGameRoundEndComponent.RoundEndData d : roundEnd.players) {
            if (d.hasWin() && d.player() != null && d.player().getName() != null) {
                topWinners.add(d.player().getName());
                if (topWinners.size() >= 4) {
                    break;
                }
            }
        }
        String winnerNames = topWinners.isEmpty() ? "—" : String.join("、", topWinners);
        int eventsCount = SRE.REPLAY_MANAGER != null ? SRE.REPLAY_MANAGER.getTimelineEvents(true).size() : 0;

        return new DynamicScreenContent(
                "上局战报摘要 · LAST MATCH SUMMARY",
                List.of(
                        "结算结果: " + winLabel,
                        "参战人数: §f" + totalPlayers + " §7| §a胜方 " + winnersCount + " §7| §b存活 " + aliveCount,
                        "胜方代表: §f" + winnerNames,
                        "回放时间轴事件: §b" + eventsCount + " 条 · 可在巨幕重播或查历史库"
                ));
    }

    private static DynamicScreenContent computeRosterSummary() {
        int totalRoles = TMMRoles.ROLES.size();
        int totalModifiers = HMLModifiers.MODIFIERS.size();
        int civilianCount = 0;
        int sheriffCount = 0;
        int killerCount = 0;
        int neutralCount = 0;
        for (SRERole role : TMMRoles.ROLES.values()) {
            if (role.isKillerTeam()) {
                killerCount++;
            } else if (role.isVigilanteTeam()) {
                sheriffCount++;
            } else if (role.isNeutralTeamBase()) {
                neutralCount++;
            } else {
                civilianCount++;
            }
        }
        RoleRosterState state = RoleRosterManager.getState();
        String rosterLine = RoleRosterManager.isEnabled()
                ? "轮换状态: §a已启用 · 当前池内 " + state.roleCounts.size() + " 职业 / " + state.modifierCounts.size() + " 修饰符"
                : "轮换状态: §e未限制（全服 " + totalRoles + " 职业全量开放）";
        String tempPool = RoleRosterManager.isPoolActive()
                ? "§d本局临时职业池生效中 (" + RoleRosterManager.poolRoleIds().size() + " 个)"
                : "§7右键屏幕打开轮换表 · 左侧终端可查百科与历史战绩";

        return new DynamicScreenContent(
                "全服职业图鉴 & 轮换池总览",
                List.of(
                        "已注册职业: §b" + totalRoles + " 个 §7| 修饰符: §d" + totalModifiers + " 个",
                        "阵营构成: §a平民 " + civilianCount + " §7· §b警长 " + sheriffCount
                                + " §7· §c杀手 " + killerCount + " §7· §e中立 " + neutralCount,
                        rosterLine,
                        tempPool
                ));
    }

    private static DynamicScreenContent computeMapCatalog(ServerLevel level) {
        MinecraftServer server = level.getServer();
        ServerLevel overworld = server.overworld();
        MapVotingComponent voting = MapVotingComponent.KEY.get(overworld);
        String presetMode = voting.getPresetGameMode();
        String modeLabel = MapVoteCommand.getLocalizedGameModeName(presetMode).getString();

        ServerMapConfig mapConfig = ServerMapConfig.getInstance(server);
        List<MapConfig.MapEntry> selectable = mapConfig.getSelectableMaps(presetMode);
        List<MapConfig.MapEntry> allMaps = mapConfig.getSelectableMaps(null);

        List<String> previewNames = new ArrayList<>();
        for (MapConfig.MapEntry entry : selectable) {
            String name = entry.displayName != null && !entry.displayName.isBlank() ? entry.displayName : entry.id;
            previewNames.add(name);
            if (previewNames.size() >= 4) {
                break;
            }
        }
        String preview = previewNames.isEmpty() ? "暂无符合当前人数的地图" : String.join(" · ", previewNames);
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(overworld);
        String loaded = areas.mapDisplayName != null && !areas.mapDisplayName.isBlank()
                ? areas.mapDisplayName
                : (areas.mapName != null ? areas.mapName : "未装载");

        return new DynamicScreenContent(
                "THE ENDLESS STAR TRAIN — 列车图池调度",
                List.of(
                        "当前模式: §b" + modeLabel + " §7| 当前地图: §f" + loaded,
                        "可用候选地图: §a" + selectable.size() + " 张 §7/ 全服共 " + allMaps.size() + " 张",
                        "精选路线: §f" + preview,
                        "右键终端查看完整图池权重或打开图形化地图图鉴"
                ));
    }

    private static DynamicScreenContent computeGameControl(ServerLevel level) {
        MinecraftServer server = level.getServer();
        ServerLevel overworld = server.overworld();
        MapVotingComponent voting = MapVotingComponent.KEY.get(overworld);
        ParticipationComponent part = ParticipationComponent.KEY.get(overworld);
        AutoStartComponent auto = AutoStartComponent.KEY.get(overworld);
        RoleRosterState roster = RoleRosterManager.getState();

        String votePause = voting.isVotingSystemPaused() ? "§c已暂停" : "§a正常运行";
        String voteActive = voting.isVotingActive()
                ? "§e地图投票中(" + Math.max(0, (voting.getVotingTimeLeft() + 19) / 20) + "s)"
                : (VoteManager.getCurrentSession() != null && !VoteManager.getCurrentSession().isEnded()
                        ? "§b模式/综合投票中" : "§7空闲");

        return new DynamicScreenContent(
                "管理员集中调控中枢 · 实时遥测",
                List.of(
                        "投票系统: " + votePause + " §7| 投票状态: " + voteActive,
                        "参战就绪: §a" + part.getParticipatingOnlineCount() + " 人 §7| 观战: §e" + part.getOptedOutOnlineCount() + " 人",
                        "职业轮换: " + (RoleRosterManager.isEnabled()
                                ? "§aON (" + roster.roleCounts.size() + "职/" + roster.modifierCounts.size() + "修)"
                                : "§eOFF (全开)")
                                + " §7| 自动开局: " + (auto.isAutoStartActive() ? "§a" + (auto.startTime / 20) + "s" : "§7关闭"),
                        "支持两段模式+地图投票、78职/30修一键轮换与图形控台"
                ));
    }

    private static GameMode resolveModeByPath(String path) {
        for (var entry : SREGameModes.GAME_MODES.entrySet()) {
            if (entry.getKey().getPath().equals(path)) {
                return entry.getValue();
            }
        }
        return SREGameModes.MURDER;
    }

    public static void sendMapPoolDetailChat(ServerPlayer player) {
        MinecraftServer server = player.getServer();
        if (server == null) {
            return;
        }
        ServerLevel overworld = server.overworld();
        MapVotingComponent voting = MapVotingComponent.KEY.get(overworld);
        String presetMode = voting.getPresetGameMode();
        String modeLabel = MapVoteCommand.getLocalizedGameModeName(presetMode).getString();
        List<MapConfig.MapEntry> selectable = ServerMapConfig.getInstance(server).getSelectableMaps(presetMode);
        int participating = ParticipationComponent.KEY.get(overworld).getParticipatingOnlineCount();

        player.sendSystemMessage(Component.literal("§b════════ ✦ 终末星空列车 · 线路图池情报 ✦ ════════"));
        player.sendSystemMessage(Component.literal("§7当前预设模式: §b" + modeLabel + " §7| 参战人数: §a" + participating));
        if (selectable.isEmpty()) {
            player.sendSystemMessage(Component.literal("§e当前人数与模式下暂无可直接抽选的地图（可切换模式或增加参战人数）。"));
            return;
        }
        double totalWeight = 0.0;
        for (MapConfig.MapEntry e : selectable) {
            totalWeight += Math.max(0.0, e.getProbability());
        }
        int shown = Math.min(selectable.size(), 10);
        for (int i = 0; i < shown; i++) {
            MapConfig.MapEntry e = selectable.get(i);
            String name = e.displayName != null && !e.displayName.isBlank() ? e.displayName : e.id;
            String pct = totalWeight > 0
                    ? String.format("%.1f%%", (Math.max(0.0, e.getProbability()) * 100.0) / totalWeight)
                    : String.format("%.1f%%", 100.0 / selectable.size());
            String countLimit = (e.minCount > 0 || e.maxCount > 0)
                    ? " (" + (e.minCount > 0 ? e.minCount : 1) + "~" + (e.maxCount > 0 ? e.maxCount : "∞") + "人)"
                    : "";
            player.sendSystemMessage(Component.literal("  §f• §b" + name + " §7" + countLimit + " §8— 权重 " + pct));
        }
        if (selectable.size() > shown) {
            player.sendSystemMessage(Component.literal("§7  ... 另有 " + (selectable.size() - shown) + " 张地图，可在「地图图鉴」中浏览全部详情。"));
        }
    }

    public static void sendPlayerProgressionSummary(ServerPlayer player) {
        SREPlayerProgressionComponent prog = SREPlayerProgressionComponent.KEY.get(player);
        int dailyDone = 0, dailyTotal = 0;
        int weeklyDone = 0, weeklyTotal = 0;
        int permDone = 0, permTotal = 0;
        for (SREPlayerProgressionComponent.PassQuest q : prog.getActiveQuests()) {
            boolean done = q.progress >= q.target;
            switch (q.category) {
                case DAILY -> { dailyTotal++; if (done) dailyDone++; }
                case WEEKLY -> { weeklyTotal++; if (done) weeklyDone++; }
                case PERMANENT -> { permTotal++; if (done) permDone++; }
            }
        }
        var cards = prog.getFactionCards();
        int civCards = cards.getOrDefault(SREPlayerProgressionComponent.FactionCardType.CIVILIAN, 0);
        int killerCards = cards.getOrDefault(SREPlayerProgressionComponent.FactionCardType.KILLER, 0);
        int neutralCards = cards.getOrDefault(SREPlayerProgressionComponent.FactionCardType.NEUTRAL, 0);
        int vigCards = cards.getOrDefault(SREPlayerProgressionComponent.FactionCardType.VIGILANTE, 0);

        player.sendSystemMessage(Component.literal("§d════════ ✦ 星穹通行证 · 个人任务速览 ✦ ════════"));
        player.sendSystemMessage(Component.literal(
                "§f当前等级: §bLv." + prog.getLevel()
                        + " §7(" + prog.getExperience() + "/" + prog.getExperienceForNextLevel() + " XP"
                        + " · 累计 " + prog.getTotalExperience() + " XP)"));
        player.sendSystemMessage(Component.literal(
                "§f任务进度: §a每日 " + dailyDone + "/" + dailyTotal
                        + " §7| §b周常 " + weeklyDone + "/" + weeklyTotal
                        + " §7| §e常驻 " + permDone + "/" + permTotal));
        player.sendSystemMessage(Component.literal(
                "§f阵营卡库存: §a平民×" + civCards + " §b警长×" + vigCards
                        + " §c杀手×" + killerCards + " §e中立×" + neutralCards));
    }

    public static void sendPlayerWalletSummary(ServerPlayer player) {
        int coins = Optional.ofNullable(ItemSkinManager.getCoinNum(player)).orElse(0);
        int loot = Optional.ofNullable(ItemSkinManager.getLootChance(player)).orElse(0);
        SREPlayerProgressionComponent prog = SREPlayerProgressionComponent.KEY.get(player);
        boolean participating = ParticipationComponent.KEY.get(player.serverLevel()).isParticipating(player);

        player.sendSystemMessage(Component.literal("§6════════ ✦ 星穹资产 · 个人钱包速览 ✦ ════════"));
        player.sendSystemMessage(Component.literal("§f星穹金币: §e" + coins + " §7| §f抽奖机会: §b" + loot + " 次"));
        player.sendSystemMessage(Component.literal(
                "§7通行证累计领取: §e" + prog.getClaimedCoinRewards() + " 金币 §7· §b" + prog.getClaimedLootRewards() + " 抽奖券"));
        player.sendSystemMessage(Component.literal(
                "§7当前参战状态: " + (participating ? "§a参与下局游戏" : "§e暂不参与（观战）")));
    }

    public static void sendBeginnerGuideNewspaper(ServerPlayer player) {
        MutableComponent body = Component.literal("")
                .append(Component.literal("《星穹空间站 · 乘车与模式完全指南》\n\n").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD))
                .append(Component.literal("一、快速发车流程\n").withStyle(ChatFormatting.DARK_AQUA, ChatFormatting.BOLD))
                .append(Component.literal("1. 前往中央大厅南侧右键「星穹启程水晶」，即可发起「模式投票 → 地图投票」两段式发车。\n").withStyle(ChatFormatting.BLACK))
                .append(Component.literal("2. 如需暂离观战，请点击终端切换「参战/观战」状态，避免挂机占用开局名额。\n\n").withStyle(ChatFormatting.BLACK))
                .append(Component.literal("二、主流游戏模式速览\n").withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.BOLD))
                .append(Component.literal("• 职业轮选 / 阳光志愿 / 海选：支持按轮次或志愿权重选择自己想玩的特色职业。\n").withStyle(ChatFormatting.BLACK))
                .append(Component.literal("• 普通谋杀 / 恋人模式：经典列车潜行推理，支持双人羁绊修饰符。\n").withStyle(ChatFormatting.BLACK))
                .append(Component.literal("• 娱乐模式：烫手山芋、邪恶战争、躲猫猫、残月暴民、恶魔轮盘等快节奏趣味玩法。\n\n").withStyle(ChatFormatting.BLACK))
                .append(Component.literal("三、大厅实用设施导航\n").withStyle(ChatFormatting.DARK_GREEN, ChatFormatting.BOLD))
                .append(Component.literal("• 档案库：全职业百科(含 Ponder 演示)与历史战绩。\n").withStyle(ChatFormatting.BLACK))
                .append(Component.literal("• 棋牌室：实装可对战「恶魔轮盘赌桌」与星穹抽奖机。\n").withStyle(ChatFormatting.BLACK))
                .append(Component.literal("• 观影厅：巨幕实时战报 + 回放播放，结束对局自动滚屏。").withStyle(ChatFormatting.BLACK));

        SRENetworkMessageUtils.sendNewspaper(
                player,
                body,
                Optional.of(Component.literal("星穹空间站 · 乘车与模式指南")),
                Optional.of(Component.literal("终末星空列车乘务组")));
    }

    public static void sendStationLoreNewspaper(ServerPlayer player) {
        MutableComponent body = Component.literal("")
                .append(Component.literal("《终末星空列车 · 航行特刊》\n\n").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD))
                .append(Component.literal("【乘务长寄语】\n").withStyle(ChatFormatting.DARK_AQUA, ChatFormatting.BOLD))
                .append(Component.literal("欢迎登上停靠在深空轨站的「终末星空列车」。发车前的闲暇时光，不妨在各舱室小憩探索。\n\n").withStyle(ChatFormatting.BLACK))
                .append(Component.literal("【休闲互动推荐】\n").withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.BOLD))
                .append(Component.literal("• 餐饮区：吧台调制「液态星云拿铁」，还能获赠一枚可随时食用的「星穹冰椰特饮🥥」。\n").withStyle(ChatFormatting.BLACK))
                .append(Component.literal("• 教程实训区：可使用真实 3D 跑步机与举重卧推架热身，并翻阅《列车指令速查手册》。\n").withStyle(ChatFormatting.BLACK))
                .append(Component.literal("• 棋牌室：与好友分别坐在恶魔轮盘两侧座椅上，右键桌面即可开启一局紧张刺激的对决！\n\n").withStyle(ChatFormatting.BLACK))
                .append(Component.literal("【实用指令提示】\n").withStyle(ChatFormatting.DARK_GREEN, ChatFormatting.BOLD))
                .append(Component.literal("• /sre:records 查询历史对局与详细回放\n• /sre:roster 查看本服当前启用的职业轮换池").withStyle(ChatFormatting.BLACK));

        SRENetworkMessageUtils.sendNewspaper(
                player,
                body,
                Optional.of(Component.literal("终末星空列车 · 航行特刊")),
                Optional.of(Component.literal("星轨编年史编辑部")));
    }

    public static boolean giveCoconutIfAbsent(ServerPlayer player) {
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack existing = player.getInventory().getItem(i);
            if (existing.is(Items.PLAYER_HEAD) && existing.has(DataComponents.FOOD)) {
                Component name = existing.get(DataComponents.ITEM_NAME);
                if (name != null && name.getString().contains("椰子")) {
                    return false;
                }
            }
        }
        ItemStack coco = new ItemStack(Items.PLAYER_HEAD);
        GameProfile profile = new GameProfile(COCONUT_UUID, "MHF_CoconutB");
        profile.getProperties().put("textures", new Property("textures", COCONUT_PROFILE_VALUE, COCONUT_PROFILE_SIG));
        coco.set(DataComponents.PROFILE, new ResolvableProfile(profile));
        coco.set(DataComponents.ITEM_NAME, Component.literal("§b星穹冰椰特饮 🥥"));
        coco.set(DataComponents.FOOD, new FoodProperties.Builder()
                .nutrition(2)
                .saturationModifier(0.8f)
                .alwaysEdible()
                .build());
        if (!player.getInventory().add(coco)) {
            player.drop(coco, false);
        }
        return true;
    }
}
