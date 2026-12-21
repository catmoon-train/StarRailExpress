/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package net.exmo.sre.client.chat;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.annotations.SerializedName;
import net.exmo.sre.npc.data.NpcItemSpec;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 聊天对话数据模型。
 * <p>
 * 对应服务端 JSON 配置文件，格式示例：
 * <pre>
 * {
 *   "id": "welcome_npc",
 *   "title": "旅行者的问候",
 *   "style": "BRASS",
 *   "lines": [
 *     { "speaker": "帕姆", "text": "欢迎乘坐星穹列车！", "color": "#FFD700", "command": "" },
 *     {
 *       "speaker": "玩家",
 *       "text": "我接下来该做什么？",
 *       "color": "#FFFFFF",
 *       "choices": [
 *         { "text": "介绍一下列车", "nextDialogue": "train_intro" },
 *         { "text": "先不聊了", "command": "say 玩家决定稍后再来", "nextLine": -1 }
 *       ]
 *     },
 *     { "speaker": "帕姆", "text": "需要我为您做些什么吗？", "color": "#FFD700", "command": "say 帕姆向你挥手" }
 *   ]
 * }
 * </pre>
 */
public class ChatDialogueData {

    public static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    /** 对话布局；旧文件、未知样式与空值均使用黄铜面板。 */
    public enum DialogueStyle {
        @SerializedName(value = "BRASS", alternate = "brass") BRASS,
        @SerializedName(value = "SUBTITLE", alternate = "subtitle") SUBTITLE,
        @SerializedName(value = "CINEMA", alternate = "cinema") CINEMA,
        @SerializedName(value = "RADIO", alternate = "radio") RADIO
    }

    public DialogueStyle style = DialogueStyle.BRASS;
    /** 对话配置唯一标识符 */
    public String id = "";
    /** 对话标题（显示在 UI 顶部） */
    public String title = "";
    /** 对话行列表 */
    public List<DialogueLine> lines = new ArrayList<>();
    /** 服务端刷新锁定状态时告知客户端继续停留在指定行（不写入磁盘）。 */
    public Integer clientStartLine = null;

    public void normalize() {
        if (style == null) style = DialogueStyle.BRASS;
        if (id == null) id = "";
        if (title == null) title = "";
        if (lines == null) {
            lines = new ArrayList<>();
            return;
        }

        List<DialogueLine> normalizedLines = new ArrayList<>(lines.size());
        for (DialogueLine line : lines) {
            if (line == null) continue;
            line.normalize();
            normalizedLines.add(line);
        }
        lines = normalizedLines;
    }

    /** 清理仅用于客户端展示的临时锁状态字段，避免写入磁盘污染配置。 */
    public void stripClientRuntimeFields() {
        this.clientStartLine = null;
        if (lines == null) return;
        for (DialogueLine line : lines) {
            if (line == null || line.choices == null) continue;
            for (DialogueChoice choice : line.choices) {
                if (choice == null) continue;
                choice.clientLocked = null;
                choice.clientLockReason = null;
            }
        }
    }

    public static String normalizeActionType(String raw) {
        if (raw == null || raw.isBlank()) return "NONE";
        String upper = raw.trim().toUpperCase(Locale.ROOT);
        return switch (upper) {
            case "OPEN_TRADE", "BRIBE_WITNESS", "INTERROGATE_WITNESS",
                    "OPEN_MODULE_HUB", "MEDIC_TREAT", "MEDIC_SHIELD",
                    "BUY_INTEL", "PLANT_FALSE_INTEL",
                    "HIRE_ESCORT", "DISMISS_ESCORT",
                    "REPAIR_BLACKOUT", "TECH_NIGHT_VISION", "SABOTAGE_TECHNICIAN",
                    "GAMBLE_ROLL",
                    "CORONER_AUTOPSY", "CORONER_TOX_SCREEN", "CORONER_TAMPER",
                    "CONDUCTOR_UNLOCK_DOORS", "CONDUCTOR_REROLL_TASK", "CONDUCTOR_LOCKDOWN",
                    "BARTENDER_DRINK", "BARTENDER_TOAST", "BARTENDER_SPIKE",
                    "BOUNTY_ACCEPT", "BOUNTY_CLAIM",
                    "SURVEILLANCE_QUERY", "SURVEILLANCE_HACK" -> upper;
            default -> "NONE";
        };
    }

