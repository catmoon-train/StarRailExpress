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

package io.wifi.starrailexpress.mapsystem.client;
import io.wifi.utils.SreI18n;

import io.wifi.starrailexpress.mapsystem.MapPackageManifest;
import io.wifi.starrailexpress.mapsystem.MapPackageRepository;
import io.wifi.starrailexpress.mapsystem.editor.MapEditorNetwork;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.client.event.CommonHudRenderCallback;

import java.util.*;

/**
 * Blender / Unity 风格 3D 地图编辑器客户端核心控制器。
 *
 * <p>
 * 负责：
 * <ul>
 *   <li>接收服务端同步的编辑会话状态与地图包列表；</li>
 *   <li>维护当前工具模式（移动 / 缩放 / 旋转 / 任务点画笔 / 方块选区 / 自由建方块）、轴向锁定（FREE/X/Y/Z）与网格吸附；</li>
 *   <li>每帧对 3D 视口内的点位、区域包围盒、XYZ 轴向手柄与六面缩放手柄执行射线拾取；</li>
 *   <li>支持 60FPS 实时 3D 拖拽预览（Grab），确认后单包提交服务端。</li>
 * </ul>
 */
@Environment(EnvType.CLIENT)
public final class MapEditorClient {

    public enum ToolMode {
        GIZMO_MOVE(SreI18n.tr("sre.auto.68d982a1cc03"), "sre.map_editor.tool.move"),
        GIZMO_RESIZE(SreI18n.tr("sre.auto.05853d9ceb10"), "sre.map_editor.tool.resize"),
        GIZMO_ROTATE(SreI18n.tr("sre.auto.79b5a6564585"), "sre.map_editor.tool.rotate"),
        TASK_BRUSH(SreI18n.tr("sre.auto.40f6f6631cee"), "sre.map_editor.tool.task"),
        BLOCK_SELECT(SreI18n.tr("sre.auto.ac99cbc6165b"), "sre.map_editor.tool.block_select"),
        FREE_BUILD(SreI18n.tr("sre.auto.8b4075ce39ec"), "sre.map_editor.tool.free_build");

        public final String fallbackName;
        public final String translationKey;

        ToolMode(String fallbackName, String translationKey) {
            this.fallbackName = fallbackName;
            this.translationKey = translationKey;
        }
    }

    public enum AxisLock {
        FREE(SreI18n.tr("sre.auto.0aaabc225418"), 0xFFFFFFFF),
        X(SreI18n.tr("sre.auto.bf3d16955fbb"), 0xFFFF4B4B),
        Y(SreI18n.tr("sre.auto.030eebaa15ad"), 0xFF5CE65C),
        Z(SreI18n.tr("sre.auto.a33411a52da1"), 0xFF4D94FF);

        public final String label;
        public final int color;

        AxisLock(String label, int color) {
            this.label = label;
            this.color = color;
        }

        public AxisLock next() {
            AxisLock[] v = values();
            return v[(ordinal() + 1) % v.length];
        }
    }

    public enum GizmoHandle {
        NONE,
        AXIS_X, AXIS_Y, AXIS_Z,
        FACE_MIN_X, FACE_MAX_X,
        FACE_MIN_Y, FACE_MAX_Y,
        FACE_MIN_Z, FACE_MAX_Z
    }

    public record TaskTypeMeta(int id, String name, int color) {
    }

