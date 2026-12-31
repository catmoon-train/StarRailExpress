package io.wifi.starrailexpress.jiangnan;

import io.wifi.starrailexpress.content.block.SimpleTrainLightBlock;
import io.wifi.starrailexpress.content.block.api.LightBlockInterface;
import io.wifi.starrailexpress.jiangnan.block.JiangnanCulvertHatchBlock;
import io.wifi.starrailexpress.jiangnan.block.JiangnanCurvedEaveBlock;
import io.wifi.starrailexpress.jiangnan.block.JiangnanLanternBlock;
import io.wifi.starrailexpress.jiangnan.block.JiangnanSeatBlock;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.EntityAttachment;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class JiangnanPlacementTest {
    private static Field frozenField;
    private static Field holdersField;
    private static Object originalHolders;
    private static boolean originallyFrozen;

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        // 原版单元测试环境已冻结注册表，临时允许创建未注册的测试方块，结束后恢复原状。
        frozenField = MappedRegistry.class.getDeclaredField("frozen");
        holdersField = MappedRegistry.class.getDeclaredField("unregisteredIntrusiveHolders");
        frozenField.setAccessible(true);
        holdersField.setAccessible(true);
        originallyFrozen = frozenField.getBoolean(BuiltInRegistries.BLOCK);
        originalHolders = holdersField.get(BuiltInRegistries.BLOCK);
        frozenField.setBoolean(BuiltInRegistries.BLOCK, false);
        holdersField.set(BuiltInRegistries.BLOCK, new IdentityHashMap<>());
    }

    @AfterAll
    static void restoreRegistry() throws ReflectiveOperationException {
        if (holdersField != null) holdersField.set(BuiltInRegistries.BLOCK, originalHolders);
        if (frozenField != null) frozenField.setBoolean(BuiltInRegistries.BLOCK, originallyFrozen);
    }

    @Test
    void eavesUpdateBothEndsWhenNeighborsArePlacedRemovedOrRotated() {
        var block = new JiangnanCurvedEaveBlock(Block.Properties.of());
        Map<BlockPos, BlockState> blocks = new HashMap<>();
        LevelAccessor level = (LevelAccessor) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{LevelAccessor.class}, (proxy, method, args) -> {
                    if (method.getName().equals("getBlockState")) return blocks.getOrDefault(args[0], Blocks.AIR.defaultBlockState());
                    throw new UnsupportedOperationException(method.getName());
                });
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            blocks.clear();
            BlockState state = block.defaultBlockState().setValue(JiangnanCurvedEaveBlock.FACING, facing);
            Direction left = facing.getCounterClockWise(), right = facing.getClockWise();
            blocks.put(BlockPos.ZERO.relative(left), state);
            state = state.updateShape(left, state, level, BlockPos.ZERO, BlockPos.ZERO.relative(left));
            assertTrue(state.getValue(JiangnanCurvedEaveBlock.LEFT));
            assertFalse(state.getValue(JiangnanCurvedEaveBlock.RIGHT));
            blocks.put(BlockPos.ZERO.relative(right), state);
            state = state.updateShape(right, state, level, BlockPos.ZERO, BlockPos.ZERO.relative(right));
            assertTrue(state.getValue(JiangnanCurvedEaveBlock.LEFT));
            assertTrue(state.getValue(JiangnanCurvedEaveBlock.RIGHT));
            blocks.remove(BlockPos.ZERO.relative(left));
            blocks.put(BlockPos.ZERO.relative(right), state.setValue(JiangnanCurvedEaveBlock.FACING, facing.getOpposite()));
            state = state.updateShape(left, Blocks.AIR.defaultBlockState(), level, BlockPos.ZERO, BlockPos.ZERO.relative(left));
            assertFalse(state.getValue(JiangnanCurvedEaveBlock.LEFT));
            assertFalse(state.getValue(JiangnanCurvedEaveBlock.RIGHT));
            BlockState end = state.setValue(JiangnanCurvedEaveBlock.LEFT, true);
            for (Mirror mirror : new Mirror[]{Mirror.LEFT_RIGHT, Mirror.FRONT_BACK}) {
                BlockState mirrored = end.mirror(mirror);
                assertEquals(mirror.mirror(facing), mirrored.getValue(JiangnanCurvedEaveBlock.FACING));
                assertFalse(mirrored.getValue(JiangnanCurvedEaveBlock.LEFT));
                assertTrue(mirrored.getValue(JiangnanCurvedEaveBlock.RIGHT));
                assertEquals(end, mirrored.mirror(mirror));
            }
            assertEquals(end, end.rotate(Rotation.CLOCKWISE_90).rotate(Rotation.COUNTERCLOCKWISE_90));
        }
    }

    @Test
    void hatchCollisionFollowsTheRenderedHingeForEveryAttachmentAndFacing() {
        var block = new JiangnanCulvertHatchBlock(Block.Properties.of());
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            for (AttachFace face : AttachFace.values()) {
                BlockState closed = block.defaultBlockState().setValue(JiangnanCulvertHatchBlock.FACING, facing)
                        .setValue(JiangnanCulvertHatchBlock.FACE, face);
                BlockState open = closed.setValue(JiangnanCulvertHatchBlock.OPEN, true);
                VoxelShape shape = open.getCollisionShape(null, BlockPos.ZERO, CollisionContext.empty());
                Vec3 lid = face == AttachFace.WALL ? new Vec3(.24, .95, .5) : new Vec3(.5, .5, .84);
                if (face == AttachFace.CEILING) lid = new Vec3(lid.x, 1 - lid.y, 1 - lid.z);
                assertTrue(contains(shape, rotate(lid, facing)), face + " " + facing);
                assertFalse(contains(shape, rotate(new Vec3(.5, .5, .5), facing)), face + " " + facing + " 井口应留空");
                assertFalse(contains(shape, rotate(new Vec3(.5, .5, face == AttachFace.CEILING ? .84 : .16), facing)));
                if (face != AttachFace.WALL) {
                    double y = face == AttachFace.CEILING ? .9 : .1;
                    assertTrue(contains(block.getShape(closed, null, BlockPos.ZERO, CollisionContext.empty()), new Vec3(.5, y, .5)));
                }
            }
        }
    }

    private static boolean contains(VoxelShape shape, Vec3 point) {
        return shape.toAabbs().stream().anyMatch(box -> box.contains(point));
    }

    private static Vec3 rotate(Vec3 point, Direction facing) {
        return switch (facing) {
            case EAST -> new Vec3(1 - point.z, point.y, point.x);
            case SOUTH -> new Vec3(1 - point.x, point.y, 1 - point.z);
            case WEST -> new Vec3(point.z, point.y, 1 - point.x);
            default -> point;
        };
    }

    @Test
    void seatedPlayerHipsRestOnTheModelSurface() {
        double passengerY = EntityDimensions.scalable(1, 1).attachments().get(EntityAttachment.PASSENGER, 0, 0).y;
        for (var style : JiangnanSeatBlock.SeatStyle.values()) {
            var block = new JiangnanSeatBlock(style, Block.Properties.of());
            double anchorY = block.getSitPos(null, block.defaultBlockState(), BlockPos.ZERO).y;
            double modelSurface = (style == JiangnanSeatBlock.SeatStyle.TAISHI_CHAIR ? 9 : 10) / 16.0;
            assertEquals(modelSurface, anchorY + passengerY - .6 + .75, 1e-6);
        }
    }

    @Test
    void palaceBracketTracksTheSupportingWallAndPreservesBlackoutState() {
        var block = new JiangnanLanternBlock(JiangnanLanternBlock.LanternKind.PALACE, Block.Properties.of());
        var stone = new JiangnanLanternBlock(JiangnanLanternBlock.LanternKind.STONE, Block.Properties.of());
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            Direction wallSide = facing.getOpposite();
            BlockPos supportPos = BlockPos.ZERO.relative(wallSide);
            BlockState state = block.defaultBlockState().setValue(JiangnanLanternBlock.FACING, facing)
                    .setValue(LightBlockInterface.LIT, false).setValue(LightBlockInterface.ACTIVE, false);
            Vec3 wallTip = rotate(new Vec3(.5, 15 / 16.0, 15.75 / 16.0), facing);
            assertFalse(contains(block.getShape(state, null, BlockPos.ZERO, CollisionContext.empty()), wallTip));
            BlockState mounted = state.updateShape(wallSide, Blocks.STONE.defaultBlockState(), null, BlockPos.ZERO, supportPos);
            assertTrue(mounted.getValue(JiangnanLanternBlock.WALL_MOUNTED));
            assertTrue(contains(block.getShape(mounted, null, BlockPos.ZERO, CollisionContext.empty()), wallTip));
            assertFalse(mounted.getValue(LightBlockInterface.LIT));
            assertFalse(mounted.getValue(LightBlockInterface.ACTIVE));
            assertEquals(state, mounted.updateShape(wallSide, Blocks.AIR.defaultBlockState(), null, BlockPos.ZERO, supportPos));
            assertEquals(mounted, mounted.updateShape(facing, Blocks.AIR.defaultBlockState(), null, BlockPos.ZERO, BlockPos.ZERO.relative(facing)));
            assertFalse(stone.defaultBlockState().setValue(JiangnanLanternBlock.FACING, facing)
                    .updateShape(wallSide, Blocks.STONE.defaultBlockState(), null, BlockPos.ZERO, supportPos)
                    .getValue(JiangnanLanternBlock.WALL_MOUNTED));
            for (Rotation rotation : Rotation.values()) {
                BlockState rotated = mounted.rotate(rotation);
                Vec3 rotatedTip = rotate(new Vec3(.5, 15 / 16.0, 15.75 / 16.0), rotation.rotate(facing));
                assertTrue(contains(block.getShape(rotated, null, BlockPos.ZERO, CollisionContext.empty()), rotatedTip));
            }
        }
    }

    @Test
    void bothLanternsExtinguishAndRestoreWithTheBlackoutProperties() {
        for (var kind : JiangnanLanternBlock.LanternKind.values()) {
            int brightness = kind == JiangnanLanternBlock.LanternKind.PALACE ? 15 : 14;
            var block = new JiangnanLanternBlock(kind, Block.Properties.of()
                    .lightLevel(state -> SimpleTrainLightBlock.lightBlockSupplier(brightness, state)));
            assertInstanceOf(LightBlockInterface.class, block);
            BlockState lit = block.defaultBlockState();
            assertEquals(brightness, lit.getLightEmission());
            assertEquals(0, lit.setValue(LightBlockInterface.LIT, false).getLightEmission());
            assertEquals(0, lit.setValue(LightBlockInterface.ACTIVE, false).getLightEmission());
            BlockState blackout = lit.setValue(LightBlockInterface.LIT, false).setValue(LightBlockInterface.ACTIVE, false);
            assertEquals(0, blackout.getLightEmission());
            assertEquals(brightness, blackout.setValue(LightBlockInterface.LIT, true)
                    .setValue(LightBlockInterface.ACTIVE, true).getLightEmission());
        }
    }
}
