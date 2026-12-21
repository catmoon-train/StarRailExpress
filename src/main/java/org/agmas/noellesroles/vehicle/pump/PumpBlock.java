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

package org.agmas.noellesroles.vehicle.pump;

import com.mojang.serialization.MapCodec;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

final class PumpBlock extends BaseEntityBlock {
    private static final MapCodec<PumpBlock> CODEC = simpleCodec(PumpBlock::new);
    private static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    private static final EnumProperty<DoubleBlockHalf> HALF = BlockStateProperties.DOUBLE_BLOCK_HALF;
    private static final Map<ServerPlayer, Integer> LAST_USE = new WeakHashMap<>();

    // 朝北时油枪在小 X 一侧。选中和碰撞共用形状，软管中间留空。
    private static final Map<Direction, VoxelShape> LOWER = rotations(Shapes.or(
            box(0.25, 0, 1.75, 15.75, 1.5, 14.25), box(2.5, 1.5, 2.75, 15.5, 2.5, 13.25),
            box(3.25, 2.5, 3.5, 14.75, 15, 12.5), box(3.75, 3, 3, 14.25, 14.5, 13),
            box(2.75, 15, 3, 15.25, 16, 13), box(0.25, 6, 11, 1.25, 16, 12.25),
            box(1.625, 6, 3, 2.625, 16, 4), box(0.25, 4, 8, 1.5, 6, 12),
            box(1.25, 4, 3, 2.625, 6, 8)));
    private static final Map<Direction, VoxelShape> UPPER = rotations(Shapes.or(
            box(3, 0, 3.25, 15, 13, 12.75), box(3.5, 1, 2.75, 14.5, 12.5, 13),
            box(4, 5.75, 2.5, 14, 12, 2.75), box(4.5, 2, 2.25, 13.5, 4.75, 2.75),
            box(2.5, 13, 2.5, 15.5, 15.5, 13.5), box(3, 15.5, 3, 15, 16, 13),
            box(0.25, 0, 11, 1.25, 6.5, 12.25), box(0.125, 6.5, 10.5, 3, 9.25, 12.75),
            box(1.25, 0, 2.75, 3, 6.75, 6.75), box(1.5, 6.75, 4.75, 3, 10.25, 9.25)));

    private static Map<Direction, VoxelShape> rotations(VoxelShape shape) {
        Map<Direction, VoxelShape> result = new EnumMap<>(Direction.class);
        for (Direction dir = Direction.NORTH; ; dir = dir.getClockWise()) {
            result.put(dir, shape);
            if (dir == Direction.WEST) return result;
            VoxelShape next = Shapes.empty();
            for (AABB b : shape.toAabbs()) {
                next = Shapes.or(next, Shapes.box(1 - b.maxZ, b.minY, b.minX, 1 - b.minZ, b.maxY, b.maxX));
            }
            shape = next;
        }
    }

    PumpBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(HALF, DoubleBlockHalf.LOWER));
    }

    @Override protected MapCodec<PumpBlock> codec() { return CODEC; }
    @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, HALF);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return (state.getValue(HALF) == DoubleBlockHalf.LOWER ? LOWER : UPPER).get(state.getValue(FACING));
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
        Level level = context.getLevel();
        BlockPos top = context.getClickedPos().above();
        BlockState state = defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
        if (!level.isInWorldBounds(top) || !level.getBlockState(top).canBeReplaced(context)
                || !level.isUnobstructed(state.setValue(HALF, DoubleBlockHalf.UPPER), top, CollisionContext.empty())) {
            return null;
        }
        return state;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        level.setBlockAndUpdate(pos.above(), state.setValue(HALF, DoubleBlockHalf.UPPER));
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        BlockState below = level.getBlockState(pos.below());
        return state.getValue(HALF) == DoubleBlockHalf.LOWER ? below.isFaceSturdy(level, pos.below(), Direction.UP)
                : below.is(this) && below.getValue(HALF) == DoubleBlockHalf.LOWER;
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction side, BlockState neighbor, LevelAccessor level,
            BlockPos pos, BlockPos neighborPos) {
        DoubleBlockHalf half = state.getValue(HALF);
        if (side == (half == DoubleBlockHalf.LOWER ? Direction.UP : Direction.DOWN)) {
            return neighbor.is(this) && neighbor.getValue(HALF) != half
                    ? state.setValue(FACING, neighbor.getValue(FACING)) : Blocks.AIR.defaultBlockState();
        }
        if (side == Direction.DOWN && !state.canSurvive(level, pos)) return Blocks.AIR.defaultBlockState();
        return super.updateShape(state, side, neighbor, level, pos, neighborPos);
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return state.getValue(HALF) == DoubleBlockHalf.LOWER ? new PumpBlockEntity(pos, state) : null;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.noellesroles.fuel_pump.use").withColor(0x7b9aba));
        tooltip.add(Component.translatable("tooltip.noellesroles.fuel_pump.edit").withColor(0x7b9aba));
        super.appendHoverText(stack, context, tooltip, flag);
    }

    // 原版潜行持物时会跳过方块的 useWithoutItem 和 useItemOn，在统一回调中拦截原版交互包。
    static InteractionResult onUse(Player player, Level level, InteractionHand hand, BlockHitResult hit) {
        if (!(player instanceof ServerPlayer serverPlayer)) return InteractionResult.PASS;
        BlockState state = level.getBlockState(hit.getBlockPos());
        if (!state.is(FuelPump.BLOCK)) return InteractionResult.PASS;
        if (hand != InteractionHand.MAIN_HAND || player.isSpectator() || !player.isAlive()) return InteractionResult.FAIL;
        int now = serverPlayer.serverLevel().getServer().getTickCount();
        Integer previous = LAST_USE.put(serverPlayer, now);
        if (previous != null && now - previous < 8) return InteractionResult.CONSUME;
        PumpBlockEntity pump = reachablePump(serverPlayer, hit);
        if (pump == null) {
            PumpBlockEntity.message(serverPlayer, "unavailable");
        } else {
            pump.interact(serverPlayer, hit);
        }
        return InteractionResult.CONSUME;
    }

    static @Nullable PumpBlockEntity reachablePump(ServerPlayer player, BlockHitResult hit) {
        ServerLevel level = player.serverLevel();
        BlockPos pos = hit.getBlockPos();
        Vec3 eyes = player.getEyePosition();
        Vec3 ray = hit.getLocation().subtract(eyes);
        double reach = Math.min(6.0, player.blockInteractionRange());
        if (!player.canInteractWithBlock(pos, 0) || !(ray.lengthSqr() <= reach * reach)
                || !level.hasChunkAt(pos) || !level.mayInteract(player, pos)) return null;
        // 沿实际点击点稍向内延伸，排除隔墙、伪造命中点和超距交互。
        BlockHitResult seen = level.clip(new ClipContext(eyes, hit.getLocation().add(ray.scale(0.01)),
                ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        if (seen.getType() != HitResult.Type.BLOCK || !seen.getBlockPos().equals(pos)) return null;
        BlockState state = level.getBlockState(pos);
        if (!state.is(FuelPump.BLOCK)) return null;
        BlockPos base = state.getValue(HALF) == DoubleBlockHalf.UPPER ? pos.below() : pos;
        BlockState lower = state.setValue(HALF, DoubleBlockHalf.LOWER);
        if (level.getBlockState(base) != lower || level.getBlockState(base.above()) != lower.setValue(HALF, DoubleBlockHalf.UPPER)) {
            return null;
        }
        return level.getBlockEntity(base) instanceof PumpBlockEntity pump ? pump : null;
    }
}
