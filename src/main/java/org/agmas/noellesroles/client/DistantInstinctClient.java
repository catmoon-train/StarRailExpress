package org.agmas.noellesroles.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.event.client.InstinctVisibility;
import io.wifi.starrailexpress.game.modes.funny.nianshou.NianSight;
import io.wifi.starrailexpress.settlement.client.SettlementRenderState;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.client.utils.InstinctManager;
import org.agmas.noellesroles.game.instinct.InstinctAccess;
import org.agmas.noellesroles.game.instinct.InstinctPositions;
import org.agmas.noellesroles.game.instinct.InstinctRange;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import java.util.UUID;

/** 不向世界添加实体。独立于原版和 Sodium 的实体可见列表，仅补画本帧缺失的直觉轮廓。 */
public final class DistantInstinctClient {
    private static final Set<UUID> outlined = new HashSet<>();
    private static final Map<UUID, Sample> distant = new HashMap<>();
    private static ClientLevel world;
    private static boolean subscribed;
    private static double radius;
    private static int age;

    private DistantInstinctClient() {}

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(InstinctPositions.ID, (packet, context) -> receive(context.client(), packet));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            subscribed = false;
            world = null;
            clear();
        });
        ClientTickEvents.END_CLIENT_TICK.register(DistantInstinctClient::tick);
        ClientEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            if (world == level && entity instanceof Player) distant.remove(entity.getUUID());
        });
        WorldRenderEvents.START.register(context -> outlined.clear());
        WorldRenderEvents.LAST.register(DistantInstinctClient::render);
    }

    public static void markOutlined(UUID id) {
        if (radius > 0) outlined.add(id);
    }

    private static void clear() {
        radius = 0;
        age = 0;
        distant.clear();
        outlined.clear();
    }

    private static boolean active(Minecraft client) {
        return client.level != null && client.player != null && client.player.isAlive()
                && SREClient.gameComponent != null
                && SREClient.gameComponent.getGameStatus() == SREGameWorldComponent.GameStatus.ACTIVE
                && (NianSight.hunter(SREClient.gameComponent, client.player) || SREClient.isInstinctEnabled());
    }

    private static void tick(Minecraft client) {
        if (world != client.level) {
            clear();
            world = client.level;
        }
        boolean enabled = active(client);
        if (enabled != subscribed && client.getConnection() != null && ClientPlayNetworking.canSend(InstinctPositions.Toggle.ID)) {
            ClientPlayNetworking.send(new InstinctPositions.Toggle(enabled));
            subscribed = enabled;
        }
        if (radius > 0 && (!enabled || ++age > 3 * InstinctRange.UPDATE_TICKS)) clear();
    }

    private static void receive(Minecraft client, InstinctPositions packet) {
        if (!subscribed || world != client.level || !active(client) || !(packet.radius() > 0)) {
            clear();
            return;
        }
        radius = packet.radius();
        age = 0;
        for (var entry : packet.entries()) {
            var info = client.player.connection.getPlayerInfo(entry.id());
            if (info == null || entry.id().equals(client.player.getUUID()) || world.getEntities().get(entry.id()) != null) continue;
            // 仅提供现有直觉回调需要的玩家视图，不进世界、不更新装备、不参与碰撞或交互。
            Sample sample = distant.computeIfAbsent(entry.id(), id -> new Sample(new RemotePlayer(world, info.getProfile())));
            sample.update(entry.position());
        }
        distant.values().removeIf(sample -> !sample.updated);
        for (Sample sample : distant.values()) sample.updated = false;
    }

    private static final class Sample {
        final RemotePlayer player;
        Vec3 previous;
        OptionalInt highlight = OptionalInt.empty();
        boolean updated;

        Sample(RemotePlayer player) { this.player = player; }

        void update(Vec3 position) {
            previous = previous == null || player.distanceToSqr(position) > 64 ? position : player.position();
            player.setPos(position);
            var viewer = Minecraft.getInstance().player;
            highlight = NianSight.hunter(SREClient.gameComponent, viewer)
                    ? NianSight.hunterOutline(SREClient.gameComponent, viewer, player, true)
                    : InstinctManager.getInstinctHighlight(player);
            updated = true;
        }
    }

    private static void render(WorldRenderContext context) {
        Minecraft client = Minecraft.getInstance();
        if (radius <= 0 || world != context.world() || !active(client)) return;
        float partial = context.tickCounter().getGameTimeDeltaPartialTick(false);
        float progress = Math.min(1, (age + partial) / InstinctRange.UPDATE_TICKS);
        BufferBuilder buffer = null;
        for (Player player : world.players()) {
            if (player == client.player || player == context.camera().getEntity() || player.isSpectator()
                    || !player.isAlive() || outlined.contains(player.getUUID())) continue;
            buffer = draw(context, client, buffer, player, player.getPosition(partial), null);
        }
        for (Sample sample : distant.values()) {
            UUID id = sample.player.getUUID();
            if (outlined.contains(id) || world.getEntities().get(id) != null || client.player.connection.getPlayerInfo(id) == null) continue;
            buffer = draw(context, client, buffer, sample.player, sample.previous.lerp(sample.player.position(), progress), sample);
        }
        if (buffer == null) return;
        try (SettlementRenderState ignored = new SettlementRenderState()) {
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();
            RenderSystem.setShaderColor(1, 1, 1, 1);
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            // LAST 已带相机矩阵；顶点已经是视图坐标，提交时不能再旋转一次。
            var view = RenderSystem.getModelViewStack();
            view.pushMatrix();
            try {
                view.identity();
                RenderSystem.applyModelViewMatrix();
                BufferUploader.drawWithShader(buffer.buildOrThrow());
            } finally {
                view.popMatrix();
                RenderSystem.applyModelViewMatrix();
            }
        }
    }

    private static BufferBuilder draw(WorldRenderContext context, Minecraft client, BufferBuilder buffer,
                                      Player target, Vec3 pos, Sample remote) {
        if (InstinctAccess.hiddenFromRange(SREClient.gameComponent, target) || target.isInvisibleTo(client.player)
                || InstinctAccess.hiddenFromInstinct(SREClient.gameComponent, client.player, target)) return buffer;
        if (!InstinctRange.contains(radius, pos.x - client.player.getX(), pos.z - client.player.getZ())) return buffer;
        Vec3 camera = context.camera().getPosition();
        Vector3f center = context.positionMatrix().transformPosition((float) (pos.x - camera.x),
                (float) (pos.y + target.getBbHeight() * .5 - camera.y), (float) (pos.z - camera.z), new Vector3f());
        float depth = -center.z;
        var projection = context.projectionMatrix();
        if (depth < .1f || Math.abs(center.x * projection.m00()) > depth + 2
                || Math.abs(center.y * projection.m11()) > depth + 2) return buffer;
        // 远端视图不写入真实实体的 UUID 高亮缓存。无颜色即不可见，不兜底透视。
        var color = remote == null ? SREClient.getCachedInstinctHighlight(target)
                : InstinctVisibility.filter(target, CloneDoctorClient.applyOutlineColor(target, remote.highlight));
        if (color.isEmpty()) return buffer;
        if (buffer == null) buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        // 沿视线等比收近，投影位置不变，绕过低视距的远裁剪面；描边最窄约一个屏幕像素。
        float scale = Math.min(1, 16 / depth);
        center.mul(scale);
        float pixel = -2 * center.z / (client.getWindow().getHeight() * projection.m11());
        float unit = Math.max(target.getBbHeight() * scale / 32, pixel * .35f);
        float half = Math.max(.55f * pixel, unit * .5f);
        int rgb = color.getAsInt() | 0xFF000000;
        for (int i = 2; i < PROFILE.length; i += 2) {
            float x0 = center.x + PROFILE[i - 2] * unit, y0 = center.y + PROFILE[i - 1] * unit;
            float x1 = center.x + PROFILE[i] * unit, y1 = center.y + PROFILE[i + 1] * unit;
            float left = Math.min(x0, x1) - half, right = Math.max(x0, x1) + half;
            float bottom = Math.min(y0, y1) - half, top = Math.max(y0, y1) + half;
            buffer.addVertex(left, bottom, center.z).setColor(rgb);
            buffer.addVertex(right, bottom, center.z).setColor(rgb);
            buffer.addVertex(right, top, center.z).setColor(rgb);
            buffer.addVertex(left, top, center.z).setColor(rgb);
        }
        return buffer;
    }

    // 正面人形外轮廓，以身体中心为原点，单位为模型像素。
    private static final int[] PROFILE = {-4, 16, 4, 16, 4, 8, 8, 8, 8, -4, 4, -4, 4, -16,
            -4, -16, -4, -4, -8, -4, -8, 8, -4, 8, -4, 16};
}
