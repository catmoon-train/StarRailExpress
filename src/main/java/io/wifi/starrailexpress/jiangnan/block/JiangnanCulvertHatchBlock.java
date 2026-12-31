package io.wifi.starrailexpress.jiangnan.block;

import com.mojang.serialization.MapCodec;
import io.wifi.starrailexpress.content.block.VentHatchBlock;
import io.wifi.starrailexpress.jiangnan.JiangnanBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;
import net.minecraft.world.level.block.state.properties.AttachFace;

public class JiangnanCulvertHatchBlock extends VentHatchBlock implements EntityBlock {
    public static final MapCodec<JiangnanCulvertHatchBlock> CODEC = simpleCodec(JiangnanCulvertHatchBlock::new);
    private static final VoxelShape FRAME = Shapes.or(
            Block.box(0, 0, 0, 16, 2, 2), Block.box(0, 0, 14, 16, 2, 16),
            Block.box(0, 0, 2, 2, 2, 14), Block.box(14, 0, 2, 16, 2, 14));
    private static final VoxelShape[][][] SHAPES = createShapes();

    private static VoxelShape[][][] createShapes() {
        VoxelShape[][][] shapes = new VoxelShape[AttachFace.values().length][2][4];
        for (AttachFace face : AttachFace.values()) {
            for (int open = 0; open < 2; open++) {
                VoxelShape north;
                if (face == AttachFace.WALL) {
                    north = Shapes.or(
                            Shapes.box(.04, .02, .88, .14, .96, .98),
                            Shapes.box(.86, .02, .88, .96, .96, .98));
                    for (int bar = 0; bar < 4; bar++) {
                        double x = .22 + bar * .17;
                        north = Shapes.or(north, open == 1
                                ? Shapes.box(x, .92, .02, x + .05, .98, .88)
                                : Shapes.box(x, .06, .90, x + .05, .92, .96));
                    }
                } else {
                    // 与渲染共用南侧铰链：开启后盖板位于南边，留下井口通行空间。
                    north = Shapes.or(FRAME, open == 1
                            ? Block.box(2, 3, 12, 14, 15, 15) : Block.box(2, 1, 2, 14, 4, 14));
                }
                for (Direction facing : Direction.Plane.HORIZONTAL) {
                    VoxelShape[] rotated = {Shapes.empty()};
                    north.forAllBoxes((x0, y0, z0, x1, y1, z1) -> {
                        if (face == AttachFace.CEILING) {
                            double oldY = y0, oldZ = z0;
                            y0 = 1 - y1; y1 = 1 - oldY;
                            z0 = 1 - z1; z1 = 1 - oldZ;
                        }
                        VoxelShape box = switch (facing) {
                            case EAST -> Shapes.box(1 - z1, y0, x0, 1 - z0, y1, x1);
                            case SOUTH -> Shapes.box(1 - x1, y0, 1 - z1, 1 - x0, y1, 1 - z0);
                            case WEST -> Shapes.box(z0, y0, 1 - x1, z1, y1, 1 - x0);
                            default -> Shapes.box(x0, y0, z0, x1, y1, z1);
                        };
                        rotated[0] = Shapes.or(rotated[0], box);
                    });
                    shapes[face.ordinal()][open][facing.get2DDataValue()] = rotated[0];
                }
            }
        }
        return shapes;
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        return SHAPES[state.getValue(FACE).ordinal()][state.getValue(OPEN) ? 1 : 0]
                [state.getValue(FACING).get2DDataValue()];
    }

    public JiangnanCulvertHatchBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<JiangnanCulvertHatchBlock> codec() {
        return CODEC;
    }

    /**
     * 地面、顶面的井口框体用区块烘焙像素模型，翻盖木板由方块实体按开启进度翻转；
     * 岸墙拱形铁栅水门没有对应模型，继续整块交给方块实体渲染。
     */
    @Override
    public RenderShape getRenderShape(BlockState state) {
        return state.getValue(FACE) == AttachFace.WALL ? RenderShape.ENTITYBLOCK_ANIMATED : RenderShape.MODEL;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level world, BlockPos pos, Player player, BlockHitResult hit) {
        boolean open = state.getValue(OPEN);
        world.setBlockAndUpdate(pos, state.setValue(OPEN, !open));
        SoundEvent sound = open ? SoundEvents.IRON_TRAPDOOR_CLOSE : SoundEvents.IRON_TRAPDOOR_OPEN;
        world.playSound(null, pos, sound, SoundSource.BLOCKS, 0.9f, 0.85f);
        return InteractionResult.sidedSuccess(world.isClientSide);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new JiangnanCulvertBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (!level.isClientSide || type != JiangnanBlocks.CULVERT_BE) {
            return null;
        }
        return (lvl, p, st, be) -> {
            if (be instanceof JiangnanCulvertBlockEntity culvert) {
                JiangnanCulvertBlockEntity.clientTick(lvl, p, st, culvert);
            }
        };
    }
}
