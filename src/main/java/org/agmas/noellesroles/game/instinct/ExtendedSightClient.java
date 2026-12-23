package org.agmas.noellesroles.game.instinct;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.client.SREClient;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** 只补画普通玩家模型，保留深度测试，不向世界插入实体，也不使用直觉描边缓冲区。 */
@Environment(EnvType.CLIENT)
public final class ExtendedSightClient {
    private static final Set<UUID> rendered = new HashSet<>();
    private static final Map<UUID, RemotePlayer> distant = new HashMap<>();
    private static ClientLevel world;
    private static double radius;
    private static int age;

    private ExtendedSightClient() {}

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(InstinctPositions.Visible.ID,
                (packet, context) -> receive(context.client(), packet.positions()));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> clear());
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (world != null && (world != client.level || !eligible(client) || ++age > 3 * InstinctRange.UPDATE_TICKS)) clear();
        });
        ClientEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            if (world == level && entity instanceof AbstractClientPlayer) distant.remove(entity.getUUID());
        });
        WorldRenderEvents.START.register(context -> rendered.clear());
        WorldRenderEvents.AFTER_ENTITIES.register(ExtendedSightClient::render);
    }

    public static void markRendered(UUID id) {
        if (world != null) rendered.add(id);
    }

    private static boolean eligible(Minecraft client) {
        var game = SREClient.gameComponent;
        return client.player != null && client.level != null && game != null
                && game.getGameStatus() == SREGameWorldComponent.GameStatus.ACTIVE
                && InstinctAccess.hasSight(game, client.player);
    }

    private static void clear() {
        world = null;
        distant.clear();
        rendered.clear();
    }

    private static void receive(Minecraft client, InstinctPositions packet) {
        if (world != client.level) clear();
        if (!(packet.radius() > 0) || !eligible(client)) {
            clear();
            return;
        }
        world = client.level;
        radius = packet.radius();
        age = 0;
        Set<UUID> current = new HashSet<>();
        for (var entry : packet.entries()) {
            var info = client.player.connection.getPlayerInfo(entry.id());
            if (info == null || entry.id().equals(client.player.getUUID()) || world.getEntities().get(entry.id()) != null) continue;
            current.add(entry.id());
            RemotePlayer player = distant.computeIfAbsent(entry.id(), id -> {
                var remote = new RemotePlayer(world, info.getProfile());
                remote.setPos(entry.position());
                return remote;
            });
            Vec3 delta = entry.position().subtract(player.position());
            player.setOldPosAndRot();
            player.setPos(entry.position());
            if (delta.lengthSqr() > 64) player.setOldPosAndRot();
            else if (delta.horizontalDistanceSqr() > .001) {
                float yaw = (float) Math.toDegrees(Math.atan2(-delta.x, delta.z));
                player.yBodyRotO = player.yBodyRot;
                player.yHeadRotO = player.yHeadRot;
                player.setYRot(yaw);
                player.setYBodyRot(yaw);
                player.setYHeadRot(yaw);
            }
        }
        distant.keySet().retainAll(current);
    }

    private static void render(WorldRenderContext context) {
        Minecraft client = Minecraft.getInstance();
        if (world == null || context.world() != world || !eligible(client) || context.camera().getEntity() != client.player
                || context.camera().getFluidInCamera() != FogType.NONE) return;
        float partial = context.tickCounter().getGameTimeDeltaPartialTick(false);
        float progress = Math.min(1, (age + partial) / InstinctRange.UPDATE_TICKS);
        for (var player : world.players()) {
            if (player != client.player && !rendered.contains(player.getUUID())) draw(context, client, player, partial);
        }
        for (var player : distant.values()) {
            UUID id = player.getUUID();
            if (world.getEntities().get(id) == null && client.player.connection.getPlayerInfo(id) != null) {
                draw(context, client, player, progress);
            }
        }
    }

    private static void draw(WorldRenderContext context, Minecraft client, AbstractClientPlayer player, float partial) {
        if (player.isSpectator() || !player.isAlive() || player.isInvisibleTo(client.player)
                || InstinctAccess.hiddenFromRange(SREClient.gameComponent, player)) return;
        Vec3 pos = player.getPosition(partial);
        if (!InstinctRange.contains(radius, pos.x - client.player.getX(), pos.z - client.player.getZ())) return;
        Vec3 camera = context.camera().getPosition();
        Vec3 offset = pos.subtract(camera);
        Vector3f center = context.positionMatrix().transformPosition(offset.toVector3f());
        if (center.z >= 0 || Math.abs(center.x * context.projectionMatrix().m00()) > 2 - center.z
                || Math.abs(center.y * context.projectionMatrix().m11()) > 2 - center.z) return;
        // 复核插值位置和当前镜头之间的遮挡，防止转弯或移动时旧快照越过墙面。
        Vec3 body = pos.add(0, player.getBbHeight() * .5, 0);
        if (world.clip(new ClipContext(camera, body, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE,
                client.player)).getType() != HitResult.Type.MISS) return;

        // 仅在超过远裁剪面时等比收至远平面内，仍位于已渲染地形之后。
        float scale = Math.min(1, (client.gameRenderer.getDepthFar() - 3) / -center.z);
        var pose = context.matrixStack();
        float fogStart = RenderSystem.getShaderFogStart(), fogEnd = RenderSystem.getShaderFogEnd();
        pose.pushPose();
        try {
            pose.translate(offset.x * scale, offset.y * scale, offset.z * scale);
            pose.scale(scale, scale, scale);
            // 只扩展这批模型的视距雾，不改变场景雾或光照；未收到区块光照时使用观察者环境光。
            float end = (float) Math.max(fogEnd, radius + 16);
            RenderSystem.setShaderFogStart(Math.max(fogStart, end * .85f));
            RenderSystem.setShaderFogEnd(end);
            var lightPos = world.hasChunkAt(player.blockPosition()) ? player.blockPosition() : client.player.blockPosition();
            int light = LevelRenderer.getLightColor(world, lightPos);
            var renderer = client.getEntityRenderDispatcher().getRenderer(player);
            renderer.render(player, player.getYRot(), partial, pose, Buffers.SOURCE, light);
            Buffers.SOURCE.endBatch();
        } finally {
            RenderSystem.setShaderFogStart(fogStart);
            RenderSystem.setShaderFogEnd(fogEnd);
            pose.popPose();
        }
    }

    private static final class Buffers {
        static final MultiBufferSource.BufferSource SOURCE = MultiBufferSource.immediate(new ByteBufferBuilder(65536));
    }
}
