package org.agmas.noellesroles.game.roles.killer.scatterer;

import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.content.block.DoorPartBlock;
import io.wifi.starrailexpress.content.block_entity.DoorBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

/** 移动步长与碰撞由服务端决定，客户端只送方向键及视角。 */
public final class ScattererMotion {
    private static final double EPS = 0.00001;
    private static final Direction[] SURFACES = Direction.values();

    private ScattererMotion() {}

    public static boolean inside(ServerPlayer player, Vec3 point) {
        var level = player.serverLevel();
        AABB area = AreasWorldComponent.KEY.get(level).getPlayArea();
        BlockPos pos = BlockPos.containing(point);
        return level.hasChunkAt(pos) && level.getWorldBorder().isWithinBounds(pos)
                && !level.isOutsideBuildHeight(pos) && (area == null || area.contains(point));
    }

    public static boolean standing(ServerPlayer player, Vec3 point) {
        return inside(player, point) && inside(player, point.add(0, 1.79, 0))
                && !player.serverLevel().getBlockCollisions(player,
                        EntityType.PLAYER.getDimensions().makeBoundingBox(point).deflate(EPS)).iterator().hasNext();
    }

    private static AABB box(Vec3 point, double width, double height) {
        double radius = width * .5;
        return new AABB(point.x - radius, point.y, point.z - radius, point.x + radius, point.y + height, point.z + radius);
    }

    private static boolean clear(ServerPlayer player, Vec3 point, double width, double height, boolean squeeze) {
        if (!inside(player, point) || !inside(player, point.add(0, height, 0))) return false;
        var level = player.serverLevel();
        AABB body = box(point, width, height).deflate(EPS);
        for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(body.minX, body.minY - .51, body.minZ),
                BlockPos.containing(body.maxX, body.maxY, body.maxZ))) {
            if (!level.hasChunkAt(pos)) return false;
            var state = level.getBlockState(pos);
            if (squeeze) {
                if (state.getBlock() instanceof DoorPartBlock) {
                    BlockPos base = state.getOptionalValue(BlockStateProperties.DOUBLE_BLOCK_HALF)
                            .orElse(DoubleBlockHalf.LOWER) == DoubleBlockHalf.UPPER ? pos.below() : pos;
                    if (level.getBlockEntity(base) instanceof DoorBlockEntity door
                            && (door.isOpen() || (!door.isJammed() && door.getKeyName().isEmpty()))) continue;
                } else if (state.getBlock() instanceof IronBarsBlock || state.is(BlockTags.FENCES)
                        || state.is(BlockTags.FENCE_GATES) || state.is(BlockTags.WOODEN_DOORS)
                        || state.is(BlockTags.WOODEN_TRAPDOORS)) {
                    continue;
                }
            }
            for (AABB part : state.getCollisionShape(level, pos, CollisionContext.of(player)).toAabbs()) {
                if (body.intersects(part.move(pos))) return false;
            }
        }
        return true;
    }

    private static Vec3 vec(Direction dir) {
        return new Vec3(dir.getStepX(), dir.getStepY(), dir.getStepZ());
    }

    private static Direction surface(ServerPlayer player, Vec3 pos, int form, Direction preferred, Vec3 looks, float forward) {
        Direction best = null;
        double highest = -1;
        for (Direction side : SURFACES) {
            if (clear(player, pos.add(vec(side).scale(.18)), width(form), height(form), false)) continue;
            double score = (side == preferred ? .62 : 0) + (side == Direction.DOWN ? .35 : 0)
                    + Math.max(0, looks.dot(vec(side)) * Math.signum(forward));
            if (score > highest) {
                best = side;
                highest = score;
            }
        }
        return best;
    }

    public static float width(int form) { return form == 1 ? .35F : form == 4 ? .58F : .50F; }
    public static float height(int form) { return form == 1 ? .38F : form == 4 ? 1.76F : form == 2 ? .74F : .48F; }

    public record Step(Vec3 point, Direction surface, double fall) {}

    public static Step step(ServerPlayer player, int form, boolean phantom, boolean immobile,
                            float side, float forward, float yaw, float pitch, Direction previous, double falling) {
        Vec3 point = player.position();
        Vec3 look = Vec3.directionFromRotation(pitch, yaw);
        Vec3 forwardFlat = Vec3.directionFromRotation(0, yaw);
        Vec3 right = new Vec3(forwardFlat.z, 0, -forwardFlat.x);
        if (phantom) {
            Vec3 delta = look.scale(forward).add(right.scale(side));
            Vec3 next = point.add(delta.lengthSqr() > 1 ? delta.normalize().scale(.49) : delta.scale(.49));
            return new Step(inside(player, next) ? next : point, null, 0);
        }
        Direction support = immobile ? null : surface(player, point, form, previous, look, forward);
        Vec3 heading = look;
        if (support != null) {
            Vec3 normal = vec(support);
            heading = look.subtract(normal.scale(look.dot(normal)));
            if (heading.lengthSqr() < .05) {
                heading = support.getAxis().isVertical() ? forwardFlat
                        : new Vec3(0, previous == Direction.UP ? -1 : 1, 0);
            }
            heading = heading.normalize();
            right = right.subtract(normal.scale(right.dot(normal))).normalize();
        } else {
            heading = forwardFlat;
        }
        Vec3 delta = immobile ? Vec3.ZERO : heading.scale(forward).add(right.scale(side));
        double speed = form == 1 ? .39 : form == 2 ? .32 : .34;
        if (delta.lengthSqr() > 1) delta = delta.normalize();
        delta = delta.scale(speed);
        double fall = support == null ? Math.max(-.55, falling - .075) : 0;
        delta = delta.add(0, fall, 0);
        double width = width(form), height = height(form);
        for (int i = 0; i < 4; i++) {
            Vec3 inc = delta.scale(.25);
            Vec3 x = point.add(inc.x, 0, 0);
            if (clear(player, x, width, height, true)) point = x;
            Vec3 z = point.add(0, 0, inc.z);
            if (clear(player, z, width, height, true)) point = z;
            Vec3 y = point.add(0, inc.y, 0);
            if (clear(player, y, width, height, true)) point = y;
            else if (inc.y < 0) fall = 0;
        }
        if (support != null) {
            Vec3 toward = point.add(vec(support).scale(.065));
            if (clear(player, toward, width, height, true)) point = toward;
        }
        return new Step(point, support, Mth.clamp(fall, -.55, 0));
    }
}
