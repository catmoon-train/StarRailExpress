package io.wifi.starrailexpress.game.modes.funny.nianshou;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.wifi.starrailexpress.content.entity.NianBeastEntity;
import io.wifi.starrailexpress.content.entity.NianBeastEntity.Skin;
import io.wifi.starrailexpress.disguise.EntityDisguise;
import io.wifi.starrailexpress.network.OpenStationScreenPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

import java.util.UUID;

import static io.wifi.starrailexpress.game.modes.funny.nianshou.NianShouKit.text;

/** 站台包只打开选择界面，提交仍走同一个服务端管理指令。 */
public final class NianSkinCommand {
    private NianSkinCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        var round = Commands.argument("round", StringArgumentType.word());
        for (Skin skin : Skin.values()) {
            round.then(Commands.literal(skin.id).executes(ctx -> run(ctx, skin)));
        }
        dispatcher.register(Commands.literal("sre:nianskin")
                .requires(source -> source.hasPermission(2))
                .executes(ctx -> run(ctx, null))
                .then(Commands.literal("select").then(round)));
    }

    static boolean directOperator(CommandSourceStack source, CommandSource actor, int playerPermission) {
        // 1.21.1 的 withSource 仅在底层命令源就是本人时返回原栈；execute as 只会改执行实体。
        return source.hasPermission(2) && playerPermission >= 2 && source.withSource(actor) == source;
    }

    static String screenId(UUID roundId, Skin skin) {
        return "nian_skin:" + roundId + ":" + skin.id;
    }

    static boolean matchesRound(UUID roundId, String submitted) {
        // 只接受界面收到的完整规范串，不能把缩写 UUID 当成另一个合法入口。
        return roundId.toString().equals(submitted);
    }

    private static int run(CommandContext<CommandSourceStack> ctx, Skin choice) throws CommandSyntaxException {
        var source = ctx.getSource();
        var player = source.getPlayerOrException();
        var server = source.getServer();
        if (!directOperator(source, player, server.getProfilePermissions(player.getGameProfile()))
                || player.serverLevel() != source.getLevel() || player.hasDisconnected()
                || server.getPlayerList().getPlayer(player.getUUID()) != player) return 0;

        var round = SRENianShouGameMode.currentRound(player.serverLevel());
        if (choice != null && (round == null || !matchesRound(round.roundId, StringArgumentType.getString(ctx, "round")))) {
            source.sendFailure(text("skin.expired"));
            return 0;
        }
        var targets = round == null ? null : round.skinTargets();
        if (targets == null || targets.isEmpty()) {
            source.sendFailure(text("skin.unavailable"));
            return 0;
        }
        if (choice == null) {
            Skin current = Skin.read(EntityDisguise.get(targets.getFirst()).nbt());
            ServerPlayNetworking.send(player, new OpenStationScreenPayload(screenId(round.roundId, current)));
        } else {
            for (var beast : targets) {
                if (!NianBeastEntity.setSkin(beast, choice)) {
                    source.sendFailure(text("skin.unavailable"));
                    return 0;
                }
            }
            source.sendSuccess(() -> text("skin.changed", Component.translatable("screen.sre.nianskin." + choice.id)), false);
        }
        return 1;
    }
}
