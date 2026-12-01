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
import com.mojang.math.Axis;
import io.wifi.starrailexpress.plush.PlushMountSlot;
import io.wifi.starrailexpress.plush.PlushPoseConfig;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.item.ItemStack;

/**
 * 玩家身上的 Fumo 穿戴渲染层（头上 / 左肩 / 右肩）。
 * <p>
 * 物品与姿势都通过 {@link PlushPoseClientApi} 按「显示皮肤拥有者」解析，
 * 因而别人变形成带有该 Fumo 的玩家时，外观、佩戴位置与姿势全部自动同步且保持不变。
 */
@Environment(EnvType.CLIENT)
public final class PlushWearableFeatureRenderer
        extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {

    private static final float HEAD_ANCHOR_Y = 0.50F;
    private static final float HEAD_BASE_SCALE = 0.58F;
    private static final float SHOULDER_ANCHOR_X = 0.38F;
    private static final float SHOULDER_ANCHOR_Y = 0.00F;
    private static final float SHOULDER_BASE_SCALE = 0.46F;

    public PlushWearableFeatureRenderer(
            RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> renderer) {
        super(renderer);
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource bufferSource, int light,
            AbstractClientPlayer entity, float limbSwing, float limbSwingAmount,
            float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        if (!PlushPoseClientApi.shouldConsiderWearableLayer()) {
            return;
        }
        boolean preview = PlushPoseClientApi.isRenderingPreview(entity);
        if (!preview && (entity.isInvisible() || entity.isSpectator())) {
            return;
        }

        PlushPoseConfig pose = PlushPoseClientApi.getDisplayedPose(entity);
        PlushMountSlot slot = pose.slot();
        if (!slot.isBodyMounted()) {
            return;
        }

        ItemStack stack = PlushPoseClientApi.getDisplayedWearableStack(entity);
        if (stack.isEmpty()) {
            return;
        }

        poseStack.pushPose();
        float baseScale;
        if (slot == PlushMountSlot.HEAD) {
            this.getParentModel().getHead().translateAndRotate(poseStack);
            // PlayerModel 空间 +Y 向下、-Z 朝前、-X 为右肩；绕 Z 转 180° 后 +Y 向上、-Z 仍朝前、+X 为右、-X 为左
            poseStack.mulPose(Axis.ZP.rotationDegrees(180.0F));
            poseStack.translate(0.0F, HEAD_ANCHOR_Y, 0.0F);
            baseScale = HEAD_BASE_SCALE;
        } else {
            this.getParentModel().body.translateAndRotate(poseStack);
            poseStack.mulPose(Axis.ZP.rotationDegrees(180.0F));
            float shoulderX = slot == PlushMountSlot.RIGHT_SHOULDER ? SHOULDER_ANCHOR_X : -SHOULDER_ANCHOR_X;
            poseStack.translate(shoulderX, SHOULDER_ANCHOR_Y, 0.0F);
            baseScale = SHOULDER_BASE_SCALE;
        }

        // 用户自定义整体偏移 / 旋转 / 缩放（+X 向玩家右侧，+Y 向上，-Z 朝玩家前方）
        if (pose.offsetX() != 0.0F || pose.offsetY() != 0.0F || pose.offsetZ() != 0.0F) {
            poseStack.translate(pose.offsetX(), pose.offsetY(), pose.offsetZ());
        }
        if (pose.rotY() != 0.0F) {
            poseStack.mulPose(Axis.YP.rotationDegrees(pose.rotY()));
        }
        if (pose.rotX() != 0.0F) {
            poseStack.mulPose(Axis.XP.rotationDegrees(pose.rotX()));
        }
        if (pose.rotZ() != 0.0F) {
            poseStack.mulPose(Axis.ZP.rotationDegrees(pose.rotZ()));
        }

        float finalScale = baseScale * pose.scale();
        poseStack.scale(finalScale, finalScale, finalScale);
        // 把 [0,1]^3 的 Fumo 底面中心对齐到锚点原点
        poseStack.translate(-0.5F, 0.0F, -0.5F);

        PlushModelRenderer.renderUnitFumo(stack, pose, poseStack, bufferSource, light, entity);
        poseStack.popPose();
    }
}
