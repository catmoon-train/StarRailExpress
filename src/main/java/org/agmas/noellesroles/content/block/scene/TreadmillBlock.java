/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package org.agmas.noellesroles.content.block.scene;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * 跑步机方块（单格方块）：
 * <ul>
 *     <li>玩家站在或跑在上面时，传送带会沿朝向反方向将其向后推出。</li>
 *     <li>可完成「锻炼」任务（与旧版黑色混凝土兼容），并会被场景扫描器识别为锻炼任务点（type = 5）。</li>
 * </ul>
 */
public class TreadmillBlock extends HorizontalDirectionalBlock {
    public static final MapCodec<TreadmillBlock> CODEC = simpleCodec(TreadmillBlock::new);

    private static final double PUSH_ACCEL = 0.13D;
    private static final double MAX_BELT_SPEED = 0.24D;

    public TreadmillBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return this.defaultBlockState().setValue(FACING, ctx.getHorizontalDirection());
    }

    @Override
    public void stepOn(Level level, BlockPos pos, BlockState state, Entity entity) {
        applyTreadmillPush(state.getValue(FACING), entity);
        super.stepOn(level, pos, state, entity);
    }

    /**
     * 对站在跑步机履带上的实体施加沿朝向反方向的推力（玩家在上面会被向后推出）。
     */
    public static void applyTreadmillPush(Direction facing, Entity entity) {
        if (entity == null || entity.isSpectator()) {
            return;
        }
        if (entity instanceof Player player && player.getAbilities().flying) {
            return;
        }
        Direction pushDir = facing.getOpposite();
        Vec3 motion = entity.getDeltaMovement();
        double dirX = pushDir.getStepX();
        double dirZ = pushDir.getStepZ();
        double along = motion.x * dirX + motion.z * dirZ;
        if (along < MAX_BELT_SPEED) {
            double add = Math.min(PUSH_ACCEL, MAX_BELT_SPEED - along);
            entity.setDeltaMovement(motion.x + dirX * add, motion.y, motion.z + dirZ * add);
            entity.hasImpulse = true;
        }
    }
}
