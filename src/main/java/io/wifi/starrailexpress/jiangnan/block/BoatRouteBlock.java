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
import io.wifi.starrailexpress.content.item.BindingToolItem;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.item.ItemStack;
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
 * 航线在地图制作阶段随 {@code /tmm:game scan} 一起被扫描并写进地图扫描缓存的可选字段
 * {@code boatRoutes}（{@code map_scanner_caches/<地图名>.cache.json}，见 {@link BoatRouteCache}），本局游戏
 * 正式开始时才按缓存沿途生成乌篷船（游戏开始与结束时都会清除旧船）。修改航线、或者换了
 * 地图粘贴区 / 地图配置之后，需要重新执行一次 {@code /tmm:game scan}。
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
     * 右键交互总入口。
     *
     * <p>
     * 手持绑定工具时<b>直接在本方块里处理航线绑定</b>，不依赖物品 {@code useOn} 是否被调用：
     * 方块覆写的 {@code useWithoutItem} 会抢先吃掉右键，这正是「怎么点都只提示航线标记点」的原因。
     * 其它物品放行给物品自身逻辑（例如放置方块），空手则显示航线信息。
     * </p>
     */
    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hit) {
        if (isHoldingBindingTool(player)) {
            if (level.isClientSide) {
                return ItemInteractionResult.SUCCESS;
            }
            BindingToolItem.bindBoatRoute(level, pos, player);
            return ItemInteractionResult.CONSUME;
        }
        if (!stack.isEmpty()) {
            // 其它物品（含方块物品）放行，交给物品自身的逻辑
            return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
        }
        // 空手：只有创造模式玩家查看航线信息；其它模式不打扰（不弹提示、不消费交互）
        if (player != null && player.isCreative()) {
            if (!level.isClientSide) {
                showRouteInfo(level, pos, player);
            }
            return ItemInteractionResult.CONSUME;
        }
        return super.useItemOn(stack, state, level, pos, player, hand, hit);
    }

    /** 兜底：万一某条交互路径不经过 {@link #useItemOn}，空手查看/工具绑定仍然可用。 */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
            BlockHitResult hit) {
        if (isHoldingBindingTool(player)) {
            if (level.isClientSide) {
                return InteractionResult.SUCCESS;
            }
            return BindingToolItem.bindBoatRoute(level, pos, player);
        }
        if (player == null || !player.isCreative()) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        showRouteInfo(level, pos, player);
        return InteractionResult.SUCCESS;
    }

    /** 把航线信息发给创造模式玩家（只在服务端调用）。 */
    private static void showRouteInfo(Level level, BlockPos pos, Player player) {
        if (player == null || !player.isCreative()
                || !(level.getBlockEntity(pos) instanceof BoatRouteBlockEntity route)) {
            return;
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
    }

    /** 玩家主手或副手是否拿着绑定工具。 */
    private static boolean isHoldingBindingTool(Player player) {
        if (player == null) {
            return false;
        }
        return player.getMainHandItem().getItem() instanceof BindingToolItem
                || player.getOffhandItem().getItem() instanceof BindingToolItem;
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
