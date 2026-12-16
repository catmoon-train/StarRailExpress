package io.wifi.starrailexpress.content.block;

import io.wifi.starrailexpress.content.block.api.LightBlockInterface;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.Property;

/**
 * 主题装饰墙上火把：与 {@link DecorativeTorchBlock} 相同，额外带 {@code FACING} 朝向。
 * 受列车关灯（断电）与开灯事件统一控制，熄灭时不再发光、不再冒火焰粒子。</p>
 */
public class DecorativeWallTorchBlock extends WallTorchBlock implements LightBlockInterface {

    public DecorativeWallTorchBlock(SimpleParticleType particle, Properties properties) {
        super(particle, properties);
        this.registerDefaultState(super.defaultBlockState().setValue(LIT, true).setValue(ACTIVE, true));
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (!SimpleTrainLightBlock.isEnabled(state)) {
            return;
        }
        super.animateTick(state, level, pos, random);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(new Property[] { LIT, ACTIVE });
    }
}
