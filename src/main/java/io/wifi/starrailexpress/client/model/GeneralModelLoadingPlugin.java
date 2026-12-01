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

package io.wifi.starrailexpress.client.model;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.util.ItemSkinManager;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.Item;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

public class GeneralModelLoadingPlugin implements ModelLoadingPlugin {

    /** 皮肤类型 → 主基准模型：决定该类型皮肤模型在 {@code models/item/skins/<类型>/} 下的路径 */
    public static final HashMap<String, ModelResourceLocation> MODEL_IDS = new HashMap<>();

    /**
     * 皮肤类型 → 所有持有该类型皮肤的物品模型。
     * <p>
     * 同一皮肤类型可能被多个物品共用（例如乘务员钥匙 {@code noellesroles:master_key_p}
     * 与列车钥匙共用 {@code key} 皮肤），这些物品各有自己的物品模型文件，
     * 必须全部接管，否则只有主基准物品能换肤。
     */
    private static final Map<String, Set<ModelResourceLocation>> BASE_MODELS = new HashMap<>();

    /**
     * 分阶段物品的模型后缀。
     * <p>
     * 原版弓/弩的拉弓、装填状态是彼此独立的模型（{@code minecraft:item/bow_pulling_0} 等），
     * 由原版 {@code overrides} 按 pulling/pull/charged/arrow/firework 条件切换。
     * 因为切换发生在 {@code ItemOverrides} 层，皮肤也必须为每个阶段各准备一份模型，
     * 这里列出需要额外处理的阶段后缀；没有后缀（空串）即物品本身。
     */
    private static final Map<String, List<String>> STAGE_SUFFIXES = Map.of(
            ItemSkinManager.SkinTypes.BOW,
            List.of("", "_pulling_0", "_pulling_1", "_pulling_2"),
            ItemSkinManager.SkinTypes.CROSSBOW,
            List.of("", "_pulling_0", "_pulling_1", "_pulling_2", "_arrow", "_firework"));

    /**
     * 皮肤模型的候选命名空间，第一个必须是主模组自身。
     * <p>
     * 扩展武器（sre-skin 的扩展小刀等）把皮肤模型放在 {@code assets/itemskins/models/item/skins/...}，
     * 若只用 {@link SRE#id(String)} 拼路径就会全部落空：资源找不到、日志出现成片
     * {@code Unable to load model}，对应皮肤在手中/快捷栏/皮肤界面里都退回原版外观。
     */
    private static final List<String> SKIN_MODEL_NAMESPACES =
            new CopyOnWriteArrayList<>(List.of(SRE.MOD_ID, "itemskins"));

    /** 登记额外的皮肤模型命名空间（扩展模组在客户端初始化时调用，重复登记会被忽略）。 */
    public static void registerSkinModelNamespace(String namespace) {
        if (namespace == null || namespace.isBlank() || SKIN_MODEL_NAMESPACES.contains(namespace)) {
            return;
        }
        SKIN_MODEL_NAMESPACES.add(namespace);
    }

    static {
        for (Item skinnableitem : TMMItems.SkinableItem) {
            String skinId = ItemSkinManager.getItemSkinType(skinnableitem);
            if (skinId != null) {
                var model = ModelResourceLocation.inventory(BuiltInRegistries.ITEM.getKey(skinnableitem));
                MODEL_IDS.putIfAbsent(skinId, model);
            }
        }
        // 原版物品（弓、弩）同样需要一个「基准模型」用于拼皮肤模型路径
        for (var entry : ItemSkinManager.getVanillaSkinItems().entrySet()) {
            MODEL_IDS.putIfAbsent(entry.getValue(),
                    ModelResourceLocation.inventory(BuiltInRegistries.ITEM.getKey(entry.getKey())));
        }
        // 扫描全部物品：凡是登记过皮肤类型的物品都要接管模型，
        // 这样与主基准共用皮肤类型的物品（如乘务员钥匙 master_key_p）也能换肤。
        for (Item item : BuiltInRegistries.ITEM) {
            String skinType = ItemSkinManager.getItemSkinType(item);
            if (skinType == null) {
                continue;
            }
            BASE_MODELS.computeIfAbsent(skinType, k -> new LinkedHashSet<>())
                    .add(ModelResourceLocation.inventory(BuiltInRegistries.ITEM.getKey(item)));
        }
        // 主基准若不在上面的扫描结果中（例如仅登记在页签列表里），一并补上
        for (var entry : MODEL_IDS.entrySet()) {
            BASE_MODELS.computeIfAbsent(entry.getKey(), k -> new LinkedHashSet<>()).add(entry.getValue());
        }
    }

