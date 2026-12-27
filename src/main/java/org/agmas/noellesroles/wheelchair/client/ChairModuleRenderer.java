package org.agmas.noellesroles.wheelchair.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import org.agmas.noellesroles.wheelchair.WheelchairModuleEntity;

public final class ChairModuleRenderer extends EntityRenderer<WheelchairModuleEntity> {
    private final ItemRenderer items;
    public ChairModuleRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        items = ctx.getItemRenderer();
    }
    @Override public void render(WheelchairModuleEntity part, float yaw, float delta, PoseStack pose, MultiBufferSource buffers, int light) {
        var viewer = net.minecraft.client.Minecraft.getInstance().player;
        if (!part.isPickable()) return;
        if (!part.occupied() && (viewer == null || !viewer.isCreative() || viewer.isSpectator())) return;
        var chair = part.chair();
        if (chair == null) return;
        float bodyYaw = net.minecraft.util.Mth.rotLerp(delta, chair.yRotO, chair.getYRot());
        var local = part.anchor();
        float heading = part.heading();
        if (net.minecraft.client.Minecraft.getInstance().screen instanceof RotationScreen edit && edit.affects(part)) {
            float turn = edit.angle-edit.original;
            var pivot = edit.root.anchor();
            local = local.subtract(pivot).yRot((float)Math.toRadians(-turn)).add(pivot);
            heading += turn;
        }
        var body = chair.bodyPose(delta);
        var anchor = body.world(chair.getPosition(delta), bodyYaw, local);
        var offset = anchor.subtract(part.getPosition(delta));
        pose.pushPose();
        pose.translate(offset.x, offset.y, offset.z);
        pose.mulPose(Axis.YP.rotationDegrees(-bodyYaw));
        pose.mulPose(body.rotation());
        draw(items, part.getItem(), part.displaySize(), heading, part.aimPitch(), pose, buffers, light, part.level());
        pose.popPose();
    }
    /** 车架物品模型的中心位于车架原点上方半格，预览与世界共用。 */
    public static void drawBicycleFrame(ItemRenderer items, PoseStack pose, MultiBufferSource buffers,
                                         int light, net.minecraft.world.level.Level level) {
        pose.pushPose();
        pose.translate(0, .5, 0);
        items.renderStatic(new net.minecraft.world.item.ItemStack(org.agmas.noellesroles.init.ModItems.BICYCLE_FRAME),
            ItemDisplayContext.FIXED, light, OverlayTexture.NO_OVERLAY, pose, buffers, level, 0);
        pose.popPose();
    }

    static void draw(ItemRenderer items, net.minecraft.world.item.ItemStack stack, float size, float yaw,
                     PoseStack pose, MultiBufferSource buffers, int light, net.minecraft.world.level.Level level) {
        draw(items,stack,size,yaw,0,pose,buffers,light,level);
    }
    private static void draw(ItemRenderer items, net.minecraft.world.item.ItemStack stack, float size, float yaw, float pitch,
                     PoseStack pose, MultiBufferSource buffers, int light, net.minecraft.world.level.Level level) {
        pose.pushPose();
        pose.translate(0, size / 2, 0);
        pose.mulPose(Axis.YP.rotationDegrees(-yaw));
        pose.mulPose(Axis.XP.rotationDegrees(pitch));
        var module = stack.get(org.agmas.noellesroles.ModDataComponentTypes.CHAIR_MODULE);
        if (stack.is(org.agmas.noellesroles.init.ModItems.CHAIR_PROPELLER) && module != null && module.enabled()) {
            // 使用实时时钟，工作室暂停世界时仍绕局部竖轴旋转。
            pose.mulPose(Axis.YP.rotationDegrees((net.minecraft.Util.getMillis() % 600L) * .6f));
        }
        float scale = size / .34f;
        pose.scale(scale, scale, scale);
        items.renderStatic(stack, ItemDisplayContext.FIXED, light, OverlayTexture.NO_OVERLAY, pose, buffers, level, 0);
        pose.popPose();
    }
    @Override public ResourceLocation getTextureLocation(WheelchairModuleEntity part) { return TextureAtlas.LOCATION_BLOCKS; }
}
