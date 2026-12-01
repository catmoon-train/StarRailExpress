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

import io.wifi.starrailexpress.index.SRECosmetics;
import io.wifi.starrailexpress.index.SREDataComponentTypes;
import io.wifi.starrailexpress.util.ItemSkinManager;
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.renderer.block.model.ItemModelGenerator;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.*;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.*;
import java.util.function.Function;
import java.util.function.Supplier;

public class GeneralModel implements UnbakedModel, BakedModel {

    /**
     * indexed by skin, then variant!
     */
    private final Map<String, Map<GeneralModelLoadingPlugin.Variant, BakedModel>> bakeModels = new HashMap<>();
    /** 复刻 ModelBakery 的 item/generated 生成逻辑（原字段是包私有，无法直接引用）。 */
    private static final ItemModelGenerator GENERATOR = new ItemModelGenerator();
    private final UnbakedModel defaultUnbakedModel;
    /** 物品自身的基准模型位置（不带 item/ 前缀，例如 {@code minecraft:bow}） */
    private final ModelResourceLocation defaultModelLocation;
    /** 分阶段物品的阶段后缀，如 {@code ""}、{@code "_pulling_0"}、{@code "_arrow"} */
    private final String stageSuffix;
    private BakedModel defaultBakedModel = null;
    private String itemType;

    public GeneralModel(String itemType, ModelResourceLocation defaulLocation, UnbakedModel defaultUnbakedModel) {
        this(itemType, defaulLocation, "", defaultUnbakedModel);
    }

    public GeneralModel(String itemType, ModelResourceLocation defaulLocation, String stageSuffix,
            UnbakedModel defaultUnbakedModel) {
        this.defaultUnbakedModel = defaultUnbakedModel;
        this.defaultModelLocation = defaulLocation;
        this.stageSuffix = stageSuffix == null ? "" : stageSuffix;
        this.itemType = itemType;
    }

    @Override
    public Collection<ResourceLocation> getDependencies() {
        return defaultUnbakedModel.getDependencies();
    }

    @Override
    public void resolveParents(Function<ResourceLocation, UnbakedModel> modelLoader) {
        defaultUnbakedModel.resolveParents(modelLoader);
    }

    @Override
    public @Nullable BakedModel bake(ModelBaker baker, Function<Material, TextureAtlasSprite> textureGetter,
            ModelState settings) {
        // 关键：item/generated 系模型（刀 / 枪 / 匕首等平面贴图物品）本身没有 elements，
        // 它的几何体要靠 ItemModelGenerator 从贴图生成，否则烘出来是个空模型 ——
        // 表现就是「默认材质全透明」。
        //
        // ModelBakery$ModelBakerImpl.bakeUncached 里有这条分支，但它只走「按 id 烘焙」，
        // 而这里不能再用同一个 id 调 baker.bake(...)（会重入正在烘焙的 top-level）。
        // 所以就地复刻：先 generateBlockModel 得到带 elements 的模型，再烘「生成出来的那一份」。
        //
        // 注意：不能写成 blockModel.bake(baker, generated, ...)。
        // 那个重载的第 2 个参数只用来取 ItemOverrides，几何体仍然取自 this.getElements()
        // （即原始的空模型），传进去的 generated 会被整个丢弃。
        if (defaultUnbakedModel instanceof BlockModel blockModel
                && blockModel.getRootModel() == ModelBakery.GENERATION_MARKER) {
            BlockModel generated = GENERATOR.generateBlockModel(textureGetter, blockModel);
            defaultBakedModel = generated.bake(baker, textureGetter, settings);
        } else {
            defaultBakedModel = defaultUnbakedModel.bake(baker, textureGetter, settings);
        }
        boolean staged = GeneralModelLoadingPlugin.isStaged(itemType);
        for (ItemSkinManager.Skin skin : ItemSkinManager.getSkins(itemType).values()) {
            for (GeneralModelLoadingPlugin.Variant variant : GeneralModelLoadingPlugin.Variant.values()) {
                // 分阶段物品只用阶段区分模型，不需要手持/GUI 变体
                if (staged && variant != GeneralModelLoadingPlugin.Variant.DEFAULT) {
                    continue;
                }
                // 皮肤模型可能位于主模组命名空间之外的资源包（扩展武器在 itemskins），
                // 按候选顺序取第一个真实存在的模型。
                BakedModel bakedModel = null;
                for (ResourceLocation location : GeneralModelLoadingPlugin.getModelLocations(itemType,
                        skin.getName(), variant, stageSuffix)) {
                    // 皮肤模型文件缺失（例如弩没有绘制「装填烟花」阶段的贴图）时，
                    // 必须在烘焙前就跳过。一旦交给 baker.bake，ModelBakery 会把
                    // 「当轮新建的 missing 实例」烘进结果并缓存成有效皮肤，
                    // 渲染出来就是紫黑方块；而且它还会打印一条误导性的
                    // Unable to load model 警告。
                    // 跳过之后 emitItemQuads 查不到该阶段的皮肤模型，会自动回退到
                    // GeneralModel 的默认模型——也就是原版同名阶段模型
                    // （如 minecraft:item/crossbow_firework）。
                    if (!GeneralModelLoadingPlugin.modelFileExists(location)) {
                        continue;
                    }
                    bakedModel = baker.bake(location, settings);
                    if (bakedModel != null) {
                        break;
                    }
                }
                // 皮肤模型被烘成「空几何体」（item/generated 没走 ItemModelGenerator 生成分支时）
                // 渲染出来就是一片空白贴图。这种情况宁可放弃该皮肤模型，
                // 让 emitItemQuads 回退到原版外观，也不要显示空白。
                if (bakedModel == null || sre$isEmptyGeometry(bakedModel)
                        || "default".equals(skin.getName())) {
                    continue;
                }
                bakeModels.computeIfAbsent(skin.getName(), k -> new HashMap<>()).put(variant, bakedModel);
            }
        }
        return this;
    }

