package net.exmo.sre.npc.runtime;
import io.wifi.utils.SreI18n;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import net.exmo.sre.client.chat.ChatDialogueAdvancePayload;
import net.exmo.sre.client.chat.ChatDialogueData;
import net.exmo.sre.client.chat.ChatDialogueManager;
import net.exmo.sre.client.chat.OpenChatDialoguePayload;
import net.exmo.sre.npc.data.NpcConfigData;
import net.exmo.sre.npc.entity.SreNpcEntity;
import net.exmo.sre.npc.network.NpcPayloads;
import net.exmo.sre.npc.patch.NpcModule;
import net.exmo.sre.npc.patch.NpcModuleRegistry;
import net.exmo.sre.npc.patch.WitnessPatch;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

import org.jetbrains.annotations.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 服务端权威对话会话管理器：校验玩家距离与会话有效性，执行条件判定、以物换物、函数和动作分发。
 */
public final class NpcDialogueSessionManager {

    private static final long SESSION_TIMEOUT_TICKS = 20L * 300L; // 5 分钟无操作自动过期
    private static final double MAX_INTERACT_DIST_SQ = 18.0 * 18.0;

    public static final class ActiveSession {
        public final String dialogueId;
        public final ChatDialogueData rawDialogue;
        public final int npcEntityId;
        public final @Nullable UUID npcUuid;
        public final String npcName;
        public final String witnessClue;
        public int currentLineIndex = 0;
        public long expiresAtTick;
        public final Map<Integer, List<Integer>> visibleChoiceMapping = new HashMap<>();
        public final java.util.Set<Integer> executedLines = new java.util.HashSet<>();

        ActiveSession(String dialogueId, ChatDialogueData rawDialogue, int npcEntityId,
                      @Nullable UUID npcUuid, String npcName, String witnessClue, long expiresAtTick) {
            this.dialogueId = dialogueId;
            this.rawDialogue = rawDialogue;
            this.npcEntityId = npcEntityId;
            this.npcUuid = npcUuid;
            this.npcName = npcName;
            this.witnessClue = witnessClue;
            this.expiresAtTick = expiresAtTick;
        }
    }

    private static final Map<UUID, ActiveSession> sessions = new ConcurrentHashMap<>();

    private NpcDialogueSessionManager() {
    }

    public static void clearSession(UUID playerUuid) {
        if (playerUuid != null) {
            sessions.remove(playerUuid);
        }
    }

    public static void clearAll() {
        sessions.clear();
    }

    public static boolean openDialogue(ServerPlayer player, String dialogueId, @Nullable SreNpcEntity npc) {
        if (player == null || player.getServer() == null || dialogueId == null || dialogueId.isBlank()) {
            return false;
        }
        ChatDialogueData raw = ChatDialogueManager.getInstance(player.getServer()).get(dialogueId);
        if (raw == null) {
            return false;
        }
        String clue = npc != null ? WitnessPatch.buildClueText(npc, WitnessPatch.getValidMemory(npc)) : "";
        return openDynamicDialogue(player, raw, npc, clue);
    }

    public static boolean openDynamicDialogue(ServerPlayer player, ChatDialogueData raw,
                                              @Nullable SreNpcEntity npc, String witnessClue) {
        if (player == null || raw == null) return false;
        raw.normalize();
        if (raw.lines.isEmpty()) return false;

        int npcEntityId = npc != null ? npc.getId() : -1;
        UUID npcUuid = npc != null ? npc.getUUID() : null;
        String npcName = npc != null ? npc.getConfig().name : "";
        long expiresAt = player.serverLevel().getGameTime() + SESSION_TIMEOUT_TICKS;

        ActiveSession session = new ActiveSession(
                raw.id, raw, npcEntityId, npcUuid, npcName,
                witnessClue == null ? "" : witnessClue, expiresAt);
        ChatDialogueData view = buildPlayerView(player, raw, npc, session);
        sessions.put(player.getUUID(), session);
        OpenChatDialoguePayload.sendToPlayer(player, view, npcEntityId);
        return true;
    }

