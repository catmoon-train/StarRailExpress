package net.exmo.sre.npc.client;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.client.util.NamedPlayerSkins;
import net.exmo.sre.npc.entity.SreNpcEntity;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.HttpTexture;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;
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

    private NpcClientSkinResolver() {
    }

    public static SkinResult resolve(SreNpcEntity entity) {
        String armStyle = entity.getArmStyle();
        boolean forceSlim = "SLIM".equals(armStyle);
        boolean forceWide = "WIDE".equals(armStyle);
        boolean fallbackSlim = forceSlim || (!forceWide && entity.isResolvedSlim());

        String source = entity.getSkinSource().trim();
        if (source.regionMatches(true, 0, "custom:", 0, 7)) source = source.substring(7).trim();
        if (source.startsWith("http://") || source.startsWith("https://")) {
            return new SkinResult(getOrRegisterHttpTexture(source), fallbackSlim);
        }

        // 实体与编辑器按同一个输入查询；服务端追加的 URL 不能盖住已经加载好的正版皮肤。
        UUID id = entity.getResolvedSkinUuid().orElse(null);
        if (id == null && source.length() == 36) {
            try {
                id = UUID.fromString(source);
            } catch (IllegalArgumentException ignored) {
                // 编辑中的无效输入暂用默认皮肤。
            }
        }
        PlayerSkin skin = NamedPlayerSkins.find(source, id);
        if (skin != null) {
            return new SkinResult(skin.texture(), forceSlim || (!forceWide && skin.model() == PlayerSkin.Model.SLIM));
        }
        String url = entity.getResolvedSkinUrl();
        return new SkinResult(url.isBlank() ? DefaultPlayerSkin.getDefaultTexture() : getOrRegisterHttpTexture(url.trim()),
                fallbackSlim);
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
