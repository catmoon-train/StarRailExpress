package io.wifi.starrailexpress.jiangnan.block;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.wifi.starrailexpress.content.block.api.LightBlockInterface;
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
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

public class JiangnanLanternBlock extends BaseEntityBlock implements LightBlockInterface {
    public enum LanternKind implements StringRepresentable {
        PALACE("palace"),
        STONE("stone");

        public static final Codec<LanternKind> CODEC = StringRepresentable.fromEnum(LanternKind::values);
        private final String name;

        LanternKind(String name) {
            this.name = name;
        }

        @Override
        public String getSerializedName() {
            return name;
        }
    }

    public static final MapCodec<JiangnanLanternBlock> CODEC = RecordCodecBuilder.mapCodec(inst -> inst.group(
            LanternKind.CODEC.fieldOf("kind").forGetter(b -> b.kind),
            propertiesCodec()
    ).apply(inst, JiangnanLanternBlock::new));

    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty WALL_MOUNTED = BooleanProperty.create("wall_mounted");
    private static final VoxelShape PALACE_SHAPE = Block.box(4, 2, 4, 12, 16, 12);
    private static final VoxelShape[] PALACE_WALL_SHAPES = createWallShapes();
    private static final VoxelShape STONE_SHAPE = Block.box(4, 0, 4, 12, 15, 12);

    private final LanternKind kind;

    public JiangnanLanternBlock(LanternKind kind, Properties properties) {
        super(properties);
        this.kind = kind;
        registerDefaultState(stateDefinition.any()
                .setValue(FACING, Direction.NORTH)
                .setValue(WALL_MOUNTED, false)
                .setValue(LIT, true)
                .setValue(ACTIVE, true));
    }

    public LanternKind getKind() {
        return kind;
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    /** 灯架与灯罩由区块烘焙像素模型，方块实体只补画点亮时的灯芯光晕。 */
    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (kind == LanternKind.STONE) return STONE_SHAPE;
        return state.getValue(WALL_MOUNTED) ? PALACE_WALL_SHAPES[state.getValue(FACING).get2DDataValue()] : PALACE_SHAPE;
    }

    private static VoxelShape[] createWallShapes() {
        // 正北模型的墙在南侧，横杆从灯顶伸向墙面，背板紧贴方块边界。
        VoxelShape bracket = Shapes.or(Block.box(7, 14, 8, 9, 16, 16), Block.box(6, 11, 15, 10, 16, 16));
        VoxelShape[] shapes = new VoxelShape[4];
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            VoxelShape[] shape = {PALACE_SHAPE};
            bracket.forAllBoxes((x0, y0, z0, x1, y1, z1) -> {
                VoxelShape rotated = switch (facing) {
                    case EAST -> Shapes.box(1 - z1, y0, x0, 1 - z0, y1, x1);
                    case SOUTH -> Shapes.box(1 - x1, y0, 1 - z1, 1 - x0, y1, 1 - z0);
                    case WEST -> Shapes.box(z0, y0, 1 - x1, z1, y1, 1 - x0);
                    default -> Shapes.box(x0, y0, z0, x1, y1, z1);
                };
                shape[0] = Shapes.or(shape[0], rotated);
            });
            shapes[facing.get2DDataValue()] = shape[0];
        }
        return shapes;
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction face = context.getClickedFace();
        Direction facing = kind == LanternKind.PALACE && face.getAxis().isHorizontal()
                ? face : context.getHorizontalDirection().getOpposite();
        BlockPos supportPos = context.getClickedPos().relative(facing.getOpposite());
        boolean mounted = kind == LanternKind.PALACE
                && context.getLevel().getBlockState(supportPos).isFaceSturdy(context.getLevel(), supportPos, facing);
        return defaultBlockState().setValue(FACING, facing).setValue(WALL_MOUNTED, mounted);
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction direction, BlockState neighbor, LevelAccessor level,
                                     BlockPos pos, BlockPos neighborPos) {
        if (kind == LanternKind.PALACE && direction == state.getValue(FACING).getOpposite()) {
            return state.setValue(WALL_MOUNTED, neighbor.isFaceSturdy(level, neighborPos, state.getValue(FACING)));
        }
        return super.updateShape(state, direction, neighbor, level, pos, neighborPos);
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, WALL_MOUNTED, LIT, ACTIVE);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new JiangnanPropBlockEntity(pos, state);
    }
}
