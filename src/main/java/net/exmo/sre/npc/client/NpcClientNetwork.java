package net.exmo.sre.npc.client;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import net.exmo.sre.client.chat.ChatDialogueData;
import net.exmo.sre.npc.data.NpcConfigData;
import net.exmo.sre.npc.data.NpcTradeOffer;
import net.exmo.sre.npc.network.NpcPayloads;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 客户端 NPC 与对话编辑器网络包接收器。
 */
@Environment(EnvType.CLIENT)
public final class NpcClientNetwork {

    private static final Gson GSON = new Gson();
    private static final Type OFFER_LIST_TYPE = new TypeToken<List<NpcTradeOffer>>() {}.getType();
    private static final Type LOCKED_MAP_TYPE = new TypeToken<Map<String, Boolean>>() {}.getType();
    private static final Type REMAINING_MAP_TYPE = new TypeToken<Map<String, Integer>>() {}.getType();
    private static final Type DIALOGUE_MAP_TYPE = new TypeToken<Map<String, ChatDialogueData>>() {}.getType();
    private static final Type PRESET_MAP_TYPE = new TypeToken<Map<String, NpcConfigData>>() {}.getType();

    private NpcClientNetwork() {
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(NpcPayloads.OpenBlockEditorS2CPayload.ID, (payload, ctx) ->
                ctx.client().execute(() -> {
                    NpcConfigData cfg = NpcConfigData.fromJson(payload.configJson());
                    Map<String, NpcConfigData> presets = parsePresets(payload.presetsJson());
                    ctx.client().setScreen(NpcConfigScreen.forBlock(payload.pos(), cfg, payload.dialogueIds(), presets));
                }));

        ClientPlayNetworking.registerGlobalReceiver(NpcPayloads.OpenEntityEditorS2CPayload.ID, (payload, ctx) ->
                ctx.client().execute(() -> {
                    NpcConfigData cfg = NpcConfigData.fromJson(payload.configJson());
                    Map<String, NpcConfigData> presets = parsePresets(payload.presetsJson());
                    ctx.client().setScreen(NpcConfigScreen.forEntity(
                            payload.entityId(), payload.persistentId(),
                            payload.x(), payload.y(), payload.z(), payload.yaw(),
                            cfg, payload.dialogueIds(), presets));
                }));

        ClientPlayNetworking.registerGlobalReceiver(NpcPayloads.OpenTradeS2CPayload.ID, (payload, ctx) ->
                ctx.client().execute(() -> {
                    List<NpcTradeOffer> offers = GSON.fromJson(payload.offersJson(), OFFER_LIST_TYPE);
                    Map<String, Boolean> locked = GSON.fromJson(payload.usesStatusJson(), LOCKED_MAP_TYPE);
                    Map<String, Integer> remaining = GSON.fromJson(payload.remainingUsesJson(), REMAINING_MAP_TYPE);
                    ctx.client().setScreen(new NpcTradeScreen(
                            payload.entityId(),
                            payload.title(),
                            payload.playerCoins(),
                            offers != null ? offers : new ArrayList<>(),
                            locked != null ? locked : new LinkedHashMap<>(),
                            remaining != null ? remaining : new LinkedHashMap<>()));
                }));

        ClientPlayNetworking.registerGlobalReceiver(NpcPayloads.OpenDialogueEditorS2CPayload.ID, (payload, ctx) ->
                ctx.client().execute(() -> {
                    Map<String, ChatDialogueData> all = GSON.fromJson(payload.allDialoguesJson(), DIALOGUE_MAP_TYPE);
                    ctx.client().setScreen(new DialogueEditorScreen(all != null ? all : new LinkedHashMap<>()));
                }));
    }

    private static Map<String, NpcConfigData> parsePresets(String json) {
        if (json == null || json.isBlank()) return new LinkedHashMap<>();
        try {
            Map<String, NpcConfigData> parsed = GSON.fromJson(json, PRESET_MAP_TYPE);
            return parsed != null ? parsed : new LinkedHashMap<>();
        } catch (Exception e) {
            return new LinkedHashMap<>();
        }
    }
}
