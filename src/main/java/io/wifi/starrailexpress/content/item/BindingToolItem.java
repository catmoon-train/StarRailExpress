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

package io.wifi.starrailexpress.content.item;
import io.wifi.utils.SreI18n;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.content.block.ZiplineBlock;
import io.wifi.starrailexpress.content.block.entity.RemoteRedstoneBlockEntity;
import io.wifi.starrailexpress.content.block_entity.CameraBlockEntity;
import io.wifi.starrailexpress.content.block_entity.SecurityMonitorBlockEntity;
import io.wifi.starrailexpress.content.block_entity.ZiplineBlockEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import io.wifi.starrailexpress.jiangnan.block.BoatRouteBlockEntity;
import java.util.UUID;
import net.minecraft.world.level.block.entity.BlockEntity;

public class BindingToolItem extends Item {
    private BlockPos lastCameraPos = null;
    private BlockPos lastReactorPos = null;
    private BlockPos lastWaterValvePos = null;
    private BlockPos lastDebrisPilePos = null;
    private BlockPos lastZiplinePos = null;
    private BlockPos lastLaserCenterPos = null;
    /** 列车出发点/终点绑定时上一次选中的端点。 */
    private BlockPos lastTrainEndpointPos = null;
    /** 每个玩家正在绑定的航线起点（按玩家隔离，避免多人同时绑定互相干扰）。 */
    private static final java.util.Map<UUID, BlockPos> BOAT_ROUTE_ANCHORS = new java.util.HashMap<>();


    public BindingToolItem(Properties settings) {
        super(settings);
    }

    private InteractionResult handleReactorBind(net.minecraft.server.level.ServerLevel level,
            org.agmas.noellesroles.content.block_entity.scene.ReactorBlockEntity reactor, BlockPos pos, Player player) {
        if (lastReactorPos == null || lastReactorPos.equals(pos)) {
            lastReactorPos = pos;
            player.displayClientMessage(
                    Component.translatable("message.noellesroles.reactor.first_selected").withStyle(ChatFormatting.AQUA),
                    true);
            return InteractionResult.SUCCESS;
        }
        // 绑定两个反应堆为配对关系
        BlockEntity firstBe = level.getBlockEntity(lastReactorPos);
        reactor.setPartnerPos(lastReactorPos);
        if (firstBe instanceof org.agmas.noellesroles.content.block_entity.scene.ReactorBlockEntity first) {
            first.setPartnerPos(pos);
        }
        player.displayClientMessage(
                Component.translatable("message.noellesroles.reactor.pair_bound").withStyle(ChatFormatting.GREEN),
                true);
        lastReactorPos = null;
        return InteractionResult.SUCCESS;
    }

    private InteractionResult handleWaterValveBind(net.minecraft.server.level.ServerLevel level,
            org.agmas.noellesroles.content.block_entity.scene.WaterValveBlockEntity valve, BlockPos pos, Player player) {
        if (lastWaterValvePos == null || lastWaterValvePos.equals(pos)) {
            lastWaterValvePos = pos;
            player.displayClientMessage(
                    Component.translatable("message.noellesroles.water_valve.first_selected").withStyle(ChatFormatting.AQUA),
                    true);
            return InteractionResult.SUCCESS;
        }
        BlockEntity firstBe = level.getBlockEntity(lastWaterValvePos);
        valve.setPartnerPos(lastWaterValvePos);
        if (firstBe instanceof org.agmas.noellesroles.content.block_entity.scene.WaterValveBlockEntity first) {
            first.setPartnerPos(pos);
        }
        player.displayClientMessage(
                Component.translatable("message.noellesroles.water_valve.pair_bound").withStyle(ChatFormatting.GREEN),
                true);
        lastWaterValvePos = null;
        return InteractionResult.SUCCESS;
    }

