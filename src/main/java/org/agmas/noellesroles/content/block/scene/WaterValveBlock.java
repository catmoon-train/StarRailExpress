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
import io.wifi.starrailexpress.content.block.PanelBlock;
import io.wifi.starrailexpress.content.block.api.TaskInstinctShowableInterface;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import org.agmas.noellesroles.content.block_entity.scene.WaterValveBlockEntity;
import org.agmas.noellesroles.init.ModSceneBlocks;
import org.jetbrains.annotations.Nullable;

import java.awt.*;
import java.util.function.Consumer;

/**
 * 水阀装置（镶板方块）：破坏任务激活时漏水，玩家右键打开关闭水阀小游戏。
 * 继承 PanelBlock → 具备镶板的方向放置和薄型碰撞箱。
 */
public class WaterValveBlock extends PanelBlock implements EntityBlock, TaskInstinctShowableInterface {

    /**
     * 任务点透视类型编号：水阀（损坏修复点）。
     * <p>
     * 不能复用 {@code 17}（灰尘）：编号重复时，未损坏的水阀会被
     * {@code TaskBlockOverlayRenderer} 当成「清扫灰尘」任务点画成灰色框。
     * 损坏修复点本身由渲染器的「修复点优先」分支处理，不参与类型开关。
     */
    public static final int TASK_INSTINCT_ID = 37;

    public static final BooleanProperty ACTIVE = BooleanProperty.create("active");
    public static final BooleanProperty CLOSED = BooleanProperty.create("closed");

    /** 客户端回调：打开水阀小游戏屏幕。由 NoellesrolesClient 在客户端初始化时设置。 */
    public static Consumer<BlockPos> openWaterValveScreenCallback;

    public WaterValveBlock(Properties settings) {
        super(settings);
        BlockState base = this.defaultBlockState();
        this.registerDefaultState(base.setValue(ACTIVE, false).setValue(CLOSED, false));
    }

    @Override
    protected MapCodec<? extends PanelBlock> codec() {
        return null;
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected void createBlockStateDefinition(
            StateDefinition.Builder<net.minecraft.world.level.block.Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(ACTIVE, CLOSED);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
            BlockHitResult hit) {
        if (level.isClientSide) {
            if (state.getValue(ACTIVE) && !state.getValue(CLOSED) && openWaterValveScreenCallback != null) {
                openWaterValveScreenCallback.accept(pos);
            }
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.PASS;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new WaterValveBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level world, BlockState state,
            BlockEntityType<T> type) {
        if (world.isClientSide)
            return null;
        if (type != ModSceneBlocks.WATER_VALVE_ENTITY)
            return null;
        return (lvl, pos, s, be) -> {
            if (be instanceof WaterValveBlockEntity wv) {
                WaterValveBlockEntity.serverTick(lvl, pos, s, wv);
            }
        };
    }

    // ── 任务透视接口 ──

    @Override
    public int taskInstinctId() {
        return TASK_INSTINCT_ID;
    }

    @Override
    public boolean shouldRenderTaskInstinct(Level level, BlockState state, BlockPos pos, Player player) {
        return state.getValue(ACTIVE) && !state.getValue(CLOSED);
    }

    @Override
    public Color taskInstinctRenderColor(BlockState state, BlockPos pos, Player player) {
        return new Color(0x0D47A1);
    }
}
