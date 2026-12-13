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
import io.wifi.utils.SreI18n;

import com.google.gson.JsonSyntaxException;
import io.wifi.starrailexpress.SRE;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Collections;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 服务端聊天对话管理器。
 * <p>
 * 从 {@code <world>/chat_dialogues/} 目录加载所有 {@code .json} 文件，
 * 每个文件解析为一个 {@link ChatDialogueData}。
 */
public class ChatDialogueManager {

    private static final LevelResource DIALOGUE_DIR = LevelResource.ROOT;
    private final Map<String, ChatDialogueData> dialogues = new ConcurrentHashMap<>();
    private Path dialogueDir;

    private static ChatDialogueManager instance;

    public static ChatDialogueManager getInstance(MinecraftServer server) {
        if (instance == null) {
            instance = new ChatDialogueManager();
            instance.load(server);
        }
        return instance;
    }

    public static void reset() {
        instance = null;
    }

    /**
     * 重新加载所有对话配置。
     */
    public void load(MinecraftServer server) {
        dialogues.clear();
        dialogueDir = server.getWorldPath(DIALOGUE_DIR).resolve(Paths.get("chat_dialogues"));

        if (!Files.isDirectory(dialogueDir)) {
            try {
                Files.createDirectories(dialogueDir);
                SRE.LOGGER.info("[SRE-Chat] Created chat_dialogues directory: {}", dialogueDir);
                // 首次创建时写入示例文件
                writeExampleFile();
            } catch (IOException e) {
                SRE.LOGGER.error("[SRE-Chat] Failed to create chat_dialogues directory", e);
                return;
            }
        }

        try (DirectoryStream<Path> stream = Files.newDirectoryStream(dialogueDir, "*.json")) {
            for (Path file : stream) {
                loadFile(file);
            }
        } catch (IOException e) {
            SRE.LOGGER.error("[SRE-Chat] Failed to list chat_dialogues directory", e);
        }

        validateBranchTargets();

        SRE.LOGGER.info("[SRE-Chat] Loaded {} dialogue(s)", dialogues.size());
    }

    private void loadFile(Path file) {
        try {
            String json = Files.readString(file, StandardCharsets.UTF_8);
            ChatDialogueData data = ChatDialogueData.GSON.fromJson(json, ChatDialogueData.class);
            if (data == null) {
                SRE.LOGGER.warn("[SRE-Chat] Skipping {} — empty or invalid JSON root", file.getFileName());
                return;
            }
            data.normalize();
            if (data.id == null || data.id.isEmpty()) {
                SRE.LOGGER.warn("[SRE-Chat] Skipping {} — missing 'id' field", file.getFileName());
                return;
            }
            dialogues.put(data.id, data);
        } catch (IOException e) {
            SRE.LOGGER.error("[SRE-Chat] Failed to read {}", file.getFileName(), e);
        } catch (JsonSyntaxException e) {
            SRE.LOGGER.error("[SRE-Chat] JSON syntax error in {}", file.getFileName(), e);
        }
    }

    /**
     * 写入示例对话文件。
     */
    private void writeExampleFile() {
        ChatDialogueData example = new ChatDialogueData();
        example.id = "example_welcome";
        example.title = SreI18n.tr("sre.auto.46a1052a3250");
        example.lines.add(new ChatDialogueData.DialogueLine(
                SreI18n.tr("sre.auto.49e512e2ec99"), SreI18n.tr("sre.auto.86da786a2e7e"), "#FFD700", ""));
        example.lines.add(new ChatDialogueData.DialogueLine(
                SreI18n.tr("sre.auto.49e512e2ec99"), SreI18n.tr("sre.auto.d0fd8c89eb20"), "#FFD700", "",
                java.util.List.of(
                        new ChatDialogueData.DialogueChoice(SreI18n.tr("sre.auto.efd6510c63cd"), "", "example_train_intro", -1),
                        new ChatDialogueData.DialogueChoice(SreI18n.tr("sre.auto.c9cd18577761"), SreI18n.tr("sre.auto.f44fc2c78398"), "", -1))));

        ChatDialogueData branch = new ChatDialogueData();
        branch.id = "example_train_intro";
        branch.title = SreI18n.tr("sre.auto.4286c1af2fe0");
        branch.lines.add(new ChatDialogueData.DialogueLine(
                SreI18n.tr("sre.auto.49e512e2ec99"), SreI18n.tr("sre.auto.fb61b8ab92f6"), "#FFD700", ""));
        branch.lines.add(new ChatDialogueData.DialogueLine(
                SreI18n.tr("sre.auto.8a8b895fcc50"), SreI18n.tr("sre.auto.0b8e2fc1ac63"), "#88AACC", ""));

        example.normalize();
        branch.normalize();

        try {
            writeExampleDialogue(dialogueDir.resolve("example_welcome.json"), example);
            writeExampleDialogue(dialogueDir.resolve("example_train_intro.json"), branch);
        } catch (IOException e) {
            SRE.LOGGER.error("[SRE-Chat] Failed to write example", e);
        }
    }