    private InteractionResult handleDebrisPileBind(net.minecraft.server.level.ServerLevel level,
            org.agmas.noellesroles.content.block_entity.scene.DebrisPileBlockEntity pile, BlockPos pos, Player player) {
        if (player.isShiftKeyDown() && lastDebrisPilePos != null && lastDebrisPilePos.equals(pos)) {
            lastDebrisPilePos = null;
            player.displayClientMessage(Component.translatable("message.noellesroles.debris_pile.selection_cleared")
                    .withStyle(ChatFormatting.GREEN), true);
            return InteractionResult.SUCCESS;
        }
        if (lastDebrisPilePos == null || lastDebrisPilePos.equals(pos)) {
            lastDebrisPilePos = pos;
            player.displayClientMessage(Component.translatable("message.noellesroles.debris_pile.first_selected")
                    .withStyle(ChatFormatting.AQUA), true);
            return InteractionResult.SUCCESS;
        }
        BlockEntity firstBe = level.getBlockEntity(lastDebrisPilePos);
        if (firstBe instanceof org.agmas.noellesroles.content.block_entity.scene.DebrisPileBlockEntity first) {
            java.util.Set<BlockPos> group = new java.util.HashSet<>();
            group.add(lastDebrisPilePos.immutable());
            group.add(pos.immutable());
            group.addAll(first.linked());
            group.addAll(pile.linked());
            for (BlockPos groupPos : group) {
                BlockEntity be = level.getBlockEntity(groupPos);
                if (be instanceof org.agmas.noellesroles.content.block_entity.scene.DebrisPileBlockEntity linkedPile) {
                    for (BlockPos target : group) {
                        linkedPile.addLinked(target);
                    }
                }
            }
            player.displayClientMessage(Component.translatable("message.noellesroles.debris_pile.group_bound")
                    .withStyle(ChatFormatting.GREEN), true);
            return InteractionResult.SUCCESS;
        }
        lastDebrisPilePos = pos;
        player.displayClientMessage(Component.translatable("message.noellesroles.debris_pile.first_selected")
                .withStyle(ChatFormatting.AQUA), true);
        return InteractionResult.SUCCESS;
    }

    /**
     * 激光轰击中心绑定：把多个中心串成<strong>同一条</strong>轰击序列（不是一对一）。
     *
     * <p>用法：右键 A 选中 → 右键 B，A、B 连成一条链（A 与 B 互相记录）；接着再右键 C，
     * 因为每次绑定后「选中点」会顺延到刚点的那个方块，所以 B、C 也会连上，最终 A/B/C 是<b>一条</b>序列。
     * 也可以直接把一个已经成链的方块与另一条链合并（两组会取并集）。
     *
     * <p>组内按每个方块自己设置的「轰击序列数」从小到大依次轰击（见 LaserStrikeDirector）。
     * 潜行右键某个中心可以清空它所在的整条链。
     */
    private InteractionResult handleLaserCenterBind(net.minecraft.server.level.ServerLevel level,
            org.agmas.noellesroles.content.block_entity.scene.LaserStrikeCenterBlockEntity center,
            BlockPos pos, Player player) {
        if (player.isShiftKeyDown()) {
            center.clearGroup();
            lastLaserCenterPos = null;
            player.displayClientMessage(Component
                    .translatable("message.noellesroles.laser_strike_center.selection_cleared")
                    .withStyle(ChatFormatting.GREEN), true);
            return InteractionResult.SUCCESS;
        }
        if (lastLaserCenterPos == null || lastLaserCenterPos.equals(pos)) {
            lastLaserCenterPos = pos.immutable();
            player.displayClientMessage(Component
                    .translatable("message.noellesroles.laser_strike_center.first_selected")
                    .withStyle(ChatFormatting.AQUA), true);
            return InteractionResult.SUCCESS;
        }
        BlockEntity anchorBe = level.getBlockEntity(lastLaserCenterPos);
        if (anchorBe instanceof org.agmas.noellesroles.content.block_entity.scene.LaserStrikeCenterBlockEntity anchor) {
            // 两组取并集：这样「A-B 之后再 B-C」会得到 A/B/C 一整条链，
            // 已存在的链与另一条链相连也会正确合并。
            java.util.Set<BlockPos> group = new java.util.HashSet<>();
            group.add(lastLaserCenterPos.immutable());
            group.add(pos.immutable());
            group.addAll(anchor.linked());
            group.addAll(center.linked());
            for (BlockPos groupPos : group) {
                // 只处理已加载区块，避免一次点击把远处区块全部强行加载
                if (level.isLoaded(groupPos) && level.getBlockEntity(groupPos)
                        instanceof org.agmas.noellesroles.content.block_entity.scene.LaserStrikeCenterBlockEntity linkedCenter) {
                    linkedCenter.attachGroup(group);
                }
            }
            // 选中点顺延到刚点的方块，方便继续往链上接下一个
            lastLaserCenterPos = pos.immutable();
            player.displayClientMessage(Component
                    .translatable("message.noellesroles.laser_strike_center.group_bound", group.size())
                    .withStyle(ChatFormatting.GREEN), true);
            return InteractionResult.SUCCESS;
        }
        lastLaserCenterPos = pos.immutable();
        player.displayClientMessage(Component
                .translatable("message.noellesroles.laser_strike_center.first_selected")
                .withStyle(ChatFormatting.AQUA), true);
        return InteractionResult.SUCCESS;
    }

