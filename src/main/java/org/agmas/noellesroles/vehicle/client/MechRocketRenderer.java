package org.agmas.noellesroles.vehicle.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.vehicle.MechRocket;
import org.agmas.noellesroles.vehicle.Vehicles;

/** 弹头朝模型 +Z 端，尾翼随弹体自旋。渲染用物品不参与弹药结算。 */
final class MechRocketRenderer extends EntityRenderer<MechRocket> {
    private final ItemRenderer items;
    private final ItemStack model = new ItemStack(Vehicles.ROCKET_ITEM);

    MechRocketRenderer(EntityRendererProvider.Context context) {
        super(context);
        items = context.getItemRenderer();
    }

    @Override public void render(MechRocket rocket, float yaw, float partial, PoseStack pose,
                                 MultiBufferSource buffers, int light) {
        var velocity = rocket.getDeltaMovement();
        pose.pushPose();
        pose.mulPose(Axis.YP.rotation((float) Math.atan2(velocity.x, velocity.z)));
        pose.mulPose(Axis.XP.rotation((float) -Math.atan2(velocity.y, velocity.horizontalDistance())));
        pose.mulPose(Axis.ZP.rotation((rocket.tickCount + partial) * .31f));
        int lit = LightTexture.pack(Math.max(10, LightTexture.block(light)), LightTexture.sky(light));
        items.renderStatic(model, ItemDisplayContext.NONE, lit, OverlayTexture.NO_OVERLAY,
                pose, buffers, rocket.level(), rocket.getId());
        pose.popPose();
        super.render(rocket, yaw, partial, pose, buffers, light);
    }

    @Override public ResourceLocation getTextureLocation(MechRocket rocket) { return TextureAtlas.LOCATION_BLOCKS; }
}
