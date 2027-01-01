package io.wifi.starrailexpress.ramfair;

import io.wifi.starrailexpress.content.block.FoodPlatterBlock;
import io.wifi.starrailexpress.content.block.MountableBlock;
import io.wifi.starrailexpress.content.block.api.LightBlockInterface;
import io.wifi.starrailexpress.content.block.api.TaskInstinctShowableInterface;
import io.wifi.starrailexpress.ramfair.RamFairStyle.Cell;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;

import static io.wifi.starrailexpress.content.block.api.LightBlockInterface.ACTIVE;
import static io.wifi.starrailexpress.content.block.api.LightBlockInterface.LIT;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING;
import static org.junit.jupiter.api.Assertions.*;

class RamFairFurnitureTest {
    private static final Map<RamFairStyle, Block> blocks = new HashMap<>();
    private static final Map<RamFairStyle, RamFairBlock.Part> parts = new HashMap<>();

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        // 同 JiangnanPlacementTest，只在创建测试实例时临时允许未注册方块。
        var frozen = MappedRegistry.class.getDeclaredField("frozen");
        var holders = MappedRegistry.class.getDeclaredField("unregisteredIntrusiveHolders");
        frozen.setAccessible(true);
        holders.setAccessible(true);
        var registry = BuiltInRegistries.BLOCK;
        boolean wasFrozen = frozen.getBoolean(registry);
        Object oldHolders = holders.get(registry);
        try {
            frozen.setBoolean(registry, false);
            holders.set(registry, new IdentityHashMap<>());
            for (RamFairStyle style : RamFairStyle.values()) {
                Block block = RamFairBlocks.createBlock(style);
                blocks.put(style, block);
                if (style.kind != RamFairStyle.Kind.SEAT && style.cells().size() > 1) {
                    parts.put(style, new RamFairBlock.Part(style, Block.Properties.of().noOcclusion().noLootTable()));
                }
            }
        } finally {
            holders.set(registry, oldHolders);
            frozen.setBoolean(registry, wasFrozen);
        }
    }

    @Test
    void onlyNineAnchorsParticipateInTrainLighting() {
        assertEquals(23, blocks.size());
        assertEquals(9, blocks.values().stream().filter(LightBlockInterface.class::isInstance).count());
        assertTrue(parts.values().stream().noneMatch(LightBlockInterface.class::isInstance));
        for (var entry : blocks.entrySet()) {
            Block block = entry.getValue();
            boolean lamp = entry.getKey().hasTrainLight();
            assertEquals(lamp, block instanceof LightBlockInterface);
            for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                boolean on = lamp && state.getValue(ACTIVE) && state.getValue(LIT);
                assertEquals(on ? 15 : 0, state.getLightEmission());
                if (lamp) {
                    assertEquals(0, state.setValue(ACTIVE, false).cycle(LIT).getLightEmission());
                    assertEquals(on ? 15 : 0, state.rotate(Rotation.CLOCKWISE_90).getLightEmission());
                }
            }
        }
    }

    @Test
    void onlyWorkingTaskBlocksGoToTheQuestTab() {
        int tasks = 0;
        for (var entry : blocks.entrySet()) {
            var style = entry.getKey();
            var block = entry.getValue();
            boolean scanned = block instanceof MountableBlock || block instanceof FoodPlatterBlock
                    || block instanceof org.agmas.noellesroles.content.block.scene.StoveBlock
                    || block instanceof TaskInstinctShowableInterface;
            assertEquals(scanned, style.isTaskPoint(), style.id());
            if (scanned) tasks++;
            if (block instanceof TaskInstinctShowableInterface point) {
                int expected = switch (style) {
                    case DRUM -> 10;
                    case SNACK_CART -> 1;
                    case BELL_RAM, WISHES -> 20;
                    default -> throw new AssertionError(style);
                };
                assertEquals(expected, point.taskInstinctId());
            }
        }
        assertEquals(11, tasks); // 另有一件注册在 TMMBlocks 的任务床。
        assertEquals(4, blocks.values().stream().filter(MountableBlock.class::isInstance).count());
        assertEquals(3, blocks.values().stream().filter(FoodPlatterBlock.class::isInstance).count());
    }

    @Test
    void cartIsAnAlwaysSwitchedOnTrainLightButOnlyOffersFood() {
        Block cart = blocks.get(RamFairStyle.SNACK_CART);
        assertInstanceOf(FoodPlatterBlock.class, cart);
        assertInstanceOf(LightBlockInterface.class, cart);
        BlockState state = cart.defaultBlockState();
        assertEquals(15, state.getLightEmission());
        assertEquals(0, state.setValue(ACTIVE, false).getLightEmission());
        assertEquals("take", parts.get(RamFairStyle.SNACK_CART).interactionHint());
        assertEquals(8, blocks.values().stream().filter(RamFairBlock.Lamp.class::isInstance).count());
        for (var block : blocks.values()) {
            if (block instanceof RamFairBlock.Lamp lamp) assertEquals("ram_fair_light", lamp.interactionHint());
        }
    }

    @Test
    void linkedCellsSurviveSwitchingAndSeparateWhenTheirNeighborIsRemoved() {
        for (var entry : parts.entrySet()) {
            RamFairStyle style = entry.getKey();
            for (Direction facing : Direction.Plane.HORIZONTAL) {
                Map<BlockPos, BlockState> footprint = new HashMap<>();
                for (Cell cell : style.cells()) {
                    BlockState state = cell == Cell.BASE ? blocks.get(style).defaultBlockState()
                            : entry.getValue().defaultBlockState().setValue(RamFairBlock.Part.PART, cell);
                    state = state.setValue(HORIZONTAL_FACING, facing);
                    assertNull(footprint.put(cell.offset(facing), state));
                    assertSame(state, state.mirror(Mirror.FRONT_BACK).mirror(Mirror.FRONT_BACK));
                }
                footprint.forEach((pos, state) -> {
                    int neighbors = 0;
                    for (Direction side : Direction.values()) {
                        BlockPos target = pos.relative(side);
                        BlockState neighbor = footprint.get(target);
                        BlockState removed = state.updateShape(side, Blocks.AIR.defaultBlockState(), null, pos, target);
                        if (neighbor == null) {
                            assertSame(state, removed);
                            continue;
                        }
                        neighbors++;
                        assertTrue(removed.isAir(), style.id());
                        assertSame(state, state.updateShape(side, neighbor, null, pos, target));
                        if (neighbor.hasProperty(LIT)) {
                            BlockState changed = neighbor.cycle(LIT).cycle(ACTIVE);
                            assertSame(state, state.updateShape(side, changed, null, pos, target));
                        }
                    }
                    assertTrue(neighbors > 0, style.id());
                });
            }
        }
    }

    @Test
    void overlayCoversAllCellsOfTheCartDrumAndWishingRackInEveryDirection() {
        for (var style : new RamFairStyle[]{RamFairStyle.SNACK_CART, RamFairStyle.DRUM, RamFairStyle.WISHES}) {
            var block = blocks.get(style);
            var task = assertInstanceOf(TaskInstinctShowableInterface.class, block);
            assertFalse(TaskInstinctShowableInterface.class.isInstance(parts.get(style)));
            for (Direction facing : Direction.Plane.HORIZONTAL) {
                var state = block.defaultBlockState().setValue(HORIZONTAL_FACING, facing);
                var bounds = task.taskInstinctBounds(null, state, BlockPos.ZERO);
                assertNotNull(bounds, style.id());
                assertTrue(bounds.maxY > 1, style.id());
                for (Cell cell : style.cells()) {
                    AABB part = style.shape(cell, facing).bounds().move(cell.offset(facing));
                    assertEquals(bounds, bounds.minmax(part), style.id() + ": " + cell + "/" + facing);
                }
                if (style == RamFairStyle.SNACK_CART) {
                    assertEquals(bounds, task.taskInstinctBounds(null, state.setValue(ACTIVE, false), BlockPos.ZERO));
                }
            }
        }
    }

    @Test
    void gateLintelIsClickableButDoesNotBlockThePassage() {
        var top = parts.get(RamFairStyle.FESTIVAL_GATE);
        BlockState state = top.defaultBlockState().setValue(RamFairBlock.Part.PART, Cell.TOP);
        assertFalse(top.getShape(state, null, BlockPos.ZERO, CollisionContext.empty()).isEmpty());
        assertTrue(top.getCollisionShape(state, null, BlockPos.ZERO, CollisionContext.empty()).isEmpty());
    }

    @Test
    void loveseatHasTwoSeparateSeatsAndMirrorsBothHalves() {
        var seat = (RamFairSeatBlock.Loveseat) blocks.get(RamFairStyle.CLOUD_LOVESEAT);
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            BlockState left = seat.defaultBlockState().setValue(HORIZONTAL_FACING, facing);
            BlockState right = left.cycle(RamFairSeatBlock.Loveseat.RIGHT);
            Direction side = facing.getClockWise();
            BlockPos other = BlockPos.ZERO.relative(side);
            assertSame(left, left.updateShape(side, right, null, BlockPos.ZERO, other));
            assertTrue(right.updateShape(side.getOpposite(), Blocks.AIR.defaultBlockState(), null, other, BlockPos.ZERO).isAir());
            assertTrue(left.mirror(Mirror.LEFT_RIGHT).getValue(RamFairSeatBlock.Loveseat.RIGHT));
            Vec3 anchor = seat.getSitPos(null, left, BlockPos.ZERO);
            AABB occupied = AABB.ofSize(anchor.add(0, 0.5, 0), 1, 1, 1);
            assertTrue(occupied.intersects(AABB.ofSize(BlockPos.ZERO.getCenter(), 1, 1, 1)));
            assertFalse(occupied.intersects(AABB.ofSize(other.getCenter(), 1, 1, 1)));
        }
    }
}