    /**
     * 滑索柱连线：右键第一根柱子选中，右键第二根柱子连上（已连上则断开）。
     * 潜行右键清空该柱子的全部连接。手动连线可以跨高度、可以斜拉。
     */
    private InteractionResult handleZiplineBind(Level level, BlockPos pos, Player player) {
        if (player.isShiftKeyDown()) {
            ZiplineBlock.unlinkAll(level, pos);
            lastZiplinePos = null;
            player.displayClientMessage(
                    Component.translatable("message.item.starrailexpress.binding_tool.zipline_cleared")
                            .withStyle(ChatFormatting.GREEN),
                    true);
            return InteractionResult.SUCCESS;
        }

        if (lastZiplinePos == null || lastZiplinePos.equals(pos)) {
            lastZiplinePos = lastZiplinePos == null ? pos.immutable() : null;
            player.displayClientMessage(
                    Component.translatable(lastZiplinePos == null
                            ? "message.item.starrailexpress.binding_tool.zipline_unselected"
                            : "message.item.starrailexpress.binding_tool.zipline_first")
                            .withStyle(ChatFormatting.AQUA),
                    true);
            return InteractionResult.SUCCESS;
        }

        if (!(level.getBlockEntity(lastZiplinePos) instanceof ZiplineBlockEntity firstZbe)) {
            lastZiplinePos = pos.immutable();
            player.displayClientMessage(
                    Component.translatable("message.item.starrailexpress.binding_tool.zipline_first")
                            .withStyle(ChatFormatting.AQUA),
                    true);
            return InteractionResult.SUCCESS;
        }

        if (!lastZiplinePos.closerThan(pos, ZiplineBlock.MAX_LINK_DISTANCE)) {
            player.displayClientMessage(
                    Component.translatable("message.item.starrailexpress.binding_tool.zipline_too_far",
                            ZiplineBlock.MAX_LINK_DISTANCE).withStyle(ChatFormatting.RED),
                    true);
            return InteractionResult.SUCCESS;
        }

        boolean connected = firstZbe.hasConnection(pos);
        if (connected) {
            ZiplineBlock.unlink(level, lastZiplinePos, pos);
        } else {
            ZiplineBlock.link(level, lastZiplinePos, pos);
        }
        player.displayClientMessage(
                Component.translatable(connected
                        ? "message.item.starrailexpress.binding_tool.zipline_unbound"
                        : "message.item.starrailexpress.binding_tool.zipline_bound",
                        lastZiplinePos.toShortString(), pos.toShortString())
                        .withStyle(connected ? ChatFormatting.YELLOW : ChatFormatting.GREEN),
                true);
        lastZiplinePos = null;
        return InteractionResult.SUCCESS;
    }

