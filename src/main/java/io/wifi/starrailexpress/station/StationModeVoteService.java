package io.wifi.starrailexpress.station;
import io.wifi.utils.SreI18n;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.command.AutoShutdownWhenNotRunningCommand;
import io.wifi.starrailexpress.content.command.MapVoteCommand;
import io.wifi.starrailexpress.content.vote.RolePoolVote;
import io.wifi.starrailexpress.content.vote.VoteManager;
import io.wifi.starrailexpress.content.vote.VoteOption;
import io.wifi.starrailexpress.content.vote.VoteSession;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.voting.MapVotingManager;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public final class StationModeVoteService {

    private record ModeEntry(String path, String title, String desc) {
    }

    private static final List<ModeEntry> FEATURED_MODES = List.of(
            new ModeEntry("role_rotation", SreI18n.tr("sre.auto.5de4c9c322ae"), SreI18n.tr("sre.auto.455dda2a9765")),
            new ModeEntry("nianshou", SreI18n.tr("gui.sre.vote_flow.mode_name.nianshou"),
                    SreI18n.tr("gui.sre.vote_flow.mode_description.nianshou")),
            new ModeEntry("dark_role_rotation", SreI18n.tr("sre.auto.4f27d13d1d28"), SreI18n.tr("sre.auto.577395fa121b")),
            new ModeEntry("ban_pick_draft", SreI18n.tr("sre.auto.e86a656e107b"), SreI18n.tr("sre.auto.1b26b05a1e86")),
            new ModeEntry("pass_the_pack", SreI18n.tr("sre.auto.7c3d139bdb62"), SreI18n.tr("sre.auto.91157a75d7e4")),
            new ModeEntry("white_elephant_draft", SreI18n.tr("sre.auto.1852c7140af9"), SreI18n.tr("sre.auto.bb0900c22fb2")),
            new ModeEntry("blind_auction_draft", SreI18n.tr("sre.auto.6318a421ab7d"), SreI18n.tr("sre.auto.09fb12981e7f")),
            new ModeEntry("dual_pocket", SreI18n.tr("sre.auto.459a0fd92781"), SreI18n.tr("sre.auto.da58070ac214")),
            new ModeEntry("risky_reroll_rotation", SreI18n.tr("sre.auto.f28a90c7abfc"), SreI18n.tr("sre.auto.0d554cecec7c")),
            new ModeEntry("murder", SreI18n.tr("sre.auto.478ab45f2489"), SreI18n.tr("sre.auto.aad706cd561a")),
            new ModeEntry("volunteer_open_select", SreI18n.tr("sre.auto.4331eaa7be68"), SreI18n.tr("sre.auto.05cdc223de1b")),
            new ModeEntry("volunteer", SreI18n.tr("sre.auto.27ad59ce84f1"), SreI18n.tr("sre.auto.625a658405c4")),
            new ModeEntry("role_pick", SreI18n.tr("sre.auto.0b585090cf4c"), SreI18n.tr("sre.auto.1e46427fedbd")),
            new ModeEntry("five_random", SreI18n.tr("sre.auto.df40d81e076a"), SreI18n.tr("sre.auto.181b33f014bb")),
            new ModeEntry("tnt_tag", SreI18n.tr("sre.auto.015bccf80eb1"), SreI18n.tr("sre.auto.f930cdb3f2b1")),
            new ModeEntry("evil_war", SreI18n.tr("sre.auto.8c18a566efc1"), SreI18n.tr("sre.auto.9db58b6ef185")),
            new ModeEntry("mob_riot", SreI18n.tr("sre.auto.a0d53f3dfac9"), SreI18n.tr("sre.auto.dc312a916ad9")),
            new ModeEntry("door_mode", SreI18n.tr("sre.auto.960f49aff22d"), SreI18n.tr("sre.auto.caea458fa6f0")),
            new ModeEntry("class_change", SreI18n.tr("sre.auto.41a41286b1f2"), SreI18n.tr("sre.auto.c98aad938ea9")),
            new ModeEntry("hide_and_seek", SreI18n.tr("sre.auto.6adb6e932792"), SreI18n.tr("sre.auto.c10f8966fde9")),
            new ModeEntry("lover", SreI18n.tr("sre.auto.2cf3ad417d13"), SreI18n.tr("sre.auto.b991a6be0a20")));

    private StationModeVoteService() {
    }

    public static boolean startModeThenMapVote(CommandSourceStack source, @Nullable ServerPlayer caller) {
        MinecraftServer server = source.getServer();
        ServerLevel overworld = server.overworld();
        if (AutoShutdownWhenNotRunningCommand.autoShutdownWhenGameNotRunning || GameUtils.isStartingGame) {
            notifyError(source, caller, SreI18n.tr("sre.auto.29dafff4ab82"));
            return false;
        }
        if (SREGameWorldComponent.KEY.get(overworld).isRunning()) {
            notifyError(source, caller, SreI18n.tr("sre.auto.bf2c0c5f309d"));
            return false;
        }
        if (RolePoolVote.isRunning()) {
            notifyError(source, caller, SreI18n.tr("sre.auto.11ef6ff125c0"));
            return false;
        }
        VoteSession existing = VoteManager.getCurrentSession();
        if (existing != null && !existing.isEnded()) {
            notifyError(source, caller, SreI18n.tr("sre.auto.0df2f2f43c30"));
            return false;
        }
        MapVotingManager votingManager = MapVotingManager.getInstance();
        if (votingManager.isVotingActive()) {
            notifyError(source, caller, SreI18n.tr("sre.auto.df747633a205"));
            return false;
        }
        // 参考数据包 sre:start_vote_mode：发车前先自动恢复可能处于暂停状态的地图投票系统
        if (votingManager.isVotingSystemPaused()) {
            votingManager.setVotingSystemPaused(false);
        }

        List<ServerPlayer> targets = new ArrayList<>();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (player.gameMode.getGameModeForPlayer() != GameType.SPECTATOR) {
                targets.add(player);
            }
        }
        if (targets.isEmpty()) {
            targets.addAll(server.getPlayerList().getPlayers());
        }
        if (targets.isEmpty()) {
            notifyError(source, caller, SreI18n.tr("sre.auto.b10282b3171a"));
            return false;
        }

        VoteManager.VoteBuilder builder = VoteManager.builder(Component.translatable("sre.auto.61dc69db57de"))
                .duration(12 * 20)
                .allowReVote(true)
                .showResults(true)
                .syncInterval(0)
                .maxSelect(1)
                .type("game_mode")
                .targetPlayers(targets);

        var options = modeOptions(votingManager::isValidGameMode);
        options.forEach(builder::addOption);
        if (options.size() < 2) {
            notifyError(source, caller, SreI18n.tr("sre.auto.f8acb83a8bee"));
            votingManager.startVoting(200);
            return true;
        }

        builder.callback(session -> onModeVoteFinished(server, session));
        VoteSession started = builder.start();
        if (started == null) {
            notifyError(source, caller, SreI18n.tr("sre.auto.96a5e9b9d54b"));
            return false;
        }

        Component announce = Component.translatable("sre.auto.7bdbd7e181dd").withStyle(ChatFormatting.AQUA)
                .append(Component.translatable("sre.auto.4187cdb37912").withStyle(ChatFormatting.WHITE));
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            p.sendSystemMessage(announce);
        }
        return true;
    }

    static List<VoteOption> modeOptions(java.util.function.Predicate<String> registered) {
        return FEATURED_MODES.stream().filter(entry -> registered.test(entry.path()))
                .map(entry -> VoteOption.text(Component.literal(entry.title()), "mode:" + entry.path(),
                        Component.literal(entry.desc())))
                .toList();
    }

    static String winningMode(List<String> leaders) {
        if (leaders.isEmpty()) return "murder";
        // 围猎移到首屏只改变展示顺序；并列时仍按原来的顺序优先其它模式。
        String id = leaders.getFirst();
        if ("mode:nianshou".equals(id) && leaders.size() > 1) id = leaders.get(1);
        return id != null && id.startsWith("mode:") ? id.substring("mode:".length()) : "murder";
    }

    private static void onModeVoteFinished(MinecraftServer server, VoteSession session) {
        var tops = session.getTopResults();
        String selectedMode = winningMode(tops == null ? List.of() : tops.stream().map(java.util.Map.Entry::getKey).toList());
        MapVotingManager votingManager = MapVotingManager.getInstance();
        if (!votingManager.isValidGameMode(selectedMode)) {
            selectedMode = "murder";
        }
        votingManager.setPresetGameMode(selectedMode);
        Component modeName = MapVoteCommand.getLocalizedGameModeName(selectedMode);
        Component msg = Component.translatable("sre.auto.ff22a5c9a174").withStyle(ChatFormatting.GREEN)
                .append(Component.translatable("sre.auto.9238694b1795").withStyle(ChatFormatting.WHITE))
                .append(modeName.copy().withStyle(ChatFormatting.GOLD))
                .append(Component.translatable("sre.auto.ccdcfe6c8f4c").withStyle(ChatFormatting.WHITE));
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            player.sendSystemMessage(msg);
        }
        try {
            votingManager.startVoting(200);
        } catch (Throwable t) {
            SRE.LOGGER.error("StationModeVoteService failed to chain map voting", t);
        }
    }

    private static void notifyError(CommandSourceStack source, @Nullable ServerPlayer caller, String text) {
        Component msg = Component.literal(text).withStyle(ChatFormatting.RED);
        if (caller != null) {
            caller.displayClientMessage(msg, true);
        } else {
            source.sendFailure(msg);
        }
    }
}
