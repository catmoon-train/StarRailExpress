package io.wifi.starrailexpress.util.drawing;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.content.item.SkinableItem;
import io.wifi.starrailexpress.util.ItemSkinManager;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import org.jetbrains.annotations.Nullable;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * 程序化默认贴图模版提取器。
 * 仅从模组内置路径与原版内置包读取资源，避免被客户端外部材质包覆盖；
 * 若目标物品支持皮肤，固定提取默认皮肤（getDefaultSkin()）而非玩家已装备皮肤。
 */
public final class DrawingBoardTemplateExtractor {

    @FunctionalInterface
    public interface AssetStreamProvider {
        @Nullable
        InputStream open(String namespace, String relativePath) throws IOException;
    }

    private static final List<String> SKIN_MODEL_NAMESPACES = List.of(SRE.MOD_ID, "itemskins");
    private static volatile @Nullable AssetStreamProvider vanillaFallbackProvider;

    private DrawingBoardTemplateExtractor() {
    }

    public static void setVanillaFallbackProvider(@Nullable AssetStreamProvider provider) {
        vanillaFallbackProvider = provider;
    }

    public static List<byte[][]> extractTemplates(ResourceLocation itemId, @Nullable Item item) {
        return extractTemplates(itemId, item, defaultBuiltInProvider());
    }

    public static List<byte[][]> extractTemplates(ResourceLocation itemId, @Nullable Item item,
            AssetStreamProvider provider) {
        if (itemId == null || provider == null) {
            return List.of();
        }
        ResolvedModel resolved = resolveDefaultModel(itemId, item, provider);
        if (resolved != null && resolved.elements != null && !resolved.elements.isEmpty()) {
            List<byte[][]> views = rasterize3dViews(resolved, provider);
            if (!views.isEmpty()) {
                return views;
            }
        }
        BufferedImage composed = compose2dLayers(itemId, resolved, provider);
        if (composed == null) {
            return List.of();
        }
        byte[][] quantized = downsampleTo16x16(composed);
        if (countForeground(quantized) == 0) {
            return List.of();
        }
        return List.<byte[][]>of(quantized);
    }

    private static @Nullable ResolvedModel resolveDefaultModel(ResourceLocation itemId, @Nullable Item item,
            AssetStreamProvider provider) {
        String skinType = item != null ? ItemSkinManager.getItemSkinType(item) : null;
        String defaultSkin = "default";
        if (item instanceof SkinableItem skinable) {
            String declared = skinable.getDefaultSkin();
            if (declared != null && !declared.isBlank()) {
                defaultSkin = declared;
            }
        }

        // 仅当默认皮肤不是 "default" 时优先解析指定默认皮肤模型，否则固定走物品自身基准模型
        if (skinType != null && !"default".equalsIgnoreCase(defaultSkin)) {
            String basePath = itemId.getPath();
            for (String ns : SKIN_MODEL_NAMESPACES) {
                ResourceLocation skinModelId = ResourceLocation.fromNamespaceAndPath(
                        ns, "item/skins/" + basePath + "/" + defaultSkin);
                ResolvedModel skinModel = loadModelChain(skinModelId, provider);
                if (skinModel != null && (!skinModel.textures.isEmpty() || skinModel.elements != null)) {
                    return skinModel;
                }
            }
        }

        for (String candidateNs : candidateNamespaces(itemId.getNamespace())) {
            ResourceLocation modelId = ResourceLocation.fromNamespaceAndPath(candidateNs, "item/" + itemId.getPath());
            ResolvedModel model = loadModelChain(modelId, provider);
            if (model != null) {
                return model;
            }
        }
        return null;
    }

    private static List<String> candidateNamespaces(String ns) {
        Set<String> list = new LinkedHashSet<>();
        list.add(ns);
        if ("trainmurdermystery".equals(ns) || "wathe".equals(ns)) {
            list.add("starrailexpress");
            list.add("wathe");
            list.add("noellesroles");
        }
        return new ArrayList<>(list);
    }

    private static final class ResolvedModel {
        final Map<String, String> textures = new LinkedHashMap<>();
        @Nullable
        JsonArray elements;
        double @Nullable [] guiRotation;
    }