    /**
     * 列车端点绑定：出发点 ↔ 终点。两种点击顺序都支持；潜行右键出发点清除绑定。
     */
    private InteractionResult handleTrainBind(Level level, BlockPos pos, Player player, boolean departure) {
        if (!departure && player.isShiftKeyDown()) {
            lastTrainEndpointPos = null;
            player.displayClientMessage(Component.translatable("message.noellesroles.train.bind_cleared")
                    .withStyle(ChatFormatting.GREEN), true);
            return InteractionResult.SUCCESS;
        }
        if (departure && player.isShiftKeyDown()) {
            if (level.getBlockEntity(pos)
                    instanceof org.agmas.noellesroles.content.block_entity.scene.TrainDepartureBlockEntity be) {
                be.setDestination(null);
            }
            lastTrainEndpointPos = null;
            player.displayClientMessage(Component.translatable("message.noellesroles.train.bind_cleared")
                    .withStyle(ChatFormatting.GREEN), true);
            return InteractionResult.SUCCESS;
        }

        BlockPos previous = lastTrainEndpointPos;
        if (previous == null || previous.equals(pos)) {
            lastTrainEndpointPos = pos.immutable();
            player.displayClientMessage(Component.translatable(departure
                            ? "message.noellesroles.train.first_departure"
                            : "message.noellesroles.train.first_destination")
                    .withStyle(ChatFormatting.AQUA), true);
            return InteractionResult.SUCCESS;
        }

        org.agmas.noellesroles.content.block_entity.scene.TrainDepartureBlockEntity departureBe = null;
        BlockPos destinationPos = null;
        if (departure && level.getBlockEntity(previous)
                instanceof org.agmas.noellesroles.content.block_entity.scene.TrainDestinationBlockEntity) {
            departureBe = (org.agmas.noellesroles.content.block_entity.scene.TrainDepartureBlockEntity)
                    level.getBlockEntity(pos);
            destinationPos = previous;
        } else if (!departure && level.getBlockEntity(previous)
                instanceof org.agmas.noellesroles.content.block_entity.scene.TrainDepartureBlockEntity) {
            departureBe = (org.agmas.noellesroles.content.block_entity.scene.TrainDepartureBlockEntity)
                    level.getBlockEntity(previous);
            destinationPos = pos;
        }
        if (departureBe != null && destinationPos != null) {
            departureBe.setDestination(destinationPos);
            player.displayClientMessage(Component.translatable("message.noellesroles.train.bind_success",
                    departureBe.getBlockPos().toShortString(), destinationPos.toShortString())
                    .withStyle(ChatFormatting.GREEN), true);
            lastTrainEndpointPos = null;
        } else {
            lastTrainEndpointPos = pos.immutable();
            player.displayClientMessage(Component.translatable(departure
                            ? "message.noellesroles.train.first_departure"
                            : "message.noellesroles.train.first_destination")
                    .withStyle(ChatFormatting.AQUA), true);
        }
        return InteractionResult.SUCCESS;
    }

    /**
     * 乌篷船航线绑定（绑定工具的 {@code useOn} 与航线方块自身交互共用的唯一入口）。
     *
     * <p>
     * 蹲下右键第一个航线方块设为起点；之后普通右键其它航线方块依次串出航点；
     * 再次蹲下右键某个航线方块即为终点（同时也是最后一个航点）。
     * 整条航线写进起点方块的方块实体，且以<b>相对起点的偏移</b>保存，
     * 因此地图从复制模板区偏移到粘贴区、或换地图包原点后航线依然对齐。
     * 蹲下右键起点自身可以取消正在进行的绑定。
     * </p>
     */
    public static InteractionResult bindBoatRoute(Level level, BlockPos pos, Player player) {
        if (level.isClientSide || player == null) {
            return InteractionResult.PASS;
        }
        if (!(level.getBlockEntity(pos) instanceof BoatRouteBlockEntity clicked)) {
            return InteractionResult.PASS;
        }
        UUID playerId = player.getUUID();
        BlockPos pending = BOAT_ROUTE_ANCHORS.get(playerId);

        if (player.isShiftKeyDown()) {
            if (pending == null) {
                clicked.beginRoute();
                BOAT_ROUTE_ANCHORS.put(playerId, pos.immutable());
                player.displayClientMessage(Component
                        .translatable("message.item.starrailexpress.binding_tool.boat_route_started")
                        .withStyle(ChatFormatting.AQUA), true);
                return InteractionResult.SUCCESS;
            }
            if (pending.equals(pos)) {
                clicked.clearRoute();
                BOAT_ROUTE_ANCHORS.remove(playerId);
                player.displayClientMessage(Component
                        .translatable("message.item.starrailexpress.binding_tool.boat_route_cancelled")
                        .withStyle(ChatFormatting.YELLOW), true);
                return InteractionResult.SUCCESS;
            }
            if (!(level.getBlockEntity(pending) instanceof BoatRouteBlockEntity anchor)) {
                BOAT_ROUTE_ANCHORS.remove(playerId);
                player.displayClientMessage(Component
                        .translatable("message.item.starrailexpress.binding_tool.boat_route_anchor_missing")
                        .withStyle(ChatFormatting.RED), true);
                return InteractionResult.SUCCESS;
            }
            anchor.appendRoutePoint(pos);
            anchor.finishRoute();
            BOAT_ROUTE_ANCHORS.remove(playerId);
            player.displayClientMessage(Component
                    .translatable("message.item.starrailexpress.binding_tool.boat_route_finished",
                            anchor.getPath().size())
                    .withStyle(ChatFormatting.GREEN), true);
            return InteractionResult.SUCCESS;
        }

        if (pending == null) {
            player.displayClientMessage(Component
                    .translatable("message.item.starrailexpress.binding_tool.boat_route_need_start")
                    .withStyle(ChatFormatting.RED), true);
            return InteractionResult.SUCCESS;
        }
        if (!(level.getBlockEntity(pending) instanceof BoatRouteBlockEntity anchor)) {
            BOAT_ROUTE_ANCHORS.remove(playerId);
            player.displayClientMessage(Component
                    .translatable("message.item.starrailexpress.binding_tool.boat_route_anchor_missing")
                    .withStyle(ChatFormatting.RED), true);
            return InteractionResult.SUCCESS;
        }
        if (!anchor.appendRoutePoint(pos)) {
            player.displayClientMessage(Component
                    .translatable("message.item.starrailexpress.binding_tool.boat_route_duplicate")
                    .withStyle(ChatFormatting.YELLOW), true);
            return InteractionResult.SUCCESS;
        }
        player.displayClientMessage(Component
                .translatable("message.item.starrailexpress.binding_tool.boat_route_point_added",
                        anchor.getPath().size())
                .withStyle(ChatFormatting.AQUA), true);
        return InteractionResult.SUCCESS;
    }
    public static BlockPos CalcRelativePosition(BlockPos from, BlockPos to) {
        var x1 = from.getX();
        var x2 = to.getX();
        var y1 = from.getY();
        var y2 = to.getY();
        var z1 = from.getZ();
        var z2 = to.getZ();
        return new BlockPos(x2 - x1, y2 - y1, z2 - z1);
    }