    /** 该皮肤类型是否带分阶段模型（弓、弩）。 */
    public static boolean isStaged(String itemType) {
        return STAGE_SUFFIXES.containsKey(itemType);
    }

    public static ResourceLocation getModelLocation(String itemType, String skin, Variant variant) {
        return getModelLocation(itemType, skin, variant, "");
    }

    /**
     * @param stageSuffix 阶段后缀，如 {@code ""}、{@code "_pulling_0"}、{@code "_arrow"}
     */
    public static ResourceLocation getModelLocation(String itemType, String skin, Variant variant, String stageSuffix) {
        var MODEL_ID = MODEL_IDS.get(itemType);
        if (MODEL_ID == null) {
            return null;
        }
        String suffix = stageSuffix == null ? "" : stageSuffix;
        if ("default".equals(skin)) {
            // 未装备皮肤 → 原版模型（分阶段时同样带上阶段后缀）
            return MODEL_ID.id().withPath(path -> "item/%s%s".formatted(path, suffix));
        }
        return SRE.id(skinModelPath(itemType, skin, variant, suffix));
    }

    /**
     * 皮肤模型的全部候选位置（按 {@link #SKIN_MODEL_NAMESPACES} 顺序，主模组命名空间在最前）。
     * <p>
     * 同一个皮肤可能只在某一个命名空间里有资源：主模组皮肤在 {@code starrailexpress}，
     * 扩展武器皮肤在 {@code itemskins}。调用方按顺序取第一个真实存在的模型即可。
     *
     * @param stageSuffix 阶段后缀，如 {@code ""}、{@code "_pulling_0"}、{@code "_arrow"}
     */
    public static List<ResourceLocation> getModelLocations(String itemType, String skin, Variant variant, String stageSuffix) {
        ResourceLocation primary = getModelLocation(itemType, skin, variant, stageSuffix);
        if (primary == null) {
            return List.of();
        }
        if ("default".equals(skin)) {
            return List.of(primary);
        }
        String path = skinModelPath(itemType, skin, variant, stageSuffix == null ? "" : stageSuffix);
        List<ResourceLocation> locations = new ArrayList<>(SKIN_MODEL_NAMESPACES.size());
        for (String namespace : SKIN_MODEL_NAMESPACES) {
            locations.add(ResourceLocation.fromNamespaceAndPath(namespace, path));
        }
        return locations;
    }

