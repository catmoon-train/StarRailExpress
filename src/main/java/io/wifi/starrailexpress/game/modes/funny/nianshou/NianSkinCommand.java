package io.wifi.starrailexpress.game.modes.funny.nianshou;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent.GameStatus;
import io.wifi.starrailexpress.content.entity.NianBeastEntity;
import io.wifi.starrailexpress.content.entity.NianBeastEntity.Skin;
import io.wifi.starrailexpress.disguise.EntityDisguise;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.network.OpenStationScreenPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.UUID;

import static io.wifi.starrailexpress.game.modes.funny.nianshou.NianShouKit.text;

/** 站台包只打开选择界面，提交仍走同一个服务端管理指令。 */
public final class NianSkinCommand {
    private NianSkinCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        var window = Commands.argument("window", StringArgumentType.word());
        for (Skin skin : Skin.values()) {
            window.then(Commands.literal(skin.id).executes(ctx -> run(ctx, skin)));
        }
        dispatcher.register(Commands.literal("sre:nianskin")
                .requires(source -> source.hasPermission(2))
                .executes(ctx -> run(ctx, null))
                .then(Commands.literal("select").then(window)));
    }

    static boolean directOperator(CommandSourceStack source, CommandSource actor, int playerPermission) {
        // 1.21.1 的 withSource 仅在底层命令源就是本人时返回原栈；execute as 只会改执行实体。
        return source.hasPermission(2) && playerPermission >= 2 && source.withSource(actor) == source;
    }

    static String screenId(UUID window, Skin skin) {
        return "nian_skin:" + window + ":" + skin.id;
    }

    static boolean canPreselect(GameStatus status, boolean starting) {
        return status == GameStatus.INACTIVE && !starting;
    }

    private static int run(CommandContext<CommandSourceStack> ctx, Skin choice) throws CommandSyntaxException {
        var source = ctx.getSource();
        var player = source.getPlayerOrException();
        var server = source.getServer();
        if (!directOperator(source, player, server.getProfilePermissions(player.getGameProfile()))
                || player.serverLevel() != source.getLevel() || player.hasDisconnected()
                || server.getPlayerList().getPlayer(player.getUUID()) != player) return 0;

        var level = player.serverLevel();
        boolean preselect = canPreselect(SREGameWorldComponent.KEY.get(level).getGameStatus(), GameUtils.isStartingGame);
        var round = preselect ? null : SRENianShouGameMode.currentRound(level);
        var targets = round == null ? List.<ServerPlayer>of() : round.skinTargets();
        if (!preselect && targets.isEmpty()) {
            source.sendFailure(text(choice == null ? "skin.unavailable" : "skin.expired"));
            return 0;
        }

        var skins = SRENianShouGameMode.skins(level);
        UUID roundId = round == null ? null : round.roundId;
        if (choice == null) {
            Skin current = preselect ? skins.pending() : skins.prepared(roundId);
            if (current == null) current = Skin.read(EntityDisguise.get(targets.getFirst()).nbt());
            UUID window = skins.open(player, roundId, level.getGameTime());
            ServerPlayNetworking.send(player, new OpenStationScreenPayload(screenId(window, current)));
            return 1;
        }
        var result = skins.submit(player, roundId, StringArgumentType.getString(ctx, "window"), choice,
                level.getGameTime(), () -> targets.stream().allMatch(beast -> NianBeastEntity.setSkin(beast, choice)));
        if (result != NianSkinState.Submission.APPLIED) {
            source.sendFailure(text(result == NianSkinState.Submission.EXPIRED ? "skin.expired" : "skin.unavailable"));
            return 0;
        }
        source.sendSuccess(() -> text(preselect ? "skin.queued" : "skin.changed",
                Component.translatable("screen.sre.nianskin." + choice.id)), false);
        return 1;
    }
}
