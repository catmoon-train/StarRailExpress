package io.wifi.starrailexpress.station.block;
import io.wifi.utils.SreI18n;

import com.mojang.serialization.MapCodec;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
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

/**
 * 全息星象浑天仪方块：中央大厅核心或各区全息星象球发射基座，右键切换超频旋转模式。
 */
public class HoloArmillaryBlock extends BaseEntityBlock {

    public static final MapCodec<HoloArmillaryBlock> CODEC = simpleCodec(HoloArmillaryBlock::new);
    private static final VoxelShape SHAPE = Block.box(2, 0, 2, 14, 10, 14);

    public HoloArmillaryBlock(Properties properties) {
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
        return new HoloArmillaryBlockEntity(pos, state);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hit) {
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (player instanceof ServerPlayer serverPlayer
                && level.getBlockEntity(pos) instanceof HoloArmillaryBlockEntity be) {
            boolean overdrive = be.toggleOverdrive();
            level.playSound(null, pos,
                    overdrive ? SoundEvents.BEACON_ACTIVATE : SoundEvents.AMETHYST_BLOCK_CHIME,
                    SoundSource.BLOCKS, 0.8f, overdrive ? 1.3f : 1.0f);
            serverPlayer.displayClientMessage(
                    Component.literal("✦ [").append(be.getLabel()).append("] ")
                            .append(overdrive ? Component.translatable("sre.auto.639fa29d53dc")
                                    : Component.translatable("sre.auto.50471e949e60"))
                            .withStyle(overdrive ? ChatFormatting.AQUA : ChatFormatting.WHITE),
                    true);
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.PASS;
    }
}
