package org.agmas.noellesroles.game.modes.breach.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceProvider;
import net.minecraft.sounds.SoundEvents;

import java.io.IOException;
import java.util.function.Predicate;

/** 只借用 Presence Footsteps 的材质库和单声道事件。计步、听距和播放时机仍由爆破控制。 */
record BreachFootstepSounds(JsonObject blocks, JsonObject primitives, JsonObject contents, String root) {
    private static WeighedSoundEvents generation;
    private static BreachFootstepSounds library;

    static ResourceLocation resolve(Minecraft mc, String block, String step, boolean land, ResourceLocation fallback) {
        if (!FabricLoader.getInstance().isModLoaded("presencefootsteps")) return fallback;
        var manager = mc.getSoundManager();
        // 声音重载会替换事件对象；不要在每次脚步时打开 JSON，也不要跨重载保留旧映射。
        var current = manager.getSoundEvent(SoundEvents.STONE_STEP.getLocation());
        if (generation != current) {
            generation = current;
            library = load(mc.getResourceManager());
        }
        if (library == null) return fallback;
        return library.select(block, step, land, fallback, id -> {
            var event = manager.getSoundEvent(id);
            return event != null && event.getWeight() > 0;
        });
    }

    private static BreachFootstepSounds load(ResourceProvider resources) {
        try {
            var acoustics = read(resources, "acoustics");
            if (!(acoustics.get("contents") instanceof JsonObject contents)) return null;
            return new BreachFootstepSounds(read(resources, "blockmap"), read(resources, "primitivemap"),
                    contents, text(acoustics.get("soundroot")));
        } catch (IOException | JsonParseException | IllegalStateException e) {
            return null; // 缺失或不兼容的资源包不影响原版材质回退。
        }
    }

    private static JsonObject read(ResourceProvider resources, String name) throws IOException {
        var id = ResourceLocation.fromNamespaceAndPath("presencefootsteps", "config/" + name + ".json");
        try (var reader = resources.openAsReader(id)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    ResourceLocation select(String block, String step, boolean land, ResourceLocation fallback,
                            Predicate<ResourceLocation> available) {
        var sound = material(text(blocks.get(block)), land, available);
        if (sound == null) sound = material(text(primitives.get(step)), land, available);
        return sound != null ? sound : fallback;
    }

    private ResourceLocation material(String keys, boolean land, Predicate<ResourceLocation> available) {
        for (var key : keys.split(",")) {
            if (!(contents.get(key.trim()) instanceof JsonObject events)) continue;
            var id = land ? attack(events.get("land"), available) : null;
            if (id == null) id = attack(events.get("run"), available);
            if (id == null) id = attack(events.get("walk"), available);
            if (id != null) return id;
        }
        return null;
    }

    // PF 可同时叠加多层或延迟补音。只选第一个可用的即时起音，由原版声音管理器随机选样一次。
    private ResourceLocation attack(JsonElement value, Predicate<ResourceLocation> available) {
        if (value instanceof JsonArray layers) {
            for (var layer : layers) {
                var id = attack(layer, available);
                if (id != null) return id;
            }
            return null;
        }
        if (value instanceof JsonObject entry) {
            if (entry.has("delay") || "delayed".equals(text(entry.get("type")))) return null;
            value = entry.get("name");
        }
        var name = text(value);
        if (name.isEmpty() || name.startsWith("@")) return null;
        var id = ResourceLocation.tryBuild("presencefootstepsmono", root + name);
        return id != null && available.test(id) ? id : null;
    }

    private static String text(JsonElement value) {
        return value instanceof JsonPrimitive p && p.isString() ? p.getAsString() : "";
    }
}
