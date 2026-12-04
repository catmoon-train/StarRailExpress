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

package org.agmas.noellesroles.content.block.scene;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.agmas.noellesroles.content.block_entity.scene.TrainTimetableBlockEntity;
import org.agmas.noellesroles.init.ModSceneBlocks;
import org.jetbrains.annotations.Nullable;

/**
 * 列车时刻表：3 格长 × 2 格高的板状多方块结构（参考床 / 跑步机的 PART 写法）。
 *
 * <p>以放置时的中心下格为锚点（PART = {@link #ANCHOR_PART}），只有锚点持有倒计时用的方块实体，
 * 碰撞形状 6 格共用同一块板。
 *
 * <p>板面本身由 6 格各自的方块模型（{@code train_timetable_part0..5}）拼出，每一格只取整张
 * 纹理中对应的那一段 UV；方块实体渲染器再在模型外侧叠一层板与倒计时文字。这样即使方块实体
 * 在客户端没有恢复（重启 / 重进世界后最容易出现），板面依然可见。
 */
public class TrainTimetableBlock extends BaseEntityBlock {
    public static final MapCodec<TrainTimetableBlock> CODEC = simpleCodec(TrainTimetableBlock::new);
    public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final IntegerProperty PART = IntegerProperty.create("part", 0, 5);
    public static final int ANCHOR_PART = 4;
    private static final ThreadLocal<Boolean> REMOVING = ThreadLocal.withInitial(() -> false);

    private static final VoxelShape SHAPE_SOUTH = Shapes.box(-1.0D, 0.0D, 0.8125D, 2.0D, 2.0D, 1.0D);
    private static final VoxelShape SHAPE_NORTH = Shapes.box(-1.0D, 0.0D, 0.0D, 2.0D, 2.0D, 0.1875D);
    private static final VoxelShape SHAPE_EAST = Shapes.box(0.8125D, 0.0D, -1.0D, 1.0D, 2.0D, 2.0D);
    private static final VoxelShape SHAPE_WEST = Shapes.box(0.0D, 0.0D, -1.0D, 0.1875D, 2.0D, 2.0D);

    public TrainTimetableBlock(Properties properties) {
        super(properties.noOcclusion());
        registerDefaultState(stateDefinition.any()
                .setValue(FACING, Direction.NORTH)
                .setValue(PART, ANCHOR_PART));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    public BlockState rotate(BlockState state, net.minecraft.world.level.block.Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    public BlockState mirror(BlockState state, net.minecraft.world.level.block.Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, PART);
    }

    /** 板面横向延伸的方向：面朝 Z 时沿 X，面朝 X 时沿 Z。 */
    public static Direction spanDirection(Direction facing) {
        return facing.getAxis() == Direction.Axis.X ? Direction.SOUTH : Direction.EAST;
    }

    /** 某个 PART 相对于锚点的偏移。 */
    public static BlockPos partOffset(Direction facing, int part) {
        Direction span = spanDirection(facing);
        int col = (part % 3) - 1;
        int row = part / 3;
        return new BlockPos(span.getStepX() * col, row, span.getStepZ() * col);
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        BlockPos origin = ctx.getClickedPos();
        Direction facing = ctx.getHorizontalDirection().getOpposite();
        Level level = ctx.getLevel();
        for (int part = 0; part < 6; part++) {
            BlockPos pos = origin.offset(partOffset(facing, part));
            if (!level.getBlockState(pos).canBeReplaced(ctx) || !level.getWorldBorder().isWithinBounds(pos)) {
                return null;
            }
        }
        return defaultBlockState().setValue(FACING, facing).setValue(PART, ANCHOR_PART);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state,
            @Nullable net.minecraft.world.entity.LivingEntity placer, net.minecraft.world.item.ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level.isClientSide) {
            return;
        }
        Direction facing = state.getValue(FACING);
        for (int part = 0; part < 6; part++) {
            if (part == ANCHOR_PART) {
                continue;
            }
            BlockPos target = pos.offset(partOffset(facing, part));
            level.setBlock(target, state.setValue(PART, part), Block.UPDATE_ALL);
        }
        level.blockUpdated(pos, Blocks.AIR);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && !movedByPiston && !REMOVING.get()) {
            REMOVING.set(true);
            try {
                Direction facing = state.getValue(FACING);
                // 被破坏的可能不是锚点格，先按 PART 反推出锚点，再以锚点为基准清理整块板。
                BlockPos anchor = pos.subtract(partOffset(facing, state.getValue(PART)));
                for (int part = 0; part < 6; part++) {
                    BlockPos target = anchor.offset(partOffset(facing, part));
                    // 必须先用 isLoaded 挡住未加载区块：区块卸载 / 保存世界期间调用
                    // getBlockState / setBlock 会触发同步区块加载，直接卡死存档流程。
                    if (target.equals(pos) || !level.isLoaded(target)) {
                        continue;
                    }
                    if (level.getBlockState(target).is(this)) {
                        level.setBlock(target, Blocks.AIR.defaultBlockState(),
                                Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
                    }
                }
            } finally {
                REMOVING.set(false);
            }
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        // 板面由 6 个 PART 各自的方块模型拼出（train_timetable_part0..5）：这条渲染路径
        // 完全走原版区块渲染，不依赖方块实体，所以重启 / 重进世界后也一定可见。
        // TrainTimetableRenderer 仍然会再画一份板 + 倒计时，位置在模型外侧，正常时把模型
        // 完全遮住，外观与以前一致；一旦方块实体渲染失效，模型就是保底可见的那一份。
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        // 6 个占位格都返回同一块板的形状，否则非锚点格没有碰撞/选中框。
        return boardShape(state);
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos,
            CollisionContext context) {
        return boardShape(state);
    }

    private static VoxelShape boardShape(BlockState state) {
        return switch (state.getValue(FACING)) {
            case SOUTH -> SHAPE_SOUTH;
            case NORTH -> SHAPE_NORTH;
            case EAST -> SHAPE_EAST;
            case WEST -> SHAPE_WEST;
            default -> SHAPE_SOUTH;
        };
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return state.getValue(PART) == ANCHOR_PART ? new TrainTimetableBlockEntity(pos, state) : null;
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(net.minecraft.world.level.Level level,
            BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null
                : createTickerHelper(type, ModSceneBlocks.TRAIN_TIMETABLE_ENTITY,
                        TrainTimetableBlockEntity::serverTick);
    }
}
