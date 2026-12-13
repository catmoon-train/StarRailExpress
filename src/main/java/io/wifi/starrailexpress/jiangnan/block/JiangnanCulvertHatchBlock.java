package io.wifi.starrailexpress.jiangnan.block;

import com.mojang.serialization.MapCodec;
import io.wifi.starrailexpress.content.block.VentHatchBlock;
import io.wifi.starrailexpress.jiangnan.JiangnanBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

public class JiangnanCulvertHatchBlock extends VentHatchBlock implements EntityBlock {
    public static final MapCodec<JiangnanCulvertHatchBlock> CODEC = simpleCodec(JiangnanCulvertHatchBlock::new);

    public JiangnanCulvertHatchBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<JiangnanCulvertHatchBlock> codec() {
        return CODEC;
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.ENTITYBLOCK_ANIMATED;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level world, BlockPos pos, Player player, BlockHitResult hit) {
        boolean open = state.getValue(OPEN);
        world.setBlockAndUpdate(pos, state.setValue(OPEN, !open));
        SoundEvent sound = open ? SoundEvents.IRON_TRAPDOOR_CLOSE : SoundEvents.IRON_TRAPDOOR_OPEN;
        world.playSound(null, pos, sound, SoundSource.BLOCKS, 0.9f, 0.85f);
        return InteractionResult.sidedSuccess(world.isClientSide);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new JiangnanCulvertBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (!level.isClientSide || type != JiangnanBlocks.CULVERT_BE) {
            return null;
        }
        return (lvl, p, st, be) -> {
            if (be instanceof JiangnanCulvertBlockEntity culvert) {
                JiangnanCulvertBlockEntity.clientTick(lvl, p, st, culvert);
            }
        };
    }
}