    // @Override
    // public void appendHoverText(ItemStack itemStack, TooltipContext
    // tooltipContext, List<Component> list,
    // TooltipFlag tooltipFlag) {
    // list.add(Component.translatable(getDescriptionId() + ".tooltip"));
    // }

    // public item.starrailexpress.binding_tool.tooltip
    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level world = context.getLevel();
        if (world.isClientSide)
            return InteractionResult.PASS;
        BlockPos pos = context.getClickedPos();
        Player player = context.getPlayer();
        if (player == null) {
            return InteractionResult.PASS;
        }

        // 反应堆绑定：好人（非创造）也可使用，用于关闭破坏任务的反应堆
        BlockEntity clicked = world.getBlockEntity(pos);
        if (clicked instanceof org.agmas.noellesroles.content.block_entity.scene.ReactorBlockEntity reactor
                && world instanceof net.minecraft.server.level.ServerLevel serverLevel) {
            return handleReactorBind(serverLevel, reactor, pos, player);
        }
        // 水阀绑定
        if (clicked instanceof org.agmas.noellesroles.content.block_entity.scene.WaterValveBlockEntity valve
                && world instanceof net.minecraft.server.level.ServerLevel serverLevel) {
            return handleWaterValveBind(serverLevel, valve, pos, player);
        }
        if (clicked instanceof org.agmas.noellesroles.content.block_entity.scene.DebrisPileBlockEntity pile
                && world instanceof net.minecraft.server.level.ServerLevel serverLevel) {
            return handleDebrisPileBind(serverLevel, pile, pos, player);
        }
        // 激光轰击中心：把多个中心串成一条轰击序列（组内按各自的「轰击序列数」依次轰击）
        if (clicked instanceof org.agmas.noellesroles.content.block_entity.scene.LaserStrikeCenterBlockEntity laser
                && world instanceof net.minecraft.server.level.ServerLevel serverLevel) {
            return handleLaserCenterBind(serverLevel, laser, pos, player);
        }
        // 列车出发点 ↔ 终点绑定
        if (clicked instanceof org.agmas.noellesroles.content.block_entity.scene.TrainDepartureBlockEntity) {
            return handleTrainBind(world, pos, player, true);
        }
        if (clicked instanceof org.agmas.noellesroles.content.block_entity.scene.TrainDestinationBlockEntity) {
            return handleTrainBind(world, pos, player, false);
        }

