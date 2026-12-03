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
import io.wifi.starrailexpress.content.block.api.AutoResetBlockInterface;
import io.wifi.starrailexpress.content.block.api.TaskInstinctShowableInterface;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.agmas.noellesroles.content.block_entity.scene.LaserStrikeCenterBlockEntity;
import org.agmas.noellesroles.init.ModSceneBlocks;
import org.jetbrains.annotations.Nullable;

import java.awt.Color;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * 激光轰击中心：创造模式右键打开配置界面。
 *
 * <p>游戏开始后由 {@link org.agmas.noellesroles.game.laser.LaserStrikeDirector} 按「轰击间隔 / 轰击序列 /
 * 轰击次数」调度，从天而降一道激光柱，命中范围内的玩家因「激光穿透」死亡，可选破坏周边墙面。
 *
 * <p>它是任务点方块：实现了 {@link TaskInstinctShowableInterface}，因此会被地图扫描器收进任务点表；
 * 但默认<strong>不</strong>参与常规任务点透视——只有被 {@link #specialTaskInstinctViewer} 判定为真的
 * 玩家才能透视到它（与监控摄像头一样由"特殊条件"控制）。
 */
public class LaserStrikeCenterBlock extends BaseEntityBlock
        implements TaskInstinctShowableInterface, AutoResetBlockInterface {

    /** 自定义任务点类型编号（接口要求 >12）。 */
    public static final int TASK_INSTINCT_ID = 1146;

    /** 客户端回调：打开配置屏幕。由 NoellesrolesClient 在客户端初始化时设置。 */
    public static Consumer<BlockPos> openConfigCallback;

    /**
     * 特殊透视条件：为 {@code null}（默认）时任何玩家都透视不到这个方块。
     *
     * <p>后续某个职业 / 机制需要「特殊任务点透视」时，给它赋值即可，不需要改透视渲染代码。
     */
    public static Predicate<Player> specialTaskInstinctViewer;

    public LaserStrikeCenterBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return null;
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
            BlockHitResult hit) {
        if (level.isClientSide && player.isCreative() && openConfigCallback != null) {
            openConfigCallback.accept(pos);
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.PASS;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new LaserStrikeCenterBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
            BlockEntityType<T> type) {
        if (level.isClientSide) {
            return null;
        }
        return createTickerHelper(type, ModSceneBlocks.LASER_STRIKE_CENTER_ENTITY,
                LaserStrikeCenterBlockEntity::serverTick);
    }

    // ─────────────── 任务点透视 ───────────────

    @Override
    public int taskInstinctId() {
        return TASK_INSTINCT_ID;
    }

    @Override
    public boolean shouldRenderTaskInstinct(Level level, BlockState state, BlockPos pos, Player player) {
        // 常规任务点透视里不显示；只有特殊条件（由后续机制赋值）才透视。
        Predicate<Player> viewer = specialTaskInstinctViewer;
        return viewer != null && viewer.test(player);
    }

    @Override
    public Color taskInstinctRenderColor(BlockState state, BlockPos pos, Player player) {
        return new Color(255, 64, 64);
    }

    // ─────────────── 开局重置 ───────────────

    @Override
    public BlockState onResetBlockState(ServerLevel level, BlockState state, BlockPos pos) {
        return state;
    }

    @Override
    public GameUtils.BlockEntityInfo onResetBlockEntity(ServerLevel level, BlockState state, BlockEntity blockEntity,
            BlockPos pos) {
        return new GameUtils.BlockEntityInfo(
                blockEntity.saveCustomOnly(level.registryAccess()), blockEntity.components());
    }
}
