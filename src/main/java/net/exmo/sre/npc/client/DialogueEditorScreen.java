package net.exmo.sre.npc.client;

import io.wifi.starrailexpress.client.ui.SRETheme;
import net.exmo.sre.client.chat.ChatDialogueData;
import net.exmo.sre.client.chat.ChatDialogueManager;
import net.exmo.sre.npc.network.NpcPayloads;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 服务端对话树可视化编辑器：三栏布局支持对话 CRUD、逐行/选项编辑、金币/以物换物/条件与函数动作配置。
 */
@Environment(EnvType.CLIENT)
public class DialogueEditorScreen extends Screen {

    private static final List<String> ACTION_TYPES = List.of(
            "NONE", "OPEN_MODULE_HUB", "OPEN_TRADE", "BRIBE_WITNESS", "INTERROGATE_WITNESS",
            "MEDIC_TREAT", "MEDIC_SHIELD",
            "BUY_INTEL", "PLANT_FALSE_INTEL",
            "HIRE_ESCORT", "DISMISS_ESCORT",
            "REPAIR_BLACKOUT", "TECH_NIGHT_VISION", "SABOTAGE_TECHNICIAN",
            "GAMBLE_ROLL",
            "CORONER_AUTOPSY", "CORONER_TOX_SCREEN", "CORONER_TAMPER",
            "CONDUCTOR_UNLOCK_DOORS", "CONDUCTOR_REROLL_TASK", "CONDUCTOR_LOCKDOWN",
            "BARTENDER_DRINK", "BARTENDER_TOAST", "BARTENDER_SPIKE",
            "BOUNTY_ACCEPT", "BOUNTY_CLAIM",
            "SURVEILLANCE_QUERY", "SURVEILLANCE_HACK");
    private static final List<String> TEAMS = List.of("", "KILLER", "CIVILIAN", "NEUTRAL");
    private static final List<String> WITNESS_REQS = List.of("", "HAS_CLUE", "CAN_BRIBE");

    private final Map<String, ChatDialogueData> dialogues = new LinkedHashMap<>();
    private final List<String> sortedIds = new ArrayList<>();
    private final List<LabeledPos> labels = new ArrayList<>();
    private final List<Runnable> commitHooks = new ArrayList<>();

    private String selectedId = "";
    private int selectedLineIdx = 0;
    private int selectedChoiceIdx = 0;
    private int listScroll = 0;

    private int panelX, panelY, panelW, panelH;

    private record LabeledPos(int x, int y, String label) {
    }

    public DialogueEditorScreen(Map<String, ChatDialogueData> initial) {
        super(Component.literal("对话编辑器"));
        if (initial != null) {
            initial.forEach((k, v) -> {
                if (v != null) {
                    v.normalize();
                    dialogues.put(v.id, v);
                }
            });
        }
        refreshSortedIds();
        if (!sortedIds.isEmpty()) {
            selectedId = sortedIds.get(0);
        }
    }

    private void refreshSortedIds() {
        sortedIds.clear();
        sortedIds.addAll(dialogues.keySet());
        Collections.sort(sortedIds);
    }

    @Override
    protected void init() {
        this.panelW = Math.min(680, this.width - 16);
        this.panelH = Math.min(380, this.height - 16);
        this.panelX = (this.width - this.panelW) / 2;
        this.panelY = (this.height - this.panelH) / 2;
        rebuild();
    }

    private void commitInputs() {
        for (Runnable r : commitHooks) r.run();
        ChatDialogueData cur = getSelectedDialogue();
        if (cur != null) cur.normalize();
    }

    private @Nullable ChatDialogueData getSelectedDialogue() {
        return dialogues.get(selectedId);
    }

    private @Nullable ChatDialogueData.DialogueLine getSelectedLine() {
        ChatDialogueData d = getSelectedDialogue();
        if (d == null || selectedLineIdx < 0 || selectedLineIdx >= d.lines.size()) return null;
        return d.lines.get(selectedLineIdx);
    }

