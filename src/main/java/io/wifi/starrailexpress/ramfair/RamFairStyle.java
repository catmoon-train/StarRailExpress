package io.wifi.starrailexpress.ramfair;

import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.EnumMap;
import java.util.Locale;
import java.util.Set;

import static net.minecraft.world.level.block.Block.box;
import static net.minecraft.world.phys.shapes.Shapes.or;

/** 按新春家具清单顺序排列。以面朝北的主格为原点，按主体轮廓划分占位，不为流苏、羊角等细节单独占格。 */
public enum RamFairStyle implements StringRepresentable {
    BELL_RAM(Kind.PRAYER, or(box(3, 0, 5, 13, 13, 15), box(1, 7, 3, 15, 16, 11))),
    LAMB_FLOAT(Kind.LIGHT, or(box(1, 0, 0, 15, 6, 16), box(3, 6, 0, 13, 16, 15), box(3, 5, 15, 13, 11, 23))),
    WOOL_CHAIR(9, or(box(1, 0, 1, 15, 9, 15), box(1, 9, 11, 15, 16, 15),
            box(0, 9, 2, 3, 11, 11), box(13, 9, 2, 16, 11, 11))),
    CLOUD_LOVESEAT(8, or(box(2, 0, 1, 30, 8, 15), box(3, 8, 11, 29, 15, 15),
            box(2, 8, 1, 6, 12, 14), box(26, 8, 1, 30, 12, 14))),
    ROCKER(15, or(box(2, 0, 0, 14, 3, 16), box(3, 3, 1, 13, 15, 15), box(2, 12, 0, 14, 16, 5))),
    WISH_TREE(Kind.LIGHT, or(box(3, 0, 4, 13, 7, 12), box(6, 7, 6, 10, 23, 10),
            box(0, 14, 5, 16, 24, 11), box(5, 24, 6, 11, 31, 10))),
    CLOUD_PENDANT(Kind.LIGHT, or(box(2, 0, 2, 14, 12, 14), box(5, 12, 5, 11, 16, 11),
            box(4, -2, 4, 12, 0, 12), box(5, -8, 7, 11, -2, 9))),
    BEAM_LAMP(Kind.LIGHT, or(box(2, 0, 3, 14, 5, 13), box(2, 5, 6, 14, 14, 10), box(3, 8, 2, 13, 16, 13))),
    CROOK(Kind.LIGHT, or(box(4, 0, 4, 12, 4, 12), box(6, 4, 6, 10, 26, 10),
            box(8, 23, 6, 20, 28, 10), box(15, 10, 4, 22, 23, 12))),
    STAR_CANNON(Kind.DECOR, or(box(2, 0, 4, 14, 6, 14), box(4, 5, 3, 12, 15, 16))),
    SPARK_ROCKETS(Kind.DECOR, or(box(2, 0, 3, 14, 10, 13), box(3, 10, 4, 13, 16, 12), box(4, 16, 5, 11, 24, 10))),
    FESTIVAL_GATE(Kind.LIGHT, or(box(-8, 0, 5, -2, 25, 11), box(18, 0, 5, 24, 25, 11),
            box(-11, 25, 3, 27, 31, 13), box(3, 22, 2, 13, 31, 4), box(0, 19, 4, 16, 25, 7))),
    SNACK_CART(Kind.PLATTER, or(box(0, 0, 1, 16, 11, 15), box(1, 11, 2, 15, 18, 10),
            box(0, 20, 0, 16, 25, 16), box(0, 7, 15, 16, 9, 22))),
    QUILT_TABLE(Kind.STOVE, or(box(0, 0, 0, 16, 11, 16), box(3, 11, 3, 13, 15, 12))),
    NAP_POUF(10, box(1, 0, 1, 15, 10, 15)),
    LAMB_BUNS(Kind.PLATTER, or(box(1, 0, 1, 15, 5, 15), box(3, 5, 3, 13, 10, 12))),
    TEA(Kind.PLATTER, or(box(0, 0, 2, 16, 3, 15), box(2, 3, 5, 13, 10, 13))),
    KUMQUAT(Kind.LIGHT, or(box(3, 0, 3, 13, 8, 13), box(6, 8, 6, 10, 14, 10),
            box(1, 13, 2, 15, 22, 14), box(4, 22, 4, 12, 26, 12))),
    PASTURE(Kind.DECOR, or(box(1, 0, 6, 15, 24, 10), box(-9, 0, 4, 2, 24, 10), box(14, 0, 4, 25, 24, 10))),
    NIGHTSTAND(Kind.LIGHT, or(box(1, 0, 2, 15, 16, 14), box(3, 16, 5, 10, 28, 12), box(11, 16, 5, 14, 19, 9))),
    MAIL(Kind.DECOR, or(box(4, 0, 4, 12, 4, 12), box(6, 4, 6, 10, 14, 10), box(1, 14, 2, 15, 29, 13))),
    DRUM(Kind.DRUM, or(box(1, 0, 4, 15, 16, 12), box(2, 16, 3, 14, 22, 13))),
    WISHES(Kind.PRAYER, or(box(-4, 0, 6, 0, 25, 10), box(16, 0, 6, 20, 25, 10),
            box(0, 4, 6, 16, 24, 10), box(3, 24, 6, 13, 29, 8)));