    public static void handleAdvance(ServerPlayer player, ChatDialogueAdvancePayload payload) {
        if (player == null || payload == null) return;
        MinecraftServer server = player.getServer();
        if (server == null) return;

        ActiveSession session = sessions.get(player.getUUID());
        if (session == null || !session.dialogueId.equals(payload.dialogueId())) {
            // 仅允许打开过有效服务端会话的对话推进；无会话时不执行任何服务端命令或经济逻辑
            return;
        }
        if (player.serverLevel().getGameTime() > session.expiresAtTick) {
            sessions.remove(player.getUUID());
            return;
        }

        SreNpcEntity npc = resolveNpc(player, session);
        if (session.npcEntityId >= 0 && (npc == null || !npc.isAlive() || npc.distanceToSqr(player) > MAX_INTERACT_DIST_SQ)) {
            sessions.remove(player.getUUID());
            return;
        }

        int lineIdx = payload.lineIndex();
        if (lineIdx < 0 || lineIdx >= session.rawDialogue.lines.size()) {
            sessions.remove(player.getUUID());
            return;
        }
        ChatDialogueData.DialogueLine line = session.rawDialogue.lines.get(lineIdx);
        session.expiresAtTick = player.serverLevel().getGameTime() + SESSION_TIMEOUT_TICKS;

        if (payload.choiceIndex() >= 0) {
            handleChoice(player, server, session, npc, lineIdx, line, payload.choiceIndex());
            return;
        }

        // 普通行推进
        if (!ensureLineEffectsExecuted(player, server, session, npc, lineIdx, line)) {
            return;
        }
        dispatchActionType(player, npc, line.actionType, line.actionArg, false);
        if (sessions.get(player.getUUID()) != session) {
            return;
        }

        int next = line.nextLine >= 0 ? line.nextLine : (lineIdx + 1);
        if (next < 0 || next >= session.rawDialogue.lines.size()) {
            sessions.remove(player.getUUID(), session);
        } else {
            session.currentLineIndex = next;
        }
    }

    private static boolean ensureLineEffectsExecuted(ServerPlayer player, MinecraftServer server,
                                                     ActiveSession session, @Nullable SreNpcEntity npc,
                                                     int lineIdx, ChatDialogueData.DialogueLine line) {
        if (session.executedLines.contains(lineIdx)) {
            return true;
        }
        if (!executeLineEffects(player, server, session, npc, lineIdx, line)) {
            return false;
        }
        session.executedLines.add(lineIdx);
        return true;
    }

