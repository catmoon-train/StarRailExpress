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

package io.wifi.starrailexpress.mixin.client.items;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.wifi.starrailexpress.client.plush.PlushModelRenderer;
import io.wifi.starrailexpress.client.plush.PlushPoseClientApi;
import io.wifi.starrailexpress.plush.PlushMountSlot;
import io.wifi.starrailexpress.plush.PlushPoseConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.content.block.SREPlushItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 当 Fumo 设置为「手上」且带有自定义姿势/偏移/缩放时，在第一/第三人称手持渲染路径应用该配置。
 * <p>
 * 姿势按「当前显示皮肤拥有者」读取，因此变形后的玩家手持 Fumo 时同样沿用被变形玩家的姿势配置。
 */
@Mixin(ItemInHandRenderer.class)
public abstract class PlushHeldPoseMixin {

    @Inject(method = "renderItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V", at = @At("HEAD"), cancellable = true)
    private void sre$renderPosedPlushInHand(LivingEntity entity, ItemStack stack, ItemDisplayContext displayContext,
            boolean leftHanded, PoseStack poseStack, MultiBufferSource bufferSource, int light, CallbackInfo ci) {
        if (stack == null || stack.isEmpty() || !(stack.getItem() instanceof SREPlushItem)) {
            return;
        }
        if (!(entity instanceof AbstractClientPlayer clientPlayer)) {
            return;
        }
        PlushPoseConfig pose = PlushPoseClientApi.getDisplayedPose(clientPlayer);
        if (pose.slot() != PlushMountSlot.HAND || pose.isDefault()) {
            return;
        }
        RenderType renderType = PlushModelRenderer.resolveRenderType(stack);
        if (renderType == null) {
            return;
        }

        poseStack.pushPose();
        BakedModel model = Minecraft.getInstance().getItemRenderer()
                .getModel(stack, entity.level(), entity, entity.getId());
        model.getTransforms().getTransform(displayContext).apply(leftHanded, poseStack);

        float handSign = leftHanded ? -1.0F : 1.0F;
        if (pose.offsetX() != 0.0F || pose.offsetY() != 0.0F || pose.offsetZ() != 0.0F) {
            // 手持 display 自带约 0.375~0.4 缩放，适度放大偏移让滑块手感与头/肩一致
            poseStack.translate(pose.offsetX() * 1.4F * handSign, pose.offsetY() * 1.4F, pose.offsetZ() * 1.4F);
        }
        if (pose.rotY() != 0.0F) {
            poseStack.mulPose(Axis.YP.rotationDegrees(pose.rotY() * handSign));
        }
        if (pose.rotX() != 0.0F) {
            poseStack.mulPose(Axis.XP.rotationDegrees(pose.rotX()));
        }
        if (pose.rotZ() != 0.0F) {
            poseStack.mulPose(Axis.ZP.rotationDegrees(pose.rotZ() * handSign));
        }
        if (pose.scale() != 1.0F) {
            poseStack.scale(pose.scale(), pose.scale(), pose.scale());
        }
        poseStack.translate(-0.5F, -0.5F, -0.5F);

        PlushModelRenderer.renderUnitFumo(stack, pose, poseStack, bufferSource, light, entity);
        poseStack.popPose();
        ci.cancel();
    }
}
