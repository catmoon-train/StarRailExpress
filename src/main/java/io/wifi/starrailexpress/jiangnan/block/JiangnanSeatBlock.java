package io.wifi.starrailexpress.jiangnan.block;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.wifi.starrailexpress.content.block.MountableBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

public class JiangnanSeatBlock extends MountableBlock implements EntityBlock {
    public enum SeatStyle implements StringRepresentable {
        TAISHI_CHAIR("taishi_chair"),
        DRUM_STOOL("drum_stool");

        public static final Codec<SeatStyle> CODEC = StringRepresentable.fromEnum(SeatStyle::values);
        private final String name;

        SeatStyle(String name) {
            this.name = name;
        }

        @Override
        public String getSerializedName() {
            return name;
        }
    }

    public static final MapCodec<JiangnanSeatBlock> CODEC = RecordCodecBuilder.mapCodec(inst -> inst.group(
            SeatStyle.CODEC.fieldOf("style").forGetter(b -> b.style),
            propertiesCodec()
    ).apply(inst, JiangnanSeatBlock::new));

    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    private static final VoxelShape CHAIR_SHAPE = Block.box(2, 0, 2, 14, 15, 14);
    private static final VoxelShape STOOL_SHAPE = Block.box(3, 0, 3, 13, 9, 13);

    private final SeatStyle style;

    public JiangnanSeatBlock(SeatStyle style, Properties properties) {
        super(properties);
        this.style = style;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    public SeatStyle getStyle() {
        return style;
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }

    /** 座椅无活动件，直接用区块烘焙的像素模型。 */
    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return style == SeatStyle.TAISHI_CHAIR ? CHAIR_SHAPE : STOOL_SHAPE;
    }

    @Nullable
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
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public Vec3 getSitPos(Level world, BlockState state, BlockPos pos) {
        double seatSurface = (style == SeatStyle.TAISHI_CHAIR ? 9 : 10) / 16.0;
        // SeatEntity 高 1 格；扣除乘客挂点和玩家坐姿臀部偏移，使臀部落在模型坐面上。
        return new Vec3(0.5, seatSurface - 1.0 + 0.6 - 0.75, 0.5);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new JiangnanPropBlockEntity(pos, state);
    }
}
