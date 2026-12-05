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

package org.agmas.noellesroles.client.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexBuffer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.train.TrainModel;
import org.agmas.noellesroles.game.train.TrainModelStore;
import io.wifi.starrailexpress.index.TMMSounds;
import org.agmas.noellesroles.packet.TrainPackets;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 客户端列车投影：模型按 RenderType 烘成静态 VBO，运行时只平移 PoseStack，
 * 与场景预览渲染器一样不在每帧逐方块绘制；位置由双方游戏刻直接插值，不收位置包。
 */
public final class TrainProjectionRenderer {
    private static final float PROJECTION_ALPHA = 0.82F;
    private static final double HORN_RANGE_SQ = 48.0D * 48.0D;
    private static final int HORN_INTERVAL_TICKS = 200;
    /** 发车后延迟 1 秒再开始淡入轰鸣声，让汽笛先响完。 */
    private static final long RUMBLE_DELAY_TICKS = 20L;

    private record Mesh(RenderType type, VertexBuffer vbo) {
    }

    private record Model(List<Mesh> meshes, int width, int height, int depth) {
    }

    private static final class Active {
        final int id;
        final String model;
        final Vec3 start;
        final Vec3 end;
        final long startTick;
        final long duration;
        final int yaw;
        final boolean preview;
        long nextHorn;
        boolean initialHornPlayed;

        Active(TrainPackets.SpawnS2C packet) {
            this.id = packet.id();
            this.model = packet.model();
            this.start = packet.start();
            this.end = packet.end();
            this.startTick = packet.startTick();
            this.duration = Math.max(1L, packet.duration());
            this.yaw = packet.yaw();
            this.preview = packet.preview();
            this.nextHorn = this.startTick + HORN_INTERVAL_TICKS;
        }

        Vec3 position(long gameTime, float partialTick) {
            double progress = ((double) gameTime + partialTick - startTick) / duration;
            return start.lerp(end, Mth.clamp(progress, 0.0D, 1.0D));
        }
    }

    private static final Map<String, Model> MODELS = new HashMap<>();
    private static final Set<String> PENDING = new HashSet<>();
    private static final List<Active> ACTIVE = new ArrayList<>();
    private static BlockPos selectionMin;
    private static BlockPos selectionMax;

    private TrainProjectionRenderer() {
    }

    public static void register() {
        WorldRenderEvents.AFTER_TRANSLUCENT.register(TrainProjectionRenderer::render);
        ClientTickEvents.END_CLIENT_TICK.register(TrainProjectionRenderer::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> clear());
    }