    public static final List<TaskTypeMeta> TASK_TYPES = List.of(
            new TaskTypeMeta(1, SreI18n.tr("sre.auto.d595463bd199"), 0xFF44DD55),
            new TaskTypeMeta(2, SreI18n.tr("sre.auto.2ed4b39d798f"), 0xFFEA5858),
            new TaskTypeMeta(3, SreI18n.tr("sre.auto.01e051d8579a"), 0xFF8DEABD),
            new TaskTypeMeta(4, SreI18n.tr("sre.auto.5cefd44e5401"), 0xFF00FFDC),
            new TaskTypeMeta(5, SreI18n.tr("sre.auto.57260aa2c3b7"), 0xFFFFF200),
            new TaskTypeMeta(6, SreI18n.tr("sre.auto.ec2eb3259b3b"), 0xFFFF7F27),
            new TaskTypeMeta(7, SreI18n.tr("sre.auto.dab794b2183f"), 0xFFC5AE8B),
            new TaskTypeMeta(8, SreI18n.tr("sre.auto.fae92448daee"), 0xFFFFAEC9),
            new TaskTypeMeta(9, SreI18n.tr("sre.auto.354acd1e19f0"), 0xFF7EFFE4),
            new TaskTypeMeta(10, SreI18n.tr("sre.auto.4b871774dbab"), 0xFF7994FF),
            new TaskTypeMeta(11, SreI18n.tr("sre.auto.e2b2caa74ad7"), 0xFFFF88CC),
            new TaskTypeMeta(12, SreI18n.tr("sre.auto.d1cee68d1fa9"), 0xFFE0AD5B),
            new TaskTypeMeta(14, SreI18n.tr("sre.auto.50d677162296"), 0xFFB18AE6),
            new TaskTypeMeta(15, SreI18n.tr("sre.auto.6c5a3e820919"), 0xFF9966FF),
            new TaskTypeMeta(16, SreI18n.tr("sre.auto.71c67d02a32b"), 0xFFFFA500),
            new TaskTypeMeta(17, SreI18n.tr("sre.auto.063bb1bf8a07"), 0xFFC0C0C0),
            new TaskTypeMeta(18, SreI18n.tr("sre.auto.c755f71bd062"), 0xFF00B84D),
            new TaskTypeMeta(19, SreI18n.tr("sre.auto.aecbd434cc27"), 0xFFD93636),
            new TaskTypeMeta(20, SreI18n.tr("sre.auto.74db97c7c646"), 0xFFFFFFA0),
            new TaskTypeMeta(21, SreI18n.tr("sre.auto.3c149e0979d3"), 0xFFADFF2F),
            new TaskTypeMeta(22, SreI18n.tr("sre.auto.29c396bfe077"), 0xFFDAA520),
            new TaskTypeMeta(23, SreI18n.tr("sre.auto.bbacbf7db9e1"), 0xFFFFD700),
            new TaskTypeMeta(24, SreI18n.tr("sre.auto.8e5fa5623082"), 0xFFFFCC33)
    );

    private static MapEditorNetwork.MapEditorStateS2CPayload state;
    private static MapPackageManifest manifest;
    private static List<MapPackageRepository.MapSummary> mapList = List.of();
    private static MapEditorNetwork.MapOverlapConflictS2CPayload pendingConflict = null;
    private static String statusBanner = "";
    private static long statusBannerUntilMs = 0L;
    private static boolean operationBusy;
    private static String operationStatus = "";
    static boolean operationBusy() { return operationBusy; }

    private static ToolMode toolMode = ToolMode.GIZMO_MOVE;
    private static AxisLock axisLock = AxisLock.FREE;
    private static double snapStep = 1.0;
    private static int brushTaskType = 1;

    private static String hoveredObjectId = "";
    private static GizmoHandle hoveredHandle = GizmoHandle.NONE;

    // 实时 3D 抓取（Blender Grab）状态
    private static boolean grabbing = false;
    private static String grabTargetId = "";
    private static GizmoHandle grabHandle = GizmoHandle.NONE;
    private static Vec3 grabInitialAnchor = Vec3.ZERO;
    private static AABB grabInitialBox = null;
    private static double grabDistance = 8.0;
    private static Vec3 grabCurrentDelta = Vec3.ZERO;

    private static boolean initialized = false;
    private static boolean lastLeftDown = false;
    private static boolean lastRightDown = false;

    private MapEditorClient() {
    }

    public static void initialize() {
        if (initialized) return;
        initialized = true;

        ClientPlayNetworking.registerGlobalReceiver(MapEditorNetwork.MapEditorStateS2CPayload.ID, (payload, ctx) ->
                ctx.client().execute(() -> applyState(payload)));
        ClientPlayNetworking.registerGlobalReceiver(MapEditorNetwork.OperationStatus.ID, (payload, ctx) ->
                ctx.client().execute(() -> {
                    operationBusy = payload.busy();
                    operationStatus = payload.message();
                    showBanner(operationStatus);
                    if (ctx.client().screen instanceof MapEditorWorkbenchScreen wb) wb.onDataUpdated();
                }));
        ClientPlayNetworking.registerGlobalReceiver(MapEditorNetwork.MapPackageListS2CPayload.ID, (payload, ctx) ->
                ctx.client().execute(() -> {
                    mapList = payload.maps() != null ? List.copyOf(payload.maps()) : List.of();
                    if (ctx.client().screen instanceof MapEditorWorkbenchScreen wb) {
                        wb.onDataUpdated();
                    }
                }));
        ClientPlayNetworking.registerGlobalReceiver(MapEditorNetwork.MapOverlapConflictS2CPayload.ID, (payload, ctx) ->
                ctx.client().execute(() -> {
                    pendingConflict = payload;
                    showBanner(payload.summary());
                    if (ctx.client().screen instanceof MapEditorWorkbenchScreen wb) {
                        wb.onDataUpdated();
                    } else {
                        openWorkbench();
                    }
                }));
        ClientPlayNetworking.registerGlobalReceiver(MapEditorNetwork.OpenWorkbenchS2CPayload.ID, (payload, ctx) ->
                ctx.client().execute(MapEditorClient::openWorkbench));

        io.wifi.starrailexpress.mapsystem.item.MapEditorWandItem.onRightClickClient = () -> {
            if (grabbing) {
                cancelGrab();
                showBanner(SreI18n.tr("sre.auto.d56b6d4f161a"));
            } else {
                openWorkbench();
            }
        };
        io.wifi.starrailexpress.mapsystem.item.MapEditorWandItem.onShiftRightClickClient = () -> {
            ToolMode[] all = ToolMode.values();
            setToolMode(all[(toolMode.ordinal() + 1) % all.length]);
        };

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> clearClientState());
        ClientTickEvents.END_CLIENT_TICK.register(MapEditorClient::onClientTick);
        CommonHudRenderCallback.EVENT.register((graphics, delta) -> MapEditorHud.render(graphics));
        MapEditorWorldRenderer.register();

