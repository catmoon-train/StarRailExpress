package io.wifi.starrailexpress.client.util;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.util.StringUtil;
import net.minecraft.world.level.block.entity.SkullBlockEntity;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/** 假人和 NPC 预览、实体共用的客户端查询。只在渲染线程读取已完成结果，绝不等待贴图上传。 */
public final class NamedPlayerSkins {
    private record Request(CompletableFuture<PlayerSkin> result, long started) {}

    private static final LinkedHashMap<String, Request> REQUESTS = new LinkedHashMap<>(32, 0.75F, true);

    private NamedPlayerSkins() {}

    public static PlayerSkin find(String name, UUID id) {
        Minecraft mc = Minecraft.getInstance();
        var connection = mc.getConnection();
        PlayerInfo info = connection == null || id == null ? null : connection.getPlayerInfo(id);
        if (info == null && id != null) info = ClientSkinCache.getCachedPlayerInfo(id);
        if (info == null && connection != null && name != null && !name.isBlank()) info = connection.getPlayerInfo(name);
        if (info != null) {
            PlayerSkin live = info.getSkin();
            if (usable(live)) return live;
        }
        if (name == null || name.isBlank()) return null;
        String key = name.toLowerCase(Locale.ROOT);
        long now = System.nanoTime();
        Request request = REQUESTS.get(key);
        if (request != null) {
            PlayerSkin skin = request.result().getNow(null);
            if (now - request.started() < TimeUnit.SECONDS.toNanos(skin == null ? 30 : 600)) return skin;
        }
        var profile = name.length() <= 16 && StringUtil.isValidPlayerName(name)
                ? SkullBlockEntity.fetchGameProfile(name)
                : id != null ? SkullBlockEntity.fetchGameProfile(id) : null;
        if (profile == null) return null;
        var result = profile.thenComposeAsync(found -> found.isEmpty()
                ? CompletableFuture.<PlayerSkin>completedFuture(null)
                : mc.getSkinManager().getOrLoad(found.get()), mc)
                .handle((skin, error) -> usable(skin) ? skin : null);
        REQUESTS.put(key, new Request(result, now));
        if (REQUESTS.size() > 256) REQUESTS.pollFirstEntry();
        return result.getNow(null);
    }

    private static boolean usable(PlayerSkin skin) {
        return skin != null && !skin.texture().equals(DefaultPlayerSkin.getDefaultTexture())
                && !skin.texture().getPath().startsWith("textures/entity/player/");
    }
}
