package org.agmas.noellesroles.game.modes.breach.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import org.agmas.noellesroles.game.modes.breach.BreachNet.Phase;

/** 近处用原版蓝色轮廓，远处由服务端只向同队同步的坐标补绘。 */
public final class TeamSight {
    public static final int BLUE = 0xff398dff;
    private static final ResourceLocation WHITE = ResourceLocation.fromNamespaceAndPath("starrailexpress",
            "textures/entity/disguise/disguise_skin_white.png");
    private TeamSight() {}

    public static boolean participant(Entity entity) {
        return entity instanceof AbstractClientPlayer && BreachClient.active() && !entity.isSpectator()
                && BreachClient.lineup.contains(entity.getStringUUID());
    }

    public static boolean ally(Entity other) {
        if (!participant(other) || other.isInvisible() || BreachClient.phase() == Phase.DRAFT) return false;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || other == mc.player || other == mc.getCameraEntity()) return false;
        var self = BreachClient.lineup.getCompound(mc.player.getStringUUID());
        var target = BreachClient.lineup.getCompound(other.getStringUUID());
        return self.contains("team") && target.getInt("team") == self.getInt("team");
    }

    static void markers(WorldRenderContext ctx) {
        var mc = Minecraft.getInstance();
        if (!BreachClient.active() || BreachClient.phase() == Phase.DRAFT || mc.level == null || mc.options.hideGui) return;
        int[] allies = BreachClient.state.getIntArray("allies");
        if (allies.length == 0 || ctx.matrixStack() == null || ctx.consumers() == null) return;
        var ps = ctx.matrixStack();
        var eye = ctx.camera().getPosition();
        var buffer = ctx.consumers().getBuffer(RenderType.textSeeThrough(WHITE));
        for (int i=0; i+4<allies.length; i+=5) {
            var entity = mc.level.getEntity(allies[i]);
            if (entity != null && !ally(entity)) continue;
            double x = allies[i+1]/32.0, y = allies[i+2]/32.0, z = allies[i+3]/32.0;
            float h = allies[i+4]/100f;
            if (entity != null) {
                var pos = entity.getPosition(ctx.tickCounter().getGameTimeDeltaPartialTick(false));
                x = pos.x; y = pos.y; z = pos.z;
            }
            double distance = eye.distanceToSqr(x,y,z);
            if (distance < 1) continue;
            ps.pushPose();
            ps.translate(x-eye.x,y+h+.18-eye.y,z-eye.z);
            ps.mulPose(ctx.camera().rotation());
            float size = (float)Math.clamp(Math.sqrt(distance)*.005, .09, .55);
            rect(buffer,ps.last(),-size,0,size,size*.28f,BLUE);
            rect(buffer,ps.last(),-size*.53f,-size*.28f,size*.53f,0,BLUE);
            if (entity == null || distance > 64*64) {
                float feet = -h-.18f;
                rect(buffer,ps.last(),-.12f,feet+h*.75f,.12f,feet+h*.93f,BLUE);
                rect(buffer,ps.last(),-.21f,feet+h*.38f,.21f,feet+h*.75f,BLUE);
                rect(buffer,ps.last(),-.15f,feet,-.02f,feet+h*.38f,BLUE);
                rect(buffer,ps.last(),.02f,feet,.15f,feet+h*.38f,BLUE);
            }
            ps.popPose();
        }
    }

    private static void rect(VertexConsumer out, PoseStack.Pose pose, float x, float y, float x2, float y2, int color) {
        out.addVertex(pose,x,y,0).setColor(color).setUv(0,0).setLight(LightTexture.FULL_BRIGHT);
        out.addVertex(pose,x2,y,0).setColor(color).setUv(1,0).setLight(LightTexture.FULL_BRIGHT);
        out.addVertex(pose,x2,y2,0).setColor(color).setUv(1,1).setLight(LightTexture.FULL_BRIGHT);
        out.addVertex(pose,x,y2,0).setColor(color).setUv(0,1).setLight(LightTexture.FULL_BRIGHT);
    }
}
