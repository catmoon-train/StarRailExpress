package net.exmo.sre.npc.network;
import io.wifi.utils.SreI18n;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import io.wifi.starrailexpress.SRE;
import net.exmo.sre.client.chat.ChatDialogueData;
import net.exmo.sre.client.chat.ChatDialogueManager;
import net.exmo.sre.npc.block.NpcSpawnBlockEntity;
import net.exmo.sre.npc.data.NpcConfigData;
import net.exmo.sre.npc.data.NpcTradeOffer;
import net.exmo.sre.npc.data.NpcWaypoint;
import net.exmo.sre.npc.entity.SreNpcEntity;
import net.exmo.sre.npc.runtime.NpcCommandExecutor;
import net.exmo.sre.npc.runtime.NpcDialogueSessionManager;
import net.exmo.sre.npc.runtime.NpcPresetManager;
import net.exmo.sre.npc.runtime.NpcRuntimeManager;
import net.exmo.sre.npc.runtime.NpcTransactionEngine;
import net.exmo.sre.npc.runtime.PersistentNpcManager;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

import org.jetbrains.annotations.Nullable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * NPC 与对话编辑器网络协议总集。
 */
public final class NpcPayloads {

    private static final Gson COMPACT_GSON = new GsonBuilder().create();
    private static final int MAX_BIG_STR = 262144;

    private NpcPayloads() {
    }

    // ==================== 编解码工具 ====================

    private static void writeBigUtf(FriendlyByteBuf buf, String s) {
        buf.writeUtf(s == null ? "" : s, MAX_BIG_STR);
    }

    private static String readBigUtf(FriendlyByteBuf buf) {
        return buf.readUtf(MAX_BIG_STR);
    }

    private static void writeStrList(FriendlyByteBuf buf, List<String> list) {
        if (list == null) {
            buf.writeVarInt(0);
            return;
        }
        buf.writeVarInt(list.size());
        for (String s : list) {
            buf.writeUtf(s == null ? "" : s, 32767);
        }
    }

