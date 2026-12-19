package io.wifi.starrailexpress.station.block;
import io.wifi.utils.SreI18n;

import com.mojang.serialization.MapCodec;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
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
 * 星穹量子传送阵方块：支持潜行触发自动跃迁，也支持右键单点直传或循环切换目标（多区主传送舱）。
 */
public class WarpPadBlock extends BaseEntityBlock {

    public static final MapCodec<WarpPadBlock> CODEC = simpleCodec(WarpPadBlock::new);
    private static final VoxelShape SHAPE = Block.box(0, 0, 0, 16, 2, 16);
    private static final Map<UUID, Long> WARP_COOLDOWNS = new ConcurrentHashMap<>();

    public WarpPadBlock(Properties properties) {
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
        return new WarpPadBlockEntity(pos, state);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hit) {
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (player instanceof ServerPlayer serverPlayer
                && level.getBlockEntity(pos) instanceof WarpPadBlockEntity be) {
            if (be.isMultiZone()) {
                if (serverPlayer.isShiftKeyDown()) {
                    tryWarp(serverPlayer, be);
                } else {
                    be.cycleTargetZone();
                    level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME,
                            SoundSource.BLOCKS, 0.8f, 1.35f);
                    serverPlayer.displayClientMessage(
                            Component.translatable("sre.auto.17b22323ff41").append(String.valueOf(be.getTargetLabel())).append(Component.translatable("sre.auto.2aaacef5724d"))
                                    .withStyle(ChatFormatting.AQUA),
                            true);
                }
            } else {
                tryWarp(serverPlayer, be);
            }
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.PASS;
    }

    @Override
    public void stepOn(Level level, BlockPos pos, BlockState state, Entity entity) {
        super.stepOn(level, pos, state, entity);
        if (!level.isClientSide && entity instanceof ServerPlayer serverPlayer && serverPlayer.isShiftKeyDown()
                && level.getBlockEntity(pos) instanceof WarpPadBlockEntity be) {
            tryWarp(serverPlayer, be);
        }
    }

    private static void tryWarp(ServerPlayer player, WarpPadBlockEntity be) {
        if (!(player.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        long now = serverLevel.getGameTime();
        Long until = WARP_COOLDOWNS.get(player.getUUID());
        if (until != null && now < until) {
            return;
        }
        BlockPos target = be.resolveDestination();
        if (target == null) {
            return;
        }
        WARP_COOLDOWNS.put(player.getUUID(), now + 30L);
        serverLevel.sendParticles(ParticleTypes.END_ROD,
                player.getX(), player.getY() + 1.0, player.getZ(),
                24, 0.45, 0.7, 0.45, 0.06);
        serverLevel.playSound(null, player.blockPosition(), SoundEvents.ENDERMAN_TELEPORT,
                SoundSource.PLAYERS, 0.7f, 1.25f);
        player.teleportTo(serverLevel, target.getX() + 0.5, target.getY() + 0.15, target.getZ() + 0.5,
                be.getTargetYaw(), player.getXRot());
        serverLevel.sendParticles(ParticleTypes.END_ROD,
                target.getX() + 0.5, target.getY() + 1.0, target.getZ() + 0.5,
                28, 0.5, 0.8, 0.5, 0.08);
        serverLevel.playSound(null, target, SoundEvents.AMETHYST_BLOCK_CHIME,
                SoundSource.BLOCKS, 0.85f, 1.4f);
        player.displayClientMessage(
                Component.translatable("sre.auto.c96feb5cdabe").append(String.valueOf(be.getTargetLabel())).withStyle(ChatFormatting.AQUA),
                true);
    }
}
