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
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.agmas.noellesroles.game.minigame.weightlifting.WeightliftingMinigameSessions;
import org.jetbrains.annotations.Nullable;

/**
 * 举重器材（卧推举重架，双格多方块结构，带 3D 建模）：
 * <ul>
 *     <li>{@link BedPart#FOOT}：卧推凳尾端与护腿滚筒。</li>
 *     <li>{@link BedPart#HEAD}：卧推靠背 + 杠铃架立柱与配重杠铃。</li>
 *     <li>右键任意部件进入举重小游戏，通过交替按 A/B（约 10 秒）完成「锻炼」任务；会被场景扫描器识别（type = 5）。</li>
 * </ul>
 */
public class WeightliftingBenchBlock extends HorizontalDirectionalBlock {
    public static final MapCodec<WeightliftingBenchBlock> CODEC = simpleCodec(WeightliftingBenchBlock::new);
    public static final EnumProperty<BedPart> PART = BlockStateProperties.BED_PART;

    private static final VoxelShape FOOT_NS = Block.box(2.0D, 0.0D, 0.0D, 14.0D, 9.0D, 16.0D);
    private static final VoxelShape FOOT_EW = Block.box(0.0D, 0.0D, 2.0D, 16.0D, 9.0D, 14.0D);

    private static final VoxelShape HEAD_NORTH = Shapes.or(
            FOOT_NS,
            Block.box(0.0D, 0.0D, 1.0D, 16.0D, 16.0D, 7.0D));
    private static final VoxelShape HEAD_SOUTH = Shapes.or(
            FOOT_NS,
            Block.box(0.0D, 0.0D, 9.0D, 16.0D, 16.0D, 15.0D));
    private static final VoxelShape HEAD_EAST = Shapes.or(
            FOOT_EW,
            Block.box(9.0D, 0.0D, 0.0D, 15.0D, 16.0D, 16.0D));
    private static final VoxelShape HEAD_WEST = Shapes.or(
            FOOT_EW,
            Block.box(1.0D, 0.0D, 0.0D, 7.0D, 16.0D, 16.0D));

    public WeightliftingBenchBlock(Properties properties) {
        super(properties.noOcclusion());
        this.registerDefaultState(this.stateDefinition.any()
                .setValue(FACING, Direction.NORTH)
                .setValue(PART, BedPart.FOOT));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, PART);
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        Direction facing = ctx.getHorizontalDirection();
        BlockPos pos = ctx.getClickedPos();
        BlockPos headPos = pos.relative(facing);
        Level level = ctx.getLevel();
        if (level.getBlockState(headPos).canBeReplaced(ctx) && level.getWorldBorder().isWithinBounds(headPos)) {
            return this.defaultBlockState().setValue(FACING, facing).setValue(PART, BedPart.FOOT);
        }
        return null;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state,
            @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide) {
            BlockPos headPos = pos.relative(state.getValue(FACING));
            level.setBlock(headPos, state.setValue(PART, BedPart.HEAD), Block.UPDATE_ALL);
            level.blockUpdated(pos, Blocks.AIR);
            state.updateNeighbourShapes(level, pos, Block.UPDATE_ALL);
        }
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction direction, BlockState neighborState,
            LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        if (direction == getNeighbourDirection(state.getValue(PART), state.getValue(FACING))) {
            return neighborState.is(this) && neighborState.getValue(PART) != state.getValue(PART)
                    ? state
                    : Blocks.AIR.defaultBlockState();
        }
        return super.updateShape(state, direction, neighborState, level, pos, neighborPos);
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide && player.isCreative()) {
            BedPart part = state.getValue(PART);
            if (part == BedPart.FOOT) {
                BlockPos headPos = pos.relative(getNeighbourDirection(part, state.getValue(FACING)));
                BlockState headState = level.getBlockState(headPos);
                if (headState.is(this) && headState.getValue(PART) == BedPart.HEAD) {
                    level.setBlock(headPos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
                    level.levelEvent(player, 2001, headPos, Block.getId(headState));
                }
            }
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    private static Direction getNeighbourDirection(BedPart part, Direction facing) {
        return part == BedPart.FOOT ? facing : facing.getOpposite();
    }

    public static BlockPos resolveAnchorPos(BlockPos pos, BlockState state) {
        if (state.getValue(PART) == BedPart.HEAD) {
            return pos;
        }
        return pos.relative(state.getValue(FACING));
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        Direction facing = state.getValue(FACING);
        if (state.getValue(PART) == BedPart.FOOT) {
            return (facing == Direction.EAST || facing == Direction.WEST) ? FOOT_EW : FOOT_NS;
        }
        return switch (facing) {
            case SOUTH -> HEAD_SOUTH;
            case EAST -> HEAD_EAST;
            case WEST -> HEAD_WEST;
            default -> HEAD_NORTH;
        };
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && level instanceof net.minecraft.server.level.ServerLevel serverLevel) {
            WeightliftingMinigameSessions.releaseBench(serverLevel, resolveAnchorPos(pos, state));
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
            BlockHitResult hit) {
        if (player.isSpectator()) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (player instanceof ServerPlayer serverPlayer) {
            BlockPos anchorPos = resolveAnchorPos(pos, state);
            WeightliftingMinigameSessions.open(serverPlayer, anchorPos);
        }
        return InteractionResult.CONSUME;
    }
}
