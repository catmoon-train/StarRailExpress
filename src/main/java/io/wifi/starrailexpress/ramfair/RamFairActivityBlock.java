package io.wifi.starrailexpress.ramfair;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.cca.SREPlayerTaskComponent;
import io.wifi.starrailexpress.content.block.api.TaskInstinctShowableInterface;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.awt.Color;

/** 鼓复用音符盒的演奏计数，羊摆件和祈愿架复用雕像的注视任务。只有主格登记任务点。 */
final class RamFairActivityBlock extends RamFairBlock implements TaskInstinctShowableInterface {
    private static final MapCodec<RamFairActivityBlock> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            RamFairStyle.CODEC.fieldOf("style").forGetter(block -> block.style), propertiesCodec()
    ).apply(instance, RamFairActivityBlock::new));

    RamFairActivityBlock(RamFairStyle style, Properties properties) {
        super(style, properties);
    }

    @Override
    protected MapCodec<RamFairActivityBlock> codec() {
        return CODEC;
    }

    static InteractionResult strikeDrum(Level level, BlockPos pos, Player player) {
        if (!level.isClientSide) {
            level.playSound(null, pos, SoundEvents.NOTE_BLOCK_BASEDRUM.value(), SoundSource.BLOCKS, 1.0f, 1.0f);
            if (!player.isCreative() && !player.isSpectator() && SREGameWorldComponent.KEY.get(level).isRunning()) {
                SREPlayerMoodComponent.KEY.get(player).playNoteBlock();
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public int taskInstinctId() {
        return style == RamFairStyle.DRUM ? 10 : 20;
    }

    @Override
    @Environment(EnvType.CLIENT)
    public boolean shouldRenderTaskInstinct(Level level, BlockState state, BlockPos pos, Player player) {
        return SREPlayerTaskComponent.KEY.get(player).hasActiveTask(style == RamFairStyle.DRUM
                ? SREPlayerTaskComponent.Task.NOTE_BLOCK : SREPlayerTaskComponent.Task.PRAY);
    }

    @Override
    @Environment(EnvType.CLIENT)
    public Color taskInstinctRenderColor(BlockState state, BlockPos pos, Player player) {
        return style == RamFairStyle.DRUM ? new Color(121, 148, 255) : new Color(255, 255, 180);
    }

    @Override
    @Environment(EnvType.CLIENT)
    public AABB taskInstinctBounds(Level level, BlockState state, BlockPos pos) {
        return style.bounds(state.getValue(FACING));
    }
}
