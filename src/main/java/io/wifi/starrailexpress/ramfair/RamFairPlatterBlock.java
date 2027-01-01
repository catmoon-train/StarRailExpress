package io.wifi.starrailexpress.ramfair;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerTaskComponent;
import io.wifi.starrailexpress.content.block.FoodPlatterBlock;
import io.wifi.starrailexpress.content.block.api.LightBlockInterface;
import io.wifi.starrailexpress.content.block.api.TaskInstinctShowableInterface;
import io.wifi.starrailexpress.content.block_entity.BeveragePlateBlockEntity;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.ramfair.RamFairStyle.Cell;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.awt.Color;
import java.util.List;

/** 点心和茶具保留餐盘的取用上限、试剂和消耗任务；不在点击方块时直接结算。 */
class RamFairPlatterBlock extends FoodPlatterBlock {
    private static final MapCodec<RamFairPlatterBlock> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            RamFairStyle.CODEC.fieldOf("style").forGetter(block -> block.style), propertiesCodec()
    ).apply(instance, RamFairPlatterBlock::new));
    final RamFairStyle style;

    RamFairPlatterBlock(RamFairStyle style, Properties properties) {
        super(properties);
        this.style = style;
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    static BeveragePlateBlockEntity createTray(BlockPos pos, BlockState state) {
        var tray = new BeveragePlateBlockEntity(RamFairBlocks.trayType, pos, state);
        RamFairStyle style = ((RamFairPlatterBlock) state.getBlock()).style;
        tray.setDrink(style == RamFairStyle.TEA);
        Item serving = switch (style) {
            case TEA -> RamFairBlocks.plumTea;
            case LAMB_BUNS -> RamFairBlocks.custardBun;
            case SNACK_CART -> RamFairBlocks.fortuneCake;
            default -> throw new IllegalArgumentException(style.id());
        };
        tray.addItem(new ItemStack(serving));
        return tray;
    }

    @Override
    public BeveragePlateBlockEntity newPlateBlockEntity(BlockPos pos, BlockState state) {
        return createTray(pos, state);
    }

    @Override
    protected VoxelShape getShape(BlockState state) {
        return style.shape(Cell.BASE, state.getValue(FACING));
    }

    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
        return RamFairBlock.placement(style, defaultBlockState(), context);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        RamFairBlock.placeParts(style, level, pos, state);
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction direction, BlockState neighbor, LevelAccessor level,
                                     BlockPos pos, BlockPos neighborPos) {
        return RamFairBlock.updatePart(style, Cell.BASE, state, direction, neighbor);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        // 预装食物只供局内使用；创造模式允许试拿，但不把建图工具塞入固定菜单。
        if (player.isCreative() && !player.getMainHandItem().isEmpty()) return InteractionResult.PASS;
        if (!level.isClientSide && !player.isCreative()
                && (!SREGameWorldComponent.KEY.get(level).isRunning() || !GameUtils.isPlayerAliveAndSurvival(player))) {
            return InteractionResult.CONSUME;
        }
        return super.useWithoutItem(state, level, pos, player, hit);
    }

    /** 不覆写餐盘交互，停电时照样可以拿取福饼。 */
    static final class Cart extends RamFairPlatterBlock implements LightBlockInterface, TaskInstinctShowableInterface {
        private static final MapCodec<Cart> CODEC = simpleCodec(Cart::new);

        Cart(Properties properties) {
            super(RamFairStyle.SNACK_CART, properties);
            registerDefaultState(defaultBlockState().setValue(LIT, true).setValue(ACTIVE, true));
        }

        @Override
        protected MapCodec<Cart> codec() {
            return CODEC;
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(LIT, ACTIVE);
        }

        @Override
        public int taskInstinctId() {
            return 1;
        }

        @Override
        @Environment(EnvType.CLIENT)
        public boolean shouldRenderTaskInstinct(Level level, BlockState state, BlockPos pos, Player player) {
            return SREPlayerTaskComponent.KEY.get(player).hasActiveTask(SREPlayerTaskComponent.Task.EAT);
        }

        @Override
        @Environment(EnvType.CLIENT)
        public Color taskInstinctRenderColor(BlockState state, BlockPos pos, Player player) {
            return Color.GREEN;
        }

        @Override
        @Environment(EnvType.CLIENT)
        public AABB taskInstinctBounds(Level level, BlockState state, BlockPos pos) {
            return style.bounds(state.getValue(FACING));
        }

        @Override
        public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
            super.appendHoverText(stack, context, tooltip, flag);
            tooltip.add(Component.translatable("tooltip.starrailexpress.ram_fair.cart").withStyle(ChatFormatting.GOLD));
        }
    }
}
