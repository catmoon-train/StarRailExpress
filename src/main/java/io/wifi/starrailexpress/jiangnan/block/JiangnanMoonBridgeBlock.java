package io.wifi.starrailexpress.jiangnan.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 桥侧的装饰锚点，桥面、桥身及碰撞仍由原版方块提供。 */
public final class JiangnanMoonBridgeBlock extends BaseEntityBlock {
    public static final MapCodec<JiangnanMoonBridgeBlock> CODEC = simpleCodec(JiangnanMoonBridgeBlock::new);
    public static final EnumProperty<Direction.Axis> AXIS = BlockStateProperties.HORIZONTAL_AXIS;
    public static final BooleanProperty WIDE = BooleanProperty.create("wide");
    // 旧存档的桥心默认在锚点北侧（X 轴桥）或西侧（Z 轴桥）。
    public static final BooleanProperty REVERSED = BooleanProperty.create("reversed");
    private static final VoxelShape OUTLINE = Block.box(5, 5, 5, 11, 11, 11);

    public JiangnanMoonBridgeBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(AXIS, Direction.Axis.X).setValue(WIDE, true)
                .setValue(REVERSED, false));
    }

    @Override
    protected MapCodec<JiangnanMoonBridgeBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(AXIS, WIDE, REVERSED);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(AXIS, context.getHorizontalDirection().getAxis())
                .setValue(WIDE, !context.isSecondaryUseActive());
    }

    public record Orientation(Direction.Axis axis, boolean reversed) {
        public static Orientation from(BlockState state) {
            return new Orientation(state.getValue(AXIS), state.getValue(REVERSED));
        }

        private Direction towardCenter() {
            Direction normal = axis == Direction.Axis.X ? Direction.NORTH : Direction.WEST;
            return reversed ? normal.getOpposite() : normal;
        }

        public Orientation transform(Mirror mirror, Rotation rotation) {
            Direction direction = rotation.rotate(mirror.mirror(towardCenter()));
            return new Orientation(direction.getClockWise().getAxis(),
                    direction.getAxisDirection() == Direction.AxisDirection.POSITIVE);
        }

        private BlockState apply(BlockState state) {
            return state.setValue(AXIS, axis).setValue(REVERSED, reversed);
        }
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return Orientation.from(state).transform(Mirror.NONE, rotation).apply(state);
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return Orientation.from(state).transform(mirror, Rotation.NONE).apply(state);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.ENTITYBLOCK_ANIMATED;
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return OUTLINE;
    }

    @Override
    public JiangnanArchBlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new JiangnanArchBlockEntity(pos, state);
    }
}