    private @Nullable ChatDialogueData.DialogueChoice getSelectedChoice() {
        ChatDialogueData.DialogueLine line = getSelectedLine();
        if (line == null || selectedChoiceIdx < 0 || selectedChoiceIdx >= line.choices.size()) return null;
        return line.choices.get(selectedChoiceIdx);
    }

    private void rebuild() {
        this.clearWidgets();
        labels.clear();
        commitHooks.clear();

        int leftX = panelX + 10;
        int leftW = 148;
        int midX = leftX + leftW + 10;
        int midW = 248;
        int rightX = midX + midW + 10;
        int rightW = panelX + panelW - 10 - rightX;
        int topY = panelY + 30;

        // ── 左栏：对话列表与基础保存 ──
        this.addRenderableWidget(Button.builder(Component.literal("+新建对话"), b -> {
            commitInputs();
            String base = "dialogue_" + (dialogues.size() + 1);
            while (dialogues.containsKey(base)) base += "_1";
            ChatDialogueData d = new ChatDialogueData();
            d.id = base;
            d.title = "新对话";
            d.lines.add(new ChatDialogueData.DialogueLine("NPC", "你好，有什么我可以帮忙的吗？", "#FFD700", ""));
            d.normalize();
            dialogues.put(d.id, d);
            refreshSortedIds();
            selectedId = d.id;
            selectedLineIdx = 0;
            selectedChoiceIdx = 0;
            rebuild();
        }).bounds(leftX, topY, 72, 18).build());

        this.addRenderableWidget(Button.builder(Component.literal("删除"), b -> {
            if (!selectedId.isEmpty()) {
                ClientPlayNetworking.send(new NpcPayloads.DeleteDialogueC2SPayload(selectedId));
                dialogues.remove(selectedId);
                refreshSortedIds();
                selectedId = sortedIds.isEmpty() ? "" : sortedIds.get(0);
                selectedLineIdx = 0;
                selectedChoiceIdx = 0;
                rebuild();
            }
        }).bounds(leftX + 76, topY, 72, 18).build());

        int maxRows = 7;
        for (int i = 0; i < maxRows; i++) {
            int idx = listScroll + i;
            if (idx >= sortedIds.size()) break;
            String id = sortedIds.get(idx);
            String prefix = id.equals(selectedId) ? "▶ " : "";
            this.addRenderableWidget(Button.builder(Component.literal(prefix + id), b -> {
                commitInputs();
                selectedId = id;
                selectedLineIdx = 0;
                selectedChoiceIdx = 0;
                rebuild();
            }).bounds(leftX, topY + 24 + i * 20, leftW, 18).build());
        }

        ChatDialogueData curDlg = getSelectedDialogue();
        int dlgMetaY = topY + 166;
        EditBox idBox = addBox(leftX, dlgMetaY, leftW, "对话 ID", curDlg == null ? "" : curDlg.id, 64);
        EditBox titleBox = addBox(leftX, dlgMetaY + 32, leftW, "对话标题", curDlg == null ? "" : curDlg.title, 64);

        this.addRenderableWidget(Button.builder(Component.literal("保存并实机测试"), b -> {
            commitInputs();
            if (curDlg != null) {
                syncDialogueIdBeforeSend(curDlg, idBox.getValue());
                curDlg.stripClientRuntimeFields();
                ClientPlayNetworking.send(new NpcPayloads.TestDialogueC2SPayload(ChatDialogueData.GSON.toJson(curDlg)));
            }
        }).bounds(leftX, panelY + panelH - 74, leftW, 18).build());

        this.addRenderableWidget(Button.builder(Component.literal("保存到服务端"), b -> {
            commitInputs();
            if (curDlg != null) {
                syncDialogueIdBeforeSend(curDlg, idBox.getValue());
                curDlg.stripClientRuntimeFields();
                ClientPlayNetworking.send(new NpcPayloads.SaveDialogueC2SPayload(ChatDialogueData.GSON.toJson(curDlg)));
            }
        }).bounds(leftX, panelY + panelH - 52, leftW, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("关闭"), b -> onClose())
                .bounds(leftX, panelY + panelH - 28, leftW, 20).build());

        if (curDlg == null) return;

        // ── 中栏：对话行编辑 ──
        int lineCount = curDlg.lines.size();
        this.addRenderableWidget(Button.builder(Component.literal("+行"), b -> {
            commitInputs();
            curDlg.lines.add(new ChatDialogueData.DialogueLine("NPC", "新的对话内容", "#FFFFFF", ""));
            selectedLineIdx = curDlg.lines.size() - 1;
            selectedChoiceIdx = 0;
            rebuild();
        }).bounds(midX, topY, 32, 18).build());

        this.addRenderableWidget(Button.builder(Component.literal("-行"), b -> {
            commitInputs();
            if (selectedLineIdx >= 0 && selectedLineIdx < curDlg.lines.size()) {
                curDlg.lines.remove(selectedLineIdx);
                selectedLineIdx = Math.max(0, selectedLineIdx - 1);
                selectedChoiceIdx = 0;
            }
            rebuild();
        }).bounds(midX + 34, topY, 32, 18).build());

        this.addRenderableWidget(Button.builder(Component.literal("行(" + (lineCount == 0 ? 0 : (selectedLineIdx + 1)) + "/" + lineCount + ")"), b -> {
            commitInputs();
            if (lineCount > 0) {
                selectedLineIdx = (selectedLineIdx + 1) % lineCount;
                selectedChoiceIdx = 0;
            }
            rebuild();
        }).bounds(midX + 68, topY, 84, 18).build());

        this.addRenderableWidget(Button.builder(Component.literal("上移"), b -> {
            commitInputs();
            if (selectedLineIdx > 0 && selectedLineIdx < curDlg.lines.size()) {
                Collections.swap(curDlg.lines, selectedLineIdx, selectedLineIdx - 1);
                selectedLineIdx--;
            }
            rebuild();
        }).bounds(midX + 154, topY, 30, 18).build());

        this.addRenderableWidget(Button.builder(Component.literal("下移"), b -> {
            commitInputs();
            if (selectedLineIdx >= 0 && selectedLineIdx + 1 < curDlg.lines.size()) {
                Collections.swap(curDlg.lines, selectedLineIdx, selectedLineIdx + 1);
                selectedLineIdx++;
            }
            rebuild();
        }).bounds(midX + 186, topY, 30, 18).build());

        this.addRenderableWidget(Button.builder(Component.literal("复制"), b -> {
            commitInputs();
            ChatDialogueData.DialogueLine cur = getSelectedLine();
            if (cur != null) {
                ChatDialogueData.DialogueLine dup = ChatDialogueData.GSON.fromJson(
                        ChatDialogueData.GSON.toJson(cur), ChatDialogueData.DialogueLine.class);
                if (dup != null) {
                    dup.normalize();
                    curDlg.lines.add(selectedLineIdx + 1, dup);
                    selectedLineIdx++;
                    selectedChoiceIdx = 0;
                }
            }
            rebuild();
        }).bounds(midX + 218, topY, 30, 18).build());

        ChatDialogueData.DialogueLine curLine = getSelectedLine();
        EditBox speakerBox = addBox(midX, topY + 24, 148, "说话者", curLine == null ? "" : curLine.speaker, 64);
        EditBox colorBox = addBox(midX + 154, topY + 24, 94, "颜色(#RRGGBB)", curLine == null ? "#FFFFFF" : curLine.color, 10);
        EditBox textBox = addBox(midX, topY + 58, midW, "对话内容(<player>/<witness_clue>)", curLine == null ? "" : curLine.text, 512);
        EditBox lineFnBox = addBox(midX, topY + 92, midW, "触发函数(mcfunction)", curLine == null ? "" : curLine.function, 128);
        EditBox lineCmdBox = addBox(midX, topY + 126, midW - 64, "触发命令", curLine == null ? "" : curLine.command, 256);
        String lineSide = curLine == null ? "client" : curLine.commandSide;
        this.addRenderableWidget(Button.builder(Component.literal(lineSide), b -> {
            commitInputs();
            if (curLine != null) curLine.commandSide = "server".equals(curLine.commandSide) ? "client" : "server";
            rebuild();
        }).bounds(midX + midW - 60, topY + 136, 60, 18).build());

        EditBox grantCoinsBox = addBox(midX, topY + 160, 78, "增减金币", curLine == null ? "0" : String.valueOf(curLine.grantCoins), 8);
        EditBox lineCostCoinsBox = addBox(midX + 84, topY + 160, 78, "扣除金币", curLine == null ? "0" : String.valueOf(curLine.costCoins), 8);
        EditBox lineNextBox = addBox(midX + 168, topY + 160, 80, "跳转行(-1顺序)", curLine == null ? "-1" : String.valueOf(curLine.nextLine), 6);

        EditBox lineCostItemsBox = addBox(midX, topY + 194, midW, "行消耗物品(id*数)", curLine == null ? "" : NpcClientSpecFormat.formatSpecList(curLine.costItems), 200);
        EditBox lineRewardItemsBox = addBox(midX, topY + 228, midW, "行奖励物品(id*数)", curLine == null ? "" : NpcClientSpecFormat.formatSpecList(curLine.rewardItems), 200);

        String lineAction = curLine == null ? "NONE" : curLine.actionType;
        this.addRenderableWidget(Button.builder(Component.literal("行动作: " + lineAction), b -> {
            commitInputs();
            if (curLine != null) curLine.actionType = NpcClientSpecFormat.cycleValue(curLine.actionType, ACTION_TYPES);
            rebuild();
        }).bounds(midX, topY + 266, midW, 18).build());

        // ── 右栏：分支选项编辑 ──
        int chCount = curLine == null ? 0 : curLine.choices.size();
        this.addRenderableWidget(Button.builder(Component.literal("+选项"), b -> {
            commitInputs();
            if (curLine != null) {
                curLine.choices.add(new ChatDialogueData.DialogueChoice("新选项", "", "", -1));
                selectedChoiceIdx = curLine.choices.size() - 1;
                rebuild();
            }
        }).bounds(rightX, topY, 52, 18).build());

        this.addRenderableWidget(Button.builder(Component.literal("-选项"), b -> {
            commitInputs();
            if (curLine != null && selectedChoiceIdx >= 0 && selectedChoiceIdx < curLine.choices.size()) {
                curLine.choices.remove(selectedChoiceIdx);
                selectedChoiceIdx = Math.max(0, selectedChoiceIdx - 1);
                rebuild();
            }
        }).bounds(rightX + 56, topY, 52, 18).build());

        this.addRenderableWidget(Button.builder(Component.literal("选项(" + (chCount == 0 ? 0 : (selectedChoiceIdx + 1)) + "/" + chCount + ")"), b -> {
            commitInputs();
            if (chCount > 0) selectedChoiceIdx = (selectedChoiceIdx + 1) % chCount;
            rebuild();
        }).bounds(rightX + 112, topY, Math.max(80, rightW - 112), 18).build());

        ChatDialogueData.DialogueChoice curChoice = getSelectedChoice();
        EditBox chText = addBox(rightX, topY + 22, rightW, "选项显示文本", curChoice == null ? "" : curChoice.text, 128);
        EditBox chNextDlg = addBox(rightX, topY + 52, rightW - 76, "跳转对话 ID", curChoice == null ? "" : curChoice.nextDialogue, 64);
        EditBox chNextLine = addBox(rightX + rightW - 72, topY + 52, 72, "跳转行(-1关)", curChoice == null ? "-1" : String.valueOf(curChoice.nextLine), 6);
        EditBox chFn = addBox(rightX, topY + 82, rightW, "选项触发函数", curChoice == null ? "" : curChoice.function, 128);
        EditBox chCmd = addBox(rightX, topY + 112, rightW - 58, "选项触发命令", curChoice == null ? "" : curChoice.command, 256);
        String chSide = curChoice == null ? "client" : curChoice.commandSide;
        this.addRenderableWidget(Button.builder(Component.literal(chSide), b -> {
            commitInputs();
            if (curChoice != null) curChoice.commandSide = "server".equals(curChoice.commandSide) ? "client" : "server";
            rebuild();
        }).bounds(rightX + rightW - 54, topY + 122, 54, 18).build());

        int thirdW = (rightW - 8) / 3;
        EditBox chMinCoins = addBox(rightX, topY + 142, thirdW, "最低金币", curChoice == null ? "0" : String.valueOf(curChoice.minCoins), 8);
        EditBox chCostCoins = addBox(rightX + thirdW + 4, topY + 142, thirdW, "扣除金币", curChoice == null ? "0" : String.valueOf(curChoice.costCoins), 8);
        EditBox chRewardCoins = addBox(rightX + (thirdW + 4) * 2, topY + 142, thirdW, "奖励金币", curChoice == null ? "0" : String.valueOf(curChoice.rewardCoins), 8);

        EditBox chCostItems = addBox(rightX, topY + 172, rightW, "扣除物品(id*数)", curChoice == null ? "" : NpcClientSpecFormat.formatSpecList(curChoice.costItems), 200);
        EditBox chRewardItems = addBox(rightX, topY + 202, rightW, "奖励物品(id*数)", curChoice == null ? "" : NpcClientSpecFormat.formatSpecList(curChoice.rewardItems), 200);
        EditBox chReqItems = addBox(rightX, topY + 232, rightW, "要求持有(不消耗,id*数)", curChoice == null ? "" : NpcClientSpecFormat.formatSpecList(curChoice.requiredItems), 200);

        String chAct = curChoice == null ? "NONE" : curChoice.actionType;
        this.addRenderableWidget(Button.builder(Component.literal("动作:" + chAct), b -> {
            commitInputs();
            if (curChoice != null) curChoice.actionType = NpcClientSpecFormat.cycleValue(curChoice.actionType, ACTION_TYPES);
            rebuild();
        }).bounds(rightX, topY + 264, rightW / 2 - 2, 18).build());

        String chTeam = curChoice == null || curChoice.requiredTeam.isEmpty() ? "不限" : curChoice.requiredTeam;
        this.addRenderableWidget(Button.builder(Component.literal("阵营:" + chTeam), b -> {
            commitInputs();
            if (curChoice != null) curChoice.requiredTeam = NpcClientSpecFormat.cycleValue(curChoice.requiredTeam, TEAMS);
            rebuild();
        }).bounds(rightX + rightW / 2 + 2, topY + 264, rightW / 2 - 2, 18).build());

        int triW = (rightW - 4) / 3;
        String chWit = curChoice == null || curChoice.witnessRequirement.isEmpty() ? "无" : curChoice.witnessRequirement;
        this.addRenderableWidget(Button.builder(Component.literal("目击:" + chWit), b -> {
            commitInputs();
            if (curChoice != null) curChoice.witnessRequirement = NpcClientSpecFormat.cycleValue(curChoice.witnessRequirement, WITNESS_REQS);
            rebuild();
        }).bounds(rightX, topY + 284, triW, 18).build());

        boolean once = curChoice != null && curChoice.oncePerPlayer;
        this.addRenderableWidget(Button.builder(Component.literal("限一次:" + (once ? "是" : "否")), b -> {
            commitInputs();
            if (curChoice != null) curChoice.oncePerPlayer = !curChoice.oncePerPlayer;
            rebuild();
        }).bounds(rightX + triW + 2, topY + 284, triW, 18).build());

        boolean hideLocked = curChoice != null && curChoice.hideWhenLocked;
        this.addRenderableWidget(Button.builder(Component.literal("锁隐:" + (hideLocked ? "是" : "否")), b -> {
            commitInputs();
            if (curChoice != null) curChoice.hideWhenLocked = !curChoice.hideWhenLocked;
            rebuild();
        }).bounds(rightX + (triW + 2) * 2, topY + 284, rightW - (triW + 2) * 2, 18).build());

        int splitW = (rightW - 8) / 3;
        EditBox chReqRole = addBox(rightX, topY + 304, splitW, "限定职业ID", curChoice == null ? "" : curChoice.requiredRole, 64);
        EditBox chActArg = addBox(rightX + splitW + 4, topY + 304, splitW, "动作参数(情报等)", curChoice == null ? "" : curChoice.actionArg, 48);
        EditBox chFailLine = addBox(rightX + (splitW + 4) * 2, topY + 304, rightW - (splitW + 4) * 2, "不满足提示", curChoice == null ? "" : curChoice.failLine, 128);

        commitHooks.add(() -> {
            curDlg.title = titleBox.getValue();
            if (curLine != null) {
                curLine.speaker = speakerBox.getValue();
                curLine.color = colorBox.getValue();
                curLine.text = textBox.getValue();
                curLine.function = lineFnBox.getValue();
                curLine.command = lineCmdBox.getValue();
                curLine.grantCoins = NpcClientSpecFormat.parseIntSafe(grantCoinsBox.getValue(), curLine.grantCoins);
                curLine.costCoins = NpcClientSpecFormat.parseIntSafe(lineCostCoinsBox.getValue(), curLine.costCoins);
                curLine.nextLine = NpcClientSpecFormat.parseIntSafe(lineNextBox.getValue(), curLine.nextLine);
                curLine.costItems = NpcClientSpecFormat.parseSpecList(lineCostItemsBox.getValue());
                curLine.rewardItems = NpcClientSpecFormat.parseSpecList(lineRewardItemsBox.getValue());
            }
            if (curChoice != null) {
                curChoice.text = chText.getValue();
                curChoice.nextDialogue = chNextDlg.getValue();
                curChoice.nextLine = NpcClientSpecFormat.parseIntSafe(chNextLine.getValue(), curChoice.nextLine);
                curChoice.function = chFn.getValue();
                curChoice.command = chCmd.getValue();
                curChoice.minCoins = NpcClientSpecFormat.parseIntSafe(chMinCoins.getValue(), curChoice.minCoins);
                curChoice.costCoins = NpcClientSpecFormat.parseIntSafe(chCostCoins.getValue(), curChoice.costCoins);
                curChoice.rewardCoins = NpcClientSpecFormat.parseIntSafe(chRewardCoins.getValue(), curChoice.rewardCoins);
                curChoice.costItems = NpcClientSpecFormat.parseSpecList(chCostItems.getValue());
                curChoice.rewardItems = NpcClientSpecFormat.parseSpecList(chRewardItems.getValue());
                curChoice.requiredItems = NpcClientSpecFormat.parseSpecList(chReqItems.getValue());
                curChoice.requiredRole = chReqRole.getValue();
                curChoice.actionArg = chActArg.getValue();
                curChoice.failLine = chFailLine.getValue();
            }
        });
    }

