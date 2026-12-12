package org.agmas.noellesroles.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.util.ClientSkinCache;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMProperties;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.Util;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.Input;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.agmas.noellesroles.packet.ZhangAngelLampActionC2SPacket;
import org.agmas.noellesroles.packet.ZhangAngelLampStateS2CPacket;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** 张天使「融入电中」客户端状态、灯内观察视角与皮肤覆盖层渲染。 */
@Environment(EnvType.CLIENT)
public final class ZhangAngelLampClient {
    private static final float BASE_U0 = 8.0F / 64.0F;
    private static final float BASE_V0 = 8.0F / 64.0F;
    private static final float BASE_U1 = 16.0F / 64.0F;
    private static final float BASE_V1 = 16.0F / 64.0F;
    private static final float HAT_U0 = 40.0F / 64.0F;
    private static final float HAT_V0 = 8.0F / 64.0F;
    private static final float HAT_U1 = 48.0F / 64.0F;
    private static final float HAT_V1 = 16.0F / 64.0F;
    private static final float SKIN_OUTSET_BASE = 0.006F;
    private static final float SKIN_OUTSET_HAT = 0.011F;
    private static final double CAMERA_OUTSET = 0.15D;
    private static final long TOGGLE_COOLDOWN_MS = 200L;
    private static final double FACE_EPS = 1.0e-4D;

    private static final Map<UUID, MergedLampEntry> ACTIVE_LAMPS = new ConcurrentHashMap<>();
    private static ClientLevel lastLevel;
    private static float cameraYaw;
    private static float cameraPitch;
    private static long lastLocalToggleMs;
    private static boolean registered;

    private ZhangAngelLampClient() {
    }

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        ClientPlayNetworking.registerGlobalReceiver(ZhangAngelLampStateS2CPacket.ID, (packet, context) -> {
            var connection = context.client().getConnection();
            context.client().execute(() -> {
                if (connection == null || context.client().getConnection() != connection) {
                    return;
                }
                handleStatePacket(context.client(), packet);
            });
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> clear());
        ClientTickEvents.END_CLIENT_TICK.register(ZhangAngelLampClient::tick);
        WorldRenderEvents.AFTER_ENTITIES.register(ZhangAngelLampClient::renderMergedLamps);
    }

    private static void handleStatePacket(Minecraft client, ZhangAngelLampStateS2CPacket packet) {
        if (client.level == null) {
            return;
        }
        lastLevel = client.level;
        if (!packet.active()) {
            ACTIVE_LAMPS.remove(packet.playerUuid());
            return;
        }
        boolean wasLocalMerged = client.player != null && packet.playerUuid().equals(client.player.getUUID())
                && ACTIVE_LAMPS.containsKey(packet.playerUuid());
        ACTIVE_LAMPS.put(packet.playerUuid(), new MergedLampEntry(
                packet.playerUuid(), packet.lampPos(), packet.endGameTime(), packet.manualLitVisual()));
        if (client.player != null && packet.playerUuid().equals(client.player.getUUID()) && !wasLocalMerged) {
            initCameraOrientation(client.level, client.player, packet.lampPos());
        }
    }

    private static void initCameraOrientation(ClientLevel level, Player player, BlockPos pos) {
        Direction outDir = resolveOutwardDirection(level, pos);
        switch (outDir) {
            case NORTH -> {
                cameraYaw = 180.0F;
                cameraPitch = 5.0F;
            }
            case SOUTH -> {
                cameraYaw = 0.0F;
                cameraPitch = 5.0F;
            }
            case WEST -> {
                cameraYaw = 90.0F;
                cameraPitch = 5.0F;
            }
            case EAST -> {
                cameraYaw = -90.0F;
                cameraPitch = 5.0F;
            }
            case DOWN -> {
                cameraYaw = player.getYRot();
                cameraPitch = 15.0F;
            }
            case UP -> {
                cameraYaw = player.getYRot();
                cameraPitch = -10.0F;
            }
        }
    }

    private static void tick(Minecraft client) {
        if (client.level == null || client.level != lastLevel) {
            clear();
            lastLevel = client.level;
            return;
        }
        if (SREClient.gameComponent != null && !SREClient.gameComponent.isRunning()) {
            clear();
            lastLevel = client.level;
            return;
        }
        long now = client.level.getGameTime();
        ACTIVE_LAMPS.entrySet().removeIf(entry -> now > entry.getValue().endGameTime() + 20L);
    }

    public static void clear() {
        ACTIVE_LAMPS.clear();
        lastLevel = null;
        cameraYaw = 0.0F;
        cameraPitch = 0.0F;
        lastLocalToggleMs = 0L;
    }