    private static void handleChoice(ServerPlayer player, MinecraftServer server, ActiveSession session,
                                     @Nullable SreNpcEntity npc, int lineIdx,
                                     ChatDialogueData.DialogueLine line, int displayedIdx) {
        if (!line.hasChoices()) return;
        if (!ensureLineEffectsExecuted(player, server, session, npc, lineIdx, line)) {
            return;
        }
        List<Integer> mapping = session.visibleChoiceMapping.get(lineIdx);
        int rawIdx;
        if (mapping != null) {
            if (displayedIdx < 0 || displayedIdx >= mapping.size()) return;
            rawIdx = mapping.get(displayedIdx);
        } else {
            rawIdx = displayedIdx;
        }
        if (rawIdx < 0 || rawIdx >= line.choices.size()) return;

        ChatDialogueData.DialogueChoice choice = line.choices.get(rawIdx);
        String scopeKey = "dlg:" + session.dialogueId + ":" + (session.npcUuid != null ? session.npcUuid : "global");
        String ledgerKey = NpcTransactionEngine.ledgerKey(scopeKey, "l" + lineIdx + "c" + rawIdx);

        ConditionCheck cond = evaluateChoiceCondition(player, npc, choice, ledgerKey);
        if (!cond.allowed) {
            String msg = !choice.failLine.isEmpty() ? choice.failLine : cond.reason;
            if (!msg.isEmpty()) {
                player.displayClientMessage(Component.literal(msg).withStyle(ChatFormatting.RED), true);
            }
            return;
        }

        NpcTransactionEngine.PlanResult tx = NpcTransactionEngine.executeForPlayer(
                player,
                choice.oncePerPlayer ? ledgerKey : "",
                choice.costCoins,
                choice.rewardCoins,
                choice.requiredItems,
                choice.costItems,
                choice.rewardItems,
                -1,
                choice.oncePerPlayer,
                true
        );
        if (!tx.success()) {
            if (!choice.failLine.isEmpty()) {
                player.displayClientMessage(Component.literal(choice.failLine).withStyle(ChatFormatting.RED), true);
            } else {
                NpcTransactionEngine.notifyFailure(player, tx.failReasonKey());
            }
            return;
        }

        String serverCmd = choice.runsOnServer() ? choice.command : "";
        NpcCommandExecutor.executeAction(server, npc, player, session.npcName,
                choice.function, serverCmd, session.witnessClue);

        boolean allowReply = !choice.opensDialogue() && choice.nextLine < 0;
        dispatchActionType(player, npc, choice.actionType, choice.actionArg, allowReply);
        if (sessions.get(player.getUUID()) != session) {
            return;
        }

        if ("OPEN_TRADE".equals(choice.actionType) || "BRIBE_WITNESS".equals(choice.actionType)) {
            if (!choice.opensDialogue()) {
                sessions.remove(player.getUUID(), session);
                return;
            }
        }

        if (choice.opensDialogue()) {
            openDialogue(player, choice.nextDialogue, npc);
            return;
        }

        if (choice.nextLine >= 0 && choice.nextLine < session.rawDialogue.lines.size()) {
            session.currentLineIndex = choice.nextLine;
            if (session.dialogueId.startsWith("__module_hub__:") && npc != null) {
                NpcModuleRegistry.openServiceHub(player, npc);
                return;
            }
            boolean needsStateRefresh = choice.costCoins > 0 || choice.rewardCoins > 0
                    || !choice.costItems.isEmpty() || !choice.rewardItems.isEmpty()
                    || choice.oncePerPlayer || "BRIBE_WITNESS".equals(choice.actionType)
                    || (!"NONE".equals(choice.actionType) && !choice.actionType.isEmpty());
            if (needsStateRefresh) {
                ChatDialogueData refreshed = buildPlayerView(player, session.rawDialogue, npc, session);
                refreshed.clientStartLine = choice.nextLine;
                OpenChatDialoguePayload.sendToPlayer(player, refreshed, session.npcEntityId);
            }
        } else {
            sessions.remove(player.getUUID(), session);
        }
    }

    private static boolean executeLineEffects(ServerPlayer player, MinecraftServer server, ActiveSession session,
                                              @Nullable SreNpcEntity npc, int lineIdx,
                                              ChatDialogueData.DialogueLine line) {
        int extraCost = line.grantCoins < 0 ? -line.grantCoins : 0;
        int rewardCoins = Math.max(0, line.grantCoins);
        int totalCost = Math.max(0, line.costCoins) + extraCost;

        if (totalCost > 0 || rewardCoins > 0 || !line.costItems.isEmpty() || !line.rewardItems.isEmpty()) {
            NpcTransactionEngine.PlanResult tx = NpcTransactionEngine.executeForPlayer(
                    player, "", totalCost, rewardCoins,
                    List.of(), line.costItems, line.rewardItems,
                    -1, false, true);
            if (!tx.success()) {
                NpcTransactionEngine.notifyFailure(player, tx.failReasonKey());
                return false;
            }
        }

        String serverCmd = line.runsOnServer() ? line.command : "";
        NpcCommandExecutor.executeAction(server, npc, player, session.npcName,
                line.function, serverCmd, session.witnessClue);
        return true;
    }

    private static void dispatchActionType(ServerPlayer player, @Nullable SreNpcEntity npc,
                                           String actionType, String actionArg, boolean allowOpenReplyDialogue) {
        if (npc == null || actionType == null) return;
        switch (actionType) {
            case "OPEN_TRADE" -> NpcPayloads.sendOpenTrade(player, npc);
            case "BRIBE_WITNESS" -> WitnessPatch.handleBribe(player, npc);
            case "INTERROGATE_WITNESS" -> WitnessPatch.openWitnessOrDefault(player, npc);
            default -> NpcModuleRegistry.dispatchModuleAction(npc, player, actionType, actionArg, allowOpenReplyDialogue);
        }
    }

