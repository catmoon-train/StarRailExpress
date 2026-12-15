package io.wifi.starrailexpress.jiangnan.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * 航线方块：驱动乌篷船沿航线来回行驶的隐形标记方块。
 *
 * <p>
 * 特性与小游戏任务点方块一致：透明不渲染、无碰撞、可含水，只在手持本方块物品时
 * 显示屏障粒子（见 {@code ClientWorldMixin} 的 {@code MARKER_PARTICLE_ITEMS}）。
 * </p>
 *
 * <p>
 * 使用流程（创造模式下由绑定工具完成）：蹲下右键第一个航线方块设起点，然后依次
 * 右键其它航线方块串出航线，最后再蹲下右键一个航线方块收尾。整条航线数据保存在
 * 起点方块的方块实体里，且是<b>相对起点</b>的偏移，所以地图从复制模板区偏移到
 * 粘贴区、或换地图包原点后航线依然正确。
 * </p>
 *
 * <p>
 * 地图内只要存在已收尾的航线起点方块，本局游戏正式开始时会沿航线生成乌篷船，
 * 游戏开始与结束时都会清除旧船。
 * </p>
 */
public class BoatRouteBlock extends BaseEntityBlock implements SimpleWaterloggedBlock {
    public static final MapCodec<BoatRouteBlock> CODEC = simpleCodec(BoatRouteBlock::new);
    public static final BooleanProperty WATERLOGGED = BlockStateProperties.WATERLOGGED;

    public BoatRouteBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any().setValue(WATERLOGGED, false));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Shapes.block();
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos,
            CollisionContext context) {
        return Shapes.empty();
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    @Override
    public float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
        return 1.0F;
    }

    @Override
    public boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        return true;
    }

    /**
     * 空手右键查看航线信息，方便地图制作者确认绑定结果。
     * 手持绑定工具时走 {@code BindingToolItem#useOn}，不会进到这里。
     */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
            BlockHitResult hit) {
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (!(level.getBlockEntity(pos) instanceof BoatRouteBlockEntity route)) {
            return InteractionResult.PASS;
        }
        if (route.isAnchor()) {
            player.displayClientMessage(Component
                    .translatable(route.isFinished()
                            ? "message.starrailexpress.boat_route.info_finished"
                            : "message.starrailexpress.boat_route.info_unfinished",
                            route.getPath().size())
                    .withStyle(route.isFinished() ? ChatFormatting.GREEN : ChatFormatting.AQUA), true);
        } else {
            player.displayClientMessage(Component
                    .translatable("message.starrailexpress.boat_route.marker")
                    .withStyle(ChatFormatting.GRAY), true);
        }
        return InteractionResult.SUCCESS;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new BoatRouteBlockEntity(pos, state);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(WATERLOGGED);
    }

    @Override
    public FluidState getFluidState(BlockState state) {
        return state.getValue(WATERLOGGED) ? Fluids.WATER.getSource(false) : super.getFluidState(state);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        FluidState fluidState = ctx.getLevel().getFluidState(ctx.getClickedPos());
        return this.defaultBlockState().setValue(WATERLOGGED, fluidState.getType() == Fluids.WATER);
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction direction, BlockState neighborState,
            LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        if (state.getValue(WATERLOGGED)) {
            level.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
        }
        return super.updateShape(state, direction, neighborState, level, pos, neighborPos);
    }
}
