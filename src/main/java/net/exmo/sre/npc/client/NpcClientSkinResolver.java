package net.exmo.sre.npc.client;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.client.util.ClientSkinCache;
import net.exmo.sre.npc.entity.SreNpcEntity;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.texture.HttpTexture;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.StringUtil;
import net.minecraft.world.level.block.entity.SkullBlockEntity;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 客户端非阻塞 NPC 皮肤解析与 URL 贴图缓存（绝不阻塞渲染线程）。
 */
@Environment(EnvType.CLIENT)
public final class NpcClientSkinResolver {

    public record SkinResult(ResourceLocation texture, boolean slim) {
    }

    private static final Map<String, ResourceLocation> URL_TEXTURES = new ConcurrentHashMap<>();
    private static final Map<String, PlayerSkin> PROFILE_SKINS = new ConcurrentHashMap<>();
    private static final Set<String> PENDING_NAMES = ConcurrentHashMap.newKeySet();

    private NpcClientSkinResolver() {
    }

    public static SkinResult resolve(SreNpcEntity entity) {
        String armStyle = entity.getArmStyle();
        boolean forceSlim = "SLIM".equals(armStyle);
        boolean forceWide = "WIDE".equals(armStyle);
        boolean fallbackSlim = forceSlim || (!forceWide && entity.isResolvedSlim());

        // 1. 优先使用服务端已解析出的皮肤 URL（支持玩家正版皮肤与自定义 URL）
        String url = entity.getResolvedSkinUrl();
        if (url != null && !url.isBlank()) {
            ResourceLocation rl = getOrRegisterHttpTexture(url.trim());
            if (rl != null) {
                return new SkinResult(rl, fallbackSlim);
            }
        }

        // 2. 在线玩家缓存或本地 PlayerInfo
        Optional<UUID> uuidOpt = entity.getResolvedSkinUuid();
        if (uuidOpt.isPresent()) {
            PlayerInfo info = lookupPlayerInfo(uuidOpt.get());
            if (info != null && info.getSkin() != null) {
                PlayerSkin skin = info.getSkin();
                boolean slim = forceSlim || (!forceWide && skin.model() == PlayerSkin.Model.SLIM);
                return new SkinResult(skin.texture(), slim);
            }
        }

        // 3. 按皮肤名异步拉取 GameProfile（不阻塞帧）
        String rawSource = entity.getSkinSource();
        if (rawSource != null && !rawSource.isBlank()) {
            String trimmed = rawSource.trim();
            if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
                ResourceLocation rl = getOrRegisterHttpTexture(trimmed);
                if (rl != null) {
                    return new SkinResult(rl, fallbackSlim);
                }
            } else {
                String clean = trimmed.regionMatches(true, 0, "custom:", 0, 7)
                        ? trimmed.substring(7).trim()
                        : trimmed;
                String key = clean.toLowerCase(Locale.ROOT);
                PlayerSkin cached = PROFILE_SKINS.get(key);
                if (cached != null) {
                    boolean slim = forceSlim || (!forceWide && cached.model() == PlayerSkin.Model.SLIM);
                    return new SkinResult(cached.texture(), slim);
                }
                if (clean.length() <= 16 && StringUtil.isValidPlayerName(clean) && PENDING_NAMES.add(key)) {
                    SkullBlockEntity.fetchGameProfile(clean).thenAccept(opt -> {
                        if (opt.isEmpty()) return;
                        Minecraft.getInstance().execute(() ->
                                Minecraft.getInstance().getSkinManager().getOrLoad(opt.get()).thenAccept(skin -> {
                                    if (skin != null) {
                                        PROFILE_SKINS.put(key, skin);
                                    }
                                }));
                    });
                }
            }
        }

        return new SkinResult(DefaultPlayerSkin.getDefaultTexture(), forceSlim);
    }

    private static PlayerInfo lookupPlayerInfo(UUID uuid) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getConnection() != null) {
            PlayerInfo info = mc.getConnection().getPlayerInfo(uuid);
            if (info != null) return info;
        }
        return ClientSkinCache.getCachedPlayerInfo(uuid);
    }

    private static ResourceLocation getOrRegisterHttpTexture(String url) {
        return URL_TEXTURES.computeIfAbsent(url, u -> {
            String hash = sha1Hex(u);
            ResourceLocation rl = SRE.id("npc_skins/" + hash);
            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> mc.getTextureManager().register(rl,
                    new HttpTexture(null, u, DefaultPlayerSkin.getDefaultTexture(), true, null)));
            return rl;
        });
    }

    private static String sha1Hex(String s) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            byte[] bytes = md.digest(s.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(bytes.length * 2);
            for (byte b : bytes) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            return Integer.toHexString(s.hashCode());
        }
    }
}
