package io.wifi.starrailexpress.jiangnan.block;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.wifi.starrailexpress.cca.SREPlayerTaskComponent;
import io.wifi.starrailexpress.content.block.api.AutoResetBlockInterface;
import io.wifi.starrailexpress.content.block.api.LightBlockInterface;
import io.wifi.starrailexpress.content.block.api.TaskInstinctShowableInterface;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.jiangnan.JiangnanBlocks;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.StringRepresentable;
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

public class JiangnanFolkTaskBlock extends BaseEntityBlock
        implements TaskInstinctShowableInterface, AutoResetBlockInterface, LightBlockInterface {
    public enum TaskKind implements StringRepresentable {
        TEA_STOVE("tea_stove", SREPlayerTaskComponent.Task.BREW_TEA, 31, new Color(0, 240, 112), SoundEvents.CAMPFIRE_CRACKLE),
        DYE_RACK("dye_rack", SREPlayerTaskComponent.Task.DYE_CLOTH, 32, new Color(240, 64, 160), SoundEvents.WOOL_PLACE),
        CALLIGRAPHY_DESK("calligraphy_desk", SREPlayerTaskComponent.Task.WRITE_SCROLL, 33, new Color(96, 240, 16), SoundEvents.BOOK_PAGE_TURN),
        WELL_WINCH("well_winch", SREPlayerTaskComponent.Task.DRAW_WELL_WATER, 34, new Color(20, 190, 150), SoundEvents.BUCKET_FILL),
        OPERA_GONG("opera_gong", SREPlayerTaskComponent.Task.STRIKE_GONG, 35, new Color(190, 220, 255), SoundEvents.ANVIL_LAND);

        public static final Codec<TaskKind> CODEC = StringRepresentable.fromEnum(TaskKind::values);
        private final String id;
        public final SREPlayerTaskComponent.Task task;
        public final int instinctId;
        public final Color color;
        public final SoundEvent sound;

        TaskKind(String id, SREPlayerTaskComponent.Task task, int instinctId, Color color, SoundEvent sound) {
            this.id = id;
            this.task = task;
            this.instinctId = instinctId;
            this.color = color;
            this.sound = sound;
        }

        @Override
        public String getSerializedName() {
            return id;
        }
    }

    public static final MapCodec<JiangnanFolkTaskBlock> CODEC = RecordCodecBuilder.mapCodec(inst -> inst.group(
            TaskKind.CODEC.fieldOf("kind").forGetter(b -> b.kind),
            propertiesCodec()
    ).apply(inst, JiangnanFolkTaskBlock::new));

    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    private static final VoxelShape SHAPE = Block.box(1, 0, 1, 15, 14, 15);
    private final TaskKind kind;

    public JiangnanFolkTaskBlock(TaskKind kind, Properties properties) {
        super(properties);
        this.kind = kind;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH)
                .setValue(LIT, true).setValue(ACTIVE, true));
    }

    public TaskKind getKind() {
        return kind;
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        // 固定结构由区块烘焙，活动部件由方块实体渲染，避免重复绘制。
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
        float pitch = kind == TaskKind.OPERA_GONG ? 1.35f : 1.0f;
        level.playSound(null, pos, kind.sound, SoundSource.BLOCKS, 0.9f, pitch);
        if (player instanceof ServerPlayer serverPlayer) {
            SREPlayerTaskComponent comp = SREPlayerTaskComponent.KEY.get(serverPlayer);
            if (comp != null && comp.completeSceneTriggeredTask(kind.task)) {
                serverPlayer.displayClientMessage(
                        Component.translatable("task.jiangnan.completed." + kind.getSerializedName())
                                .withStyle(ChatFormatting.AQUA),
                        true);
            }
        }
        return InteractionResult.SUCCESS;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new JiangnanFolkTaskBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? createTickerHelper(type, JiangnanBlocks.FOLK_TASK_BE, JiangnanFolkTaskBlockEntity::clientTick) : null;
    }

    @Override
    @Environment(EnvType.CLIENT)
    public boolean shouldRenderTaskInstinct(Level level, BlockState state, BlockPos pos, Player player) {
        SREPlayerTaskComponent comp = SREPlayerTaskComponent.KEY.get(player);
        return comp != null && comp.hasActiveTask(kind.task);
    }

    @Override
    @Environment(EnvType.CLIENT)
    public Color taskInstinctRenderColor(BlockState state, BlockPos pos, Player player) {
        return kind.color;
    }

    @Override
    public int taskInstinctId() {
        return kind.instinctId;
    }

    @Override
    public BlockState onResetBlockState(ServerLevel level, BlockState state, BlockPos pos) {
        return state;
    }

    @Override
    public GameUtils.BlockEntityInfo onResetBlockEntity(ServerLevel level, BlockState state, BlockEntity blockEntity, BlockPos pos) {
        return null;
    }
}
