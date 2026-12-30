package io.wifi.starrailexpress.game.modes.funny.nianshou;

import com.mojang.brigadier.CommandDispatcher;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.RoundOverrides;
import io.wifi.starrailexpress.game.modes.funny.nianshou.NianConfigPackets.Panel;
import io.wifi.starrailexpress.game.modes.funny.nianshou.NianConfigPackets.Result;
import io.wifi.starrailexpress.game.modes.funny.nianshou.NianConfigPackets.Save;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.UUID;

/** 围猎设置不依赖正在运行的对局。只有打开面板的在线 OP 本人能修改下局规则。 */
public final class NianConfigCommand {
    private NianConfigCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("sre:nianconfig").requires(source -> source.hasPermission(2))
                .executes(ctx -> {
                    var source = ctx.getSource();
                    var player = source.getPlayerOrException();
                    if (!allowed(source, player)) return 0;
                    if (!ServerPlayNetworking.canSend(player, Panel.TYPE)) {
                        source.sendFailure(Component.translatable("screen.sre.nianconfig.error.client"));
                        return 0;
                    }
                    var data = NianConfigData.get(source.getServer());
                    send(player, data, data.open(player), Result.OPEN);
                    return 1;
                }));
    }

    private static boolean allowed(CommandSourceStack source, ServerPlayer player) {
        var server = source.getServer();
        return player.serverLevel() == source.getLevel() && !player.hasDisconnected()
                && server.getPlayerList().getPlayer(player.getUUID()) == player
                && NianSkinCommand.directOperator(source, player, server.getProfilePermissions(player.getGameProfile()));
    }

    public static void registerPackets() {
        PayloadTypeRegistry.playS2C().register(Panel.TYPE, Panel.CODEC);
        PayloadTypeRegistry.playC2S().register(Save.TYPE, Save.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Save.TYPE, (request, ctx) -> {
            var player = ctx.player();
            ctx.server().execute(() -> {
                if (player.hasDisconnected() || !ServerPlayNetworking.canSend(player, Panel.TYPE)) return;
                var data = NianConfigData.get(ctx.server());
                var result = apply(data, request, data.window(player), allowed(player.createCommandSourceStack(), player),
                        GameUtils.isStartingGame, SREConfig.instance().safeTimeCooldown);
                if (result == Result.DENIED) {
                    ServerPlayNetworking.send(player, new Panel(request.window(), request.revision(), result,
                            0, -1, NianSettings.DEFAULT));
                    return;
                }
                send(player, data, request.window(), result);
                if (result == Result.APPLIED) player.sendSystemMessage(Component.translatable("screen.sre.nianconfig.saved"));
            });
        });
    }

    static Result apply(NianConfigData data, Save request, UUID window, boolean operator, boolean starting, int safeSeconds) {
        if (!operator || !request.window().equals(window)) return Result.DENIED;
        if (!data.revision().equals(request.revision())) return Result.STALE;
        // 时长在发车时解析，人数在地图加载完成时才确定。两者之间不接受写入。
        if (starting) return Result.BUSY;
        if (request.settings() == null) return Result.INVALID;
        if (!request.settings().longerThanSafety(safeSeconds)) return Result.SAFETY;
        return data.update(request.revision(), request.settings()) ? Result.APPLIED : Result.STALE;
    }

    private static void send(ServerPlayer player, NianConfigData data, UUID window, Result result) {
        ServerPlayNetworking.send(player, new Panel(window, data.revision(), result,
                Math.max(0, SREConfig.instance().safeTimeCooldown), RoundOverrides.minutes(), data.settings()));
    }
}