    private static @Nullable ResolvedModel loadModelChain(ResourceLocation startModelId, AssetStreamProvider provider) {
        List<JsonObject> chain = new ArrayList<>();
        ResourceLocation current = startModelId;
        for (int depth = 0; depth < 8 && current != null; depth++) {
            JsonObject obj = readModelJson(current, provider);
            if (obj == null) {
                if (depth == 0) {
                    return null;
                }
                break;
            }
            chain.add(obj);
            if (!obj.has("parent") || !obj.get("parent").isJsonPrimitive()) {
                break;
            }
            String parentStr = obj.get("parent").getAsString();
            if (parentStr.startsWith("builtin/") || parentStr.startsWith("minecraft:builtin/")) {
                break;
            }
            current = parseModelRef(parentStr);
        }
        if (chain.isEmpty()) {
            return null;
        }

        ResolvedModel resolved = new ResolvedModel();
        // 从根父模型到子模型合并，子级 textures / elements / guiRotation 覆盖父级
        for (int i = chain.size() - 1; i >= 0; i--) {
            JsonObject obj = chain.get(i);
            if (obj.has("textures") && obj.get("textures").isJsonObject()) {
                JsonObject texObj = obj.getAsJsonObject("textures");
                for (Map.Entry<String, JsonElement> e : texObj.entrySet()) {
                    if (e.getValue().isJsonPrimitive()) {
                        resolved.textures.put(e.getKey(), e.getValue().getAsString());
                    }
                }
            }
            if (obj.has("elements") && obj.get("elements").isJsonArray()) {
                resolved.elements = obj.getAsJsonArray("elements");
            }
            if (obj.has("display") && obj.get("display").isJsonObject()) {
                JsonObject display = obj.getAsJsonObject("display");
                if (display.has("gui") && display.get("gui").isJsonObject()) {
                    JsonObject gui = display.getAsJsonObject("gui");
                    if (gui.has("rotation") && gui.get("rotation").isJsonArray()) {
                        JsonArray arr = gui.getAsJsonArray("rotation");
                        if (arr.size() >= 3) {
                            resolved.guiRotation = new double[] {
                                    arr.get(0).getAsDouble(),
                                    arr.get(1).getAsDouble(),
                                    arr.get(2).getAsDouble()
                            };
                        }
                    }
                }
            }
        }
        return resolved;
    }

    private static @Nullable JsonObject readModelJson(ResourceLocation modelId, AssetStreamProvider provider) {
        String path = modelId.getPath();
        if (!path.startsWith("models/")) {
            path = "models/" + path;
        }
        if (!path.endsWith(".json")) {
            path = path + ".json";
        }
        try (InputStream in = provider.open(modelId.getNamespace(), path)) {
            if (in == null) {
                return null;
            }
            try (InputStreamReader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                JsonElement el = JsonParser.parseReader(reader);
                return el != null && el.isJsonObject() ? el.getAsJsonObject() : null;
            }
        } catch (Exception ignored) {
            return null;
        }
    }

    private static @Nullable ResourceLocation parseModelRef(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String normalized = raw.contains(":") ? raw : "minecraft:" + raw;
        return ResourceLocation.tryParse(normalized);
    }

    private static @Nullable String resolveTextureVar(Map<String, String> textures, String value) {
        String cur = value;
        for (int i = 0; i < 8 && cur != null; i++) {
            if (!cur.startsWith("#")) {
                return cur;
            }
            cur = textures.get(cur.substring(1));
        }
        return cur != null && !cur.startsWith("#") ? cur : null;
    }