    private static ChatDialogueData buildPlayerView(ServerPlayer player, ChatDialogueData raw,
                                                    @Nullable SreNpcEntity npc, ActiveSession session) {
        ChatDialogueData view = new ChatDialogueData();
        view.id = raw.id;
        view.title = applyTextVars(raw.title, player, session.npcName, session.witnessClue);
        // 仅覆盖当前玩家视图，不修改多个 NPC 共享的对话文件。
        view.style = npc != null && npc.getConfig().dialogueStyle != null ? npc.getConfig().dialogueStyle : raw.style;

        String scopeKey = "dlg:" + raw.id + ":" + (session.npcUuid != null ? session.npcUuid : "global");

        for (int lineIdx = 0; lineIdx < raw.lines.size(); lineIdx++) {
            ChatDialogueData.DialogueLine srcLine = raw.lines.get(lineIdx);
            ChatDialogueData.DialogueLine copyLine = new ChatDialogueData.DialogueLine();
            copyLine.speaker = applyTextVars(srcLine.speaker, player, session.npcName, session.witnessClue);
            copyLine.text = applyTextVars(srcLine.text, player, session.npcName, session.witnessClue);
            copyLine.color = srcLine.color;
            copyLine.command = srcLine.runsOnServer() ? "" : NpcCommandExecutor.applyPlaceholders(
                    srcLine.command, player, session.npcName, session.witnessClue);
            copyLine.commandSide = srcLine.commandSide;
            copyLine.actionType = srcLine.actionType;
            copyLine.actionArg = srcLine.actionArg;
            copyLine.nextLine = srcLine.nextLine;
            copyLine.grantCoins = srcLine.grantCoins;
            copyLine.costCoins = srcLine.costCoins;

            List<Integer> origMapping = new ArrayList<>();
            for (int cIdx = 0; cIdx < srcLine.choices.size(); cIdx++) {
                ChatDialogueData.DialogueChoice srcChoice = srcLine.choices.get(cIdx);
                String ledgerKey = NpcTransactionEngine.ledgerKey(scopeKey, "l" + lineIdx + "c" + cIdx);
                ConditionCheck cond = evaluateChoiceCondition(player, npc, srcChoice, ledgerKey);
                if (!cond.allowed && srcChoice.hideWhenLocked) {
                    continue;
                }
                origMapping.add(cIdx);

                ChatDialogueData.DialogueChoice copyChoice = new ChatDialogueData.DialogueChoice();
                copyChoice.text = applyTextVars(srcChoice.text, player, session.npcName, session.witnessClue);
                copyChoice.command = srcChoice.runsOnServer() ? "" : NpcCommandExecutor.applyPlaceholders(
                        srcChoice.command, player, session.npcName, session.witnessClue);
                copyChoice.commandSide = srcChoice.commandSide;
                copyChoice.nextDialogue = srcChoice.nextDialogue;
                copyChoice.nextLine = srcChoice.nextLine;
                copyChoice.actionType = srcChoice.actionType;
                copyChoice.actionArg = srcChoice.actionArg;
                copyChoice.costCoins = srcChoice.costCoins;
                copyChoice.rewardCoins = srcChoice.rewardCoins;
                copyChoice.costItems = srcChoice.costItems;
                copyChoice.rewardItems = srcChoice.rewardItems;
                copyChoice.oncePerPlayer = srcChoice.oncePerPlayer;
                copyChoice.clientLocked = !cond.allowed;
                copyChoice.clientLockReason = cond.allowed ? "" : cond.reason;
                copyLine.choices.add(copyChoice);
            }
            session.visibleChoiceMapping.put(lineIdx, origMapping);
            view.lines.add(copyLine);
        }
        return view;
    }

    private record ConditionCheck(boolean allowed, String reason) {
    }

