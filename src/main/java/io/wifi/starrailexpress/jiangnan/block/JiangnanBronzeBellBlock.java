package io.wifi.starrailexpress.jiangnan.block;

import com.mojang.serialization.MapCodec;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.content.block.api.LightBlockInterface;
import io.wifi.starrailexpress.content.block.api.TaskInstinctShowableInterface;
import io.wifi.starrailexpress.jiangnan.JiangnanBlocks;
import net.exmo.sre.meeting.MeetingManager;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.awt.Color;

public class JiangnanBronzeBellBlock extends BaseEntityBlock implements TaskInstinctShowableInterface, LightBlockInterface {
    public static final MapCodec<JiangnanBronzeBellBlock> CODEC = simpleCodec(JiangnanBronzeBellBlock::new);
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    private static final VoxelShape SHAPE = Block.box(2, 0, 2, 14, 16, 14);

    public JiangnanBronzeBellBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH)
                .setValue(LIT, true).setValue(ACTIVE, true));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    /** 钟架由区块烘焙像素模型，钟身与声波由方块实体渲染器绘制（可摆动）。 */
    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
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
        builder.add(FACING, LIT, ACTIVE);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        level.blockEvent(pos, this, 1, 1);
        level.playSound(null, pos, SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 1.8f, 0.78f);
        if (player instanceof ServerPlayer serverPlayer && MeetingManager.tryBellMeeting(serverPlayer)) {
            level.playSound(null, pos, SoundEvents.BELL_RESONATE, SoundSource.BLOCKS, 2.0f, 0.85f);
        }
        return InteractionResult.SUCCESS;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new JiangnanBronzeBellBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? createTickerHelper(type, JiangnanBlocks.BRONZE_BELL_BE, JiangnanBronzeBellBlockEntity::clientTick) : null;
    }

    @Override
    @Environment(EnvType.CLIENT)
    public boolean shouldRenderTaskInstinct(Level level, BlockState state, BlockPos pos, Player player) {
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(level);
        return areas != null && areas.areasSettings.meetingEnabled && areas.areasSettings.bellMeetingEnabled;
    }

    @Override
    @Environment(EnvType.CLIENT)
    public Color taskInstinctRenderColor(BlockState state, BlockPos pos, Player player) {
        return new Color(255, 215, 0);
    }

    /**
     * 任务点透视类型编号：铜锣。
     * <p>
     * 与地图扫描器给原版钟（{@code Blocks.BELL}）登记的 {@code 24} 共用同一编号：两者都是
     * 「摇铃会议」的触发点，渲染判定与颜色一致，共用是有意为之。
     */
    @Override
    public int taskInstinctId() {
        return 24;
    }
}