    private static List<String> readStrList(FriendlyByteBuf buf) {
        int n = Math.max(0, Math.min(4096, buf.readVarInt()));
        List<String> out = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            out.add(buf.readUtf(32767));
        }
        return out;
    }

    // ==================== S2C Payloads ====================

    public record OpenBlockEditorS2CPayload(
            BlockPos pos,
            String configJson,
            List<String> dialogueIds,
            String presetsJson
    ) implements CustomPacketPayload {
        public static final Type<OpenBlockEditorS2CPayload> ID = new Type<>(SRE.id("npc_open_block_editor"));
        public static final StreamCodec<FriendlyByteBuf, OpenBlockEditorS2CPayload> CODEC =
                CustomPacketPayload.codec(OpenBlockEditorS2CPayload::write, OpenBlockEditorS2CPayload::read);

        private void write(FriendlyByteBuf buf) {
            buf.writeBlockPos(pos);
            writeBigUtf(buf, configJson);
            writeStrList(buf, dialogueIds);
            writeBigUtf(buf, presetsJson);
        }

        private static OpenBlockEditorS2CPayload read(FriendlyByteBuf buf) {
            return new OpenBlockEditorS2CPayload(buf.readBlockPos(), readBigUtf(buf), readStrList(buf), readBigUtf(buf));
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    public record OpenEntityEditorS2CPayload(
            int entityId,
            String persistentId,
            double x,
            double y,
            double z,
            float yaw,
            String configJson,
            List<String> dialogueIds,
            String presetsJson
    ) implements CustomPacketPayload {
        public static final Type<OpenEntityEditorS2CPayload> ID = new Type<>(SRE.id("npc_open_entity_editor"));
        public static final StreamCodec<FriendlyByteBuf, OpenEntityEditorS2CPayload> CODEC =
                CustomPacketPayload.codec(OpenEntityEditorS2CPayload::write, OpenEntityEditorS2CPayload::read);

        private void write(FriendlyByteBuf buf) {
            buf.writeInt(entityId);
            buf.writeUtf(persistentId == null ? "" : persistentId);
            buf.writeDouble(x);
            buf.writeDouble(y);
            buf.writeDouble(z);
            buf.writeFloat(yaw);
            writeBigUtf(buf, configJson);
            writeStrList(buf, dialogueIds);
            writeBigUtf(buf, presetsJson);
        }

        private static OpenEntityEditorS2CPayload read(FriendlyByteBuf buf) {
            return new OpenEntityEditorS2CPayload(
                    buf.readInt(), buf.readUtf(),
                    buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readFloat(),
                    readBigUtf(buf), readStrList(buf), readBigUtf(buf));
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    public record OpenTradeS2CPayload(
            int entityId,
            String title,
            int playerCoins,
            String offersJson,
            String usesStatusJson,
            String remainingUsesJson
    ) implements CustomPacketPayload {
        public static final Type<OpenTradeS2CPayload> ID = new Type<>(SRE.id("npc_open_trade"));
        public static final StreamCodec<FriendlyByteBuf, OpenTradeS2CPayload> CODEC =
                CustomPacketPayload.codec(OpenTradeS2CPayload::write, OpenTradeS2CPayload::read);

        private void write(FriendlyByteBuf buf) {
            buf.writeInt(entityId);
            buf.writeUtf(title == null ? "" : title);
            buf.writeInt(playerCoins);
            writeBigUtf(buf, offersJson);
            writeBigUtf(buf, usesStatusJson);
            writeBigUtf(buf, remainingUsesJson);
        }

        private static OpenTradeS2CPayload read(FriendlyByteBuf buf) {
            return new OpenTradeS2CPayload(
                    buf.readInt(), buf.readUtf(), buf.readInt(),
                    readBigUtf(buf), readBigUtf(buf), readBigUtf(buf));
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    public record OpenDialogueEditorS2CPayload(
            String allDialoguesJson
    ) implements CustomPacketPayload {
        public static final Type<OpenDialogueEditorS2CPayload> ID = new Type<>(SRE.id("npc_open_dialogue_editor"));
        public static final StreamCodec<FriendlyByteBuf, OpenDialogueEditorS2CPayload> CODEC =
                CustomPacketPayload.codec(OpenDialogueEditorS2CPayload::write, OpenDialogueEditorS2CPayload::read);

        private void write(FriendlyByteBuf buf) {
            writeBigUtf(buf, allDialoguesJson);
        }

        private static OpenDialogueEditorS2CPayload read(FriendlyByteBuf buf) {
            return new OpenDialogueEditorS2CPayload(readBigUtf(buf));
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    // ==================== C2S Payloads ====================

    public record SaveBlockConfigC2SPayload(BlockPos pos, String configJson) implements CustomPacketPayload {
        public static final Type<SaveBlockConfigC2SPayload> ID = new Type<>(SRE.id("npc_save_block_config"));
        public static final StreamCodec<FriendlyByteBuf, SaveBlockConfigC2SPayload> CODEC =
                CustomPacketPayload.codec(SaveBlockConfigC2SPayload::write, SaveBlockConfigC2SPayload::read);

        private void write(FriendlyByteBuf buf) {
            buf.writeBlockPos(pos);
            writeBigUtf(buf, configJson);
        }

        private static SaveBlockConfigC2SPayload read(FriendlyByteBuf buf) {
            return new SaveBlockConfigC2SPayload(buf.readBlockPos(), readBigUtf(buf));
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    public record SaveEntityConfigC2SPayload(
            int entityId,
            String persistentId,
            String configJson
    ) implements CustomPacketPayload {
        public static final Type<SaveEntityConfigC2SPayload> ID = new Type<>(SRE.id("npc_save_entity_config"));
        public static final StreamCodec<FriendlyByteBuf, SaveEntityConfigC2SPayload> CODEC =
                CustomPacketPayload.codec(SaveEntityConfigC2SPayload::write, SaveEntityConfigC2SPayload::read);

        private void write(FriendlyByteBuf buf) {
            buf.writeInt(entityId);
            buf.writeUtf(persistentId == null ? "" : persistentId);
            writeBigUtf(buf, configJson);
        }

        private static SaveEntityConfigC2SPayload read(FriendlyByteBuf buf) {
            return new SaveEntityConfigC2SPayload(buf.readInt(), buf.readUtf(), readBigUtf(buf));
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    public record ExecuteTradeC2SPayload(int entityId, int offerIndex) implements CustomPacketPayload {
        public static final Type<ExecuteTradeC2SPayload> ID = new Type<>(SRE.id("npc_execute_trade"));
        public static final StreamCodec<FriendlyByteBuf, ExecuteTradeC2SPayload> CODEC =
                CustomPacketPayload.codec(ExecuteTradeC2SPayload::write, ExecuteTradeC2SPayload::read);

        private void write(FriendlyByteBuf buf) {
            buf.writeInt(entityId);
            buf.writeInt(offerIndex);
        }

        private static ExecuteTradeC2SPayload read(FriendlyByteBuf buf) {
            return new ExecuteTradeC2SPayload(buf.readInt(), buf.readInt());
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    public record SaveDialogueC2SPayload(String dialogueJson) implements CustomPacketPayload {
        public static final Type<SaveDialogueC2SPayload> ID = new Type<>(SRE.id("npc_save_dialogue"));
        public static final StreamCodec<FriendlyByteBuf, SaveDialogueC2SPayload> CODEC =
                CustomPacketPayload.codec(SaveDialogueC2SPayload::write, SaveDialogueC2SPayload::read);

        private void write(FriendlyByteBuf buf) {
            writeBigUtf(buf, dialogueJson);
        }

        private static SaveDialogueC2SPayload read(FriendlyByteBuf buf) {
            return new SaveDialogueC2SPayload(readBigUtf(buf));
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    public record DeleteDialogueC2SPayload(String dialogueId) implements CustomPacketPayload {
        public static final Type<DeleteDialogueC2SPayload> ID = new Type<>(SRE.id("npc_delete_dialogue"));
        public static final StreamCodec<FriendlyByteBuf, DeleteDialogueC2SPayload> CODEC =
                CustomPacketPayload.codec(DeleteDialogueC2SPayload::write, DeleteDialogueC2SPayload::read);

        private void write(FriendlyByteBuf buf) {
            buf.writeUtf(dialogueId == null ? "" : dialogueId);
        }

        private static DeleteDialogueC2SPayload read(FriendlyByteBuf buf) {
            return new DeleteDialogueC2SPayload(buf.readUtf());
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    public record AddPathWaypointC2SPayload(
            boolean isBlock,
            BlockPos blockPos,
            int entityId,
            double x,
            double y,
            double z,
            float yaw,
            boolean clearAll
    ) implements CustomPacketPayload {
        public static final Type<AddPathWaypointC2SPayload> ID = new Type<>(SRE.id("npc_add_path_waypoint"));
        public static final StreamCodec<FriendlyByteBuf, AddPathWaypointC2SPayload> CODEC =
                CustomPacketPayload.codec(AddPathWaypointC2SPayload::write, AddPathWaypointC2SPayload::read);

        private void write(FriendlyByteBuf buf) {
            buf.writeBoolean(isBlock);
            buf.writeBlockPos(blockPos == null ? BlockPos.ZERO : blockPos);
            buf.writeInt(entityId);
            buf.writeDouble(x);
            buf.writeDouble(y);
            buf.writeDouble(z);
            buf.writeFloat(yaw);
            buf.writeBoolean(clearAll);
        }

        private static AddPathWaypointC2SPayload read(FriendlyByteBuf buf) {
            return new AddPathWaypointC2SPayload(
                    buf.readBoolean(), buf.readBlockPos(), buf.readInt(),
                    buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readFloat(), buf.readBoolean());
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    public record RequestDialogueEditorC2SPayload() implements CustomPacketPayload {
        public static final Type<RequestDialogueEditorC2SPayload> ID = new Type<>(SRE.id("npc_request_dialogue_editor"));
        public static final StreamCodec<FriendlyByteBuf, RequestDialogueEditorC2SPayload> CODEC =
                StreamCodec.unit(new RequestDialogueEditorC2SPayload());

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    public record TestDialogueC2SPayload(String dialogueJson) implements CustomPacketPayload {
        public static final Type<TestDialogueC2SPayload> ID = new Type<>(SRE.id("npc_test_dialogue"));
        public static final StreamCodec<FriendlyByteBuf, TestDialogueC2SPayload> CODEC =
                CustomPacketPayload.codec(TestDialogueC2SPayload::write, TestDialogueC2SPayload::read);

        private void write(FriendlyByteBuf buf) {
            writeBigUtf(buf, dialogueJson);
        }

        private static TestDialogueC2SPayload read(FriendlyByteBuf buf) {
            return new TestDialogueC2SPayload(readBigUtf(buf));
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    public record SaveNpcPresetC2SPayload(String presetId, String configJson) implements CustomPacketPayload {
        public static final Type<SaveNpcPresetC2SPayload> ID = new Type<>(SRE.id("npc_save_preset"));
        public static final StreamCodec<FriendlyByteBuf, SaveNpcPresetC2SPayload> CODEC =
                CustomPacketPayload.codec(SaveNpcPresetC2SPayload::write, SaveNpcPresetC2SPayload::read);

        private void write(FriendlyByteBuf buf) {
            buf.writeUtf(presetId == null ? "" : presetId);
            writeBigUtf(buf, configJson);
        }

        private static SaveNpcPresetC2SPayload read(FriendlyByteBuf buf) {
            return new SaveNpcPresetC2SPayload(buf.readUtf(), readBigUtf(buf));
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    // ==================== 注册与发送 ====================

    public static void registerPayloads() {
        PayloadTypeRegistry.playS2C().register(OpenBlockEditorS2CPayload.ID, OpenBlockEditorS2CPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(OpenEntityEditorS2CPayload.ID, OpenEntityEditorS2CPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(OpenTradeS2CPayload.ID, OpenTradeS2CPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(OpenDialogueEditorS2CPayload.ID, OpenDialogueEditorS2CPayload.CODEC);

        PayloadTypeRegistry.playC2S().register(SaveBlockConfigC2SPayload.ID, SaveBlockConfigC2SPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(SaveEntityConfigC2SPayload.ID, SaveEntityConfigC2SPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(ExecuteTradeC2SPayload.ID, ExecuteTradeC2SPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(SaveDialogueC2SPayload.ID, SaveDialogueC2SPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(DeleteDialogueC2SPayload.ID, DeleteDialogueC2SPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(AddPathWaypointC2SPayload.ID, AddPathWaypointC2SPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(RequestDialogueEditorC2SPayload.ID, RequestDialogueEditorC2SPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(TestDialogueC2SPayload.ID, TestDialogueC2SPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(SaveNpcPresetC2SPayload.ID, SaveNpcPresetC2SPayload.CODEC);
    }

    public static void sendOpenBlockEditor(ServerPlayer player, BlockPos pos, NpcConfigData config) {
        if (player == null || player.getServer() == null) return;
        List<String> ids = new ArrayList<>(ChatDialogueManager.getInstance(player.getServer()).getAll().keySet());
        String presetsJson = COMPACT_GSON.toJson(NpcPresetManager.getAll());
        ServerPlayNetworking.send(player, new OpenBlockEditorS2CPayload(pos, config.toJson(), ids, presetsJson));
    }

    public static void sendOpenEntityEditor(ServerPlayer player, SreNpcEntity npc) {
        if (player == null || npc == null || player.getServer() == null) return;
        List<String> ids = new ArrayList<>(ChatDialogueManager.getInstance(player.getServer()).getAll().keySet());
        NpcConfigData cfg = npc.getConfig();
        String persistentId = cfg.persistentLobby ? cfg.id : "";
        String presetsJson = COMPACT_GSON.toJson(NpcPresetManager.getAll());
        ServerPlayNetworking.send(player, new OpenEntityEditorS2CPayload(
                npc.getId(), persistentId, npc.getX(), npc.getY(), npc.getZ(), npc.getYRot(),
                cfg.toJson(), ids, presetsJson));
    }

    public static void sendOpenTrade(ServerPlayer player, SreNpcEntity npc) {
        if (player == null || npc == null) return;
        NpcConfigData cfg = npc.getConfig();
        String title = !cfg.tradeTitle.isEmpty() ? cfg.tradeTitle : (cfg.name + SreI18n.tr("sre.auto.1c13ddd8e10e"));
        String scopeKey = tradeScopeKey(npc);
        Map<String, Boolean> lockedMap = new LinkedHashMap<>();
        Map<String, Integer> remainingMap = new LinkedHashMap<>();
        for (int i = 0; i < cfg.trades.size(); i++) {
            NpcTradeOffer offer = cfg.trades.get(i);
            String key = NpcTransactionEngine.ledgerKey(scopeKey, offer.id);
            int used = NpcTransactionEngine.getGlobalUses(key);
            boolean playerUsed = offer.oncePerPlayer && NpcTransactionEngine.hasPlayerUsed(key, player.getUUID());
            boolean outOfStock = (offer.maxUses >= 0 && used >= offer.maxUses) || playerUsed;
            lockedMap.put(String.valueOf(i), outOfStock);
            int rem = offer.maxUses < 0 ? -1 : Math.max(0, offer.maxUses - used);
            if (playerUsed) rem = 0;
            remainingMap.put(String.valueOf(i), rem);
        }
        ServerPlayNetworking.send(player, new OpenTradeS2CPayload(
                npc.getId(),
                title,
                NpcTransactionEngine.getPlayerCoins(player),
                COMPACT_GSON.toJson(cfg.trades),
                COMPACT_GSON.toJson(lockedMap),
                COMPACT_GSON.toJson(remainingMap)));
    }

    public static void sendOpenDialogueEditor(ServerPlayer player) {
        if (player == null || player.getServer() == null) return;
        var all = ChatDialogueManager.getInstance(player.getServer()).getAll();
        ServerPlayNetworking.send(player, new OpenDialogueEditorS2CPayload(COMPACT_GSON.toJson(all)));
    }

    public static void registerServerReceivers() {
        ServerPlayNetworking.registerGlobalReceiver(SaveBlockConfigC2SPayload.ID, (payload, ctx) ->
                ctx.server().execute(() -> {
                    ServerPlayer sp = ctx.player();
                    if (!sp.hasPermissions(2)) return;
                    ServerLevel level = sp.serverLevel();
                    if (level.getBlockEntity(payload.pos()) instanceof NpcSpawnBlockEntity be) {
                        NpcConfigData cfg = NpcConfigData.fromJson(payload.configJson());
                        cfg.persistentLobby = false;
                        be.setConfig(cfg);
                        NpcRuntimeManager.syncSpawnPresentation(level, payload.pos(), cfg);
                        sp.displayClientMessage(Component.translatable("message.sre.npc.saved").withStyle(ChatFormatting.GREEN), true);
                    }
                }));

        ServerPlayNetworking.registerGlobalReceiver(SaveEntityConfigC2SPayload.ID, (payload, ctx) ->
                ctx.server().execute(() -> {
                    ServerPlayer sp = ctx.player();
                    if (!sp.hasPermissions(2)) return;
                    NpcConfigData cfg = NpcConfigData.fromJson(payload.configJson());
                    if (payload.persistentId() != null && !payload.persistentId().isBlank()) {
                        PersistentNpcManager.updateConfig(ctx.server(), payload.persistentId(), cfg);
                    } else if (cfg.persistentLobby) {
                        Entity e = sp.serverLevel().getEntity(payload.entityId());
                        if (e instanceof SreNpcEntity npc) {
                            var entry = PersistentNpcManager.createOrUpdate(
                                    ctx.server(), cfg.id, sp.serverLevel().dimension(),
                                    npc.position(), npc.getYRot(), cfg);
                            if (!npc.isRemoved()) npc.discard();
                            sp.displayClientMessage(Component.translatable("sre.auto.fffec8b2be23").append(String.valueOf(entry.id)).withStyle(ChatFormatting.GREEN), true);
                            return;
                        }
                    } else {
                        Entity e = sp.serverLevel().getEntity(payload.entityId());
                        if (e instanceof SreNpcEntity npc) {
                            npc.applyConfig(cfg);
                        }
                    }
                    sp.displayClientMessage(Component.translatable("message.sre.npc.saved").withStyle(ChatFormatting.GREEN), true);
                }));

        ServerPlayNetworking.registerGlobalReceiver(ExecuteTradeC2SPayload.ID, (payload, ctx) ->
                ctx.server().execute(() -> {
                    ServerPlayer sp = ctx.player();
                    Entity e = sp.serverLevel().getEntity(payload.entityId());
                    if (!(e instanceof SreNpcEntity npc) || !npc.isAlive() || npc.isHiddenByRespawn()) return;
                    if (npc.distanceToSqr(sp) > 12.0 * 12.0) return;

                    List<NpcTradeOffer> offers = npc.getConfig().trades;
                    int idx = payload.offerIndex();
                    if (idx < 0 || idx >= offers.size()) return;
                    NpcTradeOffer offer = offers.get(idx);
                    String ledgerKey = NpcTransactionEngine.ledgerKey(tradeScopeKey(npc), offer.id);
                    NpcTransactionEngine.PlanResult res = NpcTransactionEngine.executeForPlayer(
                            sp, ledgerKey, offer.costCoins, offer.rewardCoins,
                            List.of(), offer.costItems, offer.rewardItems,
                            offer.maxUses, offer.oncePerPlayer, false);
                    if (!res.success()) {
                        NpcTransactionEngine.notifyFailure(sp, res.failReasonKey());
                        sendOpenTrade(sp, npc);
                        return;
                    }
                    if (!offer.function.isEmpty() || !offer.command.isEmpty()) {
                        NpcCommandExecutor.executeAction(ctx.server(), npc, sp,
                                npc.getConfig().name, offer.function, offer.command, "");
                    }
                    sp.displayClientMessage(Component.translatable("npc.sre.trade.success").withStyle(ChatFormatting.GREEN), true);
                    sendOpenTrade(sp, npc);
                }));

        ServerPlayNetworking.registerGlobalReceiver(SaveDialogueC2SPayload.ID, (payload, ctx) ->
                ctx.server().execute(() -> {
                    ServerPlayer sp = ctx.player();
                    if (!sp.hasPermissions(2)) return;
                    ChatDialogueData parsed = ChatDialogueData.GSON.fromJson(payload.dialogueJson(), ChatDialogueData.class);
                    if (parsed == null) return;
                    boolean ok = ChatDialogueManager.getInstance(ctx.server()).saveDialogue(ctx.server(), parsed);
                    if (ok) {
                        sp.displayClientMessage(Component.translatable("message.sre.dialogue.saved", parsed.id).withStyle(ChatFormatting.GREEN), true);
                        sendOpenDialogueEditor(sp);
                    } else {
                        sp.displayClientMessage(Component.translatable("message.sre.dialogue.save_failed").withStyle(ChatFormatting.RED), true);
                    }
                }));

        ServerPlayNetworking.registerGlobalReceiver(DeleteDialogueC2SPayload.ID, (payload, ctx) ->
                ctx.server().execute(() -> {
                    ServerPlayer sp = ctx.player();
                    if (!sp.hasPermissions(2)) return;
                    ChatDialogueManager.getInstance(ctx.server()).deleteDialogue(ctx.server(), payload.dialogueId());
                    sendOpenDialogueEditor(sp);
                }));

        ServerPlayNetworking.registerGlobalReceiver(RequestDialogueEditorC2SPayload.ID, (payload, ctx) ->
                ctx.server().execute(() -> {
                    ServerPlayer sp = ctx.player();
                    if (!sp.hasPermissions(2)) return;
                    sendOpenDialogueEditor(sp);
                }));

        ServerPlayNetworking.registerGlobalReceiver(AddPathWaypointC2SPayload.ID, (payload, ctx) ->
                ctx.server().execute(() -> {
                    ServerPlayer sp = ctx.player();
                    if (!sp.hasPermissions(2)) return;
                    handlePathEdit(sp, payload);
                }));

        ServerPlayNetworking.registerGlobalReceiver(TestDialogueC2SPayload.ID, (payload, ctx) ->
                ctx.server().execute(() -> {
                    ServerPlayer sp = ctx.player();
                    if (!sp.hasPermissions(2)) return;
                    ChatDialogueData parsed = ChatDialogueData.GSON.fromJson(payload.dialogueJson(), ChatDialogueData.class);
                    if (parsed == null) return;
                    if (ChatDialogueManager.getInstance(ctx.server()).saveDialogue(ctx.server(), parsed)) {
                        NpcDialogueSessionManager.openDialogue(sp, parsed.id, null);
                    } else {
                        sp.displayClientMessage(Component.translatable("message.sre.dialogue.save_failed").withStyle(ChatFormatting.RED), true);
                    }
                }));

        ServerPlayNetworking.registerGlobalReceiver(SaveNpcPresetC2SPayload.ID, (payload, ctx) ->
                ctx.server().execute(() -> {
                    ServerPlayer sp = ctx.player();
                    if (!sp.hasPermissions(2)) return;
                    NpcConfigData cfg = NpcConfigData.fromJson(payload.configJson());
                    String presetId = NpcPresetManager.sanitizeId(
                            (payload.presetId() == null || payload.presetId().isBlank()) ? cfg.name : payload.presetId());
                    if (presetId.isEmpty()) presetId = "custom_preset";
                    if (NpcPresetManager.savePreset(ctx.server(), presetId, cfg)) {
                        sp.displayClientMessage(Component.translatable("sre.auto.e488c5177668").append(String.valueOf(presetId)).withStyle(ChatFormatting.GREEN), true);
                    }
                }));
    }

    private static void handlePathEdit(ServerPlayer sp, AddPathWaypointC2SPayload payload) {
        NpcConfigData targetCfg = null;
        @Nullable NpcSpawnBlockEntity blockTarget = null;
        @Nullable SreNpcEntity entityTarget = null;

        if (payload.isBlock()) {
            if (sp.serverLevel().getBlockEntity(payload.blockPos()) instanceof NpcSpawnBlockEntity be) {
                blockTarget = be;
                targetCfg = be.getConfig().copy();
            }
        } else {
            Entity e = sp.serverLevel().getEntity(payload.entityId());
            if (e instanceof SreNpcEntity npc) {
                entityTarget = npc;
                targetCfg = npc.getConfig().copy();
            }
        }
        if (targetCfg == null) return;

        if (payload.clearAll()) {
            targetCfg.waypoints.clear();
            sp.displayClientMessage(Component.translatable("message.sre.npc.path_cleared").withStyle(ChatFormatting.YELLOW), true);
        } else {
            NpcWaypoint wp = new NpcWaypoint(payload.x(), payload.y(), payload.z(), payload.yaw(), 20, 1.0, "");
            targetCfg.waypoints.add(wp);
            if ("STATIONARY".equals(targetCfg.movementMode)) {
                targetCfg.movementMode = "PATROL_LOOP";
            }
            sp.displayClientMessage(Component.translatable("message.sre.npc.path_added", targetCfg.waypoints.size())
                    .withStyle(ChatFormatting.GREEN), true);
        }

        if (blockTarget != null) {
            blockTarget.setConfig(targetCfg);
        } else if (entityTarget != null) {
            if (targetCfg.persistentLobby && !targetCfg.id.isEmpty()) {
                PersistentNpcManager.updateConfig(sp.getServer(), targetCfg.id, targetCfg);
            } else {
                entityTarget.applyConfig(targetCfg);
            }
        }
    }

    private static String tradeScopeKey(SreNpcEntity npc) {
        NpcConfigData cfg = npc.getConfig();
        return cfg.persistentLobby && !cfg.id.isEmpty()
                ? "pnpc:" + cfg.id
                : "npc:" + npc.getUUID();
    }
}
