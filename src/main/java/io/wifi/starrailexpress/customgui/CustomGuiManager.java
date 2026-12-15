package io.wifi.starrailexpress.customgui;

import com.mojang.brigadier.CommandDispatcher;
import io.wifi.starrailexpress.customcontent.DatapackCustomContentScanner;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import java.util.Map;

/** 服务端菜单索引。替换整个快照，使重载前打开的菜单立即失效。 */
public final class CustomGuiManager {
    private static Map<String, GuiDefinition> definitions = Map.of();

    private CustomGuiManager() {}

    public static void reload(MinecraftServer server) {
        definitions = Map.copyOf(DatapackCustomContentScanner.loadGuis(server));
    }

    public static void clear() { definitions = Map.of(); }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("sre:gui").requires(src -> src.hasPermission(2))
                .then(Commands.literal("open").then(Commands.argument("players", EntityArgument.players())
                        .then(Commands.argument("gui", ResourceLocationArgument.id())
                                .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(definitions.keySet(), builder))
                                .executes(ctx -> {
                                    String id = ResourceLocationArgument.getId(ctx, "gui").toString();
                                    int opened = 0;
                                    for (ServerPlayer player : EntityArgument.getPlayers(ctx, "players")) {
                                        if (open(player, id)) opened++;
                                    }
                                    if (opened == 0) ctx.getSource().sendFailure(Component.literal("无法打开界面: " + id));
                                    return opened;
                                })))));
    }

    static boolean allowed(ServerPlayer player, String id, GuiDefinition gui) {
        return gui != null && definitions.get(id) == gui && player.isAlive() && !player.isSpectator()
                && (!gui.requireAlive || GameUtils.isPlayerAliveAndSurvival(player))
                && (gui.requiredTag.isEmpty() || player.getTags().contains(gui.requiredTag));
    }

    public static boolean open(ServerPlayer player, String id) {
        return open(player, id, null, null);
    }

    /** 导航记录仅跟随当前容器，关闭即释放，不跨玩家或重载保存。 */
    record History(String id, Selection selection, History previous, int depth) {}

    record Selection(java.util.UUID uuid, String sourceId, GuiDefinition source, long deadline) {
        ServerPlayer resolve(ServerPlayer owner) {
            if (!allowed(owner, sourceId, source) || owner.level().getGameTime() >= deadline) return null;
            var target = owner.serverLevel().getServer().getPlayerList().getPlayer(uuid);
            return CustomGuiMenu.eligible(owner, target, source.selector) ? target : null;
        }
    }

    static boolean open(ServerPlayer player, String id, Selection selection, History history) {
        if (id == null || id.isBlank()) return false;
        GuiDefinition gui = definitions.get(id);
        if (!allowed(player, id, gui) || (gui.requireSelection && selection == null)) return false;
        ServerPlayer target = selection == null ? player : selection.resolve(player);
        if (target == null) return false;
        Component title = Component.literal(CustomGuiMenu.expand(gui.title.isEmpty() ? id : gui.title, player, target, ""));
        return player.openMenu(new SimpleMenuProvider((syncId, inventory, ignored) ->
                new CustomGuiMenu(syncId, player, id, gui, selection, history), title)).isPresent();
    }
}
