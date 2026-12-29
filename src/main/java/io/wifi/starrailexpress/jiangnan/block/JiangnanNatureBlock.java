package io.wifi.starrailexpress.jiangnan.block;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

public class JiangnanNatureBlock extends BaseEntityBlock {
    public enum Kind implements StringRepresentable {
        WILLOW_CANOPY("willow_canopy"),
        BAMBOO_CLUSTER("bamboo_cluster"),
        LOTUS_POND("lotus_pond");

        public static final Codec<Kind> CODEC = StringRepresentable.fromEnum(Kind::values);
        private final String name;

        Kind(String name) {
            this.name = name;
        }

        @Override
        public String getSerializedName() {
            return name;
        }
    }

    public static final MapCodec<JiangnanNatureBlock> CODEC = RecordCodecBuilder.mapCodec(inst -> inst.group(
            Kind.CODEC.fieldOf("kind").forGetter(b -> b.kind),
            propertiesCodec()
    ).apply(inst, JiangnanNatureBlock::new));

    private static final VoxelShape WILLOW_SHAPE = Block.box(4, 0, 4, 12, 16, 12);
    private static final VoxelShape BAMBOO_SHAPE = Block.box(3, 0, 3, 13, 16, 13);
    private static final VoxelShape LOTUS_SHAPE = Block.box(1, 0, 1, 15, 4, 15);

    private final Kind kind;

    public JiangnanNatureBlock(Kind kind, Properties properties) {
        super(properties);
        this.kind = kind;
    }

    public Kind getKind() {
        return kind;
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    /** 固定枝叶由区块烘焙像素模型，垂柳丝带、浮叶水波与锦鲤见方块实体渲染器。 */
    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return switch (kind) {
            case WILLOW_CANOPY -> WILLOW_SHAPE;
            case BAMBOO_CLUSTER -> BAMBOO_SHAPE;
            case LOTUS_POND -> LOTUS_SHAPE;
        };
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return kind == Kind.LOTUS_POND ? Shapes.empty() : super.getCollisionShape(state, level, pos, context);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new JiangnanNatureBlockEntity(pos, state);
    }
}