    private void writeExampleDialogue(Path file, ChatDialogueData data) throws IOException {
        Files.writeString(file, ChatDialogueData.GSON.toJson(data), StandardCharsets.UTF_8);
        SRE.LOGGER.info("[SRE-Chat] Written example dialogue: {}", file);
    }

    private void validateBranchTargets() {
        for (ChatDialogueData dialogue : dialogues.values()) {
            for (int lineIndex = 0; lineIndex < dialogue.lines.size(); lineIndex++) {
                ChatDialogueData.DialogueLine line = dialogue.lines.get(lineIndex);
                if (!line.hasChoices())
                    continue;

                for (int choiceIndex = 0; choiceIndex < line.choices.size(); choiceIndex++) {
                    ChatDialogueData.DialogueChoice choice = line.choices.get(choiceIndex);
                    if (choice.opensDialogue() && !dialogues.containsKey(choice.nextDialogue)) {
                        SRE.LOGGER.warn(
                                "[SRE-Chat] Dialogue '{}' line {} choice {} points to missing dialogue '{}'",
                                dialogue.id, lineIndex, choiceIndex, choice.nextDialogue);
                    }
                }
            }
        }
    }

    public ChatDialogueData get(String id) {
        return dialogues.get(sanitizeId(id));
    }

    public Map<String, ChatDialogueData> getAll() {
        return Collections.unmodifiableMap(dialogues);
    }

    public Path getDialogueDir() {
        return dialogueDir;
    }

    public static String sanitizeId(String raw) {
        if (raw == null) return "";
        String cleaned = raw.trim().toLowerCase(java.util.Locale.ROOT)
                .replaceAll("[^a-z0-9_\\-]", "_")
                .replaceAll("_+", "_");
        while (cleaned.startsWith("_") || cleaned.startsWith("-")) {
            cleaned = cleaned.substring(1);
        }
        return cleaned;
    }

    public boolean saveDialogue(MinecraftServer server, ChatDialogueData data) {
        if (server == null || data == null) return false;
        if (dialogueDir == null) {
            dialogueDir = server.getWorldPath(DIALOGUE_DIR).resolve(Paths.get("chat_dialogues"));
        }
        data.id = sanitizeId(data.id);
        if (data.id.isEmpty()) return false;
        data.normalize();
        data.stripClientRuntimeFields();
        try {
            Files.createDirectories(dialogueDir);
            Path file = dialogueDir.resolve(data.id + ".json");
            Files.writeString(file, ChatDialogueData.GSON.toJson(data), StandardCharsets.UTF_8);
            dialogues.put(data.id, data);
            validateBranchTargets();
            return true;
        } catch (IOException e) {
            SRE.LOGGER.error("[SRE-Chat] Failed to save dialogue '{}'", data.id, e);
            return false;
        }
    }

    public boolean deleteDialogue(MinecraftServer server, String rawId) {
        if (server == null) return false;
        String id = sanitizeId(rawId);
        if (id.isEmpty()) return false;
        if (dialogueDir == null) {
            dialogueDir = server.getWorldPath(DIALOGUE_DIR).resolve(Paths.get("chat_dialogues"));
        }
        dialogues.remove(id);
        Path file = dialogueDir.resolve(id + ".json");
        try {
            return Files.deleteIfExists(file);
        } catch (IOException e) {
            SRE.LOGGER.error("[SRE-Chat] Failed to delete dialogue '{}'", id, e);
            return false;
        }
    }
}
