package io.wifi.starrailexpress.jiangnan.block;

import io.wifi.starrailexpress.content.block.api.LightBlockInterface;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.Property;

/**
 * 流苏红纱灯：江南场景静态灯具。
 * <p>与列车光源一样带 {@code LIT} / {@code ACTIVE} 状态，由列车关灯（断电）机制统一控制，
 * 关灯时亮度归零、开灯后恢复，无需额外注册对应的列车方块。</p>
 */
public class JiangnanSilkLanternBlock extends LanternBlock implements LightBlockInterface {

    public JiangnanSilkLanternBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(super.defaultBlockState().setValue(LIT, true).setValue(ACTIVE, true));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(new Property[] { LIT, ACTIVE });
    }
}
