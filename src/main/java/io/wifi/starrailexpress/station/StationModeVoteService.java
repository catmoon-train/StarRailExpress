package io.wifi.starrailexpress.station;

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
            new ModeEntry("role_rotation", "§f职业轮选模式", "轮流选择自己的职业，战术博弈首选"),
            new ModeEntry("dark_role_rotation", "§8不光明轮抽模式", "轮选时不显示左侧职业，全程暗牌心理博弈"),
            new ModeEntry("ban_pick_draft", "§4BP 禁选征召模式", "先匿名禁用热门职业再替补进入轮抽"),
            new ModeEntry("pass_the_pack", "§b传包轮抽模式", "小组接力传递残包，从剩牌反推上家动向"),
            new ModeEntry("white_elephant_draft", "§e白象抢牌轮抽", "可盲翻新牌或直接截胡他人已选明牌职业"),
            new ModeEntry("blind_auction_draft", "§6暗标竞拍模式", "每人100筹码暗标竞拍，余款折算为开局金币"),
            new ModeEntry("dual_pocket", "§5双身份潜伏开局", "开局携带双职业卡，前60秒内随时二选一定型"),
            new ModeEntry("risky_reroll_rotation", "§c代价重随轮抽", "可重随轮抽候选，每次必附带隐藏负面修饰符"),
            new ModeEntry("murder", "§a普通谋杀模式", "经典推理对局，系统自动分配职业"),
            new ModeEntry("volunteer_open_select", "§d海选模式", "志愿+轮抽+阳光自选综合模式"),
            new ModeEntry("volunteer", "§6阳光志愿模式", "排序志愿按权重分配心仪职业"),
            new ModeEntry("role_pick", "§b阳光自选模式", "开局自由抢选自己想玩的职业"),
            new ModeEntry("five_random", "§e五项随机模式", "五大主流模式中随机抽取一种开局"),
            new ModeEntry("tnt_tag", "§c烫手的山芋", "娱乐模式\n传递炸弹追逐，适合人数较少时"),
            new ModeEntry("evil_war", "§3邪恶战争", "娱乐模式\n亡命徒 vs 杀手团队对抗"),
            new ModeEntry("mob_riot", "§a残月暴民模式", "高能趣味混战与变身对抗"),
            new ModeEntry("door_mode", "§6诡门酒店 (DOORS)", "闯过100扇程序化酒店诡门或反杀8大特殊机制杀手"),
            new ModeEntry("class_change", "§9职业变换模式", "随时随地随机变更你的职业"),
            new ModeEntry("hide_and_seek", "§d躲猫猫模式", "躲猫猫版列车追逃推理"),
            new ModeEntry("lover", "§e恋人模式", "恋人修饰符出现概率大幅提高"));

    private StationModeVoteService() {
    }

    public static boolean startModeThenMapVote(CommandSourceStack source, @Nullable ServerPlayer caller) {
        MinecraftServer server = source.getServer();
        ServerLevel overworld = server.overworld();
        if (AutoShutdownWhenNotRunningCommand.autoShutdownWhenGameNotRunning || GameUtils.isStartingGame) {
            notifyError(source, caller, "✦ 当前游戏正在启动发车，暂时无法开启新的投票。");
            return false;
        }
        if (SREGameWorldComponent.KEY.get(overworld).isRunning()) {
            notifyError(source, caller, "✦ 对局已经开始，请在当前对局结束后再发起投票。");
            return false;
        }
        if (RolePoolVote.isRunning()) {
            notifyError(source, caller, "✦ 当前正在进行职业池投票，请等待投票结束。");
            return false;
        }
        VoteSession existing = VoteManager.getCurrentSession();
        if (existing != null && !existing.isEnded()) {
            notifyError(source, caller, "✦ 当前已有投票正在进行中，请先完成或等待结束。");
            return false;
        }
        MapVotingManager votingManager = MapVotingManager.getInstance();
        if (votingManager.isVotingActive()) {
            notifyError(source, caller, "✦ 地图投票已经在进行中，请直接选择地图或等待发车。");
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
            notifyError(source, caller, "✦ 当前在线玩家数为 0，无法发起模式投票。");
            return false;
        }

        VoteManager.VoteBuilder builder = VoteManager.builder(Component.literal("§b✦ 请选择本局想游玩的游戏模式 ✦"))
                .duration(12 * 20)
                .allowReVote(true)
                .showResults(true)
                .syncInterval(0)
                .maxSelect(1)
                .type("game_mode")
                .targetPlayers(targets);

        int optionCount = 0;
        for (ModeEntry entry : FEATURED_MODES) {
            if (votingManager.isValidGameMode(entry.path())) {
                builder.addOption(VoteOption.text(
                        Component.literal(entry.title()),
                        "mode:" + entry.path(),
                        Component.literal(entry.desc())));
                optionCount++;
            }
        }
        if (optionCount < 2) {
            notifyError(source, caller, "✦ 可用游戏模式不足 2 个，直接尝试开启地图投票。");
            votingManager.startVoting(200);
            return true;
        }

        builder.callback(session -> onModeVoteFinished(server, session));
        VoteSession started = builder.start();
        if (started == null) {
            notifyError(source, caller, "✦ 投票启动失败，当前已有活跃投票。");
            return false;
        }

        Component announce = Component.literal("✦ [星穹发车投票] ").withStyle(ChatFormatting.AQUA)
                .append(Component.literal("已开启 12 秒游戏模式投票，结束后将自动进入地图投票！").withStyle(ChatFormatting.WHITE));
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            p.sendSystemMessage(announce);
        }
        return true;
    }

    private static void onModeVoteFinished(MinecraftServer server, VoteSession session) {
        String selectedMode = "murder";
        List<java.util.Map.Entry<String, VoteSession.VoteResultOption>> tops = session.getTopResults();
        if (tops != null && !tops.isEmpty()) {
            String rid = tops.getFirst().getValue().option().resultId();
            if (rid != null && rid.startsWith("mode:")) {
                selectedMode = rid.substring("mode:".length());
            }
        }
        MapVotingManager votingManager = MapVotingManager.getInstance();
        if (!votingManager.isValidGameMode(selectedMode)) {
            selectedMode = "murder";
        }
        votingManager.setPresetGameMode(selectedMode);
        Component modeName = MapVoteCommand.getLocalizedGameModeName(selectedMode);
        Component msg = Component.literal("✦ [模式确认] ").withStyle(ChatFormatting.GREEN)
                .append(Component.literal("本局模式已选定为「").withStyle(ChatFormatting.WHITE))
                .append(modeName.copy().withStyle(ChatFormatting.GOLD))
                .append(Component.literal("」，请投票选择地图！").withStyle(ChatFormatting.WHITE));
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