    /** {@code item/skins/<类型>/<皮肤><阶段><变体>}，不含命名空间。 */
    private static String skinModelPath(String itemType, String skin, Variant variant, String suffix) {
        var MODEL_ID = MODEL_IDS.get(itemType);
        // 分阶段物品只用阶段区分模型，不再区分手持/GUI
        var variantPart = (variant == Variant.DEFAULT || isStaged(itemType)) ? ""
                : "_%s".formatted(variant.getSerializedName());
        return "item/skins/%s/%s%s%s".formatted(MODEL_ID.id().getPath(), skin, suffix, variantPart);
    }
    /**
     * 判断一个模型 id 对应的 JSON 是否真实存在于资源包中。
     * <p>
     * <b>不能用「烘焙结果 == ModelManager.getMissingModel()」判断缺失</b>：
     * <ul>
     * <li>模型烘焙发生在 {@code ModelManager.apply} 之前，此刻 {@code missingModel}
     * 还是上一轮的旧实例（首次加载时为 {@code null}）；</li>
     * <li>{@code ModelBakery} 对缺失模型返回的是<b>当轮新建</b>的 missing 实例。</li>
     * </ul>
     * 两者永远不相等，缺失模型会被当成有效皮肤缓存下来，渲染成紫黑方块。
     * 因此改为在烘焙前直接查文件：缺失就跳过，由调用方回退到原版模型。
     *
     * @return 资源管理器尚未就绪时返回 {@code true}（不做判断，保持原有行为）
     */
    public static boolean modelFileExists(ResourceLocation modelId) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null) {
            return true;
        }
        var resourceManager = minecraft.getResourceManager();
        if (resourceManager == null) {
            return true;
        }
        return resourceManager.getResource(ModelBakery.MODEL_LISTER.idToFile(modelId)).isPresent();
    }

    @Override
    public void onInitializeModelLoader(Context pluginContext) {
        // make sure all models get loaded
        for (var entry : ItemSkinManager.getSkins().entrySet()) {
            List<String> stages = STAGE_SUFFIXES.getOrDefault(entry.getKey(), List.of(""));
            for (ItemSkinManager.Skin skin : entry.getValue().values()) {
                for (Variant variant : Variant.values()) {
                    for (String stage : stages) {
                        if (getModelLocation(entry.getKey(), skin.getName(), variant, stage) == null) {
                            continue;
                        }
                        for (ResourceLocation location : getModelLocations(entry.getKey(), skin.getName(), variant, stage)) {
                            // 资源包里不存在的模型不能登记：弩没有绘制装填烟花阶段、扩展皮肤只提供部分变体时，
                            // ModelBakery 会为这些 id 各打印一条 Unable to load model 警告，并把 missing 模型
                            // 当成「有效皮肤」记进缓存（渲染成紫黑方块）。
                            if (modelFileExists(location)) {
                                pluginContext.addModels(location);
                            }
                        }
                    }
                }
            }
        }
        // 弓 / 弩的「拉弦 / 装填」阶段模型是 overrides 的依赖模型，不是 top-level，
        // 因此不会被上面的 modifyModelOnLoad 包装成 GeneralModel —— 直接渲染原版贴图，
        // 表现为「皮肤只在待发状态生效，一拉弦就变回原版」。
        // modifyModelBeforeBake 会在每个模型（含 overrides 依赖）烘焙前触发，
        // 且不改动缓存里的 unbaked 模型（不会污染把它当 parent 的其它模型），正合此处需要。
        pluginContext.modifyModelBeforeBake().register((unbakedModel, context) -> {
            ResourceLocation resourceId = context.resourceId();
            if (resourceId == null) {
                return unbakedModel;
            }
            // resourceId 形如 minecraft:item/bow_pulling_1
            String path = resourceId.getPath();
            if (!path.startsWith("item/")) {
                return unbakedModel;
            }
            path = path.substring("item/".length());
            for (var entry : BASE_MODELS.entrySet()) {
                String itemType = entry.getKey();
                List<String> stages = STAGE_SUFFIXES.get(itemType);
                // 只有分阶段类型（弓 / 弩）才有依赖阶段模型需要接管
                if (stages == null) {
                    continue;
                }
                for (ModelResourceLocation base : entry.getValue()) {
                    if (!base.id().getNamespace().equals(resourceId.getNamespace())) {
                        continue;
                    }
                    String basePath = base.id().getPath();
                    if (!path.startsWith(basePath)) {
                        continue;
                    }
                    String suffix = path.substring(basePath.length());
                    // 只接管明确登记过的阶段后缀，避免误伤同前缀的无关模型
                    if (!stages.contains(suffix)) {
                        continue;
                    }
                    return new GeneralModel(itemType, base, suffix, unbakedModel);
                }
            }
            return unbakedModel;
        });

        pluginContext.modifyModelOnLoad().register((unbakedModel, context) -> {
            if (context.topLevelId() != null) {
                ResourceLocation id = context.topLevelId().id();
                String path = id.getPath();
                if (path.startsWith("item/")) {
                    path = path.substring("item/".length());
                }
                for (var entry : BASE_MODELS.entrySet()) {
                    String itemType = entry.getKey();
                    for (ModelResourceLocation base : entry.getValue()) {
                        if (!base.id().getNamespace().equals(id.getNamespace())) {
                            continue;
                        }
                        String basePath = base.id().getPath();
                        if (!path.startsWith(basePath)) {
                            continue;
                        }
                        String suffix = path.substring(basePath.length());
                        if (!suffix.isEmpty()) {
                            // 只接受该类型明确登记过的阶段后缀，避免误匹配同前缀的模型
                            List<String> stages = STAGE_SUFFIXES.get(itemType);
                            if (stages == null || !stages.contains(suffix)) {
                                continue;
                            }
                        }
                        return new GeneralModel(itemType, base, suffix, unbakedModel);
                    }
                }
            }
            return unbakedModel;
        });
    }

    public enum Variant implements StringRepresentable {
        DEFAULT("default"),
        IN_HAND("in_hand");

        private final String name;

        Variant(String name) {
            this.name = name;
        }

        @Override
        public String getSerializedName() {
            return name;
        }
    }
}