    public enum Kind { DECOR, LIGHT, SEAT, PLATTER, STOVE, PRAYER, DRUM }

    public boolean isTaskPoint() {
        return kind != Kind.DECOR && kind != Kind.LIGHT;
    }

    /** 光源与右键用途分开：糕饼铺跟随供电，但交互始终用于取物。 */
    public boolean hasTrainLight() {
        return kind == Kind.LIGHT || this == SNACK_CART;
    }

    public static final Codec<RamFairStyle> CODEC = StringRepresentable.fromEnum(RamFairStyle::values);
    public final Kind kind;
    final int seatHeight;
    private final EnumMap<Cell, VoxelShape[]> shapes = new EnumMap<>(Cell.class);
    private final AABB[] bounds = new AABB[4];

    RamFairStyle(Kind kind, VoxelShape shape) {
        this(kind, 0, shape);
    }

    RamFairStyle(int seatHeight, VoxelShape shape) {
        this(Kind.SEAT, seatHeight, shape);
    }

    RamFairStyle(Kind kind, int seatHeight, VoxelShape shape) {
        this.kind = kind;
        this.seatHeight = seatHeight;
        for (Cell cell : Cell.values()) {
            VoxelShape local = Shapes.join(shape.move(-cell.x, -cell.y, -cell.z), Shapes.block(), BooleanOp.AND);
            if (cell != Cell.BASE && local.isEmpty()) continue;
            VoxelShape[] turns = new VoxelShape[4];
            for (Direction facing : Direction.Plane.HORIZONTAL) {
                int index = facing.get2DDataValue();
                turns[index] = rotate(local, facing);
                if (!turns[index].isEmpty()) {
                    AABB part = turns[index].bounds().move(cell.offset(facing));
                    bounds[index] = bounds[index] == null ? part : bounds[index].minmax(part);
                }
            }
            shapes.put(cell, turns);
        }
    }

    private static VoxelShape rotate(VoxelShape north, Direction facing) {
        if (facing == Direction.NORTH) return north;
        VoxelShape[] result = {Shapes.empty()};
        north.forAllBoxes((x0, y0, z0, x1, y1, z1) -> {
            VoxelShape box = switch (facing) {
                case EAST -> Shapes.box(1 - z1, y0, x0, 1 - z0, y1, x1);
                case SOUTH -> Shapes.box(1 - x1, y0, 1 - z1, 1 - x0, y1, 1 - z0);
                case WEST -> Shapes.box(z0, y0, 1 - x1, z1, y1, 1 - x0);
                default -> throw new IllegalArgumentException("需要水平朝向");
            };
            result[0] = or(result[0], box);
        });
        return result[0];
    }

    /** 任务透视只登记主格，线框需包含同一件家具的所有占位格。 */
    AABB bounds(Direction facing) {
        return bounds[facing.get2DDataValue()];
    }

    Set<Cell> cells() {
        return shapes.keySet();
    }

    VoxelShape shape(Cell cell, Direction facing) {
        VoxelShape[] turns = shapes.get(cell);
        return turns == null ? Shapes.empty() : turns[facing.get2DDataValue()];
    }

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }

    public String id() {
        return "ram_fair_" + getSerializedName();
    }

    enum Cell implements StringRepresentable {
        BASE(0, 0, 0), TOP(0, 1, 0), BELOW(0, -1, 0), BACK(0, 0, 1),
        LEFT(-1, 0, 0), RIGHT(1, 0, 0), TOP_LEFT(-1, 1, 0), TOP_RIGHT(1, 1, 0);

        final int x, y, z;

        Cell(int x, int y, int z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }

        BlockPos offset(Direction facing) {
            return BlockPos.ZERO.relative(facing.getClockWise(), x).above(y).relative(facing, -z);
        }

        Cell mirrored() {
            return switch (this) {
                case LEFT -> RIGHT;
                case RIGHT -> LEFT;
                case TOP_LEFT -> TOP_RIGHT;
                case TOP_RIGHT -> TOP_LEFT;
                default -> this;
            };
        }

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }
}