    private static List<NpcItemSpec> normalizeSpecs(List<NpcItemSpec> raw) {
        List<NpcItemSpec> out = new ArrayList<>();
        if (raw == null) return out;
        for (NpcItemSpec spec : raw) {
            if (spec == null) continue;
            spec.normalize();
            if (!spec.isEmpty()) out.add(spec);
        }
        return out;
    }

    public static class DialogueLine {
        /** 说话者名称 */
        public String speaker = "";
        /** 对话内容 */
        public String text = "";
        /** 文字颜色（十六进制如 "#FFD700"，留空则用默认色） */
        public String color = "";
        /** 推进到此行时执行的命令（留空则不执行） */
        public String command = "";
        /** 命令执行端：client/server，默认 client */
        public String commandSide = "client";
        /** 进入该行时在服务端执行的函数（如 namespace:path） */
        public String function = "";
        /** 进入该行时增减的金币数（正数发放，负数扣除） */
        public int grantCoins = 0;
        /** 进入该行时额外要求并扣除的金币数 */
        public int costCoins = 0;
        /** 进入该行时扣除的物品（以物换物/任务交付） */
        public List<NpcItemSpec> costItems = new ArrayList<>();
        /** 进入该行时发放的物品 */
        public List<NpcItemSpec> rewardItems = new ArrayList<>();
        /** 额外动作：NONE / OPEN_TRADE / BRIBE_WITNESS / INTERROGATE_WITNESS */
        public String actionType = "NONE";
        /** 动作参数（保留扩展） */
        public String actionArg = "";
        /** 进入该行并处理完后若自动跳转，-1 表示顺序推进 */
        public int nextLine = -1;
        /** 该行可选分支，存在时需要玩家做出选择 */
        public List<DialogueChoice> choices = new ArrayList<>();

        public DialogueLine() {}

        public DialogueLine(String speaker, String text, String color, String command) {
            this.speaker = speaker;
            this.text = text;
            this.color = color;
            this.command = command;
        }

        public DialogueLine(String speaker, String text, String color, String command, String commandSide) {
            this.speaker = speaker;
            this.text = text;
            this.color = color;
            this.command = command;
            this.commandSide = commandSide;
        }

        public DialogueLine(String speaker, String text, String color, String command,
                            List<DialogueChoice> choices) {
            this.speaker = speaker;
            this.text = text;
            this.color = color;
            this.command = command;
            this.choices = choices;
        }

        public void normalize() {
            if (speaker == null) speaker = "";
            if (text == null) text = "";
            if (color == null) color = "";
            if (command == null) command = "";
            if (command.startsWith("server:")) {
                command = command.substring("server:".length()).trim();
                commandSide = "server";
            } else if (command.startsWith("client:")) {
                command = command.substring("client:".length()).trim();
                commandSide = "client";
            }
            if (commandSide == null || commandSide.isEmpty()) {
                commandSide = "client";
            } else {
                commandSide = commandSide.toLowerCase();
                if (!commandSide.equals("client") && !commandSide.equals("server")) {
                    commandSide = "client";
                }
            }
            if (function == null) function = "";
            else function = function.trim();
            if (costCoins < 0) costCoins = 0;
            costItems = normalizeSpecs(costItems);
            rewardItems = normalizeSpecs(rewardItems);
            actionType = normalizeActionType(actionType);
            if (actionArg == null) actionArg = "";
            else actionArg = actionArg.trim();
            if (nextLine < -1) nextLine = -1;
            if (choices == null) {
                choices = new ArrayList<>();
                return;
            }

            List<DialogueChoice> normalizedChoices = new ArrayList<>(choices.size());
            for (DialogueChoice choice : choices) {
                if (choice == null) continue;
                choice.normalize();
                normalizedChoices.add(choice);
            }
            choices = normalizedChoices;
        }

        public boolean hasChoices() {
            return choices != null && !choices.isEmpty();
        }

        public boolean runsOnServer() {
            return "server".equals(commandSide);
        }

