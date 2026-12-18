package org.agmas.noellesroles.game.dragon.link;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.commands.BroadcastCommand;
import org.agmas.noellesroles.content.item.RadioItem;
import org.agmas.noellesroles.game.dragon.DragonData;
import org.agmas.noellesroles.game.roles.neutral.pelican.PelicanManager;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.utils.MCItemsUtils;
import pro.fazeclan.river.stupid_express.modifier.twin_children.TwinChildrenHandler;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** 仅从主线程解析羁绊，语音线程只读短期路由快照。 */
public final class DragonLink {
    public record Route(UUID listener, Vec3 position, long expires) {}
    private static volatile Map<UUID, Route> routes = Map.of();

    private DragonLink() {}

    public static void register() {
        DragonDraw.register();
        // CHAT_MESSAGE 在禁言和特殊频道过滤之后触发，不取消原有聊天。
        ServerMessageEvents.CHAT_MESSAGE.register((message, sender, bound) -> {
            ServerPlayer receiver = listener(sender);
            if (receiver == null || receiver == TwinChildrenHandler.getPartner(sender)
                    || (radioEnabled(sender) && radioEnabled(receiver))) return;
            // 与双生、对讲机相同，局内不开放全局聊天栏，仅给搭档发一条顶部消息。
            BroadcastCommand.BroadcastMessage(receiver, Component.empty().append(sender.getDisplayName())
                    .append(Component.literal(": " + message.signedContent()).withStyle(ChatFormatting.WHITE)));
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            Map<UUID, Route> next = new HashMap<>();
            long expires = System.nanoTime() + 500_000_000L;
            for (ServerPlayer sender : server.getPlayerList().getPlayers()) {
                ServerPlayer receiver = listener(sender);
                if (receiver != null) {
                    next.put(sender.getUUID(), new Route(receiver.getUUID(), receiver.position(), expires));
                }
            }
            routes = Map.copyOf(next);
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> routes = Map.of());
    }

    private static boolean radioEnabled(ServerPlayer player) {
        return RadioItem.RADIO_GROUP.contains(player.getUUID()) && MCItemsUtils.hasItem(player, ModItems.RADIO);
    }

    private static ServerPlayer listener(ServerPlayer sender) {
        if (!DragonData.isBonded(sender)) return null;
        ServerPlayer receiver = DragonData.partner(sender);
        if (receiver == null || receiver == sender || receiver.level() != sender.level()) return null;
        var game = SREGameWorldComponent.KEY.get(sender.level());
        if (game.getGameStatus() != SREGameWorldComponent.GameStatus.ACTIVE
                || !GameUtils.isPlayerAliveAndSurvival(sender)
                || !GameUtils.isPlayerAliveAndSurvival(receiver)
                || PelicanManager.isExcludedFromOtherRoleChannels(sender, game)
                || PelicanManager.isExcludedFromOtherRoleChannels(receiver, game)) return null;
        return receiver;
    }

    public static Route route(UUID speaker) {
        Route route = routes.get(speaker);
        return route != null && System.nanoTime() < route.expires() ? route : null;
    }

    public static boolean relays(UUID speaker, UUID receiver) {
        Route route = route(speaker);
        return route != null && route.listener().equals(receiver);
    }
}
