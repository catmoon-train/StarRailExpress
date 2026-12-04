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

package org.agmas.noellesroles.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import org.agmas.noellesroles.content.entity.MatchBallEntity;

/**
 * 比赛用球 3D 实体渲染器：使用 3D 物品模型渲染并随真实移动/滚动角度旋转。
 */
public class MatchBallRenderer extends EntityRenderer<MatchBallEntity> {
    private final ItemRenderer itemRenderer;

    public MatchBallRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.itemRenderer = ctx.getItemRenderer();
        this.shadowRadius = 0.22F;
    }

    @Override
    public void render(MatchBallEntity entity, float yaw, float tickDelta, PoseStack matrices,
            MultiBufferSource buffers, int light) {
        matrices.pushPose();
        matrices.translate(0.0D, 0.22D, 0.0D);
        matrices.mulPose(Axis.YP.rotationDegrees(-entity.getVisualYaw()));
        float roll = Mth.lerp(tickDelta, entity.prevRollAngle, entity.rollAngle);
        matrices.mulPose(Axis.XP.rotationDegrees(roll));
        matrices.scale(0.75F, 0.75F, 0.75F);
        this.itemRenderer.renderStatic(entity.getItem(), ItemDisplayContext.FIXED, light,
                OverlayTexture.NO_OVERLAY, matrices, buffers, entity.level(), entity.getId());
        matrices.popPose();
        super.render(entity, yaw, tickDelta, matrices, buffers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(MatchBallEntity entity) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}