    private static ConditionCheck evaluateChoiceCondition(ServerPlayer player, @Nullable SreNpcEntity npc,
                                                          ChatDialogueData.DialogueChoice choice,
                                                          String ledgerKey) {
        if (choice.oncePerPlayer && NpcTransactionEngine.hasPlayerUsed(ledgerKey, player.getUUID())) {
            return new ConditionCheck(false, SreI18n.tr("sre.auto.fad5222ca0ac"));
        }
        int coins = NpcTransactionEngine.getPlayerCoins(player);
        int neededCoins = Math.max(choice.minCoins, choice.costCoins);
        if (neededCoins > 0) {
            if (NpcTransactionEngine.hasNoCoinSystem(player)) {
                return new ConditionCheck(false, SreI18n.tr("sre.auto.56911a1e9a98"));
            }
            if (coins < neededCoins) {
                return new ConditionCheck(false, SreI18n.tr("sre.auto.967b4e9ec87a") + neededCoins + SreI18n.tr("sre.auto.cab4fc466514"));
            }
        }
        if (!choice.requiredTeam.isEmpty() || !choice.requiredRole.isEmpty()) {
            SREGameWorldComponent game = SREGameWorldComponent.KEY.get(player.level());
            SRERole role = game.getRole(player);
            if (!choice.requiredTeam.isEmpty()) {
                boolean teamOk = switch (choice.requiredTeam) {
                    case "KILLER" -> role != null && role.isKillerTeam();
                    case "CIVILIAN" -> role != null && role.isInnocentTeam();
                    case "NEUTRAL" -> role != null && role.isNeutralTeam();
                    default -> true;
                };
                if (!teamOk) return new ConditionCheck(false, SreI18n.tr("sre.auto.5fa971a7ff78"));
            }
            if (!choice.requiredRole.isEmpty()) {
                String roleId = role != null && role.identifier() != null ? role.identifier().toString() : "";
                if (!roleId.equalsIgnoreCase(choice.requiredRole)
                        && (role == null || role.identifier() == null || !role.identifier().getPath().equalsIgnoreCase(choice.requiredRole))) {
                    return new ConditionCheck(false, SreI18n.tr("sre.auto.4a0a5b2296b3"));
                }
            }
        }
        if (!choice.witnessRequirement.isEmpty()) {
            WitnessPatch.WitnessMemory mem = npc != null ? WitnessPatch.getValidMemory(npc) : null;
            if ("HAS_CLUE".equals(choice.witnessRequirement) && (mem == null || mem.bribed)) {
                return new ConditionCheck(false, SreI18n.tr("sre.auto.e6ad0716aa31"));
            }
            if ("CAN_BRIBE".equals(choice.witnessRequirement)
                    && (mem == null || mem.bribed || npc == null || npc.getConfig().witness.bribeCoins <= 0)) {
                return new ConditionCheck(false, SreI18n.tr("sre.auto.69cb6d00a6d5"));
            }
        }
        if (!choice.requiredItems.isEmpty() || !choice.costItems.isEmpty()) {
            NpcTransactionEngine.PlanResult dry = NpcTransactionEngine.checkSpecs(
                    player, choice.costCoins, choice.rewardCoins,
                    choice.requiredItems, choice.costItems, choice.rewardItems,
                    0, -1, false, false, true);
            if (!dry.success()) {
                return new ConditionCheck(false, SreI18n.tr("sre.auto.69a2e519ac23"));
            }
        }
        if (!choice.actionType.isEmpty() && !"NONE".equals(choice.actionType)) {
            NpcModule.ActionCheck modCheck = NpcModuleRegistry.checkActionCondition(
                    npc, player, choice.actionType, choice.actionArg);
            if (!modCheck.allowed()) {
                return new ConditionCheck(false, modCheck.lockReason());
            }
        }
        return new ConditionCheck(true, "");
    }

    private static @Nullable SreNpcEntity resolveNpc(ServerPlayer player, ActiveSession session) {
        if (session.npcEntityId < 0) return null;
        Entity e = player.serverLevel().getEntity(session.npcEntityId);
        return e instanceof SreNpcEntity npc ? npc : null;
    }

    private static String applyTextVars(String raw, ServerPlayer player, String npcName, String witnessClue) {
        if (raw == null || raw.isEmpty()) return "";
        return raw.replace("<player>", player.getGameProfile().getName())
                .replace("<npc_name>", npcName == null || npcName.isEmpty() ? "NPC" : npcName)
                .replace("<coins>", String.valueOf(NpcTransactionEngine.getPlayerCoins(player)))
                .replace("<witness_clue>", witnessClue == null ? "" : witnessClue);
    }
}
