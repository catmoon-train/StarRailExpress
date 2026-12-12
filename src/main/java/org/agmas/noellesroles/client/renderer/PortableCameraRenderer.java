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
import io.wifi.starrailexpress.client.SecurityCameraClientState;
import io.wifi.starrailexpress.client.gui.SecurityMonitorFeedRenderer;
import io.wifi.starrailexpress.content.block.CameraBlock;
import io.wifi.starrailexpress.index.TMMBlocks;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import org.agmas.noellesroles.content.entity.PortableCameraEntity;

public class PortableCameraRenderer extends EntityRenderer<PortableCameraEntity> {
    private static final BlockState CAMERA_STATE = TMMBlocks.CAMERA.defaultBlockState()
            .setValue(CameraBlock.FACING, Direction.SOUTH);

    private final BlockRenderDispatcher blockRenderer;

    public PortableCameraRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.blockRenderer = context.getBlockRenderDispatcher();
        this.shadowRadius = 0.0F;
    }

    @Override
    public void render(PortableCameraEntity entity, float yaw, float tickDelta, PoseStack matrices,
            MultiBufferSource vertexConsumers, int light) {
        if (SecurityCameraClientState.isViewingPortableCamera(entity.getId())
                && !SecurityMonitorFeedRenderer.isCapturing()) {
            return;
        }
        matrices.pushPose();
        matrices.translate(0.0D, 0.225D, 0.0D);
        matrices.mulPose(Axis.YP.rotationDegrees(180.0F - entity.getCameraYaw()));
        if (entity.getCameraPitch() != 0.0F) {
            matrices.mulPose(Axis.XP.rotationDegrees(-entity.getCameraPitch()));
        }
        matrices.translate(-0.5D, -0.2D, -0.78D);
        this.blockRenderer.renderSingleBlock(CAMERA_STATE, matrices, vertexConsumers, light, OverlayTexture.NO_OVERLAY);
        matrices.popPose();
        super.render(entity, yaw, tickDelta, matrices, vertexConsumers, light);
    }

    @Override
    @SuppressWarnings("deprecation")
    public ResourceLocation getTextureLocation(PortableCameraEntity entity) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}
