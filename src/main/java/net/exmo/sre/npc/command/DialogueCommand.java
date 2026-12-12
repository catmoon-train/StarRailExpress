package net.exmo.sre.npc.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.exmo.sre.client.chat.ChatDialogueManager;
import net.exmo.sre.npc.network.NpcPayloads;
import net.exmo.sre.npc.runtime.NpcDialogueSessionManager;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.Collection;

/**
 * 服务端对话管理指令（{@code /sre:dialogue} 与 {@code /sre:chat}）。
 */
public final class DialogueCommand {

    private DialogueCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(buildTree("sre:dialogue"));
        dispatcher.register(buildTree("sre:chat"));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildTree(String root) {
        return Commands.literal(root)
                .requires(src -> src.hasPermission(2))
                .then(Commands.literal("editor")
                        .executes(ctx -> openEditor(ctx.getSource())))
                .then(Commands.literal("open")
                        .then(Commands.argument("id", StringArgumentType.word())
                                .executes(ctx -> openForSelf(ctx.getSource(), StringArgumentType.getString(ctx, "id")))
                                .then(Commands.argument("targets", EntityArgument.players())
                                        .executes(ctx -> openForTargets(
                                                ctx.getSource(),
                                                StringArgumentType.getString(ctx, "id"),
                                                EntityArgument.getPlayers(ctx, "targets"))))))
                .then(Commands.literal("reload")
                        .executes(ctx -> reload(ctx.getSource())))
                .then(Commands.literal("list")
                        .executes(ctx -> list(ctx.getSource())));
    }

    private static int openEditor(CommandSourceStack src) {
        if (!(src.getEntity() instanceof ServerPlayer sp)) return 0;
        NpcPayloads.sendOpenDialogueEditor(sp);
        return 1;
    }

    private static int openForSelf(CommandSourceStack src, String id) {
        if (!(src.getEntity() instanceof ServerPlayer sp)) return 0;
        if (!NpcDialogueSessionManager.openDialogue(sp, id, null)) {
            src.sendFailure(Component.literal("对话不存在: " + id));
            return 0;
        }
        return 1;
    }

    private static int openForTargets(CommandSourceStack src, String id, Collection<ServerPlayer> targets) {
        int count = 0;
        for (ServerPlayer sp : targets) {
            if (NpcDialogueSessionManager.openDialogue(sp, id, null)) {
                count++;
            }
        }
        int finalCount = count;
        src.sendSuccess(() -> Component.literal("已为 " + finalCount + " 名玩家打开对话: " + id).withStyle(ChatFormatting.GREEN), false);
        return count;
    }

    private static int reload(CommandSourceStack src) {
        ChatDialogueManager.getInstance(src.getServer()).load(src.getServer());
        int count = ChatDialogueManager.getInstance(src.getServer()).getAll().size();
        src.sendSuccess(() -> Component.literal("已重新加载 " + count + " 份服务端对话配置").withStyle(ChatFormatting.GREEN), true);
        return count;
    }

    private static int list(CommandSourceStack src) {
        var all = ChatDialogueManager.getInstance(src.getServer()).getAll();
        src.sendSuccess(() -> Component.literal("=== 对话配置 (" + all.size() + ") ===").withStyle(ChatFormatting.GOLD), false);
        all.forEach((id, data) ->
                src.sendSuccess(() -> Component.literal(" - " + id + " : " + data.title + " (" + data.lines.size() + " 行)")
                        .withStyle(ChatFormatting.GRAY), false));
        return all.size();
    }
}