        // 乌篷船航线绑定：蹲下右键起点 → 依次右键串航点 → 再次蹲下右键收尾
        if (clicked instanceof BoatRouteBlockEntity) {
            return bindBoatRoute(world, pos, player);
        }

        if (!player.isCreative()) {
            return InteractionResult.PASS;
        }

        BlockEntity blockEntity = world.getBlockEntity(pos);

        if (blockEntity instanceof ZiplineBlockEntity) {
            return handleZiplineBind(world, pos, player);
        }

        if (blockEntity instanceof CameraBlockEntity) {
            // 右键点击摄像头：保存摄像头位置
            lastCameraPos = pos;
            player.displayClientMessage(
                    Component.translatable("sre.auto.d17ebe83ebbc").append(String.valueOf(pos.getX())).append(", Y=").append(String.valueOf(pos.getY())).append(", Z=").append(String.valueOf(pos.getZ()))
                            .withStyle(ChatFormatting.GREEN),
                    true);
            if (SRE.REPLAY_MANAGER != null) {
                SRE.REPLAY_MANAGER.recordItemUse(player.getUUID(), BuiltInRegistries.ITEM.getKey(this));
            }
            return InteractionResult.SUCCESS;
        } else if (blockEntity instanceof SecurityMonitorBlockEntity) {
            // 右键点击监控器：保存摄像头位置到监控器
            if (lastCameraPos != null) {
                SecurityMonitorBlockEntity monitorEntity = (SecurityMonitorBlockEntity) blockEntity;
                monitorEntity.addCameraPosition(CalcRelativePosition(pos, lastCameraPos));
                player.displayClientMessage(Component.translatable("sre.auto.5e3b433909c7").withStyle(ChatFormatting.AQUA), true);
                player.displayClientMessage(Component.translatable("sre.auto.acb6eb2a2c2d").append(String.valueOf(lastCameraPos.getX())).append(", Y=").append(String.valueOf(lastCameraPos.getY())).append(", Z=").append(String.valueOf(lastCameraPos.getZ())).withStyle(ChatFormatting.GRAY), false);
                player.displayClientMessage(
                        Component.translatable("sre.auto.6927d293aaa0").append(String.valueOf(pos.getX())).append(", Y=").append(String.valueOf(pos.getY())).append(", Z=").append(String.valueOf(pos.getZ()))
                                .withStyle(ChatFormatting.GRAY),
                        false);
                if (SRE.REPLAY_MANAGER != null) {
                    SRE.REPLAY_MANAGER.recordItemUse(player.getUUID(), BuiltInRegistries.ITEM.getKey(this));
                }
            } else {
                player.displayClientMessage(Component.translatable("sre.auto.ccbc17bcd6e2").withStyle(ChatFormatting.RED), true);
            }
            return InteractionResult.SUCCESS;
        } else if (blockEntity instanceof RemoteRedstoneBlockEntity re) {
            if (player.isShiftKeyDown()) {
                lastCameraPos = null;
                re.setTargetBlockPos(null);
                player.displayClientMessage(
                        Component.translatable("message.item.starrailexpress.binding_tool.cleared")
                                .withStyle(ChatFormatting.GREEN),
                        true);
                return InteractionResult.SUCCESS;
            }
            if (lastCameraPos == null) {
                lastCameraPos = pos;
                player.displayClientMessage(
                        Component.translatable("message.item.starrailexpress.binding_tool.bind_pos_remote_redstone")
                                .withStyle(ChatFormatting.AQUA),
                        true);
            } else {
                var blockEntity2 = world.getBlockEntity(lastCameraPos);
                if (blockEntity2 instanceof RemoteRedstoneBlockEntity re2) {
                    re2.setTargetBlockPos(CalcRelativePosition(lastCameraPos,pos));
                    player.displayClientMessage(
                            Component
                                    .translatable("message.item.starrailexpress.binding_tool.bind_remote_redstone",
                                            lastCameraPos.toShortString(), pos.toShortString())
                                    .withStyle(ChatFormatting.GREEN),
                            true);
                }

                lastCameraPos = null;
            }
            return InteractionResult.SUCCESS;
        }
        player.displayClientMessage(
                Component.translatable("message.item.starrailexpress.binding_tool.invalid")
                        .withStyle(ChatFormatting.RED),
                true);
        return InteractionResult.PASS;
    }
}
