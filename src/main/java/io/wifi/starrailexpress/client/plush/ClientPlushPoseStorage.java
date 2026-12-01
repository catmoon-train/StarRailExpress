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

package io.wifi.starrailexpress.client.plush;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.wifi.starrailexpress.plush.PlushMountSlot;
import io.wifi.starrailexpress.plush.PlushPoseConfig;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * 客户端本地 Fumo 姿势配置持久化（JSON 文件保存在客户端 config 目录）。
 */
@Environment(EnvType.CLIENT)
public final class ClientPlushPoseStorage {
    private static final Logger LOGGER = LoggerFactory.getLogger("SRE-PlushPose");
    private static final String FILE_NAME = "starrailexpress_fumo_pose.json";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static volatile boolean loaded = false;
    private static volatile PlushPoseConfig activePose = PlushPoseConfig.DEFAULT;

    private ClientPlushPoseStorage() {
    }

    public static PlushPoseConfig getActivePose() {
        if (!loaded) {
            reload();
        }
        return activePose;
    }

    public static synchronized void reload() {
        activePose = loadFrom(defaultConfigPath());
        loaded = true;
    }

    public static synchronized void saveActivePose(PlushPoseConfig pose) {
        PlushPoseConfig sanitized = (pose == null ? PlushPoseConfig.DEFAULT : pose).sanitize();
        activePose = sanitized;
        loaded = true;
        saveTo(defaultConfigPath(), sanitized);
    }

    public static Path defaultConfigPath() {
        return FabricLoader.getInstance().getConfigDir().resolve(FILE_NAME);
    }

    public static PlushPoseConfig loadFrom(Path path) {
        if (path == null || !Files.exists(path)) {
            return PlushPoseConfig.DEFAULT;
        }
        try {
            String raw = Files.readString(path, StandardCharsets.UTF_8);
            if (raw.isBlank()) {
                return PlushPoseConfig.DEFAULT;
            }
            JsonElement parsed = JsonParser.parseString(raw);
            if (!parsed.isJsonObject()) {
                return PlushPoseConfig.DEFAULT;
            }
            return fromJson(parsed.getAsJsonObject());
        } catch (Exception e) {
            LOGGER.warn("[PlushPose] 读取客户端 Fumo 姿势配置失败，已回退默认值：{}", path, e);
            return PlushPoseConfig.DEFAULT;
        }
    }

    public static void saveTo(Path path, PlushPoseConfig pose) {
        if (path == null) {
            return;
        }
        PlushPoseConfig sanitized = (pose == null ? PlushPoseConfig.DEFAULT : pose).sanitize();
        try {
            Path parent = path.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            String json = GSON.toJson(toJson(sanitized));
            Path tmp = path.resolveSibling(path.getFileName().toString() + ".tmp");
            Files.writeString(tmp, json, StandardCharsets.UTF_8);
            try {
                Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException atomicUnsupported) {
                Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (Exception e) {
            LOGGER.warn("[PlushPose] 保存客户端 Fumo 姿势配置失败：{}", path, e);
        }
    }

    public static JsonObject toJson(PlushPoseConfig pose) {
        PlushPoseConfig safe = (pose == null ? PlushPoseConfig.DEFAULT : pose).sanitize();
        JsonObject root = new JsonObject();
        root.addProperty("version", 1);
        root.addProperty("slot", safe.slot().id());
        root.addProperty("offsetX", safe.offsetX());
        root.addProperty("offsetY", safe.offsetY());
        root.addProperty("offsetZ", safe.offsetZ());
        root.addProperty("rotX", safe.rotX());
        root.addProperty("rotY", safe.rotY());
        root.addProperty("rotZ", safe.rotZ());
        root.addProperty("scale", safe.scale());
        root.addProperty("headPitch", safe.headPitch());
        root.addProperty("headYaw", safe.headYaw());
        root.addProperty("headRoll", safe.headRoll());
        root.addProperty("leftArmRaise", safe.leftArmRaise());
        root.addProperty("leftArmForward", safe.leftArmForward());
        root.addProperty("rightArmRaise", safe.rightArmRaise());
        root.addProperty("rightArmForward", safe.rightArmForward());
        root.addProperty("leftLegLift", safe.leftLegLift());
        root.addProperty("leftLegSplay", safe.leftLegSplay());
        root.addProperty("rightLegLift", safe.rightLegLift());
        root.addProperty("rightLegSplay", safe.rightLegSplay());
        return root;
    }

    public static PlushPoseConfig fromJson(JsonObject root) {
        if (root == null) {
            return PlushPoseConfig.DEFAULT;
        }
        PlushMountSlot slot = PlushMountSlot.fromId(getString(root, "slot", PlushMountSlot.HAND.id()));
        return new PlushPoseConfig(
                slot,
                getFloat(root, "offsetX", 0.0F),
                getFloat(root, "offsetY", 0.0F),
                getFloat(root, "offsetZ", 0.0F),
                getFloat(root, "rotX", 0.0F),
                getFloat(root, "rotY", 0.0F),
                getFloat(root, "rotZ", 0.0F),
                getFloat(root, "scale", 1.0F),
                getFloat(root, "headPitch", 0.0F),
                getFloat(root, "headYaw", 0.0F),
                getFloat(root, "headRoll", 0.0F),
                getFloat(root, "leftArmRaise", 0.0F),
                getFloat(root, "leftArmForward", 0.0F),
                getFloat(root, "rightArmRaise", 0.0F),
                getFloat(root, "rightArmForward", 0.0F),
                getFloat(root, "leftLegLift", 0.0F),
                getFloat(root, "leftLegSplay", 0.0F),
                getFloat(root, "rightLegLift", 0.0F),
                getFloat(root, "rightLegSplay", 0.0F)).sanitize();
    }

    private static String getString(JsonObject obj, String key, String fallback) {
        JsonElement el = obj.get(key);
        if (el == null || !el.isJsonPrimitive()) {
            return fallback;
        }
        try {
            return el.getAsString();
        } catch (Exception ignored) {
            return fallback;
        }
    }

    private static float getFloat(JsonObject obj, String key, float fallback) {
        JsonElement el = obj.get(key);
        if (el == null || !el.isJsonPrimitive()) {
            return fallback;
        }
        try {
            return el.getAsFloat();
        } catch (Exception ignored) {
            return fallback;
        }
    }
}
