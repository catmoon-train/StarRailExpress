package io.wifi.starrailexpress.station.block;
import io.wifi.utils.SreI18n;

import com.mojang.serialization.MapCodec;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 星穹启程水晶方块：中央大厅核心互动水晶，右键可执行自定义绑定指令（可通过 /sre:station crystal setcommand 修改）。
 */
public class StartCrystalBlock extends BaseEntityBlock {

    public static final MapCodec<StartCrystalBlock> CODEC = simpleCodec(StartCrystalBlock::new);
    private static final VoxelShape SHAPE = Block.box(2, 0, 2, 14, 12, 14);
    private static final Map<UUID, Long> COOLDOWNS = new ConcurrentHashMap<>();

    public StartCrystalBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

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
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new StartCrystalBlockEntity(pos, state);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hit) {
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (!(player instanceof ServerPlayer serverPlayer)
                || !(level.getBlockEntity(pos) instanceof StartCrystalBlockEntity be)) {
            return InteractionResult.PASS;
        }
        if (!(level instanceof ServerLevel serverLevel)) {
            return InteractionResult.PASS;
        }

        long now = serverLevel.getGameTime();
        Long until = COOLDOWNS.get(serverPlayer.getUUID());
        if (until != null && now < until) {
            return InteractionResult.SUCCESS;
        }
        COOLDOWNS.put(serverPlayer.getUUID(), now + 20L);

        if (be.isRequireOp() && !serverPlayer.hasPermissions(2)) {
            serverPlayer.displayClientMessage(
                    Component.literal(SreI18n.tr("sre.auto.b54cc147ea3f")).withStyle(ChatFormatting.RED),
                    true);
            return InteractionResult.SUCCESS;
        }

        String rawCmd = be.getCommand();
        if (rawCmd == null || rawCmd.isBlank()) {
            serverPlayer.displayClientMessage(
                    Component.literal(SreI18n.tr("sre.auto.523a9f3889a6"))
                            .withStyle(ChatFormatting.GRAY),
                    true);
            return InteractionResult.SUCCESS;
        }

        String cleanCmd = rawCmd.startsWith("/") ? rawCmd.substring(1) : rawCmd;
        MinecraftServer server = serverPlayer.getServer();
        if (server != null) {
            CommandSourceStack src = serverPlayer.createCommandSourceStack();
            if (be.isRunElevated()) {
                src = src.withPermission(4);
            }
            server.getCommands().performPrefixedCommand(src, cleanCmd);
        }

        serverLevel.playSound(null, pos, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 0.85f, 1.35f);
        serverLevel.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.9f, 1.5f);
        serverLevel.sendParticles(ParticleTypes.END_ROD,
                pos.getX() + 0.5, pos.getY() + 2.4, pos.getZ() + 0.5,
                28, 0.7, 1.0, 0.7, 0.06);
        return InteractionResult.SUCCESS;
    }
}
