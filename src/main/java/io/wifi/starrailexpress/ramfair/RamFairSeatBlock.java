package io.wifi.starrailexpress.ramfair;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.wifi.starrailexpress.content.block.MountableBlock;
import io.wifi.starrailexpress.ramfair.RamFairStyle.Cell;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

class RamFairSeatBlock extends MountableBlock {
    private static final MapCodec<RamFairSeatBlock> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            RamFairStyle.CODEC.fieldOf("style").forGetter(block -> block.style), propertiesCodec()
    ).apply(instance, RamFairSeatBlock::new));
    static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    final RamFairStyle style;

    RamFairSeatBlock(RamFairStyle style, Properties properties) {
        super(properties);
        this.style = style;
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.setValue(FACING, mirror.mirror(state.getValue(FACING)));
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        Cell cell = state.getOptionalValue(Loveseat.RIGHT).orElse(false) ? Cell.RIGHT : Cell.BASE;
        return style.shape(cell, state.getValue(FACING));
    }

    @Override
    public Vec3 getSitPos(Level level, BlockState state, BlockPos pos) {
        // 与江南坐具共用 SeatEntity 的乘客挂点及坐姿偏移。
        return new Vec3(0.5, style.seatHeight / 16.0 - 1.0 + 0.6 - 0.75, 0.5);
    }

    /** 两个独立坐位，按模型的局部 X 轴分左右；只由左半格掉落整件。 */
    static final class Loveseat extends RamFairSeatBlock {
        static final BooleanProperty RIGHT = BooleanProperty.create("right");
        private static final MapCodec<Loveseat> CODEC = simpleCodec(Loveseat::new);

        Loveseat(Properties properties) {
            super(RamFairStyle.CLOUD_LOVESEAT, properties);
            registerDefaultState(defaultBlockState().setValue(RIGHT, false));
        }

        @Override
        protected MapCodec<Loveseat> codec() {
            return CODEC;
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(RIGHT);
        }

        private static Direction towardOther(BlockState state) {
            Direction facing = state.getValue(FACING);
            return state.getValue(RIGHT) ? facing.getCounterClockWise() : facing.getClockWise();
        }

        @Override
        public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
            BlockState left = super.getStateForPlacement(context);
            BlockPos right = context.getClickedPos().relative(towardOther(left));
            return RamFairBlock.canPlacePart(context, right, left.setValue(RIGHT, true)) ? left : null;
        }

        @Override
        public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
            super.setPlacedBy(level, pos, state, placer, stack);
            if (!level.isClientSide) {
                level.setBlock(pos.relative(towardOther(state)), state.cycle(RIGHT), Block.UPDATE_ALL);
            }
        }

        @Override
        protected BlockState updateShape(BlockState state, Direction direction, BlockState neighbor, LevelAccessor level,
                                         BlockPos pos, BlockPos neighborPos) {
            if (direction == towardOther(state) && neighbor != state.cycle(RIGHT)) return Blocks.AIR.defaultBlockState();
            return state;
        }

        @Override
        public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
            if (!level.isClientSide && player.isCreative() && state.getValue(RIGHT)) {
                BlockPos left = pos.relative(towardOther(state));
                if (level.getBlockState(left) == state.cycle(RIGHT)) {
                    level.setBlock(left, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
                }
            }
            return super.playerWillDestroy(level, pos, state, player);
        }

        @Override
        protected BlockState mirror(BlockState state, Mirror mirror) {
            return mirror == Mirror.NONE ? state : super.mirror(state, mirror).cycle(RIGHT);
        }
    }
}
