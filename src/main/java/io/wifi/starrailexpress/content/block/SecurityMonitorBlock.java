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

package io.wifi.starrailexpress.content.block;
import io.wifi.utils.SreI18n;

import com.mojang.serialization.MapCodec;
import io.wifi.starrailexpress.cca.SRERoleWorldComponent;
import io.wifi.starrailexpress.content.block.api.TaskInstinctShowableInterface;
import io.wifi.starrailexpress.content.block_entity.SecurityMonitorBlockEntity;
import io.wifi.starrailexpress.game.SecurityCameraChunkTickets;
import io.wifi.starrailexpress.network.PacketTracker;
import io.wifi.starrailexpress.network.SecurityCameraModePayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.agmas.noellesroles.content.entity.PortableCameraEntity;
import org.agmas.noellesroles.init.ModEntities;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.game.roles.neutral.rival_blades.RivalBladesArenaViewer;
import org.jetbrains.annotations.Nullable;

import java.awt.*;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class SecurityMonitorBlock extends BaseEntityBlock implements TaskInstinctShowableInterface {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    protected static final VoxelShape SHAPE = Block.box(0.0D, 0.0D, 0.0D, 16.0D, 12.0D, 16.0D);

    // 服务端监控会话状态。客户端侧的监控状态见 io.wifi.starrailexpress.client.SecurityCameraClientState，
    // 两者彻底隔离：局域网/开放服务器下服务端与主机客户端共享同一个 JVM，
    // 如果客户端状态存在这里，其他玩家点击监视器会污染主机客户端的渲染/输入逻辑。
    private static BlockPos currentCameraPos = null;
    private static BlockPos currentCameraOffset = null;

    private static BlockPos currentMonitorPos = null; // 当前监控控制台的位置
    public static float currentYaw = 0.0f; // 记录当前视角的yaw偏移量
    // public static float currentPitch = 0.0f; // 记录当前视角的pitch偏移量

    public static int lastCameraId = -1;

    private static final Map<UUID, PlayerCameraSession> PLAYER_SESSIONS = new ConcurrentHashMap<>();

    private static final class PlayerCameraSession {
        int cycleIndex = -1;
        @Nullable
        UUID viewingPortableCameraUuid;
    }

    public sealed interface CameraTarget permits CameraTarget.Fixed, CameraTarget.Portable {
        record Fixed(BlockPos monitorPos, BlockPos cameraPos) implements CameraTarget {
        }

        record Portable(PortableCameraEntity entity, @Nullable BlockPos monitorPos) implements CameraTarget {
        }
    }

    public SecurityMonitorBlock(BlockBehaviour.Properties settings) {
        super(settings);
        this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    private static final MapCodec<SecurityMonitorBlock> CODEC = simpleCodec(SecurityMonitorBlock::new);

    /**
     * 根据方向获取基础偏航角
     * 
     * @param direction 摄像头方向
     * @return 对应的基础偏航角
     */
    private static float getBaseYawFromDirection(Direction direction) {
        switch (direction) {
            case SOUTH: // -Z方向
                return 180.0f;
            case NORTH: // +Z方向
                return 0.0f;
            case EAST: // -X方向
                return 90.0f;
            case WEST: // +X方向
                return -90.0f;
            default:
                return 0.0f;
        }
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return this.defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SecurityMonitorBlockEntity(pos, state);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public InteractionResult useWithoutItem(BlockState state, Level world, BlockPos pos, Player player,
            BlockHitResult hit) {
        ItemStack stack = player.getItemInHand(InteractionHand.MAIN_HAND);
        if (stack.is(ModItems.MONITORING_TERMINAL)) {
            return InteractionResult.PASS; // 传递给物品处理
        }
        if (world.isClientSide) {
            return InteractionResult.SUCCESS; // 客户端直接返回，主要逻辑在服务端
        }
        // 检查玩家是否按下了Shift键
        if (player.isShiftKeyDown()) {
            // 退出监控模式
            exitSecurityMode((net.minecraft.server.level.ServerPlayer) player);
            return InteractionResult.SUCCESS;
        } else {
            if (player instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
                openMonitorRemotely(serverPlayer, pos);
            }
            return InteractionResult.SUCCESS;
        }
    }

    public static List<PortableCameraEntity> collectPortableCameras(ServerLevel level, @Nullable UUID preferOwner) {
        List<PortableCameraEntity> list = new ArrayList<>(
                level.getEntities(ModEntities.PORTABLE_CAMERA, entity -> !entity.isRemoved()));
        list.sort(Comparator
                .comparing((PortableCameraEntity cam) -> preferOwner == null
                        || cam.getOwnerUuid().map(preferOwner::equals).orElse(false) ? 0 : 1)
                .thenComparingInt(PortableCameraEntity::getId));
        return list;
    }

    public static boolean openMonitorRemotely(ServerPlayer player, BlockPos monitorPos) {
        Level world = player.level();
        if (!(world instanceof ServerLevel serverLevel)) {
            return false;
        }
        BlockEntity blockEntity = world.getBlockEntity(monitorPos);
        if (!(blockEntity instanceof SecurityMonitorBlockEntity monitorEntity)) {
            player.displayClientMessage(Component.literal(SreI18n.tr("sre.auto.cc4169ed77ca")).withStyle(ChatFormatting.RED), true);
            return false;
        }

        List<CameraTarget> targets = new ArrayList<>();
        for (BlockPos offset : monitorEntity.getCameraPositions()) {
            targets.add(new CameraTarget.Fixed(monitorPos, AddBlockPosOffset(monitorPos, offset)));
        }
        for (PortableCameraEntity portable : collectPortableCameras(serverLevel, player.getUUID())) {
            targets.add(new CameraTarget.Portable(portable, monitorPos));
        }
        if (targets.isEmpty()) {
            player.displayClientMessage(Component.literal(SreI18n.tr("sre.auto.4d93619dce7c")).withStyle(ChatFormatting.RED), true);
            return false;
        }
        return openCameraSequence(player, targets);
    }

    public static boolean openCameraSequence(ServerPlayer player, List<CameraTarget> targets) {
        if (targets.isEmpty() || !(player.level() instanceof ServerLevel serverLevel)) {
            return false;
        }
        RivalBladesArenaViewer.stopViewing(player);

        PlayerCameraSession session = PLAYER_SESSIONS.computeIfAbsent(player.getUUID(), id -> new PlayerCameraSession());
        int nextIndex = (session.cycleIndex + 1) % targets.size();
        session.cycleIndex = nextIndex;
        CameraTarget target = targets.get(nextIndex);

        if (target instanceof CameraTarget.Fixed fixed) {
            session.viewingPortableCameraUuid = null;
            BlockPos cameraPos = fixed.cameraPos();
            BlockPos monitorPos = fixed.monitorPos();
            currentMonitorPos = monitorPos;
            currentCameraPos = cameraPos;
            lastCameraId = nextIndex;
            float baseYaw = 0.0F;
            BlockState blockState = serverLevel.getBlockState(cameraPos);
            if (blockState.getBlock() instanceof CameraBlock) {
                Direction cameraFacing = blockState.getValue(CameraBlock.FACING);
                baseYaw = getBaseYawFromDirection(cameraFacing);
                player.displayClientMessage(Component.literal(SreI18n.tr("sre.auto.198dfbbeb60c") + (nextIndex + 1) +
                        ": X=" + cameraPos.getX() + ", Y=" + cameraPos.getY() +
                        ", Z=" + cameraPos.getZ() + SreI18n.tr("sre.auto.f3a1fe2291e1") + cameraFacing.getName())
                        .withStyle(ChatFormatting.AQUA),
                        true);
            } else {
                player.displayClientMessage(Component.literal(SreI18n.tr("sre.auto.198dfbbeb60c") + (nextIndex + 1) +
                        ": X=" + cameraPos.getX() + ", Y=" + cameraPos.getY() +
                        ", Z=" + cameraPos.getZ()).withStyle(ChatFormatting.AQUA), true);
            }
            currentYaw = baseYaw;
            ServerPlayNetworking.send(player,
                    new SecurityCameraModePayload(true, cameraPos, monitorPos, baseYaw, nextIndex));
            org.agmas.noellesroles.game.roles.innocence.central_control.CentralControlRole
                    .onCameraViewed(player, cameraPos);
            SecurityCameraChunkTickets.trackForPlayer(serverLevel, player, cameraPos);
            return true;
        }

        if (target instanceof CameraTarget.Portable portable) {
            PortableCameraEntity camera = portable.entity();
            if (camera.isRemoved()) {
                return false;
            }
            session.viewingPortableCameraUuid = camera.getUUID();
            BlockPos blockPos = camera.blockPosition();
            currentMonitorPos = portable.monitorPos();
            currentCameraPos = blockPos;
            currentYaw = camera.getCameraYaw();
            lastCameraId = nextIndex;
            org.agmas.noellesroles.game.roles.innocence.central_control.CentralControlRole
                    .onCameraViewStopped(player);
            SecurityCameraChunkTickets.trackForPlayer(serverLevel, player, blockPos);
            ServerPlayNetworking.send(player, SecurityCameraModePayload.portable(
                    camera.getId(),
                    blockPos,
                    portable.monitorPos(),
                    camera.getCameraEyePos(),
                    camera.getCameraYaw(),
                    camera.getCameraPitch(),
                    nextIndex));
            player.displayClientMessage(
                    Component.translatable("message.noellesroles.portable_camera.switched",
                            blockPos.getX(), blockPos.getY(), blockPos.getZ()).withStyle(ChatFormatting.AQUA),
                    true);
            return true;
        }
        return false;
    }

    public static void cycleToNextCamera(Player player, List<BlockPos> cameraPositions) {
        if (cameraPositions.isEmpty())
            return;

        int currentIndex = -1;
        if (currentCameraOffset != null) {
            currentIndex = cameraPositions.indexOf(currentCameraOffset);
        }

        int nextIndex = (currentIndex + 1) % cameraPositions.size();
        currentCameraOffset = cameraPositions.get(nextIndex);
        currentCameraPos = AddBlockPosOffset(currentMonitorPos, currentCameraOffset);
        lastCameraId = nextIndex;
        // 重置视角为新摄像头的初始视角
        currentYaw = 0.0f;
        // currentPitch = 0.0f;
        // 切换摄像头后，红外线扫描仪要立刻跟着切到新镜头（旧镜头的观察登记作废）
        if (player instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
            org.agmas.noellesroles.game.roles.innocence.central_control.CentralControlRole
                    .onCameraViewed(serverPlayer, currentCameraPos);
        }

        // 获取摄像头的朝向信息
        if (player.level() != null) {
            var blockState = player.level().getBlockState(currentCameraPos);
            if (blockState.getBlock() instanceof CameraBlock) {
                Direction cameraFacing = blockState.getValue(CameraBlock.FACING);
                player.displayClientMessage(Component.literal(SreI18n.tr("sre.auto.198dfbbeb60c") + (nextIndex + 1) +
                        ": X=" + currentCameraPos.getX() + ", Y=" + currentCameraPos.getY() +
                        ", Z=" + currentCameraPos.getZ() + SreI18n.tr("sre.auto.f3a1fe2291e1") + cameraFacing.getName())
                        .withStyle(ChatFormatting.AQUA),
                        true);
                currentYaw = getBaseYawFromDirection(cameraFacing);
            } else {
                player.displayClientMessage(Component.literal(SreI18n.tr("sre.auto.198dfbbeb60c") + (nextIndex + 1) +
                        ": X=" + currentCameraPos.getX() + ", Y=" + currentCameraPos.getY() +
                        ", Z=" + currentCameraPos.getZ()).withStyle(ChatFormatting.AQUA), true);
            }
        }

    }

    private static BlockPos AddBlockPosOffset(BlockPos pos, BlockPos add) {
        var x1 = pos.getX();
        var y1 = pos.getY();
        var z1 = pos.getZ();
        var addx = add.getX();
        var addy = add.getY();
        var addz = add.getZ();
        return new BlockPos(x1 + addx, y1 + addy, z1 + addz);
    }

    private static void enterSecurityMode(net.minecraft.server.level.ServerPlayer player) {
        BlockPos monitorPos = getCurrentMonitorPos();
        var level = player.level();
        if (level != null && monitorPos != null) {
            BlockState monitorState = level.getBlockState(getCurrentCameraPos());
            if (monitorState.getBlock() instanceof CameraBlock) {
                Direction monitorFacing = monitorState.getValue(FACING);

                // 根据监控控制台方向计算基础旋转角度
                float baseYaw = getBaseYawFromDirection(monitorFacing);
                currentYaw = baseYaw;
            }
        }
        // currentPitch = 0f;
        player.displayClientMessage(Component.literal(SreI18n.tr("sre.auto.6e484d56464b")).withStyle(ChatFormatting.GREEN), true);
        // 发送网络包到客户端以更新视角
        ServerPlayNetworking.send(player,
                new SecurityCameraModePayload(true, currentCameraPos, currentMonitorPos, currentYaw, lastCameraId));
        // 服务端登记「谁正在看哪台摄像头」：红外线扫描仪只对正在被观看的摄像头生效。
        // 必须按玩家分别记录——上面的 currentCameraPos 是全局静态字段，多人同时看监控会互相覆盖。
        org.agmas.noellesroles.game.roles.innocence.central_control.CentralControlRole
                .onCameraViewed(player, currentCameraPos);
        // 把摄像头视野区块强制推送给这个玩家：监控画面是客户端虚拟相机，
        // 不推送的话客户端收不到远端区块，画面就是全透明的空洞。
        SecurityCameraChunkTickets.trackForPlayer((ServerLevel) player.level(), player, currentCameraPos);
    }

    public static void exitSecurityMode(net.minecraft.server.level.ServerPlayer player) {
        if (RivalBladesArenaViewer.stopViewing(player)) return;
        PLAYER_SESSIONS.remove(player.getUUID());
        leaveCameraTracking(player);
        currentCameraPos = null;
        currentCameraOffset = null;
        currentMonitorPos = null; // 清除监控控制台位置
        // 重置视角参数
        currentYaw = 0.0f;
        player.displayClientMessage(Component.literal(SreI18n.tr("sre.auto.a0b2629d0abe")).withStyle(ChatFormatting.RED), true);

        // 发送网络包到客户端以更新视角
        // 退出监控模式后通知客户端。
        PacketTracker.sendToClient(player,
                new SecurityCameraModePayload(false, BlockPos.ZERO, BlockPos.ZERO, currentYaw, -1));
    }

    public static void exitViewersOfPortableCamera(ServerLevel level, UUID cameraUuid) {
        if (level == null || cameraUuid == null) {
            return;
        }
        List<ServerPlayer> viewers = new ArrayList<>();
        for (var entry : PLAYER_SESSIONS.entrySet()) {
            if (cameraUuid.equals(entry.getValue().viewingPortableCameraUuid)) {
                ServerPlayer player = level.getServer().getPlayerList().getPlayer(entry.getKey());
                if (player != null && player.level() == level) {
                    viewers.add(player);
                } else {
                    PLAYER_SESSIONS.remove(entry.getKey());
                }
            }
        }
        for (ServerPlayer viewer : viewers) {
            exitSecurityMode(viewer);
        }
    }

    public static void clearAllSessions(ServerLevel level) {
        if (level == null) {
            return;
        }
        List<ServerPlayer> viewers = new ArrayList<>();
        for (UUID uuid : new ArrayList<>(PLAYER_SESSIONS.keySet())) {
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(uuid);
            if (player != null && player.level() == level) {
                viewers.add(player);
            } else {
                PLAYER_SESSIONS.remove(uuid);
            }
        }
        for (ServerPlayer viewer : viewers) {
            exitSecurityMode(viewer);
        }
    }

    public static void onPlayerDisconnect(ServerPlayer player) {
        if (player == null) {
            return;
        }
        PLAYER_SESSIONS.remove(player.getUUID());
        leaveCameraTracking(player);
    }

    /** 斗场观战与普通监控都使用区块追踪；切换时只解除当前玩家的普通监控登记。 */
    public static void leaveCameraTracking(net.minecraft.server.level.ServerPlayer player) {
        SecurityCameraChunkTickets.untrackForPlayer(player.serverLevel(), player, null);
        org.agmas.noellesroles.game.roles.innocence.central_control.CentralControlRole.onCameraViewStopped(player);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
            BlockEntityType<T> type) {
        return null;
    }

    // 提供公共方法供其他类使用
    public static BlockPos getCurrentCameraPos() {
        return currentCameraPos;
    }

    public static BlockPos getCurrentMonitorPos() {
        return currentMonitorPos;
    }

    /** 谁能透视到监控控制台：滞时鬼（拆监控）与中控员（找监控台看画面）。 */
    @Override
    public boolean shouldRenderTaskInstinct(Level level, BlockState state, BlockPos pos, Player player) {
        var roleCCA = SRERoleWorldComponent.KEY.get(level);
        return roleCCA.isRole(player, ModRoles.DELAYER) || roleCCA.isRole(player, ModRoles.CENTRAL_CONTROL);
    }

    @Override
    public Color taskInstinctRenderColor(BlockState state, BlockPos pos, Player player) {
        return java.awt.Color.WHITE;
    }
}