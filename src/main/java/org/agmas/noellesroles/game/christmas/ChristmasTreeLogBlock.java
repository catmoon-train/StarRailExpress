package org.agmas.noellesroles.game.christmas;

import io.wifi.starrailexpress.content.block.api.TaskInstinctShowableInterface;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.awt.Color;

/**
 * 圣诞树原木：材质/手感沿用原版云杉木。
 *
 * <p>作为地图可放置方块，参与地图扫描（{@link TaskInstinctShowableInterface}），
 * 并在圣诞地图开启时由 {@code ChristmasTreeManager} 作为圣诞树交互坐标收录。
 */
public final class ChristmasTreeLogBlock extends RotatedPillarBlock implements TaskInstinctShowableInterface {
    /** 自定义任务点类型，需 >= 12。 */
    public static final int TASK_INSTINCT_ID = 27;

    public ChristmasTreeLogBlock(Properties properties) {
        super(properties);
    }

    @Override
    public int taskInstinctId() {
        return TASK_INSTINCT_ID;
    }

    /** 所有人可见：对任意观看者都返回 true。 */
    @Override
    public boolean shouldRenderTaskInstinct(Level level, BlockState state, BlockPos pos, Player player) {
        return true;
    }

    /** 深绿色透视框。 */
    @Override
    public Color taskInstinctRenderColor(BlockState state, BlockPos pos, Player player) {
        return new Color(0, 100, 0);
    }
}