        /** 解析颜色字符串为 ARGB int，失败时返回默认白色 */
        public int parseColor() {
            if (color == null || color.isEmpty()) return 0xFFFFFF;
            try {
                String hex = color.startsWith("#") ? color.substring(1) : color;
                return Integer.parseUnsignedInt(hex, 16) & 0xFFFFFF;
            } catch (NumberFormatException e) {
                return 0xFFFFFF;
            }
        }
    }

    public static class DialogueChoice {
        /** 选项文本 */
        public String text = "";
        /** 选择该项时执行的命令 */
        public String command = "";
        /** 命令执行端：client/server，默认 client */
        public String commandSide = "client";
        /** 选择该项后打开的新对话 ID；留空则不切换到新对话 */
        public String nextDialogue = "";
        /** 选择该项后跳转到当前对话中的行号；-1 表示不跳转 */
        public int nextLine = -1;
        /** 选择该项时在服务端执行的 mcfunction */
        public String function = "";
        /** 选择动作：NONE / OPEN_TRADE / BRIBE_WITNESS / INTERROGATE_WITNESS */
        public String actionType = "NONE";
        public String actionArg = "";
        /** 条件与经济/以物换物配置 */
        public int minCoins = 0;
        public int costCoins = 0;
        public int rewardCoins = 0;
        public List<NpcItemSpec> requiredItems = new ArrayList<>();
        public List<NpcItemSpec> costItems = new ArrayList<>();
        public List<NpcItemSpec> rewardItems = new ArrayList<>();
        public String requiredTeam = ""; // "" | KILLER | CIVILIAN | NEUTRAL
        public String requiredRole = "";
        public String witnessRequirement = ""; // "" | HAS_CLUE | CAN_BRIBE
        public boolean oncePerPlayer = false;
        public boolean hideWhenLocked = false;
        public String failLine = "";
        /** 服务端下发给客户端的当前玩家可用状态（磁盘保存前由 stripClientRuntimeFields 清空） */
        public Boolean clientLocked = null;
        public String clientLockReason = null;

        public DialogueChoice() {}

        public DialogueChoice(String text, String command, String nextDialogue, int nextLine) {
            this.text = text;
            this.command = command;
            this.nextDialogue = nextDialogue;
            this.nextLine = nextLine;
        }

        public DialogueChoice(String text, String command, String commandSide, String nextDialogue, int nextLine) {
            this.text = text;
            this.command = command;
            this.commandSide = commandSide;
            this.nextDialogue = nextDialogue;
            this.nextLine = nextLine;
        }

        public void normalize() {
            if (text == null) text = "";
            if (command == null) command = "";
            if (command.startsWith("server:")) {
                command = command.substring("server:".length()).trim();
                commandSide = "server";
            } else if (command.startsWith("client:")) {
                command = command.substring("client:".length()).trim();
                commandSide = "client";
            }
            if (commandSide == null || commandSide.isEmpty()) {
                commandSide = "client";
            } else {
                commandSide = commandSide.toLowerCase();
                if (!commandSide.equals("client") && !commandSide.equals("server")) {
                    commandSide = "client";
                }
            }
            if (nextDialogue == null) nextDialogue = "";
            if (nextLine < -1) nextLine = -1;
            function = function == null ? "" : function.trim();
            actionType = normalizeActionType(actionType);
            actionArg = actionArg == null ? "" : actionArg.trim();
            if (minCoins < 0) minCoins = 0;
            if (costCoins < 0) costCoins = 0;
            if (rewardCoins < 0) rewardCoins = 0;
            requiredItems = normalizeSpecs(requiredItems);
            costItems = normalizeSpecs(costItems);
            rewardItems = normalizeSpecs(rewardItems);
            requiredTeam = requiredTeam == null ? "" : requiredTeam.trim().toUpperCase(Locale.ROOT);
            requiredRole = requiredRole == null ? "" : requiredRole.trim();
            witnessRequirement = witnessRequirement == null ? "" : witnessRequirement.trim().toUpperCase(Locale.ROOT);
            failLine = failLine == null ? "" : failLine.trim();
        }

        public boolean opensDialogue() {
            return nextDialogue != null && !nextDialogue.isEmpty();
        }

        public boolean runsOnServer() {
            return "server".equals(commandSide);
        }
    }
}
