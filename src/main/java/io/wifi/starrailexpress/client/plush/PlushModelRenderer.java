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

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.PlushApi;
import io.wifi.starrailexpress.client.model.entity.CustomPlayerPlushModel;
import io.wifi.starrailexpress.index.SREDataComponentTypes;
import io.wifi.starrailexpress.plush.PlushPoseConfig;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ResolvableProfile;
import org.agmas.noellesroles.client.renderer.SREPlushBlockEntityRenderer;
import org.agmas.noellesroles.init.SREFumoBlocks;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 统一的 Fumo 姿势模型渲染工具：同时支持赞助者具名 Fumo（{@code noellesroles:<name>_plush}）
 * 与自定义玩家 Fumo（{@code noellesroles:custom_player_plush}）。
 */
@Environment(EnvType.CLIENT)
public final class PlushModelRenderer {
    private static final Map<ResourceLocation, Optional<ResourceLocation>> NAMED_TEXTURE_CACHE = new ConcurrentHashMap<>();

    private PlushModelRenderer() {
    }

    /**
     * 解析 Fumo 物品对应的 64×64 皮肤 {@link RenderType}；
     * 若无法解析为标准 Fumo 贴图则返回 {@code null}，由调用方回退到原版物品模型渲染。
     */
    @Nullable
    public static RenderType resolveRenderType(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        ResourceLocation customTexture = stack.get(SREDataComponentTypes.TEXTURE);
        if (customTexture != null) {
            return SREPlushBlockEntityRenderer.getRenderType(customTexture);
        }
        if (stack.is(SREFumoBlocks.CUSTOM_PLAYER_PLUSH_ITEM)) {
            ResolvableProfile profile = stack.get(DataComponents.PROFILE);
            return SREPlushBlockEntityRenderer.getRenderType(profile);
        }
        ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (itemId == null || !PlushApi.PLUSH_NAMESPACE.equals(itemId.getNamespace())) {
            return null;
        }
        String path = itemId.getPath();
        if (!path.endsWith(PlushApi.PLUSH_SUFFIX)) {
            return null;
        }
        ResourceLocation texture = NAMED_TEXTURE_CACHE.computeIfAbsent(itemId, key -> {
            String skinName = path.substring(0, path.length() - PlushApi.PLUSH_SUFFIX.length());
            ResourceLocation candidate = SRE.id("textures/block/plush/" + skinName + ".png");
            Minecraft client = Minecraft.getInstance();
            if (client != null && client.getResourceManager().getResource(candidate).isPresent()) {
                return Optional.of(candidate);
            }
            return Optional.empty();
        }).orElse(null);
        return texture == null ? null : RenderType.entityTranslucent(texture);
    }

    /**
     * 在当前矩阵空间的 {@code [0,1]^3} 内渲染带姿势的 Fumo（底面中心在 (0.5, 0, 0.5)，正面朝 -Z）。
     */
    public static void renderUnitFumo(ItemStack stack, PlushPoseConfig pose, PoseStack poseStack,
            MultiBufferSource buffers, int light, @Nullable LivingEntity entity) {
        RenderType renderType = resolveRenderType(stack);
        if (renderType != null) {
            VertexConsumer vc = buffers.getBuffer(renderType);
            CustomPlayerPlushModel.render(poseStack, vc, light, OverlayTexture.NO_OVERLAY, pose);
            return;
        }
        // 回退：非标准模型直接渲染原版物品模型
        poseStack.pushPose();
        poseStack.translate(0.5F, 0.5F, 0.5F);
        Minecraft.getInstance().getItemRenderer().renderStatic(
                stack, ItemDisplayContext.NONE, light, OverlayTexture.NO_OVERLAY,
                poseStack, buffers, entity == null ? null : entity.level(), entity == null ? 0 : entity.getId());
        poseStack.popPose();
    }

    public static void clearTextureCache() {
        NAMED_TEXTURE_CACHE.clear();
    }
}