    private static @Nullable BufferedImage compose2dLayers(ResourceLocation itemId, @Nullable ResolvedModel resolved,
            AssetStreamProvider provider) {
        List<ResourceLocation> layerIds = new ArrayList<>();
        if (resolved != null) {
            for (String key : List.of("layer0", "layer1", "layer2", "layer3")) {
                if (resolved.textures.containsKey(key)) {
                    String texRef = resolveTextureVar(resolved.textures, resolved.textures.get(key));
                    ResourceLocation loc = parseTextureRef(texRef);
                    if (loc != null) {
                        layerIds.add(loc);
                    }
                }
            }
            if (layerIds.isEmpty()) {
                for (String key : List.of("texture", "particle")) {
                    if (resolved.textures.containsKey(key)) {
                        String texRef = resolveTextureVar(resolved.textures, resolved.textures.get(key));
                        ResourceLocation loc = parseTextureRef(texRef);
                        if (loc != null) {
                            layerIds.add(loc);
                            break;
                        }
                    }
                }
            }
            if (layerIds.isEmpty()) {
                for (String val : resolved.textures.values()) {
                    String texRef = resolveTextureVar(resolved.textures, val);
                    ResourceLocation loc = parseTextureRef(texRef);
                    if (loc != null) {
                        layerIds.add(loc);
                        break;
                    }
                }
            }
        }

        if (layerIds.isEmpty()) {
            for (String ns : candidateNamespaces(itemId.getNamespace())) {
                ResourceLocation fallback = ResourceLocation.fromNamespaceAndPath(ns, "item/" + itemId.getPath());
                BufferedImage img = loadFirstFramePng(fallback, provider);
                if (img != null) {
                    return img;
                }
            }
            return null;
        }

        BufferedImage canvas = null;
        for (ResourceLocation layerId : layerIds) {
            BufferedImage img = loadFirstFramePng(layerId, provider);
            if (img == null) {
                continue;
            }
            if (canvas == null) {
                canvas = new BufferedImage(img.getWidth(), img.getHeight(), BufferedImage.TYPE_INT_ARGB);
            }
            int cw = canvas.getWidth();
            int ch = canvas.getHeight();
            int iw = img.getWidth();
            int ih = img.getHeight();
            for (int y = 0; y < ch; y++) {
                int sy = (int) ((long) y * ih / ch);
                for (int x = 0; x < cw; x++) {
                    int sx = (int) ((long) x * iw / cw);
                    int src = img.getRGB(sx, sy);
                    int dst = canvas.getRGB(x, y);
                    canvas.setRGB(x, y, blendSourceOver(dst, src));
                }
            }
        }
        return canvas;
    }

    private static int blendSourceOver(int dst, int src) {
        int sa = (src >>> 24) & 0xFF;
        if (sa == 0) {
            return dst;
        }
        if (sa == 255) {
            return src;
        }
        int da = (dst >>> 24) & 0xFF;
        if (da == 0) {
            return src;
        }
        double alphaS = sa / 255.0;
        double alphaD = da / 255.0;
        double outA = alphaS + alphaD * (1.0 - alphaS);
        if (outA <= 1e-6) {
            return 0;
        }
        int sr = (src >>> 16) & 0xFF;
        int sg = (src >>> 8) & 0xFF;
        int sb = src & 0xFF;
        int dr = (dst >>> 16) & 0xFF;
        int dg = (dst >>> 8) & 0xFF;
        int db = dst & 0xFF;
        int or = (int) Math.round((sr * alphaS + dr * alphaD * (1.0 - alphaS)) / outA);
        int og = (int) Math.round((sg * alphaS + dg * alphaD * (1.0 - alphaS)) / outA);
        int ob = (int) Math.round((sb * alphaS + db * alphaD * (1.0 - alphaS)) / outA);
        int oa = (int) Math.round(outA * 255.0);
        return (clamp8(oa) << 24) | (clamp8(or) << 16) | (clamp8(og) << 8) | clamp8(ob);
    }

    private static @Nullable ResourceLocation parseTextureRef(@Nullable String ref) {
        if (ref == null || ref.isBlank()) {
            return null;
        }
        String normalized = ref.contains(":") ? ref : "minecraft:" + ref;
        return ResourceLocation.tryParse(normalized);
    }

    private static @Nullable BufferedImage loadFirstFramePng(ResourceLocation texId, AssetStreamProvider provider) {
        String path = texId.getPath();
        if (!path.startsWith("textures/")) {
            path = "textures/" + path;
        }
        if (!path.endsWith(".png")) {
            path = path + ".png";
        }
        try (InputStream in = provider.open(texId.getNamespace(), path)) {
            if (in == null) {
                return null;
            }
            BufferedImage img = ImageIO.read(in);
            if (img == null) {
                return null;
            }
            // 动态条带贴图仅取首帧方形区域
            if (img.getHeight() > img.getWidth() && img.getWidth() > 0 && img.getHeight() % img.getWidth() == 0) {
                return img.getSubimage(0, 0, img.getWidth(), img.getWidth());
            }
            return img;
        } catch (Exception ignored) {
            return null;
        }
    }