    /** 服务端按需下发的模型数据：只烘一次，之后按 ID 复用。 */
    public static void onModelData(TrainPackets.ModelDataS2C packet) {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null) {
            return;
        }
        TrainModel model = TrainModelStore.decode(packet.data(), client.level.registryAccess());
        if (model == null) {
            PENDING.remove(packet.model());
            return;
        }
        List<TrainModel.BlockEntry> blocks = model.blocks();
        Map<RenderType, List<TrainModel.BlockEntry>> byType = new LinkedHashMap<>();
        for (TrainModel.BlockEntry entry : blocks) {
            if (entry.state().getRenderShape() != RenderShape.MODEL) {
                continue;
            }
            RenderType type = ItemBlockRenderTypes.getRenderType(entry.state(), false);
            byType.computeIfAbsent(type, ignored -> new ArrayList<>()).add(entry);
        }
        List<Mesh> meshes = new ArrayList<>();
        if (!byType.isEmpty()) {
            List<Map.Entry<RenderType, List<TrainModel.BlockEntry>>> entries = List.copyOf(byType.entrySet());
            buildMeshes(entries, meshes);
        }
        Model built = new Model(meshes, model.width(), model.height(), model.depth());
        PENDING.remove(packet.model());
        if (RenderSystem.isOnRenderThread()) {
            replaceModel(packet.model(), built);
        } else {
            RenderSystem.recordRenderCall(() -> replaceModel(packet.model(), built));
        }
    }

    private static void replaceModel(String id, Model model) {
        Model old = MODELS.put(id, model);
        if (old != null) {
            for (Mesh mesh : old.meshes()) {
                mesh.vbo().close();
            }
        }
    }

    private static void buildMeshes(List<Map.Entry<RenderType, List<TrainModel.BlockEntry>>> entries,
            List<Mesh> output) {
        RenderSystem.recordRenderCall(() -> {
            BlockRenderDispatcher dispatcher = Minecraft.getInstance().getBlockRenderer();
            for (Map.Entry<RenderType, List<TrainModel.BlockEntry>> entry : entries) {
                RenderType type = entry.getKey();
                BufferBuilder builder = Tesselator.getInstance().begin(type.mode(), type.format());
                PoseStack poseStack = new PoseStack();
                for (TrainModel.BlockEntry block : entry.getValue()) {
                    poseStack.pushPose();
                    poseStack.translate(block.x(), block.y(), block.z());
                    dispatcher.getModelRenderer().renderModel(poseStack.last(), builder, block.state(),
                            dispatcher.getBlockModel(block.state()), 1.0F, 1.0F, 1.0F,
                            0x00F000F0, OverlayTexture.NO_OVERLAY);
                    poseStack.popPose();
                }
                try (MeshData mesh = builder.buildOrThrow()) {
                    VertexBuffer vbo = new VertexBuffer(VertexBuffer.Usage.STATIC);
                    vbo.bind();
                    vbo.upload(mesh);
                    VertexBuffer.unbind();
                    output.add(new Mesh(type, vbo));
                }
            }
        });
    }

    /** 发车包：模型已缓存就直接加入，否则先请求一次。 */
    public static void onSpawn(TrainPackets.SpawnS2C packet) {
        ACTIVE.removeIf(train -> train.id == packet.id());
        Active active = new Active(packet);
        ACTIVE.add(active);
        if (!MODELS.containsKey(packet.model()) && !PENDING.contains(packet.model())) {
            PENDING.add(packet.model());
            ClientPlayNetworking.send(new TrainPackets.ModelRequestC2S(packet.model()));
        }
    }

    public static void onDespawn(TrainPackets.DespawnS2C packet) {
        ACTIVE.removeIf(train -> train.id == packet.id());
    }

    public static void onSelection(TrainPackets.SelectionS2C packet) {
        selectionMin = packet.min();
        selectionMax = packet.max();
    }

    private static void tick(Minecraft client) {
        if (client.level == null || client.player == null) {
            return;
        }
        long now = client.level.getGameTime();
        // 到达终点即移除，不再留 1 秒余量：车尾越过终点的瞬间投影就该消失。
        ACTIVE.removeIf(train -> now - train.startTick >= train.duration);
        if (!PENDING.isEmpty()) {
            for (String model : PENDING) {
                ClientPlayNetworking.send(new TrainPackets.ModelRequestC2S(model));
            }
        }
        // 轰鸣声要等汽笛响过之后才淡入；用带最小车龄的判断，避免列车一出现就隆隆响。
        boolean near = hasTrainNear(client, now, RUMBLE_DELAY_TICKS);
        TrainRumbleSound.update(near);

        for (Active train : ACTIVE) {
            boolean horn = false;
            if (!train.initialHornPlayed) {
                // 预览车没有服务端汽笛包，首次出现时在本地立刻鸣笛。
                train.initialHornPlayed = true;
                horn = true;
            } else if (train.preview && now >= train.nextHorn) {
                train.nextHorn = now + HORN_INTERVAL_TICKS;
                horn = true;
            }
            if (horn && train.preview) {
                Vec3 hornPos = train.position(now, 0.0F);
                if (hornPos.distanceToSqr(client.player.position()) <= HORN_RANGE_SQ) {
                    client.level.playSound(client.player, hornPos.x, hornPos.y, hornPos.z,
                            TMMSounds.AMBIENT_TRAIN_HORN, SoundSource.AMBIENT, 100.0F, 1.0F);
                }
            }
        }
    }

    /** 客户端是否有运行中的列车在玩家附近（含本地预览）。 */
    public static boolean hasTrainNear(Minecraft client, long gameTime) {
        return hasTrainNear(client, gameTime, 0L);
    }

    private static boolean hasTrainNear(Minecraft client, long gameTime, long minAgeTicks) {
        if (client.player == null) {
            return false;
        }
        Vec3 player = client.player.position();
        for (Active train : ACTIVE) {
            if (gameTime - train.startTick < minAgeTicks) {
                continue;
            }
            if (train.position(gameTime, 0.0F).distanceToSqr(player) <= HORN_RANGE_SQ) {
                return true;
            }
        }
        return false;
    }

    private static void render(WorldRenderContext context) {
        if (ACTIVE.isEmpty() && selectionMin == null) {
            return;
        }
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || context.consumers() == null) {
            return;
        }
        long now = client.level.getGameTime();
        float partial = context.tickCounter().getGameTimeDeltaPartialTick(false);
        Vec3 camera = context.camera().getPosition();

        for (Active train : ACTIVE) {
            Model model = MODELS.get(train.model);
            if (model == null || model.meshes().isEmpty()) {
                continue;
            }
            Vec3 pos = train.position(now, partial);
            // 以 LevelRenderer 已同步好的世界视图矩阵为基准，只叠加列车自身的平移与朝向，
            // 不复用共享 PoseStack 的当前状态，投影因此不随玩家视角改变。
            Matrix4f matrix = new Matrix4f(RenderSystem.getModelViewMatrix());
            matrix.translate((float) (pos.x - camera.x), (float) (pos.y - camera.y), (float) (pos.z - camera.z));
            matrix.rotate(com.mojang.math.Axis.YP.rotationDegrees(train.yaw));
            matrix.translate(-model.width() * 0.5F, 0.0F, -model.depth() * 0.5F);
            for (Mesh mesh : model.meshes()) {
                mesh.type().setupRenderState();
                RenderSystem.enableBlend();
                RenderSystem.defaultBlendFunc();
                RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, PROJECTION_ALPHA);
                mesh.vbo().bind();
                mesh.vbo().drawWithShader(matrix, context.projectionMatrix(), RenderSystem.getShader());
                VertexBuffer.unbind();
                mesh.type().clearRenderState();
            }
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            RenderSystem.disableBlend();
        }

        PoseStack poseStack = context.matrixStack();
        if (selectionMin != null && selectionMax != null && poseStack != null) {
            poseStack.pushPose();
            poseStack.translate(-camera.x, -camera.y, -camera.z);
            AABB box = new AABB(selectionMin.getX(), selectionMin.getY(), selectionMin.getZ(),
                    selectionMax.getX() + 1, selectionMax.getY() + 1, selectionMax.getZ() + 1).inflate(0.02D);
            LevelRenderer.renderLineBox(poseStack, context.consumers().getBuffer(RenderType.lines()),
                    box, 0.2F, 0.9F, 1.0F, 0.9F);
            poseStack.popPose();
        }
    }

    private static void clear() {
        PENDING.clear();
        ACTIVE.clear();
        selectionMin = null;
        selectionMax = null;
        TrainRumbleSound.stop();
        if (RenderSystem.isOnRenderThread()) {
            releaseModels();
        } else {
            RenderSystem.recordRenderCall(TrainProjectionRenderer::releaseModels);
        }
    }

    private static void releaseModels() {
        for (Model model : MODELS.values()) {
            for (Mesh mesh : model.meshes()) {
                mesh.vbo().close();
            }
        }
        MODELS.clear();
    }
}
