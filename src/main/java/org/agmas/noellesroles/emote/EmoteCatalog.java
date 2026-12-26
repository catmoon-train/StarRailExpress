package org.agmas.noellesroles.emote;

import com.google.gson.JsonParser;
import io.wifi.starrailexpress.cca.SREPlayerSkinsComponent;
import io.wifi.starrailexpress.data.PlayerSkinEconomyManager;
import io.wifi.starrailexpress.util.ItemSkinManager;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.emote.EmoteCooldowns.Kind;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/** 两端只读取模组随包目录。服务端不加载客户端骨架，也不接受客户端提交的贴图或关键帧。 */
public final class EmoteCatalog {
    public static final String TYPE = ItemSkinManager.SkinTypes.EMOTE;
    private static final Map<String, Entry> ENTRIES = new LinkedHashMap<>();
    private static final Set<String> BONES = Set.of("head", "torso", "main_arm", "off_arm", "main_leg", "off_leg", "view");
    /** 动作自身可长于 3 秒冷却；下一动作会从当前姿势平滑打断，关键帧上限不与冷却绑定。 */
    private static final float MAX_KEY_TICK = 73;

    public record Key(float tick, float pitch, float yaw, float roll) {}
    public record Entry(String id, Kind kind, boolean requiresUnlock, ResourceLocation texture,
                        Map<String, List<Key>> tracks) {
        public String nameKey() { return "screen.sre.skins.emote." + id + ".name"; }
    }

    private EmoteCatalog() {}

    public static Entry get(String id) { return ENTRIES.get(id); }
    public static Collection<Entry> all() { return Collections.unmodifiableCollection(ENTRIES.values()); }

    public static boolean owned(Player player, String id) {
        var entry = get(id);
        return entry != null && (!entry.requiresUnlock()
                || SREPlayerSkinsComponent.KEY.get(player).isSkinUnlockedForItemType(TYPE, id)
                || PlayerSkinEconomyManager.isSkinUnlockedForItemType(player, TYPE, id));
    }

    static void register() {
        var loader = FabricLoader.getInstance();
        add(loader.getModContainer("starrailexpress").orElseThrow().findPath("assets/noellesroles/emotes.json").orElseThrow(), "noellesroles", false);
        loader.getModContainer("starrail-express-item-skin-mod").flatMap(mod -> mod.findPath("assets/sre_emotes/emotes.json"))
                .ifPresent(path -> add(path, "sre_emotes", true));
        for (Entry entry : all()) {
            var quality = entry.requiresUnlock() ? ItemSkinManager.QualityColor.RARE : ItemSkinManager.QualityColor.COMMON;
            ItemSkinManager.registerACustomSkin(TYPE, entry.id(), quality.getColor());
        }
    }

    private static void add(Path path, String namespace, boolean defaultLocked) {
        try (var reader = Files.newBufferedReader(path)) {
            read(reader, namespace, defaultLocked).forEach((id, entry) -> {
                if (ENTRIES.putIfAbsent(id, entry) != null) throw new IllegalArgumentException("表情重复：" + id);
            });
        } catch (IOException e) {
            throw new IllegalStateException("无法读取表情目录：" + path, e);
        }
    }

    static Map<String, Entry> read(Reader reader, String namespace) {
        return read(reader, namespace, false);
    }

    static Map<String, Entry> read(Reader reader, String namespace, boolean defaultLocked) {
        var entries = new LinkedHashMap<String, Entry>();
        for (var element : JsonParser.parseReader(reader).getAsJsonArray()) {
            var data = element.getAsJsonObject();
            String id = data.get("id").getAsString();
            if (!EmoteWheel.ID.matcher(id).matches() || entries.containsKey(id) || id.equals("default") || id.equals("random"))
                throw new IllegalArgumentException("无效或重复表情：" + id);
            boolean locked = data.has("requires_unlock") ? data.get("requires_unlock").getAsBoolean() : defaultLocked;
            var tracks = new LinkedHashMap<String, List<Key>>();
            if (data.has("pose")) {
                for (var track : data.getAsJsonObject("pose").entrySet()) {
                    String bone = track.getKey();
                    if (!BONES.contains(bone)) throw new IllegalArgumentException("未知骨骼：" + bone);
                    var keys = new ArrayList<Key>();
                    float previous = 0;
                    for (var row : track.getValue().getAsJsonArray()) {
                        var v = row.getAsJsonArray();
                        if (v.size() != 4) throw new IllegalArgumentException("需要 [刻,俯仰,偏航,侧倾]：" + id);
                        var key = new Key(v.get(0).getAsFloat(), v.get(1).getAsFloat(), v.get(2).getAsFloat(), v.get(3).getAsFloat());
                        if (!(key.tick() > previous && key.tick() <= MAX_KEY_TICK)
                                || !Float.isFinite(key.pitch()) || !Float.isFinite(key.yaw()) || !Float.isFinite(key.roll()))
                            throw new IllegalArgumentException("无效动作关键帧：" + id);
                        keys.add(key);
                        previous = key.tick();
                    }
                    if (keys.isEmpty()) throw new IllegalArgumentException("空轨道：" + id);
                    tracks.put(bone, List.copyOf(keys));
                }
                if (tracks.isEmpty()) throw new IllegalArgumentException("空动作：" + id);
            }
            boolean sticker = tracks.isEmpty();
            var texture = sticker ? ResourceLocation.fromNamespaceAndPath(namespace, "textures/emote/" + id + ".png") : null;
            entries.put(id, new Entry(id, sticker ? Kind.STICKER : Kind.ACTION, locked, texture, Map.copyOf(tracks)));
        }
        return entries;
    }
}