    public static boolean isLocalMerged() {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.level == null || lastLevel != client.level) {
            return false;
        }
        if (!GameUtils.isPlayerAliveAndSurvival(client.player)) {
            return false;
        }
        MergedLampEntry entry = ACTIVE_LAMPS.get(client.player.getUUID());
        return entry != null && client.level.getGameTime() < entry.endGameTime();
    }

    public static boolean shouldHidePlayer(Entity entity) {
        if (!(entity instanceof Player player)) {
            return false;
        }
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || lastLevel != client.level || entity.level() != client.level) {
            return false;
        }
        MergedLampEntry entry = ACTIVE_LAMPS.get(player.getUUID());
        return entry != null && client.level.getGameTime() < entry.endGameTime();
    }

    public static boolean setupCamera(Camera camera, BlockGetter level, float partialTick) {
        Minecraft client = Minecraft.getInstance();
        if (!isLocalMerged() || client.player == null || level == null) {
            return false;
        }
        MergedLampEntry entry = ACTIVE_LAMPS.get(client.player.getUUID());
        if (entry == null) {
            return false;
        }
        BlockPos pos = entry.lampPos();
        Direction outDir = resolveOutwardDirection(level, pos);
        AABB bounds = resolveLampBounds(level, pos);
        double cx = pos.getX() + (bounds.minX + bounds.maxX) * 0.5D;
        double cy = pos.getY() + (bounds.minY + bounds.maxY) * 0.5D;
        double cz = pos.getZ() + (bounds.minZ + bounds.maxZ) * 0.5D;
        Vec3 camPos = switch (outDir) {
            case DOWN -> new Vec3(cx, pos.getY() + bounds.minY - CAMERA_OUTSET, cz);
            case UP -> new Vec3(cx, pos.getY() + bounds.maxY + CAMERA_OUTSET, cz);
            case NORTH -> new Vec3(cx, cy, pos.getZ() + bounds.minZ - CAMERA_OUTSET);
            case SOUTH -> new Vec3(cx, cy, pos.getZ() + bounds.maxZ + CAMERA_OUTSET);
            case WEST -> new Vec3(pos.getX() + bounds.minX - CAMERA_OUTSET, cy, cz);
            case EAST -> new Vec3(pos.getX() + bounds.maxX + CAMERA_OUTSET, cy, cz);
        };
        camera.setRotation(cameraYaw, cameraPitch);
        camera.setPosition(camPos);
        return true;
    }

    public static void turnCamera(double dx, double dy) {
        Minecraft client = Minecraft.getInstance();
        if (client.options == null) {
            return;
        }
        double sensitivity = client.options.sensitivity().get() * 0.6D + 0.2D;
        double scale = sensitivity * sensitivity * sensitivity * 8.0D * 0.15D;
        float yawDelta = (float) (dx * scale);
        float pitchDelta = (float) (dy * scale);
        if (client.options.invertYMouse().get()) {
            pitchDelta = -pitchDelta;
        }
        cameraYaw = Mth.wrapDegrees(cameraYaw + yawDelta);
        cameraPitch = Mth.clamp(cameraPitch + pitchDelta, -85.0F, 85.0F);
    }

    public static void modifyInputUpdate(Input input) {
        if (!isLocalMerged()) {
            return;
        }
        input.up = false;
        input.down = false;
        input.left = false;
        input.right = false;
        input.forwardImpulse = 0.0F;
        input.leftImpulse = 0.0F;
        input.jumping = false;
        input.shiftKeyDown = false;
    }

    public static boolean onMousePress(int button, int action) {
        Minecraft client = Minecraft.getInstance();
        if (!isLocalMerged() || client.screen != null) {
            return false;
        }
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT && button != GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            return false;
        }
        if (action == GLFW.GLFW_PRESS) {
            long nowMs = Util.getMillis();
            if (nowMs - lastLocalToggleMs >= TOGGLE_COOLDOWN_MS && ClientPlayNetworking.canSend(ZhangAngelLampActionC2SPacket.ID)) {
                lastLocalToggleMs = nowMs;
                ClientPlayNetworking.send(new ZhangAngelLampActionC2SPacket(ZhangAngelLampActionC2SPacket.ACTION_TOGGLE_LAMP));
            }
        }
        return true;
    }

    public static boolean onKeyPress(int key, int scanCode, int action) {
        Minecraft client = Minecraft.getInstance();
        if (!isLocalMerged() || client.screen != null) {
            return false;
        }
        var options = client.options;
        if (action == GLFW.GLFW_PRESS && (key == GLFW.GLFW_KEY_ESCAPE || options.keyShift.matches(key, scanCode))) {
            if (ClientPlayNetworking.canSend(ZhangAngelLampActionC2SPacket.ID)) {
                ClientPlayNetworking.send(new ZhangAngelLampActionC2SPacket(ZhangAngelLampActionC2SPacket.ACTION_EXIT));
            }
            return true;
        }
        return options.keyInventory.matches(key, scanCode)
                || options.keyDrop.matches(key, scanCode)
                || options.keySwapOffhand.matches(key, scanCode)
                || options.keyTogglePerspective.matches(key, scanCode)
                || options.keyJump.matches(key, scanCode);
    }

    private static Direction resolveOutwardDirection(BlockGetter level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.hasProperty(BlockStateProperties.FACING)) {
            Direction facing = state.getValue(BlockStateProperties.FACING);
            BlockPos neighborPos = pos.relative(facing);
            if (!level.getBlockState(neighborPos).isSolidRender(level, neighborPos)) {
                return facing;
            }
        }
        Direction[] order = { Direction.DOWN, Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST, Direction.UP };
        for (Direction dir : order) {
            BlockPos neighborPos = pos.relative(dir);
            if (!level.getBlockState(neighborPos).isSolidRender(level, neighborPos)) {
                return dir;
            }
        }
        return Direction.DOWN;
    }

    private static AABB resolveLampBounds(BlockGetter level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        VoxelShape shape = state.getShape(level, pos);
        if (shape.isEmpty()) {
            shape = Shapes.block();
        }
        return shape.bounds();
    }

    private static void renderMergedLamps(WorldRenderContext context) {
        Minecraft client = Minecraft.getInstance();
        ClientLevel level = client.level;
        if (level == null || lastLevel != level || ACTIVE_LAMPS.isEmpty()
                || context.matrixStack() == null || context.consumers() == null) {
            return;
        }
        long now = level.getGameTime();
        Vec3 cam = context.camera().getPosition();
        PoseStack poses = context.matrixStack();
        MultiBufferSource consumers = context.consumers();

        for (MergedLampEntry entry : ACTIVE_LAMPS.values()) {
            if (now >= entry.endGameTime()) {
                continue;
            }
            if (client.player != null && entry.playerUuid().equals(client.player.getUUID())) {
                continue;
            }
            BlockPos pos = entry.lampPos();
            if (!level.isLoaded(pos)) {
                continue;
            }
            BlockState state = level.getBlockState(pos);
            if (state.isAir()) {
                continue;
            }

            ResourceLocation skin = resolvePlayerSkin(client, level, entry.playerUuid());
            AABB bounds = resolveLampBounds(level, pos);
            boolean lit = isLampLit(state, entry);
            int light = lit ? LightTexture.FULL_BRIGHT : resolveDimLight(level, pos);
            int r = lit ? 255 : 145;
            int g = lit ? 255 : 145;
            int b = lit ? 245 : 160;

            poses.pushPose();
            poses.translate(pos.getX() - cam.x, pos.getY() - cam.y, pos.getZ() - cam.z);
            Matrix4f matrix = poses.last().pose();
            PoseStack.Pose pose = poses.last();

            VertexConsumer baseConsumer = consumers.getBuffer(RenderType.entityCutout(skin));
            emitSkinBox(baseConsumer, pose, matrix, level, pos, bounds, SKIN_OUTSET_BASE,
                    BASE_U0, BASE_V0, BASE_U1, BASE_V1, light, r, g, b);

            VertexConsumer hatConsumer = consumers.getBuffer(RenderType.entityTranslucentCull(skin));
            emitSkinBox(hatConsumer, pose, matrix, level, pos, bounds, SKIN_OUTSET_HAT,
                    HAT_U0, HAT_V0, HAT_U1, HAT_V1, light, r, g, b);
            poses.popPose();
        }
    }

    private static boolean isLampLit(BlockState state, MergedLampEntry entry) {
        if (state.hasProperty(BlockStateProperties.LIT)) {
            boolean active = !state.hasProperty(TMMProperties.ACTIVE) || state.getValue(TMMProperties.ACTIVE);
            return state.getValue(BlockStateProperties.LIT) && active;
        }
        return entry.manualLitVisual();
    }

    private static int resolveDimLight(Level level, BlockPos pos) {
        Direction out = resolveOutwardDirection(level, pos);
        return LevelRenderer.getLightColor(level, pos.relative(out));
    }

    private static ResourceLocation resolvePlayerSkin(Minecraft client, ClientLevel level, UUID uuid) {
        Player worldPlayer = level.getPlayerByUUID(uuid);
        if (worldPlayer instanceof AbstractClientPlayer acp) {
            return acp.getSkin().texture();
        }
        if (client.getConnection() != null) {
            PlayerInfo info = client.getConnection().getPlayerInfo(uuid);
            if (info != null) {
                return info.getSkin().texture();
            }
        }
        PlayerInfo cached = ClientSkinCache.getCachedPlayerInfo(uuid);
        if (cached != null) {
            return cached.getSkin().texture();
        }
        return DefaultPlayerSkin.get(uuid).texture();
    }

    private static void emitSkinBox(VertexConsumer vc, PoseStack.Pose pose, Matrix4f matrix,
            Level level, BlockPos pos, AABB bounds, float outset,
            float u0, float v0, float u1, float v1, int light, int r, int g, int b) {
        float x1 = (float) bounds.minX - outset;
        float y1 = (float) bounds.minY - outset;
        float z1 = (float) bounds.minZ - outset;
        float x2 = (float) bounds.maxX + outset;
        float y2 = (float) bounds.maxY + outset;
        float z2 = (float) bounds.maxZ + outset;

        if (!isFaceOccluded(level, pos, bounds, Direction.NORTH)) {
            quad(vc, pose, matrix, x2, y2, z1, x2, y1, z1, x1, y1, z1, x1, y2, z1,
                    u0, v0, u1, v1, light, r, g, b, 0.0F, 0.0F, -1.0F);
        }
        if (!isFaceOccluded(level, pos, bounds, Direction.SOUTH)) {
            quad(vc, pose, matrix, x1, y2, z2, x1, y1, z2, x2, y1, z2, x2, y2, z2,
                    u0, v0, u1, v1, light, r, g, b, 0.0F, 0.0F, 1.0F);
        }
        if (!isFaceOccluded(level, pos, bounds, Direction.WEST)) {
            quad(vc, pose, matrix, x1, y2, z1, x1, y1, z1, x1, y1, z2, x1, y2, z2,
                    u0, v0, u1, v1, light, r, g, b, -1.0F, 0.0F, 0.0F);
        }
        if (!isFaceOccluded(level, pos, bounds, Direction.EAST)) {
            quad(vc, pose, matrix, x2, y2, z2, x2, y1, z2, x2, y1, z1, x2, y2, z1,
                    u0, v0, u1, v1, light, r, g, b, 1.0F, 0.0F, 0.0F);
        }
        if (!isFaceOccluded(level, pos, bounds, Direction.UP)) {
            quad(vc, pose, matrix, x1, y2, z1, x1, y2, z2, x2, y2, z2, x2, y2, z1,
                    u0, v0, u1, v1, light, r, g, b, 0.0F, 1.0F, 0.0F);
        }
        if (!isFaceOccluded(level, pos, bounds, Direction.DOWN)) {
            quad(vc, pose, matrix, x1, y1, z2, x1, y1, z1, x2, y1, z1, x2, y1, z2,
                    u0, v0, u1, v1, light, r, g, b, 0.0F, -1.0F, 0.0F);
        }
    }

    private static boolean isFaceOccluded(Level level, BlockPos pos, AABB bounds, Direction dir) {
        boolean flush = switch (dir) {
            case NORTH -> bounds.minZ <= FACE_EPS;
            case SOUTH -> bounds.maxZ >= 1.0D - FACE_EPS;
            case WEST -> bounds.minX <= FACE_EPS;
            case EAST -> bounds.maxX >= 1.0D - FACE_EPS;
            case DOWN -> bounds.minY <= FACE_EPS;
            case UP -> bounds.maxY >= 1.0D - FACE_EPS;
        };
        if (!flush) {
            return false;
        }
        BlockPos neighbor = pos.relative(dir);
        return level.getBlockState(neighbor).isSolidRender(level, neighbor);
    }

    private static void quad(VertexConsumer vc, PoseStack.Pose pose, Matrix4f matrix,
            float x1, float y1, float z1, float x2, float y2, float z2,
            float x3, float y3, float z3, float x4, float y4, float z4,
            float u0, float v0, float u1, float v1, int light, int r, int g, int b,
            float nx, float ny, float nz) {
        vc.addVertex(matrix, x1, y1, z1).setColor(r, g, b, 255).setUv(u0, v0)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
        vc.addVertex(matrix, x2, y2, z2).setColor(r, g, b, 255).setUv(u0, v1)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
        vc.addVertex(matrix, x3, y3, z3).setColor(r, g, b, 255).setUv(u1, v1)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
        vc.addVertex(matrix, x4, y4, z4).setColor(r, g, b, 255).setUv(u1, v0)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
    }

    private record MergedLampEntry(UUID playerUuid, BlockPos lampPos, long endGameTime, boolean manualLitVisual) {
    }
}
