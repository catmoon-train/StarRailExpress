package org.agmas.noellesroles.game.christmas;

import io.wifi.starrailexpress.content.block.api.TaskInstinctShowableInterface;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.awt.Color;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 多碰撞箱 3D 建模圣诞树方块（12 格占位，PART=0 为底座中心锚点）。
 *
 * <p>保留注册 ID {@code noellesroles:christmas_tree_log} 以向下兼容已有地图；
 * 地图重进或开局扫描到孤立 {@code part=0} 时会自动补齐周围空气占位格。
 */
public final class ChristmasTreeLogBlock extends Block implements TaskInstinctShowableInterface {
    public static final int TASK_INSTINCT_ID = 27;
    public static final int PART_COUNT = 12;
    public static final IntegerProperty PART = IntegerProperty.create("part", 0, PART_COUNT - 1);
    public static final AtomicBoolean BULK_UPDATE = new AtomicBoolean(false);
    private static final ThreadLocal<Boolean> REMOVING = ThreadLocal.withInitial(() -> false);

    private static final BlockPos[] PART_OFFSETS = {
            new BlockPos(0, 0, 0),   // 0: 底座中心锚点（渲染下部树体）
            new BlockPos(0, 0, -1),  // 1: 北侧底层礼盒与枝裙
            new BlockPos(0, 0, 1),   // 2: 南侧底层礼盒与枝裙
            new BlockPos(-1, 0, 0),  // 3: 西侧底层礼盒与枝裙
            new BlockPos(1, 0, 0),   // 4: 东侧底层礼盒与枝裙
            new BlockPos(0, 1, 0),   // 5: 中下层主干与树冠核心
            new BlockPos(0, 1, -1),  // 6: 北侧下层树冠
            new BlockPos(0, 1, 1),   // 7: 南侧下层树冠
            new BlockPos(-1, 1, 0),  // 8: 西侧下层树冠
            new BlockPos(1, 1, 0),   // 9: 东侧下层树冠
            new BlockPos(0, 2, 0),   // 10: 中上层树冠（渲染上部树体与树顶星）
            new BlockPos(0, 3, 0)    // 11: 树顶尖与金色发光星
    };

    private static final VoxelShape[] PART_SHAPES = {
            Block.box(2, 0, 2, 14, 16, 14),
            Block.box(2, 0, 6, 14, 14, 16),
            Block.box(2, 0, 0, 14, 14, 10),
            Block.box(6, 0, 2, 16, 14, 14),
            Block.box(0, 0, 2, 10, 14, 14),
            Block.box(0, 0, 0, 16, 16, 16),
            Block.box(1, 0, 5, 15, 16, 16),
            Block.box(1, 0, 0, 15, 16, 11),
            Block.box(5, 0, 1, 16, 16, 15),
            Block.box(0, 0, 1, 11, 16, 15),
            Block.box(1, 0, 1, 15, 16, 15),
            Block.box(4, 0, 4, 12, 16, 12)
    };

    public ChristmasTreeLogBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(PART, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(PART);
    }

    public static BlockPos partOffset(int part) {
        if (part < 0 || part >= PART_COUNT) {
            return BlockPos.ZERO;
        }
        return PART_OFFSETS[part];
    }

    public static BlockPos anchorPos(BlockPos pos, BlockState state) {
        if (!state.hasProperty(PART)) {
            return pos;
        }
        return pos.subtract(partOffset(state.getValue(PART)));
    }

    /** 仅对空气或可替换方块补全占位格，保证老地图单格圣诞树无缝升级而不破坏地图装饰。 */
    public static void ensureStructure(ServerLevel level, BlockPos anchor) {
        BlockState anchorState = level.getBlockState(anchor);
        if (!(anchorState.getBlock() instanceof ChristmasTreeLogBlock) || anchorState.getValue(PART) != 0) {
            return;
        }
        for (int part = 1; part < PART_COUNT; part++) {
            BlockPos target = anchor.offset(PART_OFFSETS[part]);
            if (level.isOutsideBuildHeight(target) || !level.getWorldBorder().isWithinBounds(target) || !level.isLoaded(target)) {
                continue;
            }
            BlockState existing = level.getBlockState(target);
            if (existing.isAir() || existing.canBeReplaced()) {
                level.setBlock(target, anchorState.setValue(PART, part), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            }
        }
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        BlockPos origin = ctx.getClickedPos();
        Level level = ctx.getLevel();
        for (int part = 0; part < PART_COUNT; part++) {
            BlockPos target = origin.offset(PART_OFFSETS[part]);
            if (level.isOutsideBuildHeight(target) || !level.getWorldBorder().isWithinBounds(target)
                    || !level.getBlockState(target).canBeReplaced(ctx)) {
                return null;
            }
        }
        return defaultBlockState().setValue(PART, 0);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level.isClientSide) {
            return;
        }
        for (int part = 1; part < PART_COUNT; part++) {
            BlockPos target = pos.offset(PART_OFFSETS[part]);
            level.setBlock(target, state.setValue(PART, part), Block.UPDATE_ALL);
        }
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && !movedByPiston && !REMOVING.get()
                && !BULK_UPDATE.get() && !org.agmas.noellesroles.content.block.scene.TrainTimetableBlock.BULK_UPDATE.get()) {
            REMOVING.set(true);
            try {
                BlockPos anchor = anchorPos(pos, state);
                for (int part = 0; part < PART_COUNT; part++) {
                    BlockPos target = anchor.offset(PART_OFFSETS[part]);
                    if (target.equals(pos) || !level.isLoaded(target)) {
                        continue;
                    }
                    if (level.getBlockState(target).is(this)) {
                        level.setBlock(target, Blocks.AIR.defaultBlockState(),
                                Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
                    }
                }
            } finally {
                REMOVING.set(false);
            }
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return PART_SHAPES[state.hasProperty(PART) ? state.getValue(PART) : 0];
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return PART_SHAPES[state.hasProperty(PART) ? state.getValue(PART) : 0];
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                            Player player, InteractionHand hand, BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND || !ChristmasRuntime.isEnabled(level)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (level.isClientSide) {
            return ItemInteractionResult.SUCCESS;
        }
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return ItemInteractionResult.FAIL;
        }
        var session = ChristmasRuntime.session(serverPlayer.serverLevel());
        if (session == null) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        InteractionResult result = session.trees.interact(serverPlayer, anchorPos(pos, state));
        return switch (result) {
            case CONSUME, CONSUME_PARTIAL -> ItemInteractionResult.CONSUME;
            case SUCCESS -> ItemInteractionResult.SUCCESS;
            case FAIL -> ItemInteractionResult.FAIL;
            default -> ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        };
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!ChristmasRuntime.isEnabled(level)) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResult.FAIL;
        }
        var session = ChristmasRuntime.session(serverPlayer.serverLevel());
        if (session == null) {
            return InteractionResult.PASS;
        }
        return session.trees.interact(serverPlayer, anchorPos(pos, state));
    }

    @Override
    public int taskInstinctId() {
        return TASK_INSTINCT_ID;
    }

    /** 仅锚点格显示深绿色透视框，避免 12 格占位重复渲染。 */
    @Override
    public boolean shouldRenderTaskInstinct(Level level, BlockState state, BlockPos pos, Player player) {
        return !state.hasProperty(PART) || state.getValue(PART) == 0;
    }

    @Override
    public Color taskInstinctRenderColor(BlockState state, BlockPos pos, Player player) {
        return new Color(0, 100, 0);
    }
}
