package net.exmo.sre.npc.patch;
import io.wifi.utils.SreI18n;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import net.exmo.sre.client.chat.ChatDialogueData;
import net.exmo.sre.npc.data.NpcConfigData;
import net.exmo.sre.npc.entity.SreNpcEntity;
import net.exmo.sre.npc.runtime.NpcDialogueSessionManager;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 统一 NPC 模块注册中心：集中管理全部拓展补丁/功能模块的生命周期、Tick 驱动与动态服务终端构建。
 */
public final class NpcModuleRegistry {

    private static final Map<String, NpcModule> MODULES = new LinkedHashMap<>();

    static {
        register(new WitnessBridgeModule());
        register(new FleeBridgeModule());
        register(new GuardBridgeModule());
        register(new ChatterBridgeModule());
        register(new MedicModule());
        register(new InformantModule());
        register(new EscortModule());
        register(new TechnicianModule());
        register(new GamblerModule());
        register(new CoronerModule());
        register(new ConductorModule());
        register(new BartenderModule());
        register(new BountyModule());
        register(new SurveillanceModule());
    }

    private NpcModuleRegistry() {
    }

    public static boolean isKillerPlayer(@Nullable ServerPlayer player) {
        if (player == null) return false;
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(player.level());
        SRERole role = game.getRole(player);
        return (role != null && role.isKillerTeam()) || game.canUseKillerFeatures(player);
    }

    public static void register(NpcModule module) {
        if (module != null && module.id() != null && !module.id().isBlank()) {
            MODULES.put(module.id(), module);
        }
    }

    public static Map<String, NpcModule> getAll() {
        return Collections.unmodifiableMap(MODULES);
    }

    public static @Nullable NpcModule get(String id) {
        return id == null ? null : MODULES.get(id);
    }

    public static List<String> getEnabledIds(@Nullable NpcConfigData cfg) {
        List<String> out = new ArrayList<>();
        if (cfg == null) return out;
        for (NpcModule m : MODULES.values()) {
            if (m.isEnabled(cfg)) {
                out.add(m.id());
            }
        }
        return out;
    }

    public static boolean hasInteractiveService(@Nullable SreNpcEntity npc) {
        return npc != null && hasInteractiveModule(npc.getConfig());
    }

    private static boolean hasInteractiveModule(NpcConfigData cfg) {
        for (NpcModule m : MODULES.values()) {
            if (m.isInteractiveService(cfg)) {
                return true;
            }
        }
        return false;
    }

    /** 兼容旧地图：普通对话未绑定脚本时，服务模块也会自动接管交互。 */
    public static boolean usesServiceHub(NpcConfigData cfg) {
        return "MODULE_SERVICE".equals(cfg.interactMode)
                || ("DIALOGUE".equals(cfg.interactMode) && cfg.dialogueId.isEmpty() && hasInteractiveModule(cfg));
    }

    public static void setInteractionMode(NpcConfigData cfg, String mode) {
        if ("MODULE_SERVICE".equals(mode)) {
            if (!"MODULE_SERVICE".equals(cfg.interactMode)) cfg.modeBeforeService = cfg.interactMode;
        } else {
            cfg.modeBeforeService = "";
        }
        cfg.interactMode = mode;
    }

    public static void toggleServiceHub(NpcConfigData cfg) {
        if (!usesServiceHub(cfg)) {
            setInteractionMode(cfg, "MODULE_SERVICE");
            return;
        }
        String restore = cfg.modeBeforeService;
        if (restore.isEmpty() || ("DIALOGUE".equals(restore) && cfg.dialogueId.isEmpty() && hasInteractiveModule(cfg))) {
            // 空对话会再次触发服务兜底；无可用入口时明确关闭，而不清空模块配置。
            restore = !cfg.dialogueId.isEmpty() ? "DIALOGUE" : cfg.trades.isEmpty() ? "NONE" : "TRADE";
        }
        setInteractionMode(cfg, restore);
    }

    public static void tickAll(SreNpcEntity npc) {
        NpcConfigData cfg = npc.getConfig();
        for (NpcModule m : MODULES.values()) {
            m.onTick(npc);
        }
    }

    public static void resetAll(SreNpcEntity npc) {
        for (NpcModule m : MODULES.values()) {
            m.onReset(npc);
        }
    }

    public static void notifyHurt(SreNpcEntity npc, @Nullable ServerPlayer attacker) {
        NpcConfigData cfg = npc.getConfig();
        for (NpcModule m : MODULES.values()) {
            if (m.isEnabled(cfg)) {
                m.onHurt(npc, attacker);
            }
        }
    }

    public static NpcModule.ActionCheck checkActionCondition(@Nullable SreNpcEntity npc, ServerPlayer player,
                                                             String actionType, String actionArg) {
        if (npc == null || actionType == null || actionType.isEmpty() || "NONE".equals(actionType)) {
            return NpcModule.ActionCheck.OK;
        }
        for (NpcModule m : MODULES.values()) {
            NpcModule.ActionCheck res = m.checkAction(npc, player, actionType, actionArg == null ? "" : actionArg);
            if (!res.allowed()) {
                return res;
            }
        }
        return NpcModule.ActionCheck.OK;
    }

