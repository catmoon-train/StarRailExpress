package net.exmo.sre.npc.runtime;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.game.GameUtils;
import net.exmo.sre.npc.runtime.NpcTransactionEngine;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

import org.jetbrains.annotations.Nullable;

/**
 * 统一执行 NPC 与对话绑定的函数（mcfunction）和指令，并处理占位符替换。
 */
public final class NpcCommandExecutor {

    private NpcCommandExecutor() {
    }

    public static void executeAction(
            MinecraftServer server,
            @Nullable Entity npcEntity,
            @Nullable ServerPlayer player,
            String npcName,
            String functionId,
            String command,
            @Nullable String witnessClue
    ) {
        if (server == null) return;
        CommandSourceStack source = buildSource(server, npcEntity, player);

        if (functionId != null && !functionId.isBlank()) {
            String fn = stripLeadingSlash(functionId.trim());
            if (fn.startsWith("function ")) {
                fn = fn.substring("function ".length()).trim();
            }
            if (!fn.isEmpty()) {
                GameUtils.executeFunction(source, fn);
            }
        }

        if (command != null && !command.isBlank()) {
            String resolved = applyPlaceholders(command, player, npcName, witnessClue);
            if (!resolved.isEmpty()) {
                GameUtils.executeCommand(source, resolved);
            }
        }
    }

    public static String applyPlaceholders(
            String raw,
            @Nullable ServerPlayer player,
            @Nullable String npcName,
            @Nullable String witnessClue
    ) {
        if (raw == null) return "";
        String cmd = stripLeadingSlash(raw.trim());
        if (cmd.isEmpty()) return "";

        String playerName = player != null ? player.getGameProfile().getName() : "";
        String uuid = player != null ? player.getUUID().toString() : "";
        String coins = player != null ? String.valueOf(NpcTransactionEngine.getPlayerCoins(player)) : "0";
        String npc = npcName != null ? npcName : "NPC";
        String clue = witnessClue != null ? witnessClue : "";

        cmd = cmd.replace("<player>", playerName)
                .replace("<uuid>", uuid)
                .replace("<coins>", coins)
                .replace("<npc_name>", npc)
                .replace("<witness_clue>", clue);

        if (player != null) {
            String coords = String.format(java.util.Locale.ROOT, "%.2f %.2f %.2f",
                    player.getX(), player.getY(), player.getZ());
            cmd = cmd.replace("~ ~ ~", coords);
        }
        return cmd;
    }

    private static CommandSourceStack buildSource(
            MinecraftServer server,
            @Nullable Entity npcEntity,
            @Nullable ServerPlayer player
    ) {
        if (player != null) {
            return player.createCommandSourceStack().withSuppressedOutput().withPermission(2);
        }
        if (npcEntity != null && npcEntity.level() instanceof ServerLevel serverLevel) {
            return server.createCommandSourceStack()
                    .withLevel(serverLevel)
                    .withPosition(npcEntity.position())
                    .withEntity(npcEntity)
                    .withSuppressedOutput()
                    .withPermission(2);
        }
        return server.createCommandSourceStack().withSuppressedOutput().withPermission(2);
    }

    private static String stripLeadingSlash(String s) {
        String out = s;
        while (out.startsWith("/")) {
            out = out.substring(1).trim();
        }
        return out;
    }

    public static void logWarning(String msg, Object... args) {
        SRE.LOGGER.warn(msg, args);
    }
}
