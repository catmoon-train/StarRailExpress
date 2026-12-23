package org.agmas.noellesroles.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import io.wifi.starrailexpress.settlement.client.SettlementRenderState;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.packet.GhostEyeCenterS2CPacket;
import org.agmas.noellesroles.role_data.vigilante.GhostEyeDomain;
import org.joml.Matrix4f;

/** 以杨间脚下为球心的诡域边界。相机不在球心时，近侧和远侧的雾距也与实际边界一致。 */
public final class GhostEyeFog {
    private static final int LATITUDES = 32;
    private static final int LONGITUDES = 64;
    private static final int LAYERS = 10;
    private static int ownerId;
    private static LocalPlayer participant;
    private static VertexBuffer fog;

    private GhostEyeFog() {}

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(GhostEyeCenterS2CPacket.ID, (packet, context) -> {
            participant = context.client().player;
            ownerId = packet.ownerId();
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> participant = null);
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
            if (fog != null) fog.close();
            fog = null;
        });
        WorldRenderEvents.LAST.register(GhostEyeFog::render);
    }

    private static void render(WorldRenderContext context) {
        if (participant == null) return;
        Minecraft client = Minecraft.getInstance();
        if (client.player != participant || participant.level() != context.world()
                || ModEffects.getDomainMarkLevel(participant) != GhostEyeDomain.MARK_LEVEL) {
            participant = null;
            return;
        }
        if (!(context.world().getEntity(ownerId) instanceof Player owner)) return;
        float partial = context.tickCounter().getGameTimeDeltaPartialTick(false);
        Vec3 offset = owner.getPosition(partial).subtract(context.camera().getPosition());
        Matrix4f view = new Matrix4f(context.positionMatrix()).translate((float) offset.x, (float) offset.y, (float) offset.z);
        try (SettlementRenderState ignored = new SettlementRenderState()) {
            if (fog == null) fog = buildFog();
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.enableCull();
            RenderSystem.setShaderColor(1, 1, 1, 1);
            fog.bind();
            try {
                fog.drawWithShader(view, context.projectionMatrix(), GameRenderer.getPositionColorShader());
            } finally {
                VertexBuffer.unbind();
            }
        }
    }

    /** 从外向内叠加两格厚的雾带，外缘完全不透光。仅画内表面，靠近边界回头时不会被近侧雾层糊住。 */
    private static VertexBuffer buildFog() {
        BufferBuilder mesh = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (int layer = 0; layer < LAYERS; layer++) {
            float radius = GhostEyeDomain.RADIUS - 2F * layer / LAYERS;
            // 每穿过一层增加等量的累计遮蔽，避免内侧出现突兀的实心红墙。
            int alpha = Math.round(255F / (layer + 1));
            for (int lat = 0; lat < LATITUDES; lat++) {
                for (int lon = 0; lon < LONGITUDES; lon++) {
                    vertex(mesh, lat, lon, radius, alpha);
                    vertex(mesh, lat, lon + 1, radius, alpha);
                    vertex(mesh, lat + 1, lon + 1, radius, alpha);
                    vertex(mesh, lat + 1, lon, radius, alpha);
                }
            }
        }
        VertexBuffer buffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
        buffer.bind();
        try {
            buffer.upload(mesh.buildOrThrow());
        } finally {
            VertexBuffer.unbind();
        }
        return buffer;
    }

    private static void vertex(BufferBuilder mesh, int lat, int lon, float radius, int alpha) {
        double elevation = Math.PI * (lat / (double) LATITUDES - 0.5);
        double angle = 2 * Math.PI * (lon % LONGITUDES) / LONGITUDES;
        double ring = radius * Math.cos(elevation);
        double y = radius * Math.sin(elevation);
        int red = 82 + (int) (Math.cos(elevation) * (16 * Math.sin(3 * angle + y) + 10 * Math.cos(7 * angle - y)));
        mesh.addVertex((float) (ring * Math.cos(angle)), (float) y, (float) (ring * Math.sin(angle)))
                .setColor(red, 5, 13, alpha);
    }
}