    private void syncDialogueIdBeforeSend(ChatDialogueData curDlg, String rawId) {
        String sanitized = ChatDialogueManager.sanitizeId(rawId);
        if (!sanitized.isEmpty() && !sanitized.equals(curDlg.id)) {
            dialogues.remove(curDlg.id);
            curDlg.id = sanitized;
            dialogues.put(sanitized, curDlg);
            selectedId = sanitized;
            refreshSortedIds();
        }
    }

    private EditBox addBox(int x, int y, int w, String label, String val, int maxLen) {
        labels.add(new LabeledPos(x, y, label));
        EditBox box = NpcClientSpecFormat.createBox(this.font, x, y + 10, w, 18, val, maxLen);
        this.addRenderableWidget(box);
        return box;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int maxScroll = Math.max(0, sortedIds.size() - 7);
        if (maxScroll > 0 && mouseX < panelX + 170) {
            listScroll = Math.max(0, Math.min(maxScroll, listScroll - (int) Math.signum(scrollY)));
            rebuild();
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        g.fill(0, 0, this.width, this.height, SRETheme.withAlpha(SRETheme.BLACK, 165));
        g.fill(panelX, panelY, panelX + panelW, panelY + panelH, SRETheme.SURFACE_TOP);
        NpcClientSpecFormat.drawBorder(g, panelX, panelY, panelW, panelH, SRETheme.BORDER);
        g.drawString(this.font, "服务端对话树编辑器 (<world>/chat_dialogues/*.json)", panelX + 12, panelY + 10, SRETheme.TITLE, false);

        for (LabeledPos lp : labels) {
            g.drawString(this.font, lp.label(), lp.x(), lp.y(), SRETheme.MUTED, false);
        }
        super.render(g, mouseX, mouseY, delta);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
