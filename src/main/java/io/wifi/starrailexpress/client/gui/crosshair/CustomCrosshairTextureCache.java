package io.wifi.starrailexpress.client.gui.crosshair;

import com.mojang.blaze3d.platform.NativeImage;
import io.wifi.starrailexpress.SRE;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

import java.util.Objects;

/**
 * 自由手绘准星 GPU DynamicTexture 缓存：仅在像素或描边开关变化时重传纹理，平时零解码/零上传。
 */
@Environment(EnvType.CLIENT)
public final class CustomCrosshairTextureCache {
    public record TextureView(ResourceLocation textureId, int size) {
    }

    private static final ResourceLocation TEXTURE_ID = SRE.id("dynamic/custom_crosshair");
    private static final int AUTO_OUTLINE_ARGB = 0x7A080A10;

    private static boolean stoppingHooked;
    private static DynamicTexture texture;
    private static int cachedSize;
    private static String cachedEncoded = "";
    private static int cachedLiveRevision = -1;
    private static boolean cachedAutoOutline;
    private static boolean cachedIsLive;

    private CustomCrosshairTextureCache() {
    }

    public static TextureView bindProfile(CrosshairConfigData.CrosshairCanvasProfile profile, boolean autoOutline) {
        ensureLifecycleHook();
        int size = CrosshairPixelCanvas.normalizeSize(profile != null ? profile.size : 21);
        String encoded = profile != null && profile.encodedPixels != null ? profile.encodedPixels : "";
        if (texture == null || cachedIsLive || cachedSize != size || cachedAutoOutline != autoOutline
                || !Objects.equals(cachedEncoded, encoded)) {
            int[] pixels = CrosshairShareCodec.decodePixels(encoded, size);
            uploadPixels(size, pixels, autoOutline);
            cachedIsLive = false;
            cachedEncoded = encoded;
            cachedLiveRevision = -1;
        }
        return new TextureView(TEXTURE_ID, cachedSize);
    }

    public static TextureView bindLiveCanvas(CrosshairPixelCanvas canvas, boolean autoOutline) {
        ensureLifecycleHook();
        int size = canvas.getSize();
        int rev = canvas.getRevision();
        if (texture == null || !cachedIsLive || cachedSize != size || cachedAutoOutline != autoOutline
                || cachedLiveRevision != rev) {
            uploadPixels(size, canvas.rawPixels(), autoOutline);
            cachedIsLive = true;
            cachedLiveRevision = rev;
            cachedEncoded = "";
        }
        return new TextureView(TEXTURE_ID, cachedSize);
    }

    private static void uploadPixels(int size, int[] sourcePixels, boolean autoOutline) {
        int[] finalPixels = autoOutline
                ? CrosshairPixelCanvas.bakeOutline(sourcePixels, size, AUTO_OUTLINE_ARGB)
                : sourcePixels;

        if (texture == null || cachedSize != size) {
            if (texture != null) {
                texture.close();
            }
            texture = new DynamicTexture(size, size, true);
            texture.setFilter(false, false);
            Minecraft.getInstance().getTextureManager().register(TEXTURE_ID, texture);
        }

        NativeImage img = texture.getPixels();
        if (img != null) {
            for (int y = 0; y < size; y++) {
                for (int x = 0; x < size; x++) {
                    int idx = y * size + x;
                    int argb = idx < finalPixels.length ? finalPixels[idx] : 0;
                    img.setPixelRGBA(x, y, CrosshairPixelCanvas.argbToAbgr(argb));
                }
            }
            texture.upload();
        }

        cachedSize = size;
        cachedAutoOutline = autoOutline;
    }

    private static void ensureLifecycleHook() {
        if (stoppingHooked) {
            return;
        }
        stoppingHooked = true;
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> close());
    }

    public static void close() {
        if (texture != null) {
            texture.close();
            texture = null;
        }
        cachedSize = 0;
        cachedEncoded = "";
        cachedLiveRevision = -1;
        cachedIsLive = false;
    }
}