    public static boolean dispatchModuleAction(@Nullable SreNpcEntity npc, ServerPlayer player,
                                               String actionType, String actionArg,
                                               boolean allowOpenReplyDialogue) {
        if (npc == null || actionType == null) return false;
        if ("OPEN_MODULE_HUB".equals(actionType)) {
            openServiceHub(player, npc);
            return true;
        }
        String arg = actionArg == null ? "" : actionArg;
        for (NpcModule m : MODULES.values()) {
            if (m.handleAction(npc, player, actionType, arg, allowOpenReplyDialogue)) {
                return true;
            }
        }
        return false;
    }

    public static ChatDialogueData buildServiceHubDialogue(ServerPlayer player, SreNpcEntity npc) {
        NpcConfigData cfg = npc.getConfig();
        ChatDialogueData data = new ChatDialogueData();
        data.id = "__module_hub__:" + npc.getId();
        data.title = cfg.name + (cfg.subtitle.isEmpty() ? "" : " - " + cfg.subtitle);

        List<String> notes = new ArrayList<>();
        List<ChatDialogueData.DialogueChoice> choices = new ArrayList<>();
        for (NpcModule m : MODULES.values()) {
            if (m.isEnabled(cfg)) {
                m.appendServiceGreeting(npc, player, notes);
                m.appendServiceChoices(npc, player, choices);
            }
        }

        if (!cfg.dialogueId.isEmpty()) {
            ChatDialogueData.DialogueChoice dlg = new ChatDialogueData.DialogueChoice();
            dlg.text = SreI18n.tr("sre.auto.10dcc7b1b711");
            dlg.nextDialogue = cfg.dialogueId;
            choices.add(dlg);
        }
        if (!cfg.trades.isEmpty()) {
            ChatDialogueData.DialogueChoice trade = new ChatDialogueData.DialogueChoice();
            trade.text = SreI18n.tr("sre.auto.f8c78b475077");
            trade.actionType = "OPEN_TRADE";
            choices.add(trade);
        }

        ChatDialogueData.DialogueChoice leave = new ChatDialogueData.DialogueChoice();
        leave.text = SreI18n.tr("sre.auto.0a5ada90baf0");
        leave.nextLine = -1;
        choices.add(leave);

        String bodyText = notes.isEmpty() ? SreI18n.tr("sre.auto.516c6648c1be") : String.join("\n", notes);
        ChatDialogueData.DialogueLine line = new ChatDialogueData.DialogueLine(
                cfg.name, bodyText, cfg.nameColor, "", choices);
        data.lines.add(line);
        data.normalize();
        return data;
    }

    public static void openServiceHub(ServerPlayer player, SreNpcEntity npc) {
        ChatDialogueData hub = buildServiceHubDialogue(player, npc);
        String clue = WitnessPatch.buildClueText(npc, WitnessPatch.getValidMemory(npc));
        NpcDialogueSessionManager.openDynamicDialogue(player, hub, npc, clue);
    }

    private static final class WitnessBridgeModule implements NpcModule {
        @Override public String id() { return "witness"; }
        @Override public String displayName() { return SreI18n.tr("sre.auto.88574e914a1f"); }
        @Override public boolean isEnabled(NpcConfigData c) { return c != null && c.witness != null && c.witness.enabled; }
        @Override public boolean isInteractiveService(NpcConfigData c) { return isEnabled(c); }
        @Override public void onTick(SreNpcEntity npc) { WitnessPatch.tickWitness(npc); }
        @Override
        public void appendServiceChoices(SreNpcEntity npc, ServerPlayer player, List<ChatDialogueData.DialogueChoice> out) {
            WitnessPatch.WitnessMemory mem = WitnessPatch.getValidMemory(npc);
            if (mem != null && !mem.bribed) {
                ChatDialogueData.DialogueChoice ask = new ChatDialogueData.DialogueChoice();
                ask.text = SreI18n.tr("sre.auto.0c6f8e2ca0db");
                ask.actionType = "INTERROGATE_WITNESS";
                out.add(ask);
            }
        }
    }

    private static final class FleeBridgeModule implements NpcModule {
        @Override public String id() { return "flee"; }
        @Override public String displayName() { return SreI18n.tr("sre.auto.cf54dc8b5fb4"); }
        @Override public boolean isEnabled(NpcConfigData c) { return c != null && c.flee != null && c.flee.enabled; }
        @Override public void onTick(SreNpcEntity npc) { FleePatch.tickFlee(npc); }
    }

    private static final class GuardBridgeModule implements NpcModule {
        @Override public String id() { return "guard"; }
        @Override public String displayName() { return SreI18n.tr("sre.auto.68d7a18730c0"); }
        @Override public boolean isEnabled(NpcConfigData c) { return c != null && c.guard != null && c.guard.enabled; }
        @Override public void onTick(SreNpcEntity npc) { GuardPatch.tickGuard(npc); }
    }

    private static final class ChatterBridgeModule implements NpcModule {
        @Override public String id() { return "chatter"; }
        @Override public String displayName() { return SreI18n.tr("sre.auto.b0925caf7e3f"); }
        @Override public boolean isEnabled(NpcConfigData c) { return c != null && c.chatter != null && c.chatter.enabled; }
        @Override public void onTick(SreNpcEntity npc) { ChatterPatch.tickChatter(npc); }
        @Override public void onReset(SreNpcEntity npc) { ChatterPatch.reset(npc); }
    }
}