    /**
     * 皮肤模型是否烘成了「空几何体」。
     * <p>
     * {@code item/generated} 系列的皮肤 JSON 没有 {@code elements}，几何体必须由
     * {@link ItemModelGenerator} 从贴图生成。一旦这条生成分支没走到（例如回退读取的 JSON
     * 没有正确解析出 {@code item/generated} 父模型），烘出来的模型就没有任何四边形，
     * 渲染结果是一片<b>空白贴图</b>——比原版外观更糟，也没有任何报错。
     * <p>
     * 物品渲染固定读取 {@code getQuads(null, null, random)}，所以这里用它判空；
     * {@code builtin/entity} 等自定义渲染器模型不参与判断。
     */
    private static boolean sre$isEmptyGeometry(BakedModel model) {
        if (model == null || model.isCustomRenderer()) {
            return false;
        }
        return model.getQuads(null, null, RandomSource.create(42L)).isEmpty();
    }

    @Override
    public boolean isVanillaAdapter() {
        return false;
    }

    private static final Set<ItemDisplayContext> IN_HAND = EnumSet.of(ItemDisplayContext.THIRD_PERSON_LEFT_HAND,
            ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, ItemDisplayContext.HEAD, ItemDisplayContext.FIXED);

    @Override
    public void emitItemQuads(ItemStack stack, Supplier<RandomSource> randomSupplier, RenderContext context) {
        var mode = context.itemTransformationMode();
        // 分阶段物品（弓/弩）的阶段已由原版 overrides 拆成独立模型，这里固定用 DEFAULT
        var variant = (!GeneralModelLoadingPlugin.isStaged(itemType)
                && (mode.firstPerson() || IN_HAND.contains(mode)))
                        ? GeneralModelLoadingPlugin.Variant.IN_HAND
                        : GeneralModelLoadingPlugin.Variant.DEFAULT;

        // 从玩家的CCA组件获取皮肤，而不是仅依赖TMMCosmetics
        String skinName = stack.get(SREDataComponentTypes.SKIN);
        if (skinName == null) {
            skinName = getSkinFromPlayerComponent(stack);
        }
        var skin = ItemSkinManager.Skin.fromString(itemType, skinName);

        Map<GeneralModelLoadingPlugin.Variant, BakedModel> variants = skin == null ? null
                : bakeModels.get(skin.getName());
        if (variants != null) {
            BakedModel baked = variants.get(variant);
            // 分阶段物品（弓/弩）绝不跨阶段回退：拿「待发」模型去画「装填烟花」
            // 会变成一张不匹配的贴图，正确做法是回退原版同名阶段模型。
            if (baked == null && !GeneralModelLoadingPlugin.isStaged(itemType)) {
                // 皮肤只提供了 GUI 模型时，手持也退化到同一份皮肤模型，避免露出原版贴图
                baked = variants.get(GeneralModelLoadingPlugin.Variant.DEFAULT);
            }
            if (baked != null) {
                baked.emitItemQuads(stack, randomSupplier, context);
                return;
            }
        }
        getDefaultModel().emitItemQuads(stack, randomSupplier, context);
    }

    /**
     * 从玩家的CCA组件获取皮肤名称
     */
    private String getSkinFromPlayerComponent(ItemStack stack) {
        Player player = Minecraft.getInstance().player;
        if (player != null) {
            return ItemSkinManager.getEquippedSkin(player, stack);
        }
        // 如果无法获取玩家或组件，则回退到原始方法
        return SRECosmetics.getSkin(stack);
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction face, RandomSource random) {
        return getDefaultModel().getQuads(state, face, random);
    }

    @Override
    public boolean useAmbientOcclusion() {
        return getDefaultModel().useAmbientOcclusion();
    }

    @Override
    public boolean isGui3d() {
        return getDefaultModel().isGui3d();
    }

    @Override
    public boolean usesBlockLight() {
        return getDefaultModel().usesBlockLight();
    }

    @Override
    public boolean isCustomRenderer() {
        return getDefaultModel().isCustomRenderer();
    }

    @Override
    public TextureAtlasSprite getParticleIcon() {
        return getDefaultModel().getParticleIcon();
    }

    @Override
    public ItemTransforms getTransforms() {
        return getDefaultModel().getTransforms();
    }

    @Override
    public ItemOverrides getOverrides() {
        return getDefaultModel().getOverrides();
    }

    private BakedModel getDefaultModel() {
        if (!bakeModels.containsKey("default")) {
            return defaultBakedModel;
        }
        return bakeModels.get("default")
                .getOrDefault(GeneralModelLoadingPlugin.Variant.DEFAULT, defaultBakedModel);
    }
}
