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

package io.wifi.starrailexpress.client.commandmacro;
import io.wifi.utils.SreI18n;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class CommandMacroStorage {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE_PATH = FabricLoader.getInstance().getConfigDir().resolve("sre_command_macros.json");
    private static final Type LIST_TYPE = new TypeToken<List<MacroScript>>() {}.getType();

    private CommandMacroStorage() {}

    public static List<MacroScript> load() {
        if (!Files.exists(FILE_PATH)) {
            return new ArrayList<>();
        }
        try {
            String json = Files.readString(FILE_PATH);
            List<MacroScript> scripts = GSON.fromJson(json, LIST_TYPE);
            return scripts == null ? new ArrayList<>() : scripts;
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    public static void save(List<MacroScript> scripts) {
        try {
            Files.createDirectories(FILE_PATH.getParent());
            Files.writeString(FILE_PATH, GSON.toJson(scripts, LIST_TYPE));
        } catch (IOException ignored) {
        }
    }

    public static MacroScript createDefaultScript() {
        MacroScript script = new MacroScript();
        script.id = UUID.randomUUID().toString();
        script.name = SreI18n.tr("sre.auto.d81821600d0b");
        script.group = SreI18n.tr("sre.auto.9b4019141476");
        script.commands.add(new MacroCommand("say hello", 1000));
        return script;
    }

    public static class MacroScript {
        public String id;
        public String name;
        public String group;
        public List<MacroCommand> commands = new ArrayList<>();
    }

    public static class MacroCommand {
        public String command;
        public int delayMs;

        public MacroCommand() {}

        public MacroCommand(String command, int delayMs) {
            this.command = command;
            this.delayMs = delayMs;
        }
    }
}