    /**
     * 保边超采样到 16x16：16x16 直接逐像素量化；更高分辨率时优先提取主体前景代表色，防止细轮廓被背景吞没。
     */
    public static byte[][] downsampleTo16x16(BufferedImage img) {
        byte[][] out = DrawingBoardPalette.createEmptyCanvas();
        int w = img.getWidth();
        int h = img.getHeight();
        if (w <= 0 || h <= 0) {
            return out;
        }
        if (w == 16 && h == 16) {
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    out[y][x] = (byte) DrawingBoardPalette.quantizeArgb(img.getRGB(x, y));
                }
            }
            return out;
        }

        for (int gy = 0; gy < 16; gy++) {
            int sy0 = (int) Math.floor(gy * (double) h / 16.0);
            int sy1 = Math.max(sy0 + 1, (int) Math.ceil((gy + 1) * (double) h / 16.0));
            sy1 = Math.min(h, sy1);
            for (int gx = 0; gx < 16; gx++) {
                int sx0 = (int) Math.floor(gx * (double) w / 16.0);
                int sx1 = Math.max(sx0 + 1, (int) Math.ceil((gx + 1) * (double) w / 16.0));
                sx1 = Math.min(w, sx1);

                int maxAlpha = 0;
                int totalCount = 0;
                int opaqueCount = 0;
                double sumAlpha = 0;
                double sumR = 0, sumG = 0, sumB = 0, weightSum = 0;
                double bestVividScore = -1.0;
                int bestVividRgb = 0;

                for (int sy = sy0; sy < sy1; sy++) {
                    for (int sx = sx0; sx < sx1; sx++) {
                        int argb = img.getRGB(sx, sy);
                        int a = (argb >>> 24) & 0xFF;
                        totalCount++;
                        sumAlpha += a;
                        if (a > maxAlpha) {
                            maxAlpha = a;
                        }
                        if (a >= 48) {
                            opaqueCount++;
                            int r = (argb >>> 16) & 0xFF;
                            int g = (argb >>> 8) & 0xFF;
                            int b = argb & 0xFF;
                            double wPx = a / 255.0;
                            sumR += r * wPx;
                            sumG += g * wPx;
                            sumB += b * wPx;
                            weightSum += wPx;

                            int maxC = Math.max(r, Math.max(g, b));
                            int minC = Math.min(r, Math.min(g, b));
                            double sat = maxC == 0 ? 0.0 : (double) (maxC - minC) / maxC;
                            double luma = (0.299 * r + 0.587 * g + 0.114 * b) / 255.0;
                            // 优先保留高 alpha、非极暗描边且有一定彩度的主体颜色
                            double vivid = wPx * (0.4 + sat * 1.2 + (luma > 0.18 ? 0.35 : 0.0));
                            if (vivid > bestVividScore) {
                                bestVividScore = vivid;
                                bestVividRgb = argb;
                            }
                        }
                    }
                }

                double avgAlpha = totalCount > 0 ? sumAlpha / totalCount : 0.0;
                if (opaqueCount == 0 || (maxAlpha < 88 && avgAlpha < 44)) {
                    out[gy][gx] = (byte) DrawingBoardPalette.BACKGROUND_WHITE;
                    continue;
                }
                int chosenArgb;
                if (opaqueCount <= 2 && bestVividScore > 0) {
                    chosenArgb = bestVividRgb;
                } else {
                    int avgR = clamp8((int) Math.round(sumR / weightSum));
                    int avgG = clamp8((int) Math.round(sumG / weightSum));
                    int avgB = clamp8((int) Math.round(sumB / weightSum));
                    int avgArgb = (0xFF << 24) | (avgR << 16) | (avgG << 8) | avgB;
                    // 若块内均值偏暗但存在显著高饱和主体，采用代表色以防细边框混灰
                    int avgMax = Math.max(avgR, Math.max(avgG, avgB));
                    int avgMin = Math.min(avgR, Math.min(avgG, avgB));
                    double avgSat = avgMax == 0 ? 0.0 : (double) (avgMax - avgMin) / avgMax;
                    chosenArgb = avgSat < 0.25 && bestVividScore > 1.15 ? bestVividRgb : avgArgb;
                }
                out[gy][gx] = (byte) DrawingBoardPalette.quantizeArgb(chosenArgb);
            }
        }
        return out;
    }

    // ==================== 3D Blockbench elements 正交软件光栅化 ====================

    private static List<byte[][]> rasterize3dViews(ResolvedModel resolved, AssetStreamProvider provider) {
        Map<String, BufferedImage> loadedTextures = new HashMap<>();
        for (Map.Entry<String, String> e : resolved.textures.entrySet()) {
            String ref = resolveTextureVar(resolved.textures, e.getValue());
            ResourceLocation loc = parseTextureRef(ref);
            if (loc != null) {
                BufferedImage img = loadFirstFramePng(loc, provider);
                if (img != null) {
                    loadedTextures.put(e.getKey(), img);
                }
            }
        }
        if (loadedTextures.isEmpty() || resolved.elements == null) {
            return List.of();
        }

        List<double[]> viewAngles = new ArrayList<>();
        if (resolved.guiRotation != null) {
            viewAngles.add(resolved.guiRotation);
        } else {
            viewAngles.add(new double[] { 20.0, -30.0, 0.0 });
        }
        viewAngles.add(new double[] { 0.0, 0.0, 0.0 });
        viewAngles.add(new double[] { 0.0, 90.0, 0.0 });
        viewAngles.add(new double[] { 30.0, 225.0, 0.0 });

        List<byte[][]> results = new ArrayList<>();
        for (double[] angles : viewAngles) {
            BufferedImage rendered = rasterizeElements(resolved.elements, resolved.textures, loadedTextures,
                    angles[0], angles[1], angles[2]);
            if (rendered != null) {
                byte[][] q = downsampleTo16x16(rendered);
                if (countForeground(q) > 0) {
                    results.add(q);
                }
            }
        }
        return results;
    }

    private record QuadFace(double[][] verts, double[][] uvs, BufferedImage texture, double shade) {
    }

    private static @Nullable BufferedImage rasterizeElements(JsonArray elements, Map<String, String> texAliases,
            Map<String, BufferedImage> loadedTextures, double viewRx, double viewRy, double viewRz) {
        List<QuadFace> faces = new ArrayList<>();
        double minX = Double.MAX_VALUE, maxX = -Double.MAX_VALUE;
        double minY = Double.MAX_VALUE, maxY = -Double.MAX_VALUE;

        for (JsonElement elemEl : elements) {
            if (!elemEl.isJsonObject()) {
                continue;
            }
            JsonObject elem = elemEl.getAsJsonObject();
            double[] from = readVec3(elem.getAsJsonArray("from"), 0);
            double[] to = readVec3(elem.getAsJsonArray("to"), 16);
            if (from == null || to == null) {
                continue;
            }

            double localAngle = 0.0;
            String localAxis = "y";
            double[] localOrigin = { 8.0, 8.0, 8.0 };
            if (elem.has("rotation") && elem.get("rotation").isJsonObject()) {
                JsonObject rot = elem.getAsJsonObject("rotation");
                if (rot.has("angle")) {
                    localAngle = rot.get("angle").getAsDouble();
                }
                if (rot.has("axis")) {
                    localAxis = rot.get("axis").getAsString();
                }
                double[] o = readVec3(rot.getAsJsonArray("origin"), 8);
                if (o != null) {
                    localOrigin = o;
                }
            }

            if (!elem.has("faces") || !elem.get("faces").isJsonObject()) {
                continue;
            }
            JsonObject facesObj = elem.getAsJsonObject("faces");
            for (String dir : List.of("north", "south", "west", "east", "up", "down")) {
                if (!facesObj.has(dir) || !facesObj.get(dir).isJsonObject()) {
                    continue;
                }
                JsonObject faceObj = facesObj.getAsJsonObject(dir);
                String texKey = faceObj.has("texture") ? faceObj.get("texture").getAsString() : "";
                if (texKey.startsWith("#")) {
                    texKey = texKey.substring(1);
                }
                BufferedImage tex = loadedTextures.get(texKey);
                if (tex == null && texAliases.containsKey(texKey)) {
                    String resolvedKey = texAliases.get(texKey);
                    if (resolvedKey.startsWith("#")) {
                        tex = loadedTextures.get(resolvedKey.substring(1));
                    }
                }
                if (tex == null) {
                    continue;
                }

                double[][] baseVerts = faceVertices(dir, from, to);
                double[] uvRect = readUvRect(faceObj.getAsJsonArray("uv"), dir, from, to);
                int uvRot = faceObj.has("rotation") ? faceObj.get("rotation").getAsInt() : 0;
                double[][] uvs = buildFaceUvs(uvRect, uvRot);

                double[][] transformed = new double[4][3];
                for (int i = 0; i < 4; i++) {
                    double[] p = Arrays.copyOf(baseVerts[i], 3);
                    if (Math.abs(localAngle) > 1e-4) {
                        rotateAroundPoint(p, localOrigin, localAxis, localAngle);
                    }
                    // 视图旋转：围绕模型中心 (8,8,8) 顺序 Y -> X -> Z
                    rotateAroundPoint(p, new double[] { 8.0, 8.0, 8.0 }, "y", viewRy);
                    rotateAroundPoint(p, new double[] { 8.0, 8.0, 8.0 }, "x", viewRx);
                    rotateAroundPoint(p, new double[] { 8.0, 8.0, 8.0 }, "z", viewRz);
                    transformed[i] = p;
                    minX = Math.min(minX, p[0]);
                    maxX = Math.max(maxX, p[0]);
                    minY = Math.min(minY, p[1]);
                    maxY = Math.max(maxY, p[1]);
                }

                double nx = (transformed[1][1] - transformed[0][1]) * (transformed[2][2] - transformed[0][2])
                        - (transformed[1][2] - transformed[0][2]) * (transformed[2][1] - transformed[0][1]);
                double ny = (transformed[1][2] - transformed[0][2]) * (transformed[2][0] - transformed[0][0])
                        - (transformed[1][0] - transformed[0][0]) * (transformed[2][2] - transformed[0][2]);
                double nz = (transformed[1][0] - transformed[0][0]) * (transformed[2][1] - transformed[0][1])
                        - (transformed[1][1] - transformed[0][1]) * (transformed[2][0] - transformed[0][0]);
                double len = Math.sqrt(nx * nx + ny * ny + nz * nz);
                double shade = 1.0;
                if (len > 1e-6) {
                    // 温和定向光：保留轮廓立体感但不破坏原色量化
                    double dot = Math.abs(ny / len) * 0.12 + Math.abs(nz / len) * 0.08;
                    shade = Math.min(1.0, 0.84 + dot);
                }
                faces.add(new QuadFace(transformed, uvs, tex, shade));
            }
        }

        if (faces.isEmpty() || maxX <= minX || maxY <= minY) {
            return null;
        }

        final int res = 48;
        final double margin = 3.0;
        double span = Math.max(maxX - minX, maxY - minY);
        double scale = (res - 2.0 * margin) / span;
        double cx = (minX + maxX) * 0.5;
        double cy = (minY + maxY) * 0.5;

        BufferedImage img = new BufferedImage(res, res, BufferedImage.TYPE_INT_ARGB);
        double[][] zbuf = new double[res][res];
        for (double[] row : zbuf) {
            Arrays.fill(row, -Double.MAX_VALUE);
        }

        for (QuadFace face : faces) {
            double[] sx = new double[4];
            double[] sy = new double[4];
            double[] sz = new double[4];
            for (int i = 0; i < 4; i++) {
                sx[i] = res * 0.5 + (face.verts[i][0] - cx) * scale;
                sy[i] = res * 0.5 - (face.verts[i][1] - cy) * scale;
                sz[i] = face.verts[i][2];
            }
            rasterizeTriangle(img, zbuf, sx[0], sy[0], sz[0], face.uvs[0], sx[1], sy[1], sz[1], face.uvs[1],
                    sx[2], sy[2], sz[2], face.uvs[2], face.texture, face.shade);
            rasterizeTriangle(img, zbuf, sx[0], sy[0], sz[0], face.uvs[0], sx[2], sy[2], sz[2], face.uvs[2],
                    sx[3], sy[3], sz[3], face.uvs[3], face.texture, face.shade);
        }
        return img;
    }

    private static void rasterizeTriangle(BufferedImage img, double[][] zbuf,
            double x0, double y0, double z0, double[] uv0,
            double x1, double y1, double z1, double[] uv1,
            double x2, double y2, double z2, double[] uv2,
            BufferedImage tex, double shade) {
        int res = img.getWidth();
        int minPx = Math.max(0, (int) Math.floor(Math.min(x0, Math.min(x1, x2))));
        int maxPx = Math.min(res - 1, (int) Math.ceil(Math.max(x0, Math.max(x1, x2))));
        int minPy = Math.max(0, (int) Math.floor(Math.min(y0, Math.min(y1, y2))));
        int maxPy = Math.min(res - 1, (int) Math.ceil(Math.max(y0, Math.max(y1, y2))));

        double area = edge(x0, y0, x1, y1, x2, y2);
        if (Math.abs(area) < 1e-6) {
            return;
        }
        int tw = tex.getWidth();
        int th = tex.getHeight();

        for (int py = minPy; py <= maxPy; py++) {
            double cy = py + 0.5;
            for (int px = minPx; px <= maxPx; px++) {
                double cx = px + 0.5;
                double w0 = edge(x1, y1, x2, y2, cx, cy) / area;
                double w1 = edge(x2, y2, x0, y0, cx, cy) / area;
                double w2 = edge(x0, y0, x1, y1, cx, cy) / area;
                if (w0 < -1e-4 || w1 < -1e-4 || w2 < -1e-4) {
                    continue;
                }
                double z = w0 * z0 + w1 * z1 + w2 * z2;
                if (z <= zbuf[py][px]) {
                    continue;
                }
                double u = w0 * uv0[0] + w1 * uv1[0] + w2 * uv2[0];
                double v = w0 * uv0[1] + w1 * uv1[1] + w2 * uv2[1];
                int tx = Math.max(0, Math.min(tw - 1, (int) Math.floor((u / 16.0) * tw)));
                int ty = Math.max(0, Math.min(th - 1, (int) Math.floor((v / 16.0) * th)));
                int argb = tex.getRGB(tx, ty);
                int a = (argb >>> 24) & 0xFF;
                if (a < 48) {
                    continue;
                }
                int r = clamp8((int) Math.round(((argb >>> 16) & 0xFF) * shade));
                int g = clamp8((int) Math.round(((argb >>> 8) & 0xFF) * shade));
                int b = clamp8((int) Math.round((argb & 0xFF) * shade));
                zbuf[py][px] = z;
                img.setRGB(px, py, (a << 24) | (r << 16) | (g << 8) | b);
            }
        }
    }

    private static double edge(double ax, double ay, double bx, double by, double px, double py) {
        return (px - ax) * (by - ay) - (py - ay) * (bx - ax);
    }

    private static double @Nullable [] readVec3(@Nullable JsonArray arr, double def) {
        if (arr == null || arr.size() < 3) {
            return null;
        }
        return new double[] { arr.get(0).getAsDouble(), arr.get(1).getAsDouble(), arr.get(2).getAsDouble() };
    }

    private static double[] readUvRect(@Nullable JsonArray arr, String dir, double[] from, double[] to) {
        if (arr != null && arr.size() >= 4) {
            return new double[] {
                    arr.get(0).getAsDouble(), arr.get(1).getAsDouble(),
                    arr.get(2).getAsDouble(), arr.get(3).getAsDouble()
            };
        }
        return switch (dir) {
            case "north", "south" -> new double[] { from[0], 16 - to[1], to[0], 16 - from[1] };
            case "west", "east" -> new double[] { from[2], 16 - to[1], to[2], 16 - from[1] };
            default -> new double[] { from[0], from[2], to[0], to[2] };
        };
    }

    private static double[][] buildFaceUvs(double[] uv, int rot) {
        double u0 = uv[0], v0 = uv[1], u1 = uv[2], v1 = uv[3];
        double[][] base = { { u0, v0 }, { u1, v0 }, { u1, v1 }, { u0, v1 } };
        int shift = ((rot / 90) % 4 + 4) % 4;
        double[][] out = new double[4][2];
        for (int i = 0; i < 4; i++) {
            out[i] = base[(i + shift) % 4];
        }
        return out;
    }

    private static double[][] faceVertices(String dir, double[] f, double[] t) {
        return switch (dir) {
            case "north" -> new double[][] {
                    { t[0], t[1], f[2] }, { f[0], t[1], f[2] }, { f[0], f[1], f[2] }, { t[0], f[1], f[2] }
            };
            case "south" -> new double[][] {
                    { f[0], t[1], t[2] }, { t[0], t[1], t[2] }, { t[0], f[1], t[2] }, { f[0], f[1], t[2] }
            };
            case "west" -> new double[][] {
                    { f[0], t[1], f[2] }, { f[0], t[1], t[2] }, { f[0], f[1], t[2] }, { f[0], f[1], f[2] }
            };
            case "east" -> new double[][] {
                    { t[0], t[1], t[2] }, { t[0], t[1], f[2] }, { t[0], f[1], f[2] }, { t[0], f[1], t[2] }
            };
            case "up" -> new double[][] {
                    { f[0], t[1], f[2] }, { t[0], t[1], f[2] }, { t[0], t[1], t[2] }, { f[0], t[1], t[2] }
            };
            default -> new double[][] {
                    { f[0], f[1], t[2] }, { t[0], f[1], t[2] }, { t[0], f[1], f[2] }, { f[0], f[1], f[2] }
            };
        };
    }

    private static void rotateAroundPoint(double[] p, double[] origin, String axis, double angleDeg) {
        double rad = Math.toRadians(angleDeg);
        double cos = Math.cos(rad);
        double sin = Math.sin(rad);
        double x = p[0] - origin[0];
        double y = p[1] - origin[1];
        double z = p[2] - origin[2];
        switch (axis) {
            case "x" -> {
                double ny = y * cos - z * sin;
                double nz = y * sin + z * cos;
                p[1] = origin[1] + ny;
                p[2] = origin[2] + nz;
            }
            case "y" -> {
                double nx = x * cos + z * sin;
                double nz = -x * sin + z * cos;
                p[0] = origin[0] + nx;
                p[2] = origin[2] + nz;
            }
            case "z" -> {
                double nx = x * cos - y * sin;
                double ny = x * sin + y * cos;
                p[0] = origin[0] + nx;
                p[1] = origin[1] + ny;
            }
            default -> {
            }
        }
    }

    private static int countForeground(byte[][] canvas) {
        int count = 0;
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                if ((canvas[y][x] & 0xFF) != DrawingBoardPalette.BACKGROUND_WHITE) {
                    count++;
                }
            }
        }
        return count;
    }

    private static int clamp8(int v) {
        return Math.max(0, Math.min(255, v));
    }

    /**
     * 默认内置资源提供器：优先读取模组容器内 assets，不读取客户端外部 resourcepacks/。
     */
    public static AssetStreamProvider defaultBuiltInProvider() {
        return (namespace, relativePath) -> {
            String fullPath = "assets/" + namespace + "/" + relativePath;
            try {
                FabricLoader loader = FabricLoader.getInstance();
                Optional<ModContainer> directMod = loader.getModContainer(namespace);
                if (directMod.isPresent()) {
                    Optional<Path> p = directMod.get().findPath(fullPath);
                    if (p.isPresent() && Files.isRegularFile(p.get())) {
                        return Files.newInputStream(p.get());
                    }
                }
                for (ModContainer mod : loader.getAllMods()) {
                    Optional<Path> p = mod.findPath(fullPath);
                    if (p.isPresent() && Files.isRegularFile(p.get())) {
                        return Files.newInputStream(p.get());
                    }
                }
            } catch (Throwable ignored) {
                // 离线单元测试环境 FabricLoader 未初始化时继续走兜底分支
            }

            AssetStreamProvider vanilla = vanillaFallbackProvider;
            if (vanilla != null) {
                InputStream stream = vanilla.open(namespace, relativePath);
                if (stream != null) {
                    return stream;
                }
            }
            return DrawingBoardTemplateExtractor.class.getClassLoader().getResourceAsStream(fullPath);
        };
    }
}