        // 世界交互拦截：仅在编辑模式激活且非 FREE_BUILD 工具下接管点击，保证自由建方块零干扰
        AttackBlockCallback.EVENT.register((player, world, hand, pos, dir) -> {
            if (!world.isClientSide || !shouldInterceptWorldClicks(player)) return InteractionResult.PASS;
            if (toolMode == ToolMode.BLOCK_SELECT) {
                sendBlockSelection(1, pos);
                return InteractionResult.SUCCESS;
            }
            if (toolMode == ToolMode.TASK_BRUSH) {
                sendAddTask(pos, brushTaskType, "");
                return InteractionResult.SUCCESS;
            }
            handleGizmoLeftClick();
            return InteractionResult.SUCCESS;
        });

        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            if (!world.isClientSide || hand != InteractionHand.MAIN_HAND || !shouldInterceptWorldClicks(player)) {
                return InteractionResult.PASS;
            }
            if (toolMode == ToolMode.BLOCK_SELECT) {
                sendBlockSelection(2, hit.getBlockPos());
                return InteractionResult.SUCCESS;
            }
            if (toolMode == ToolMode.TASK_BRUSH) {
                openWorkbench();
                return InteractionResult.SUCCESS;
            }
            handleGizmoRightClick();
            return InteractionResult.SUCCESS;
        });

        UseItemCallback.EVENT.register((player, world, hand) -> {
            if (!world.isClientSide || hand != InteractionHand.MAIN_HAND || !shouldInterceptWorldClicks(player)) {
                return InteractionResultHolder.pass(player.getItemInHand(hand));
            }
            handleGizmoRightClick();
            return InteractionResultHolder.success(player.getItemInHand(hand));
        });
    }

    private static void applyState(MapEditorNetwork.MapEditorStateS2CPayload payload) {
        state = payload;
        if (payload != null && payload.active() && payload.manifestJson() != null && !payload.manifestJson().isBlank()) {
            manifest = MapPackageManifest.fromJson(payload.manifestJson());
        } else {
            manifest = null;
            cancelGrab();
        }
        if (payload != null && payload.statusMessage() != null && !payload.statusMessage().isBlank()) {
            showBanner(payload.statusMessage());
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof MapEditorWorkbenchScreen wb) {
            wb.onDataUpdated();
        }
    }

    public static void clearClientState() {
        state = null;
        manifest = null;
        mapList = List.of();
        pendingConflict = null;
        operationBusy = false;
        operationStatus = "";
        cancelGrab();
    }

    public static MapEditorNetwork.MapOverlapConflictS2CPayload pendingConflict() {
        return pendingConflict;
    }

    public static void clearPendingConflict() {
        pendingConflict = null;
    }

    public static boolean holdingEditorWand(Player player) {
        if (player == null) return false;
        return player.getMainHandItem().is(io.wifi.starrailexpress.index.TMMItems.MAP_EDITOR_WAND)
                || player.getOffhandItem().is(io.wifi.starrailexpress.index.TMMItems.MAP_EDITOR_WAND);
    }

    public static boolean isActive() {
        return state != null && state.active() && manifest != null;
    }

    public static MapEditorNetwork.MapEditorStateS2CPayload state() {
        return state;
    }

    public static MapPackageManifest manifest() {
        return manifest;
    }

    public static List<MapPackageRepository.MapSummary> mapList() {
        return mapList;
    }

    public static String selectedId() {
        return state != null ? state.selectedId() : "";
    }

    public static ToolMode toolMode() {
        return toolMode;
    }

    public static void setToolMode(ToolMode mode) {
        if (mode == null) return;
        cancelGrab();
        toolMode = mode;
        showBanner(SreI18n.tr("sre.auto.2955aa0d1609") + mode.fallbackName);
    }

    public static AxisLock axisLock() {
        return axisLock;
    }

    public static void setAxisLock(AxisLock lock) {
        if (lock == null) return;
        axisLock = lock;
    }

    public static double snapStep() {
        return snapStep;
    }

    public static void cycleSnapStep() {
        if (snapStep >= 1.0) snapStep = 0.5;
        else if (snapStep >= 0.5) snapStep = 0.25;
        else if (snapStep >= 0.25) snapStep = 0.1;
        else snapStep = 1.0;
        showBanner(SreI18n.tr("sre.auto.5bc03fc5cb0a") + snapStep);
    }

    public static int brushTaskType() {
        return brushTaskType;
    }

    public static void setBrushTaskType(int type) {
        brushTaskType = Math.max(1, type);
    }

    public static String hoveredObjectId() {
        return hoveredObjectId;
    }

    public static GizmoHandle hoveredHandle() {
        return hoveredHandle;
    }

    public static boolean isGrabbing() {
        return grabbing;
    }

    public static String grabTargetId() {
        return grabTargetId;
    }

    public static GizmoHandle grabHandle() {
        return grabHandle;
    }

    public static Vec3 grabCurrentDelta() {
        return grabCurrentDelta;
    }

    public static String statusBanner() {
        if (operationBusy) return operationStatus;
        return System.currentTimeMillis() <= statusBannerUntilMs ? statusBanner : "";
    }

    public static void showBanner(String msg) {
        statusBanner = msg == null ? "" : msg;
        statusBannerUntilMs = System.currentTimeMillis() + 4500L;
    }

    public static TaskTypeMeta taskMeta(int typeId) {
        for (TaskTypeMeta m : TASK_TYPES) {
            if (m.id == typeId) return m;
        }
        return new TaskTypeMeta(typeId, SreI18n.tr("sre.auto.8520daaab1f7") + typeId, 0xFFE0AD5B);
    }

    public static void openWorkbench() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        send(MapEditorNetwork.MapEditorActionC2SPayload.simple(MapEditorNetwork.ActionType.REQUEST_STATE));
        send(MapEditorNetwork.MapEditorActionC2SPayload.simple(MapEditorNetwork.ActionType.REQUEST_MAP_LIST));
        mc.setScreen(new MapEditorWorkbenchScreen());
    }

    public static void send(MapEditorNetwork.MapEditorActionC2SPayload payload) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.getConnection() != null) {
            ClientPlayNetworking.send(payload);
        }
    }

    public static void sendBlockSelection(int corner, BlockPos pos) {
        send(new MapEditorNetwork.MapEditorActionC2SPayload(
                MapEditorNetwork.ActionType.SET_BLOCK_SEL, "", "", "",
                pos.getX(), pos.getY(), pos.getZ(), 0, 0, 0, 0f, 0f, corner));
    }

    public static void sendAddTask(BlockPos pos, int taskType, String label) {
        send(new MapEditorNetwork.MapEditorActionC2SPayload(
                MapEditorNetwork.ActionType.ADD_TASK, "", label, "",
                pos.getX(), pos.getY(), pos.getZ(), 0, 0, 0, 0f, 0f, taskType));
    }

    private static boolean shouldInterceptWorldClicks(Player player) {
        if (!isActive() || player == null) return false;
        if (Minecraft.getInstance().screen != null) return false;
        if (grabbing) return true;
        if (toolMode == ToolMode.FREE_BUILD) return false;
        // 仅手持地图编辑杖时接管左/右键 3D 交互；切到普通方块即可零干扰创造建造！
        if (!holdingEditorWand(player)) return false;
        // 潜行时允许临时穿透
        if (player.isShiftKeyDown() && toolMode != ToolMode.BLOCK_SELECT) return false;
        return true;
    }

    // ======================== Tick, Raycast & Live 3D Grab ========================

    private static void onClientTick(Minecraft mc) {
        if (!isActive() || mc.player == null || mc.level == null) {
            hoveredObjectId = "";
            hoveredHandle = GizmoHandle.NONE;
            return;
        }
        if (mc.screen != null) {
            lastLeftDown = false;
            lastRightDown = false;
            return;
        }

        updateHoverAndGrab(mc);

        // 处理空气点击（AttackBlockCallback 仅在指向方块时触发，对空中 3D Gizmo 也需要响应左键）
        boolean leftDown = mc.options.keyAttack.isDown();
        boolean rightDown = mc.options.keyUse.isDown();
        if (shouldInterceptWorldClicks(mc.player)) {
            if (leftDown && !lastLeftDown && (mc.hitResult == null || mc.hitResult.getType() == HitResult.Type.MISS)) {
                handleGizmoLeftClick();
            }
            if (rightDown && !lastRightDown && (mc.hitResult == null || mc.hitResult.getType() == HitResult.Type.MISS)) {
                handleGizmoRightClick();
            }
        }
        lastLeftDown = leftDown;
        lastRightDown = rightDown;
    }

    private static void updateHoverAndGrab(Minecraft mc) {
        Vec3 eye = mc.player.getEyePosition(1.0f);
        Vec3 look = mc.player.getLookAngle();
        Vec3 rayEnd = eye.add(look.scale(64.0));

        if (grabbing) {
            Vec3 targetPoint = eye.add(look.scale(grabDistance));
            Vec3 rawDelta = targetPoint.subtract(grabInitialAnchor);
            grabCurrentDelta = constrainAndSnap(rawDelta, grabHandle);
            return;
        }

        // 1. 优先射线命中当前选中对象的 3D 手柄（XYZ 轴或 AABB 六面）
        String sel = selectedId();
        GizmoHandle hitHandle = raycastSelectedHandles(sel, eye, rayEnd);
        if (hitHandle != GizmoHandle.NONE) {
            hoveredHandle = hitHandle;
            hoveredObjectId = sel;
            return;
        }

        // 2. 否则射线拾取最近的点位对象
        hoveredHandle = GizmoHandle.NONE;
        String bestId = "";
        double bestDistSq = Double.MAX_VALUE;
        for (Map.Entry<String, Vec3> e : collectPointAnchors(manifest).entrySet()) {
            AABB hitBox = new AABB(e.getValue().subtract(0.45, 0.45, 0.45), e.getValue().add(0.45, 0.45, 0.45));
            Optional<Vec3> hit = hitBox.clip(eye, rayEnd);
            if (hit.isPresent()) {
                double d2 = hit.get().distanceToSqr(eye);
                if (d2 < bestDistSq) {
                    bestDistSq = d2;
                    bestId = e.getKey();
                }
            }
        }
        hoveredObjectId = bestId;
    }

    private static void handleGizmoLeftClick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;

        if (grabbing) {
            commitGrab();
            return;
        }

        if (toolMode == ToolMode.GIZMO_ROTATE && "point:spectatorSpawn".equals(selectedId())) {
            Vec3 pos = getObjectAnchor(manifest, selectedId());
            if (pos != null) {
                send(new MapEditorNetwork.MapEditorActionC2SPayload(
                        MapEditorNetwork.ActionType.SET_ORIENTED_POINT, selectedId(), "", "",
                        pos.x, pos.y, pos.z, 0, 0, 0, mc.player.getYRot(), mc.player.getXRot(), 0));
                showBanner(SreI18n.tr("sre.auto.17445fcb17a8"));
            }
            return;
        }

        if (hoveredHandle != GizmoHandle.NONE) {
            beginGrab(selectedId(), hoveredHandle);
            return;
        }

        if (!hoveredObjectId.isEmpty()) {
            if (hoveredObjectId.equals(selectedId()) && toolMode == ToolMode.GIZMO_MOVE) {
                beginGrab(selectedId(), axisHandleFromLock(axisLock));
            } else {
                send(MapEditorNetwork.MapEditorActionC2SPayload.target(
                        MapEditorNetwork.ActionType.SELECT, hoveredObjectId));
                showBanner(SreI18n.tr("sre.auto.d39eb584c0f1") + friendlyObjectName(hoveredObjectId));
            }
            return;
        }

        // 若未指向点位，在 MOVE 模式下对当前选中对象发起自由抓取
        if (toolMode == ToolMode.GIZMO_MOVE && !selectedId().isEmpty()) {
            beginGrab(selectedId(), axisHandleFromLock(axisLock));
        }
    }

    private static void handleGizmoRightClick() {
        if (grabbing) {
            cancelGrab();
            showBanner(SreI18n.tr("sre.auto.d56b6d4f161a"));
            return;
        }
        openWorkbench();
    }

    public static void beginGrab(String targetId, GizmoHandle handle) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || manifest == null || targetId == null || targetId.isBlank()) return;
        Vec3 anchor = getObjectAnchor(manifest, targetId);
        if (anchor == null) return;
        grabbing = true;
        grabTargetId = targetId;
        grabHandle = handle == null ? GizmoHandle.NONE : handle;
        grabInitialAnchor = anchor;
        grabInitialBox = getAreaBox(manifest, targetId);
        grabDistance = Math.max(2.5, Math.min(40.0, mc.player.getEyePosition(1.0f).distanceTo(anchor)));
        grabCurrentDelta = Vec3.ZERO;
        showBanner(SreI18n.tr("sre.auto.7af3e372d705") + friendlyObjectName(targetId) + SreI18n.tr("sre.auto.cf4a820361b2"));
    }

    public static void commitGrab() {
        if (!grabbing || manifest == null) return;
        Vec3 delta = grabCurrentDelta;
        String target = grabTargetId;
        GizmoHandle handle = grabHandle;
        AABB initialBox = grabInitialBox;
        Vec3 initialAnchor = grabInitialAnchor;
        cancelGrab();

        if (delta.lengthSqr() < 1e-6) return;

        if (target.startsWith("area:") && initialBox != null) {
            AABB updated = applyBoxDelta(initialBox, handle, delta);
            send(new MapEditorNetwork.MapEditorActionC2SPayload(
                    MapEditorNetwork.ActionType.SET_AREA, target, "", "",
                    updated.minX, updated.minY, updated.minZ,
                    updated.maxX, updated.maxY, updated.maxZ, 0f, 0f, 0));
        } else {
            Vec3 moved = initialAnchor.add(delta);
            send(new MapEditorNetwork.MapEditorActionC2SPayload(
                    MapEditorNetwork.ActionType.MOVE_POINT, target, "", "",
                    moved.x, moved.y, moved.z, 0, 0, 0, 0f, 0f, 0));
        }
    }

    public static void cancelGrab() {
        grabbing = false;
        grabTargetId = "";
        grabHandle = GizmoHandle.NONE;
        grabCurrentDelta = Vec3.ZERO;
        grabInitialBox = null;
    }

    /** 按指定步长沿某轴微调当前选中对象（供工作台按钮 / 命令调用）。 */
    public static void nudgeSelected(double dx, double dy, double dz) {
        if (!isActive() || selectedId().isEmpty()) return;
        String sel = selectedId();
        if (sel.startsWith("area:")) {
            send(new MapEditorNetwork.MapEditorActionC2SPayload(
                    MapEditorNetwork.ActionType.MOVE_AREA, sel, "", "", dx, dy, dz, 0, 0, 0, 0f, 0f, 0));
        } else {
            Vec3 cur = getObjectAnchor(manifest, sel);
            if (cur != null) {
                send(new MapEditorNetwork.MapEditorActionC2SPayload(
                        MapEditorNetwork.ActionType.MOVE_POINT, sel, "", "",
                        cur.x + dx, cur.y + dy, cur.z + dz, 0, 0, 0, 0f, 0f, 0));
            }
        }
    }

    public static AABB applyBoxDelta(AABB box, GizmoHandle handle, Vec3 delta) {
        double minX = box.minX, minY = box.minY, minZ = box.minZ;
        double maxX = box.maxX, maxY = box.maxY, maxZ = box.maxZ;
        switch (handle) {
            case FACE_MIN_X -> minX = Math.min(maxX - 1.0, minX + delta.x);
            case FACE_MAX_X -> maxX = Math.max(minX + 1.0, maxX + delta.x);
            case FACE_MIN_Y -> minY = Math.min(maxY - 1.0, minY + delta.y);
            case FACE_MAX_Y -> maxY = Math.max(minY + 1.0, maxY + delta.y);
            case FACE_MIN_Z -> minZ = Math.min(maxZ - 1.0, minZ + delta.z);
            case FACE_MAX_Z -> maxZ = Math.max(minZ + 1.0, maxZ + delta.z);
            default -> {
                minX += delta.x; maxX += delta.x;
                minY += delta.y; maxY += delta.y;
                minZ += delta.z; maxZ += delta.z;
            }
        }
        return new AABB(minX, minY, minZ, maxX, maxY, maxZ);
    }

    private static Vec3 constrainAndSnap(Vec3 raw, GizmoHandle handle) {
        double x = raw.x, y = raw.y, z = raw.z;
        switch (handle) {
            case AXIS_X, FACE_MIN_X, FACE_MAX_X -> { y = 0; z = 0; }
            case AXIS_Y, FACE_MIN_Y, FACE_MAX_Y -> { x = 0; z = 0; }
            case AXIS_Z, FACE_MIN_Z, FACE_MAX_Z -> { x = 0; y = 0; }
            default -> {
                if (axisLock == AxisLock.X) { y = 0; z = 0; }
                else if (axisLock == AxisLock.Y) { x = 0; z = 0; }
                else if (axisLock == AxisLock.Z) { x = 0; y = 0; }
            }
        }
        if (snapStep > 0.001) {
            x = Math.round(x / snapStep) * snapStep;
            y = Math.round(y / snapStep) * snapStep;
            z = Math.round(z / snapStep) * snapStep;
        }
        return new Vec3(x, y, z);
    }

    private static GizmoHandle axisHandleFromLock(AxisLock lock) {
        return switch (lock) {
            case X -> GizmoHandle.AXIS_X;
            case Y -> GizmoHandle.AXIS_Y;
            case Z -> GizmoHandle.AXIS_Z;
            case FREE -> GizmoHandle.NONE;
        };
    }

    private static GizmoHandle raycastSelectedHandles(String sel, Vec3 eye, Vec3 rayEnd) {
        if (sel == null || sel.isBlank() || manifest == null) return GizmoHandle.NONE;
        if (sel.startsWith("area:") && toolMode == ToolMode.GIZMO_RESIZE) {
            AABB box = getAreaBox(manifest, sel);
            if (box != null) {
                GizmoHandle best = GizmoHandle.NONE;
                double bestD = Double.MAX_VALUE;
                for (Map.Entry<GizmoHandle, Vec3> f : faceHandleCenters(box).entrySet()) {
                    AABB hb = new AABB(f.getValue().subtract(0.55, 0.55, 0.55), f.getValue().add(0.55, 0.55, 0.55));
                    Optional<Vec3> hit = hb.clip(eye, rayEnd);
                    if (hit.isPresent()) {
                        double d = hit.get().distanceToSqr(eye);
                        if (d < bestD) { bestD = d; best = f.getKey(); }
                    }
                }
                if (best != GizmoHandle.NONE) return best;
            }
        }

        Vec3 anchor = getObjectAnchor(manifest, sel);
        if (anchor == null) return GizmoHandle.NONE;
        double len = 2.4;
        Map<GizmoHandle, AABB> axisBoxes = Map.of(
                GizmoHandle.AXIS_X, new AABB(anchor.x + 0.2, anchor.y - 0.25, anchor.z - 0.25, anchor.x + len, anchor.y + 0.25, anchor.z + 0.25),
                GizmoHandle.AXIS_Y, new AABB(anchor.x - 0.25, anchor.y + 0.2, anchor.z - 0.25, anchor.x + 0.25, anchor.y + len, anchor.z + 0.25),
                GizmoHandle.AXIS_Z, new AABB(anchor.x - 0.25, anchor.y - 0.25, anchor.z + 0.2, anchor.x + 0.25, anchor.y + 0.25, anchor.z + len)
        );
        GizmoHandle best = GizmoHandle.NONE;
        double bestD = Double.MAX_VALUE;
        for (Map.Entry<GizmoHandle, AABB> entry : axisBoxes.entrySet()) {
            Optional<Vec3> hit = entry.getValue().clip(eye, rayEnd);
            if (hit.isPresent()) {
                double d = hit.get().distanceToSqr(eye);
                if (d < bestD) { bestD = d; best = entry.getKey(); }
            }
        }
        return best;
    }

    // ======================== Object Geometry Queries ========================

    public static Map<GizmoHandle, Vec3> faceHandleCenters(AABB box) {
        Vec3 c = box.getCenter();
        Map<GizmoHandle, Vec3> map = new LinkedHashMap<>();
        map.put(GizmoHandle.FACE_MIN_X, new Vec3(box.minX, c.y, c.z));
        map.put(GizmoHandle.FACE_MAX_X, new Vec3(box.maxX, c.y, c.z));
        map.put(GizmoHandle.FACE_MIN_Y, new Vec3(c.x, box.minY, c.z));
        map.put(GizmoHandle.FACE_MAX_Y, new Vec3(c.x, box.maxY, c.z));
        map.put(GizmoHandle.FACE_MIN_Z, new Vec3(c.x, c.y, box.minZ));
        map.put(GizmoHandle.FACE_MAX_Z, new Vec3(c.x, c.y, box.maxZ));
        return map;
    }

    public static AABB getAreaBox(MapPackageManifest m, String id) {
        if (m == null || id == null) return null;
        return switch (id) {
            case "area:playArea" -> m.playArea.toAABB();
            case "area:resetPasteArea" -> m.resetPasteArea.toAABB();
            case "area:resetTemplateArea" -> m.resetTemplateArea.toAABB();
            case "area:sceneArea" -> m.sceneArea.toAABB();
            case "area:meetingChairScanBox" -> {
                var mp = m.settings.meetingPosition;
                var sb = m.settings.meetingChairScanBox;
                yield new AABB(mp.x + sb.minX, mp.y + sb.minY, mp.z + sb.minZ,
                        mp.x + sb.maxX, mp.y + sb.maxY, mp.z + sb.maxZ);
            }
            default -> null;
        };
    }

    public static Vec3 getObjectAnchor(MapPackageManifest m, String id) {
        if (m == null || id == null) return null;
        if (id.startsWith("area:")) {
            AABB b = getAreaBox(m, id);
            return b == null ? null : b.getCenter();
        }
        if ("point:spectatorSpawn".equals(id)) {
            return new Vec3(m.spectatorSpawnPos.x, m.spectatorSpawnPos.y, m.spectatorSpawnPos.z);
        }
        if ("point:meeting".equals(id)) {
            return m.settings.meetingPosition.toVec3();
        }
        if ("point:halloweenNpc".equals(id)) {
            var p = m.settings.halloweenNpcSpawnPos;
            return new Vec3(p.x + 0.5, p.y + 0.5, p.z + 0.5);
        }
        if (id.startsWith("room:")) {
            try {
                int rid = Integer.parseInt(id.substring(5));
                var v = m.roomPositions.get(rid);
                return v == null ? null : v.toVec3();
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        if (id.startsWith("task:")) {
            try {
                int idx = Integer.parseInt(id.substring(5));
                if (idx >= 0 && idx < m.taskPoints.size()) {
                    var t = m.taskPoints.get(idx);
                    return new Vec3(t.x + 0.5, t.y + 0.5, t.z + 0.5);
                }
            } catch (NumberFormatException ignored) {
            }
        }
        if (id.startsWith("waypoint:")) {
            try {
                int idx = Integer.parseInt(id.substring(9));
                if (idx >= 0 && idx < m.waypoints.size()) {
                    var w = m.waypoints.get(idx);
                    return new Vec3(w.x + 0.5, w.y + 0.5, w.z + 0.5);
                }
            } catch (NumberFormatException ignored) {
            }
        }
        return null;
    }

    public static Map<String, Vec3> collectPointAnchors(MapPackageManifest m) {
        Map<String, Vec3> out = new LinkedHashMap<>();
        if (m == null) return out;
        out.put("point:spectatorSpawn", new Vec3(m.spectatorSpawnPos.x, m.spectatorSpawnPos.y, m.spectatorSpawnPos.z));
        if (m.settings != null && m.settings.meetingPosition != null) {
            out.put("point:meeting", m.settings.meetingPosition.toVec3());
        }
        if (m.settings != null && m.settings.halloweenNpcSpawnPos != null
                && !(m.settings.halloweenNpcSpawnPos.x == 0 && m.settings.halloweenNpcSpawnPos.y == 0
                && m.settings.halloweenNpcSpawnPos.z == 0)) {
            var hp = m.settings.halloweenNpcSpawnPos;
            out.put("point:halloweenNpc", new Vec3(hp.x + 0.5, hp.y + 0.5, hp.z + 0.5));
        }
        for (Map.Entry<Integer, MapPackageManifest.Vec3Data> e : m.roomPositions.entrySet()) {
            if (e.getValue() != null) out.put("room:" + e.getKey(), e.getValue().toVec3());
        }
        for (int i = 0; i < m.taskPoints.size(); i++) {
            var t = m.taskPoints.get(i);
            out.put("task:" + i, new Vec3(t.x + 0.5, t.y + 0.5, t.z + 0.5));
        }
        for (int i = 0; i < m.waypoints.size(); i++) {
            var w = m.waypoints.get(i);
            out.put("waypoint:" + i, new Vec3(w.x + 0.5, w.y + 0.5, w.z + 0.5));
        }
        return out;
    }

    public static String friendlyObjectName(String id) {
        if (id == null || id.isBlank()) return SreI18n.tr("sre.auto.7d32bb7888a7");
        return switch (id) {
            case "area:playArea" -> SreI18n.tr("sre.auto.2d028d006a6f");
            case "area:resetPasteArea" -> SreI18n.tr("sre.auto.5f7aae6ad934");
            case "area:resetTemplateArea" -> SreI18n.tr("sre.auto.5a1da0eee522");
            case "area:sceneArea" -> SreI18n.tr("sre.auto.59440fcc0cc0");
            case "area:meetingChairScanBox" -> SreI18n.tr("sre.auto.71b294045af6");
            case "point:spectatorSpawn" -> SreI18n.tr("sre.auto.6568da09750c");
            case "point:meeting" -> SreI18n.tr("sre.auto.1ec83f0ab33a");
            case "point:halloweenNpc" -> SreI18n.tr("sre.auto.51e3fbc7eb2c");
            default -> {
                if (id.startsWith("room:")) yield SreI18n.tr("sre.auto.b45f4aab5e27") + id.substring(5);
                if (id.startsWith("task:")) {
                    try {
                        int idx = Integer.parseInt(id.substring(5));
                        if (manifest != null && idx >= 0 && idx < manifest.taskPoints.size()) {
                            var tp = manifest.taskPoints.get(idx);
                            yield SreI18n.tr("sre.auto.4d6e5b63c479") + taskMeta(tp.taskType).name + "] #" + idx;
                        }
                    } catch (Exception ignored) {
                    }
                    yield SreI18n.tr("sre.auto.081367b87a0f") + id;
                }
                if (id.startsWith("waypoint:")) {
                    try {
                        int idx = Integer.parseInt(id.substring(9));
                        if (manifest != null && idx >= 0 && idx < manifest.waypoints.size()) {
                            yield SreI18n.tr("sre.auto.a95389c8330d") + manifest.waypoints.get(idx).name + "]";
                        }
                    } catch (Exception ignored) {
                    }
                    yield SreI18n.tr("sre.auto.154603077b42") + id;
                }
                yield id;
            }
        };
    }
}
