package io.wifi.starrailexpress.jiangnan.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

public class JiangnanCurvedEaveBlock extends BaseEntityBlock {
    public enum EaveShape implements StringRepresentable {
        STRAIGHT("straight"),
        OUTER_CORNER("outer_corner"),
        INNER_CORNER("inner_corner"),
        RIDGE_END("ridge_end");

        private final String serialized;

        EaveShape(String serialized) {
            this.serialized = serialized;
        }

        @Override
        public String getSerializedName() {
            return serialized;
        }
    }

    public static final MapCodec<JiangnanCurvedEaveBlock> CODEC = simpleCodec(JiangnanCurvedEaveBlock::new);
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final EnumProperty<EaveShape> SHAPE = EnumProperty.create("eave_shape", EaveShape.class);
    public static final BooleanProperty LEFT = BooleanProperty.create("left");
    public static final BooleanProperty RIGHT = BooleanProperty.create("right");
    private static final VoxelShape BASE_SHAPE = Block.box(0, 0, 0, 16, 10, 16);

    public JiangnanCurvedEaveBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(SHAPE, EaveShape.STRAIGHT)
                .setValue(LEFT, false).setValue(RIGHT, false));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    /** 飞檐固定造型由区块烘焙像素模型，方块实体只补画檐角风铎。 */
    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return BASE_SHAPE;
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction facing = context.getHorizontalDirection().getOpposite();
        Direction side = context.getClickedFace();
        if (side.getAxis().isHorizontal() && !context.isSecondaryUseActive()) {
            BlockState adjacent = context.getLevel().getBlockState(context.getClickedPos().relative(side.getOpposite()));
            if (adjacent.is(this) && adjacent.getValue(FACING).getAxis() != side.getAxis()) {
                facing = adjacent.getValue(FACING);
            }
        }
        return withConnections(defaultBlockState().setValue(FACING, facing), context.getLevel(), context.getClickedPos());
    }

    private BlockState withConnections(BlockState state, BlockGetter level, BlockPos pos) {
        Direction facing = state.getValue(FACING);
        // 正北模型的左端为西侧；旋转时两端随朝向一起转动。
        return state.setValue(LEFT, connects(level.getBlockState(pos.relative(facing.getCounterClockWise())), facing))
                .setValue(RIGHT, connects(level.getBlockState(pos.relative(facing.getClockWise())), facing));
    }

    private boolean connects(BlockState neighbor, Direction facing) {
        return neighbor.is(this) && neighbor.getValue(FACING) == facing;
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction direction, BlockState neighbor, LevelAccessor level,
                                     BlockPos pos, BlockPos neighborPos) {
        return withConnections(state, level, pos);
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        if (mirror == Mirror.NONE) return state;
        return state.setValue(FACING, mirror.mirror(state.getValue(FACING)))
                .setValue(LEFT, state.getValue(RIGHT)).setValue(RIGHT, state.getValue(LEFT));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, SHAPE, LEFT, RIGHT);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new JiangnanArchBlockEntity(pos, state);
    }
}
