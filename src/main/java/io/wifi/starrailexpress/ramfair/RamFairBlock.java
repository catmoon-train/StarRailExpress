package io.wifi.starrailexpress.ramfair;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.wifi.starrailexpress.content.block.ToggleableFacingLightBlock;
import io.wifi.starrailexpress.content.block.api.LightBlockInterface;
import io.wifi.starrailexpress.ramfair.RamFairStyle.Cell;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** 新春家具只在主格烘焙整件模型，跨格的部分负责选取、碰撞和转交交互。 */
public class RamFairBlock extends HorizontalDirectionalBlock {
    private static final MapCodec<RamFairBlock> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            RamFairStyle.CODEC.fieldOf("style").forGetter(block -> block.style), propertiesCodec()
    ).apply(instance, RamFairBlock::new));

    final RamFairStyle style;

    RamFairBlock(RamFairStyle style, Properties properties) {
        super(properties);
        this.style = style;
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    public boolean isLamp() {
        return style.kind == RamFairStyle.Kind.LIGHT;
    }

    public @Nullable String interactionHint() {
        if (style.kind == RamFairStyle.Kind.PLATTER) return "take";
        if (style == RamFairStyle.DRUM) return "ram_fair_drum";
        return isLamp() ? "ram_fair_light" : null;
    }

    Cell cell(BlockState state) {
        return Cell.BASE;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return style.shape(cell(state), state.getValue(FACING));
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        // 迎宾门的灯串和牌匾可点选，但不拦住正常身高的玩家。
        if (style == RamFairStyle.FESTIVAL_GATE && cell(state) == Cell.TOP) return Shapes.empty();
        return super.getCollisionShape(state, level, pos, context);
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        if (mirror == Mirror.NONE) return state;
        Direction facing = mirror.mirror(state.getValue(FACING));
        // 牧杖仅向一侧挑出，镜像时以灯钩方向为准。
        if (style == RamFairStyle.CROOK) facing = facing.getOpposite();
        return state.setValue(FACING, facing);
    }

    static boolean canPlacePart(BlockPlaceContext context, BlockPos pos, BlockState state) {
        Level level = context.getLevel();
        return !level.isOutsideBuildHeight(pos) && level.getWorldBorder().isWithinBounds(pos)
                && level.getBlockState(pos).canBeReplaced(context)
                && level.isUnobstructed(state, pos, CollisionContext.empty());
    }

    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
        return placement(style, defaultBlockState(), context);
    }

    static @Nullable BlockState placement(RamFairStyle style, BlockState base, BlockPlaceContext context) {
        Direction facing = context.getHorizontalDirection().getOpposite();
        for (Cell part : style.cells()) {
            if (part == Cell.BASE) continue;
            BlockPos target = context.getClickedPos().offset(part.offset(facing));
            if (!canPlacePart(context, target, RamFairBlocks.partState(style, part, facing))) return null;
        }
        return base.setValue(FACING, facing);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        placeParts(style, level, pos, state);
    }

    static void placeParts(RamFairStyle style, Level level, BlockPos pos, BlockState state) {
        if (level.isClientSide) return;
        Direction facing = state.getValue(FACING);
        for (Cell part : style.cells()) {
            if (part == Cell.BASE) continue;
            level.setBlock(pos.offset(part.offset(facing)), RamFairBlocks.partState(style, part, facing), Block.UPDATE_ALL);
        }
    }

    static boolean matches(RamFairStyle style, BlockState state, Cell expected, Direction facing) {
        if (state.getBlock() instanceof RamFairPlatterBlock platter) {
            return expected == Cell.BASE && platter.style == style && state.getValue(FACING) == facing;
        }
        return state.getBlock() instanceof RamFairBlock other && other.style == style
                && state.getValue(FACING) == facing && other.cell(state) == expected;
    }

    public static boolean isPrayerTarget(BlockGetter level, BlockPos pos, BlockState state) {
        if (!(state.getBlock() instanceof RamFairBlock block) || block.style.kind != RamFairStyle.Kind.PRAYER) return false;
        Direction facing = state.getValue(FACING);
        BlockPos base = pos.subtract(block.cell(state).offset(facing));
        return matches(block.style, level.getBlockState(base), Cell.BASE, facing);
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction direction, BlockState neighbor, LevelAccessor level,
                                     BlockPos pos, BlockPos neighborPos) {
        return updatePart(style, cell(state), state, direction, neighbor);
    }

    static BlockState updatePart(RamFairStyle style, Cell cell, BlockState state, Direction direction, BlockState neighbor) {
        // 像床一样只响应相连格的形状更新。地图复制和灯光重置临时写入屏障时使用 UPDATE_KNOWN_SHAPE，
        // 不会触发整件拆除；切换 lit / active 也不改变格子间的关联。
        if (style.cells().size() > 1) {
            Direction facing = state.getValue(FACING);
            BlockPos adjacent = cell.offset(facing).relative(direction);
            for (Cell part : style.cells()) {
                if (part.offset(facing).equals(adjacent) && !matches(style, neighbor, part, facing)) {
                    return Blocks.AIR.defaultBlockState();
                }
            }
        }
        return state;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hit) {
        if (style.kind != RamFairStyle.Kind.PLATTER && style != RamFairStyle.DRUM && !isLamp()) {
            return super.useWithoutItem(state, level, pos, player, hit);
        }
        Direction facing = state.getValue(FACING);
        BlockPos base = pos.subtract(cell(state).offset(facing));
        BlockState root = level.getBlockState(base);
        if (!matches(style, root, Cell.BASE, facing)) return InteractionResult.PASS;
        if (root.getBlock() instanceof RamFairPlatterBlock platter) {
            return platter.useWithoutItem(root, level, base, player, hit.withPosition(base));
        }
        if (player.isSecondaryUseActive()) return InteractionResult.PASS;
        if (style == RamFairStyle.DRUM) return RamFairActivityBlock.strikeDrum(level, base, player);
        return ToggleableFacingLightBlock.toggleLight(root, level, base, player);
    }

    /** 只有主格参加列车灯光扫描，避免每个附属格各自断电和复电。 */
    static final class Lamp extends RamFairBlock implements LightBlockInterface {
        private static final MapCodec<Lamp> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                RamFairStyle.CODEC.fieldOf("style").forGetter(block -> block.style), propertiesCodec()
        ).apply(instance, Lamp::new));

        Lamp(RamFairStyle style, Properties properties) {
            super(style, properties);
            registerDefaultState(defaultBlockState().setValue(LIT, false).setValue(ACTIVE, true));
        }

        @Override
        public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
            super.appendHoverText(stack, context, tooltip, flag);
            tooltip.add(Component.translatable("tooltip.starrailexpress.ram_fair.train_light").withStyle(ChatFormatting.GOLD));
        }

        @Override
        protected MapCodec<Lamp> codec() {
            return CODEC;
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(LIT, ACTIVE);
        }
    }

    static final class Part extends RamFairBlock {
        static final EnumProperty<Cell> PART = EnumProperty.create("part", Cell.class, cell -> cell != Cell.BASE);
        private static final MapCodec<Part> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                RamFairStyle.CODEC.fieldOf("style").forGetter(block -> block.style), propertiesCodec()
        ).apply(instance, Part::new));

        Part(RamFairStyle style, Properties properties) {
            super(style, properties);
            registerDefaultState(defaultBlockState().setValue(PART, style.cells().stream()
                    .filter(cell -> cell != Cell.BASE).findFirst().orElseThrow()));
        }

        @Override
        protected MapCodec<Part> codec() {
            return CODEC;
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(PART);
        }

        @Override
        Cell cell(BlockState state) {
            return state.getValue(PART);
        }

        @Override
        protected BlockState mirror(BlockState state, Mirror mirror) {
            BlockState result = super.mirror(state, mirror);
            return mirror == Mirror.NONE || style == RamFairStyle.CROOK ? result : result.setValue(PART, cell(state).mirrored());
        }

        @Override
        protected RenderShape getRenderShape(BlockState state) {
            return RenderShape.INVISIBLE;
        }

        @Override
        public String getDescriptionId() {
            return "block.starrailexpress." + style.id();
        }

        @Override
        public ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state) {
            return new ItemStack(RamFairBlocks.get(style));
        }

        @Override
        public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
            // 附属格本身不掉落；创造拆除时先无掉落地移除主格，避免触发邻格生存掉落。
            if (!level.isClientSide && player.isCreative()) {
                Direction facing = state.getValue(FACING);
                BlockPos base = pos.subtract(cell(state).offset(facing));
                if (matches(style, level.getBlockState(base), Cell.BASE, facing)) {
                    level.setBlock(base, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
                }
            }
            return super.playerWillDestroy(level, pos, state, player);
        }
    }
}
