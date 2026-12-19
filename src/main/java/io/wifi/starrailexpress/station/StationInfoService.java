package io.wifi.starrailexpress.station;
import io.wifi.utils.SreI18n;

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
                : (areas.mapName != null ? areas.mapName : SreI18n.tr("sre.auto.0bc8928cdba7"));

        String statusLine;
        VoteSession voteSession = VoteManager.getCurrentSession();
        if (game.isRunning()) {
            statusLine = SreI18n.tr("sre.auto.aa1bc98cc852") + loadedMap + ")";
        } else if (RolePoolVote.isRunning()) {
            statusLine = SreI18n.tr("sre.auto.703a49ee3486");
        } else if (voteSession != null && !voteSession.isEnded()) {
            statusLine = SreI18n.tr("sre.auto.c437a52b0bb3");
        } else if (voting.isVotingActive()) {
            int sec = Math.max(0, (voting.getVotingTimeLeft() + 19) / 20);
            statusLine = SreI18n.tr("sre.auto.47eb4a0d2d4d") + sec + "s";
        } else {
            int diff = Math.max(0, minPlayers - participating);
            statusLine = diff == 0
                    ? SreI18n.tr("sre.auto.3296ff8d26ae")
                    : SreI18n.tr("sre.auto.71246f613115") + diff + SreI18n.tr("sre.auto.2987919d36ff");
        }

        RoleRosterState roster = RoleRosterManager.getState();
        String rosterText = RoleRosterManager.isEnabled()
                ? SreI18n.tr("sre.auto.15c95dee1a0c") + roster.roleCounts.size() + SreI18n.tr("sre.auto.6cc463b203ca") + roster.modifierCounts.size() + SreI18n.tr("sre.auto.19d15448fade")
                : SreI18n.tr("sre.auto.2413e0ba0948");

        AutoStartComponent autoStart = AutoStartComponent.KEY.get(overworld);
        String autoText = autoStart.isAutoStartActive()
                ? SreI18n.tr("sre.auto.644dc2a8ff9b") + Math.max(0, (autoStart.getTime() + 19) / 20) + "s"
                : SreI18n.tr("sre.auto.7a7de874a083");

        return new DynamicScreenContent(
                SreI18n.tr("sre.auto.6f9d709f73a9"),
                List.of(
                        statusLine,
                        SreI18n.tr("sre.auto.adb551a5a58c") + online + SreI18n.tr("sre.auto.ea637a6541f4") + participating + SreI18n.tr("sre.auto.5f007c2387d5") + spectating,
                        SreI18n.tr("sre.auto.fb77847ed504") + modeLabel + SreI18n.tr("sre.auto.7a3ad4591325") + minPlayers + SreI18n.tr("sre.auto.cf5bdcef4101") + autoText,
                        rosterText,
                        SreI18n.tr("sre.auto.38928bdf7ec2")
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
            case PASSENGERS -> SreI18n.tr("sre.auto.a407f511a0fa");
            case KILLERS -> SreI18n.tr("sre.auto.36d79044f4af");
            case TIME -> SreI18n.tr("sre.auto.fa95abc603b4");
            case LOOSE_END -> SreI18n.tr("sre.auto.4c77930fd1b4");
            case GAMBLER -> SreI18n.tr("sre.auto.f6f60b237f07");
            case RECORDER -> SreI18n.tr("sre.auto.5e7f57d7eb4b");
            case NIAN_SHOU -> SreI18n.tr("sre.auto.ac083f02eef4");
            case LOVERS -> SreI18n.tr("sre.auto.310f253c6913");
            case CUSTOM, CUSTOM_COMPONENT -> roundEnd.CustomWinnerTitle != null
                    ? roundEnd.CustomWinnerTitle.getString() : SreI18n.tr("sre.auto.f35030fcc5f4");
            case NO_PLAYER, NOT_MODIFY, NONE -> SreI18n.tr("sre.auto.ede491abd849");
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
                SreI18n.tr("sre.auto.6c988575345e"),
                List.of(
                        SreI18n.tr("sre.auto.87ea7cc5223f") + winLabel,
                        SreI18n.tr("sre.auto.3eb5640a4389") + totalPlayers + SreI18n.tr("sre.auto.d673c9b80aaa") + winnersCount + SreI18n.tr("sre.auto.24c61c7efa2a") + aliveCount,
                        SreI18n.tr("sre.auto.cf0eb9fa1089") + winnerNames,
                        SreI18n.tr("sre.auto.f3888f21b198") + eventsCount + SreI18n.tr("sre.auto.9749a66e21fc")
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
                ? SreI18n.tr("sre.auto.1ab9d6a55dee") + state.roleCounts.size() + SreI18n.tr("sre.auto.41d94a0fe0c3") + state.modifierCounts.size() + SreI18n.tr("sre.auto.3d1a90625ebd")
                : SreI18n.tr("sre.auto.1f7a5056e8d4") + totalRoles + SreI18n.tr("sre.auto.01372a958e69");
        String tempPool = RoleRosterManager.isPoolActive()
                ? SreI18n.tr("sre.auto.ed13dff8cac9") + RoleRosterManager.poolRoleIds().size() + SreI18n.tr("sre.auto.5191ee07cf3c")
                : SreI18n.tr("sre.auto.2deaa851cafb");

        return new DynamicScreenContent(
                SreI18n.tr("sre.auto.f715cbf2cba2"),
                List.of(
                        SreI18n.tr("sre.auto.89cd13800441") + totalRoles + SreI18n.tr("sre.auto.f7c2422778db") + totalModifiers + SreI18n.tr("sre.auto.5d2af7d2aee5"),
                        SreI18n.tr("sre.auto.1df2e9a81bda") + civilianCount + SreI18n.tr("sre.auto.73db7e99b461") + sheriffCount
                                + SreI18n.tr("sre.auto.23a3356a6de0") + killerCount + SreI18n.tr("sre.auto.93b74890352c") + neutralCount,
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
        String preview = previewNames.isEmpty() ? SreI18n.tr("sre.auto.b814de1d2863") : String.join(" · ", previewNames);
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(overworld);
        String loaded = areas.mapDisplayName != null && !areas.mapDisplayName.isBlank()
                ? areas.mapDisplayName
                : (areas.mapName != null ? areas.mapName : SreI18n.tr("sre.auto.0bc8928cdba7"));

        return new DynamicScreenContent(
                SreI18n.tr("sre.auto.234b8d685641"),
                List.of(
                        SreI18n.tr("sre.auto.6a883fa9d7f2") + modeLabel + SreI18n.tr("sre.auto.c0dca536a9db") + loaded,
                        SreI18n.tr("sre.auto.9aea96b6e6f2") + selectable.size() + SreI18n.tr("sre.auto.8e5893c99ce3") + allMaps.size() + SreI18n.tr("sre.auto.555383ea66f9"),
                        SreI18n.tr("sre.auto.d81489e36e51") + preview,
                        SreI18n.tr("sre.auto.09dc13e0b106")
                ));
    }

    private static DynamicScreenContent computeGameControl(ServerLevel level) {
        MinecraftServer server = level.getServer();
        ServerLevel overworld = server.overworld();
        MapVotingComponent voting = MapVotingComponent.KEY.get(overworld);
        ParticipationComponent part = ParticipationComponent.KEY.get(overworld);
        AutoStartComponent auto = AutoStartComponent.KEY.get(overworld);
        RoleRosterState roster = RoleRosterManager.getState();

        String votePause = voting.isVotingSystemPaused() ? SreI18n.tr("sre.auto.0316bef68430") : SreI18n.tr("sre.auto.14b68841fff9");
        String voteActive = voting.isVotingActive()
                ? SreI18n.tr("sre.auto.6e6866356012") + Math.max(0, (voting.getVotingTimeLeft() + 19) / 20) + "s)"
                : (VoteManager.getCurrentSession() != null && !VoteManager.getCurrentSession().isEnded()
                        ? SreI18n.tr("sre.auto.12fe4ad3c8d5") : SreI18n.tr("sre.auto.7f33fc9fa772"));

        return new DynamicScreenContent(
                SreI18n.tr("sre.auto.22fa2b79b857"),
                List.of(
                        SreI18n.tr("sre.auto.a2552fa971de") + votePause + SreI18n.tr("sre.auto.24c356168762") + voteActive,
                        SreI18n.tr("sre.auto.00b97516e0aa") + part.getParticipatingOnlineCount() + SreI18n.tr("sre.auto.348d59a51f6f") + part.getOptedOutOnlineCount() + SreI18n.tr("sre.auto.3d16caaa6ac4"),
                        SreI18n.tr("sre.auto.f4ada1d2ef6d") + (RoleRosterManager.isEnabled()
                                ? "§aON (" + roster.roleCounts.size() + SreI18n.tr("sre.auto.6cc463b203ca") + roster.modifierCounts.size() + SreI18n.tr("sre.auto.19d15448fade")
                                : SreI18n.tr("sre.auto.b4425bda5436"))
                                + SreI18n.tr("sre.auto.56eafaa00a6b") + (auto.isAutoStartActive() ? "§a" + (auto.startTime / 20) + "s" : SreI18n.tr("sre.auto.444c8bcbe795")),
                        SreI18n.tr("sre.auto.d5b6b0d12164")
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

        player.sendSystemMessage(Component.translatable("sre.auto.7a4e46da3db9"));
        player.sendSystemMessage(Component.translatable("sre.auto.c6a9ba289762").append(String.valueOf(modeLabel)).append(Component.translatable("sre.auto.6199d6511908")).append(String.valueOf(participating)));
        if (selectable.isEmpty()) {
            player.sendSystemMessage(Component.translatable("sre.auto.fde1d3350c41"));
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
                    ? " (" + (e.minCount > 0 ? e.minCount : 1) + "~" + (e.maxCount > 0 ? e.maxCount : "∞") + SreI18n.tr("sre.auto.78cf8528aa82")
                    : "";
            player.sendSystemMessage(Component.literal("  §f• §b").append(String.valueOf(name)).append(" §7").append(String.valueOf(countLimit)).append(Component.translatable("sre.auto.5f778d8425f4")).append(String.valueOf(pct)));
        }
        if (selectable.size() > shown) {
            player.sendSystemMessage(Component.translatable("sre.auto.3e6aecb8ccbe").append(String.valueOf((selectable.size() - shown))).append(Component.translatable("sre.auto.bd616b909e3a")));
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

        player.sendSystemMessage(Component.translatable("sre.auto.a5d21ab0ad8e"));
        player.sendSystemMessage(Component.translatable("sre.auto.3f3b9fbb85d5").append(String.valueOf(prog.getLevel())).append(" §7(").append(String.valueOf(prog.getExperience())).append("/").append(String.valueOf(prog.getExperienceForNextLevel())).append(" XP").append(Component.translatable("sre.auto.8a15477a91df")).append(String.valueOf(prog.getTotalExperience())).append(" XP)"));
        player.sendSystemMessage(Component.translatable("sre.auto.0ad938a72af6").append(String.valueOf(dailyDone)).append("/").append(String.valueOf(dailyTotal)).append(Component.translatable("sre.auto.8c2080041a42")).append(String.valueOf(weeklyDone)).append("/").append(String.valueOf(weeklyTotal)).append(Component.translatable("sre.auto.fd08fbe0eb58")).append(String.valueOf(permDone)).append("/").append(String.valueOf(permTotal)));
        player.sendSystemMessage(Component.translatable("sre.auto.863cb32e27b5").append(String.valueOf(civCards)).append(Component.translatable("sre.auto.afa354ceeb84")).append(String.valueOf(vigCards)).append(Component.translatable("sre.auto.5784b8840cbb")).append(String.valueOf(killerCards)).append(Component.translatable("sre.auto.5eada3a7ec43")).append(String.valueOf(neutralCards)));
    }

    public static void sendPlayerWalletSummary(ServerPlayer player) {
        int coins = Optional.ofNullable(ItemSkinManager.getCoinNum(player)).orElse(0);
        int loot = Optional.ofNullable(ItemSkinManager.getLootChance(player)).orElse(0);
        SREPlayerProgressionComponent prog = SREPlayerProgressionComponent.KEY.get(player);
        boolean participating = ParticipationComponent.KEY.get(player.serverLevel()).isParticipating(player);

        player.sendSystemMessage(Component.translatable("sre.auto.acc2adfbdcf5"));
        player.sendSystemMessage(Component.translatable("sre.auto.347354404d96").append(String.valueOf(coins)).append(Component.translatable("sre.auto.a1ba432417e1")).append(String.valueOf(loot)).append(Component.translatable("sre.auto.95410f85b8e2")));
        player.sendSystemMessage(Component.translatable("sre.auto.9d8168176b31").append(String.valueOf(prog.getClaimedCoinRewards())).append(Component.translatable("sre.auto.b8c2614bfd26")).append(String.valueOf(prog.getClaimedLootRewards())).append(Component.translatable("sre.auto.0b33a0e73a66")));
        player.sendSystemMessage(Component.translatable("sre.auto.7d59c33249c6")
                .append(participating ? Component.translatable("sre.auto.6e59ea0dbc4b")
                        : Component.translatable("sre.auto.29a690313dd1")));
    }

    public static void sendBeginnerGuideNewspaper(ServerPlayer player) {
        MutableComponent body = Component.literal("")
                .append(Component.translatable("sre.auto.29607991099e").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD))
                .append(Component.translatable("sre.auto.1b4bf9a112aa").withStyle(ChatFormatting.DARK_AQUA, ChatFormatting.BOLD))
                .append(Component.translatable("sre.auto.878cd2ad000a").withStyle(ChatFormatting.BLACK))
                .append(Component.translatable("sre.auto.9c4ce459fd5e").withStyle(ChatFormatting.BLACK))
                .append(Component.translatable("sre.auto.4c71b8ed29db").withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.BOLD))
                .append(Component.translatable("sre.auto.4c78f1b363fe").withStyle(ChatFormatting.BLACK))
                .append(Component.translatable("sre.auto.84a8e7cd1cb1").withStyle(ChatFormatting.BLACK))
                .append(Component.translatable("sre.auto.4712680311d5").withStyle(ChatFormatting.BLACK))
                .append(Component.translatable("sre.auto.1b9fc422b674").withStyle(ChatFormatting.DARK_GREEN, ChatFormatting.BOLD))
                .append(Component.translatable("sre.auto.7038c02a46a1").withStyle(ChatFormatting.BLACK))
                .append(Component.translatable("sre.auto.8d1103a63520").withStyle(ChatFormatting.BLACK))
                .append(Component.translatable("sre.auto.cd18407b8f33").withStyle(ChatFormatting.BLACK));

        SRENetworkMessageUtils.sendNewspaper(
                player,
                body,
                Optional.of(Component.translatable("sre.auto.44c2d53b548e")),
                Optional.of(Component.translatable("sre.auto.ee8b5839083a")));
    }

    public static void sendStationLoreNewspaper(ServerPlayer player) {
        MutableComponent body = Component.literal("")
                .append(Component.translatable("sre.auto.784c58645c29").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD))
                .append(Component.translatable("sre.auto.40cc6062ad36").withStyle(ChatFormatting.DARK_AQUA, ChatFormatting.BOLD))
                .append(Component.translatable("sre.auto.c1bec4c133ca").withStyle(ChatFormatting.BLACK))
                .append(Component.translatable("sre.auto.6d9f619419bc").withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.BOLD))
                .append(Component.translatable("sre.auto.726fb8a09de5").withStyle(ChatFormatting.BLACK))
                .append(Component.translatable("sre.auto.bcedf21cfb44").withStyle(ChatFormatting.BLACK))
                .append(Component.translatable("sre.auto.c8559c6a2401").withStyle(ChatFormatting.BLACK))
                .append(Component.translatable("sre.auto.f690e02ea68b").withStyle(ChatFormatting.DARK_GREEN, ChatFormatting.BOLD))
                .append(Component.translatable("sre.auto.01fc778ae194").withStyle(ChatFormatting.BLACK));

        SRENetworkMessageUtils.sendNewspaper(
                player,
                body,
                Optional.of(Component.translatable("sre.auto.b4f3b6931bf8")),
                Optional.of(Component.translatable("sre.auto.1f90cbd31d26")));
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
        coco.set(DataComponents.ITEM_NAME, Component.translatable("sre.auto.1256cb40b11a"));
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
