package net.exmo.sre.npc.patch;

import net.exmo.sre.client.chat.ChatDialogueData;
import net.exmo.sre.npc.data.NpcConfigData;
import net.exmo.sre.npc.entity.SreNpcEntity;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 统一 NPC 模块扩展接口。
 */
public interface NpcModule {

    record ActionCheck(boolean allowed, String lockReason) {
        public static final ActionCheck OK = new ActionCheck(true, "");
    }

    String id();

    String displayName();

    boolean isEnabled(NpcConfigData config);

    default boolean isInteractiveService(NpcConfigData config) {
        return false;
    }

    default void onTick(SreNpcEntity npc) {
    }

    default void onHurt(SreNpcEntity npc, @Nullable ServerPlayer attacker) {
    }

    default void onReset(SreNpcEntity npc) {
    }

    default void appendServiceGreeting(SreNpcEntity npc, ServerPlayer player, List<String> notes) {
    }

    default void appendServiceChoices(SreNpcEntity npc, ServerPlayer player, List<ChatDialogueData.DialogueChoice> out) {
    }

    default ActionCheck checkAction(SreNpcEntity npc, ServerPlayer player, String actionType, String actionArg) {
        return ActionCheck.OK;
    }

    default boolean handleAction(SreNpcEntity npc, ServerPlayer player, String actionType,
                                 String actionArg, boolean allowOpenReplyDialogue) {
        return false;
    }
}
