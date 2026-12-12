/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package io.wifi.starrailexpress.content.block;

import com.mojang.serialization.MapCodec;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerMinigameTaskComponent;
import io.wifi.starrailexpress.content.block.api.TaskInstinctShowableInterface;
import io.wifi.starrailexpress.content.block_entity.MinigameQuestBlockEntity;
import io.wifi.starrailexpress.index.TMMBlockEntities;
import io.wifi.starrailexpress.network.MinigameQuestPayload;
import io.wifi.starrailexpress.util.EditorGuard;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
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
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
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

import java.awt.*;

/**
 * 小游戏任务点方块
 * 透明、可含水、无碰撞体积，类似实体交互方块
 * 创造模式玩家右键可打开小游戏选择GUI
 * 冒险模式玩家右键直接打开配置的小游戏
 */
public class MinigameQuestBlock extends BaseEntityBlock
        implements TaskInstinctShowableInterface, SimpleWaterloggedBlock {

    public static final BooleanProperty WATERLOGGED = BlockStateProperties.WATERLOGGED;
    public static final int TASK_INSTINCT_ID = 14;

    public MinigameQuestBlock(Properties settings) {
        super(settings.noOcclusion().noCollission());
        this.registerDefaultState(this.stateDefinition.any().setValue(WATERLOGGED, false));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return null;
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        return Shapes.block();
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        return Shapes.empty();
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    @Override
    public float getShadeBrightness(BlockState state, BlockGetter world, BlockPos pos) {
        return 1.0F;
    }

    @Override
    public boolean propagatesSkylightDown(BlockState state, BlockGetter world, BlockPos pos) {
        return true;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level world, BlockPos pos, Player player,
            BlockHitResult hit) {
        return handleUseWithoutItem(world, pos, player);
    }

    static InteractionResult handleUseWithoutItem(Level world, BlockPos pos, Player player) {
        BlockEntity be = world.getBlockEntity(pos);
        if (!(be instanceof MinigameQuestBlockEntity questBe)) {
            return InteractionResult.PASS;
        }

        if (!world.isClientSide && player instanceof ServerPlayer sp && EditorGuard.canEdit(sp)) {
            questBe.openConfigUI(sp);
            return InteractionResult.SUCCESS;
        }
        if (world.isClientSide && player.isCreative()) {
            return InteractionResult.SUCCESS;
        }

        if (SREGameWorldComponent.KEY.get(world).isRunning()) {
            if (!SREPlayerMinigameTaskComponent.shouldShowMinigameBlock(world, pos, player, questBe)) {
                return InteractionResult.PASS;
            }
            if (world.isClientSide) {
                return InteractionResult.SUCCESS;
            }
            if (player instanceof ServerPlayer sp) {
                String minigameId = questBe.getMinigameId();
                if (minigameId == null || minigameId.isEmpty()) {
                    return InteractionResult.PASS;
                }
                if (!questBe.isSabotageTrigger()) {
                    Player effective = SREPlayerMinigameTaskComponent.resolveEffectivePlayer(world, sp);
                    Player target = effective != null ? effective : sp;
                    SREPlayerMinigameTaskComponent.KEY.get(target).startBlockCooldown(pos);
                }
                ServerPlayNetworking.send(sp, new MinigameQuestPayload.OpenGame(pos, minigameId));
                return InteractionResult.SUCCESS;
            }
            return InteractionResult.PASS;
        }

        String minigameId = questBe.getMinigameId();
        if (minigameId == null || minigameId.isEmpty()) {
            return InteractionResult.PASS;
        }
        if (world.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (player instanceof ServerPlayer sp) {
            ServerPlayNetworking.send(sp, new MinigameQuestPayload.OpenGame(pos, minigameId));
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.PASS;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new MinigameQuestBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level world, BlockState state,
            BlockEntityType<T> type) {
        return createTickerHelper(type, TMMBlockEntities.MINIGAME_QUEST,
                (lvl, pos, s, be) -> {
                    /* 无需tick */ });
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

    // ══════════════════════════════════════════
    // 任务路标接口（支持scan同步）
    // ══════════════════════════════════════════

    @Override
    public int taskInstinctId() {
        return TASK_INSTINCT_ID;
    }

    @Override
    public boolean shouldRenderTaskInstinct(Level level, BlockState state, BlockPos pos, Player player) {
        return shouldShowTaskInstinct(level, pos, player);
    }

    static boolean shouldShowTaskInstinct(Level level, BlockPos pos, Player player) {
        if (level == null || player == null) {
            return false;
        }
        if (level.getBlockEntity(pos) instanceof MinigameQuestBlockEntity questBe) {
            if (!questBe.isSabotageTrigger() && !questBe.isTaskMarker()) {
                return false;
            }
            return SREPlayerMinigameTaskComponent.shouldShowMinigameBlock(level, pos, player, questBe);
        }
        return false;
    }

    @Override
    public Color taskInstinctRenderColor(BlockState state, BlockPos pos, Player player) {
        Level level = player.level();
        if (level != null) {
            BlockEntity be = level.getBlockEntity(pos);
            if (be instanceof MinigameQuestBlockEntity questBe) {
                int c = questBe.getMarkerColor();
                // 破坏任务触发点：若颜色为默认金色则改为红色
                if (questBe.isSabotageTrigger() && c == 0xFFD700) {
                    return Color.RED;
                }
                return new Color(c);
            }
        }
        return new Color(255, 215, 0); // 金色
    }
}
