package org.agmas.noellesroles.game.roles.killer.scatterer;

import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.content.block.DoorPartBlock;
import io.wifi.starrailexpress.content.block_entity.DoorBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.jetbrains.annotations.Nullable;

import java.util.function.Predicate;

/** 双端共享确定性移动、棱角包覆与智能索敌；严禁引入客户端类以保证 Common 安全。 */
public final class ScattererMotion {
    public static final int BUTTON_JUMP = 1;
    public static final int BUTTON_SNEAK = 2;
    public static final double SHADOW_SPEED = 0.35 * 0.85;

    private static final double EPS = 0.00001;
    private static final double CONE_MIN_DOT = 0.913545; // cos(24 deg)
    private static final Direction[] SURFACES = Direction.values();
    private static final double[][] OFFSETS_8 = {
            {1, 0}, {-1, 0}, {0, 1}, {0, -1},
            {0.7071, 0.7071}, {0.7071, -0.7071}, {-0.7071, 0.7071}, {-0.7071, -0.7071}
    };

    public record State(Vec3 pos, Vec3 vel, @Nullable Direction surface, int detachTicks) {
        public static State at(Vec3 pos) {
            return new State(pos, Vec3.ZERO, null, 0);
        }
    }

    private ScattererMotion() {}

    public static boolean inside(Player player, Vec3 point) {
        var level = player.level();
        AABB area = AreasWorldComponent.KEY.get(level).getPlayArea();
        BlockPos pos = BlockPos.containing(point);
        return level.hasChunkAt(pos) && level.getWorldBorder().isWithinBounds(pos)
                && !level.isOutsideBuildHeight(pos) && (area == null || area.contains(point));
    }

    public static boolean standing(Player player, Vec3 point) {
        return inside(player, point) && inside(player, point.add(0, 1.79, 0))
                && !player.level().getBlockCollisions(player,
                        EntityType.PLAYER.getDimensions().makeBoundingBox(point).deflate(EPS)).iterator().hasNext();
    }

    public static AABB reformBox(Vec3 point) {
        return box(point, 1.6, 1.7);
    }

    private static AABB box(Vec3 point, double width, double height) {
        double radius = width * .5;
        return new AABB(point.x - radius, point.y, point.z - radius, point.x + radius, point.y + height, point.z + radius);
    }

    private static boolean clear(Player player, Vec3 point, double width, double height, boolean squeeze) {
        if (!inside(player, point) || !inside(player, point.add(0, height, 0))) return false;
        var level = player.level();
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

    @Nullable
    public static Direction detectSurface(Player player, Vec3 pos, int form, @Nullable Direction preferred,
                                          Vec3 looks, float forward, @Nullable Direction detachedFrom) {
        Direction best = null;
        double highest = -1;
        double width = width(form), height = height(form);
        boolean onFloor = !clear(player, pos.add(0, -.18, 0), width, height, false);
        for (Direction side : SURFACES) {
            if (detachedFrom != null) {
                if (detachedFrom == Direction.DOWN && side == Direction.DOWN) continue;
                if (detachedFrom != Direction.DOWN && side != Direction.DOWN) continue;
            }
            Vec3 probe = pos.add(vec(side).scale(.18));
            if (clear(player, probe, width, height, false)) continue;
            if (onFloor && side.getAxis().isHorizontal() && stepUp(player, pos, probe, width, height) != pos) continue;
            double score = (side == preferred ? .62 : 0) + (side == Direction.DOWN ? .35 : 0)
                    + Math.max(0, looks.dot(vec(side)) * Math.signum(forward));
            if (score > highest) {
                best = side;
                highest = score;
            }
        }
        return best;
    }

    public static float width(int form) {
        return switch (form) {
            case 1 -> 0.40F; // 蠹虫
            case 3 -> 0.40F; // 兔子
            case 5 -> 0.58F; // 借相玩家
            default -> 0.50F; // 体素团 / 猪 / 尸体
        };
    }

    public static float height(int form) {
        return switch (form) {
            case 1 -> 0.30F; // 蠹虫
            case 2 -> 0.74F; // 猪
            case 3 -> 0.50F; // 兔子
            case 5 -> 1.76F; // 借相玩家
            default -> 0.48F; // 体素团 / 尸体
        };
    }

    @Nullable
    public static Vec3 resolveStartPos(Player player) {
        Vec3 base = player.position();
        double w = width(0), h = height(0);
        if (clear(player, base, w, h, true)) return base;
        for (double[] off : OFFSETS_8) {
            Vec3 probe = base.add(off[0] * .25, 0, off[1] * .25);
            if (clear(player, probe, w, h, true) && noSolidWallBetween(player, base.add(0, .24, 0), probe.add(0, .24, 0))) {
                return probe;
            }
        }
        Vec3 up = base.add(0, .25, 0);
        if (clear(player, up, w, h, true)) return up;
        return null;
    }

    public static State step(Player player, int form, boolean phantom, boolean immobile,
                             float side, float forward, int buttons, float yaw, float pitch, State prev) {
        if (prev == null) prev = State.at(player.position());
        Vec3 point = prev.pos();
        Vec3 look = Vec3.directionFromRotation(pitch, yaw);
        Vec3 forwardFlat = Vec3.directionFromRotation(0, yaw);
        Vec3 right = new Vec3(forwardFlat.z, 0, -forwardFlat.x);
        boolean jump = (buttons & BUTTON_JUMP) != 0;
        boolean sneak = (buttons & BUTTON_SNEAK) != 0;
        boolean hasMove = Math.abs(side) > 1e-3F || Math.abs(forward) > 1e-3F;

        if (phantom) {
            double vert = (jump ? .78 : 0) - (sneak ? .78 : 0);
            Vec3 raw = look.scale(forward).add(right.scale(side)).add(0, vert, 0);
            boolean hasAny = hasMove || Math.abs(vert) > 1e-3;
            Vec3 targetVel = raw.lengthSqr() > 1e-6 ? (raw.lengthSqr() > 1 ? raw.normalize() : raw).scale(SHADOW_SPEED) : Vec3.ZERO;
            Vec3 vel = prev.vel().lerp(targetVel, hasAny ? .52 : .42);
            if (vel.lengthSqr() < 1e-5) vel = Vec3.ZERO;
            Vec3 next = point.add(vel);
            if (!inside(player, next)) {
                Vec3 slid = point;
                if (inside(player, slid.add(vel.x, 0, 0))) slid = slid.add(vel.x, 0, 0);
                if (inside(player, slid.add(0, vel.y, 0))) slid = slid.add(0, vel.y, 0);
                if (inside(player, slid.add(0, 0, vel.z))) slid = slid.add(0, 0, vel.z);
                next = slid;
                if (next.distanceToSqr(point) < 1e-8) vel = Vec3.ZERO;
            }
            return new State(next, vel, null, 0);
        }

        int detach = Math.max(0, prev.detachTicks() - 1);
        Direction detachedFrom = detach > 0 ? prev.surface() : null;
        Direction support = immobile ? null : detectSurface(player, point, form, prev.surface(), look, forward, detachedFrom);
        double width = width(form), height = height(form);

        boolean jumped = false;
        Vec3 jumpVel = Vec3.ZERO;
        if (!immobile && jump && support != null) {
            jumped = true;
            if (support == Direction.DOWN) {
                jumpVel = new Vec3(prev.vel().x, .33, prev.vel().z);
                detach = 5;
            } else {
                jumpVel = prev.vel().add(vec(support).scale(-.24)).add(0, .08, 0);
                detach = 7;
            }
            support = null;
        }

        Vec3 heading;
        Vec3 tangentRight;
        if (support != null) {
            Vec3 normal = vec(support);
            heading = look.subtract(normal.scale(look.dot(normal)));
            if (heading.lengthSqr() < .05) {
                heading = support.getAxis().isVertical() ? forwardFlat
                        : new Vec3(0, prev.surface() == Direction.UP ? -1 : 1, 0);
            }
            heading = heading.normalize();
            Vec3 tr = right.subtract(normal.scale(right.dot(normal)));
            tangentRight = tr.lengthSqr() > 1e-4 ? tr.normalize() : normal.cross(heading).normalize();
        } else {
            heading = forwardFlat;
            tangentRight = right;
        }

        Vec3 wish = immobile ? Vec3.ZERO : heading.scale(forward).add(tangentRight.scale(side));
        if (wish.lengthSqr() > 1) wish = wish.normalize();
        double speed = form == 1 ? .40 : form == 2 ? .33 : .36;
        if (support == Direction.DOWN && sneak) speed *= .58;
        Vec3 targetTan = wish.scale(speed);

        Vec3 vel;
        if (jumped) {
            Vec3 hPrev = new Vec3(jumpVel.x, 0, jumpVel.z);
            Vec3 hTarget = new Vec3(targetTan.x, 0, targetTan.z);
            Vec3 h = hPrev.lerp(hTarget, hasMove ? .35 : .10);
            vel = new Vec3(h.x, jumpVel.y, h.z);
        } else if (support != null) {
            Vec3 normal = vec(support);
            Vec3 prevTan = prev.vel().subtract(normal.scale(prev.vel().dot(normal)));
            vel = prevTan.lerp(targetTan, hasMove && !immobile ? .58 : .48);
            if (vel.lengthSqr() < 1e-5) vel = Vec3.ZERO;
        } else {
            Vec3 hPrev = new Vec3(prev.vel().x, 0, prev.vel().z);
            Vec3 h = hPrev.lerp(new Vec3(targetTan.x, 0, targetTan.z), hasMove && !immobile ? .35 : .12);
            double vy = Math.max(-.55, prev.vel().y - .075);
            vel = new Vec3(h.x, vy, h.z);
        }

        Vec3 startPoint = point;
        Direction innerWall = null;
        double blockedHoriz = 0;
        boolean ceilingBlocked = false;

        for (int i = 0; i < 4; i++) {
            Vec3 inc = vel.scale(.25);
            Vec3 x = point.add(inc.x, 0, 0);
            if (clear(player, x, width, height, true)) {
                point = x;
            } else if (support == Direction.DOWN && inc.x != 0) {
                Vec3 raised = stepUp(player, point, x, width, height);
                if (raised != point) {
                    point = raised;
                } else if (!immobile && Math.abs(vel.x) > .03) {
                    innerWall = vel.x > 0 ? Direction.EAST : Direction.WEST;
                    blockedHoriz += Math.abs(inc.x);
                }
            }
            Vec3 z = point.add(0, 0, inc.z);
            if (clear(player, z, width, height, true)) {
                point = z;
            } else if (support == Direction.DOWN && inc.z != 0) {
                Vec3 raised = stepUp(player, point, z, width, height);
                if (raised != point) {
                    point = raised;
                } else if (!immobile && Math.abs(vel.z) > .03) {
                    innerWall = vel.z > 0 ? Direction.SOUTH : Direction.NORTH;
                    blockedHoriz += Math.abs(inc.z);
                }
            }
            Vec3 y = point.add(0, inc.y, 0);
            if (clear(player, y, width, height, true)) {
                point = y;
            } else {
                if (support != null && support.getAxis().isHorizontal() && inc.y > 0 && !immobile) {
                    ceilingBlocked = true;
                }
                vel = new Vec3(vel.x, 0, vel.z);
            }
        }

        // 内转角自动上墙：平走撞墙且非台阶时，把前进速率折算成向上爬墙。
        if (support == Direction.DOWN && innerWall != null && !immobile && detach == 0) {
            boolean pushIntoWall = wish.lengthSqr() > 1e-4
                    && (wish.normalize().dot(vec(innerWall)) > .52 || look.y > .22);
            if (pushIntoWall && !clear(player, point.add(vec(innerWall).scale(.18)), width, height, false)) {
                double climb = Math.min(speed * .75, Math.max(.08, blockedHoriz));
                Vec3 climbed = point.add(0, climb, 0);
                if (clear(player, climbed, width, height, true)) {
                    point = climbed;
                    support = innerWall;
                    vel = new Vec3(0, climb, 0);
                }
            }
        } else if (support != null && support.getAxis().isHorizontal() && ceilingBlocked && wish.y > .2 && !immobile && detach == 0) {
            if (!clear(player, point.add(0, .18, 0), width, height, false)) {
                Vec3 stepIn = forwardFlat.scale(Math.min(speed * .55, .16));
                Vec3 ontoCeiling = point.add(stepIn);
                if (clear(player, ontoCeiling, width, height, true)
                        && !clear(player, ontoCeiling.add(0, .20, 0), width, height, false)) {
                    point = ontoCeiling;
                    support = Direction.UP;
                    vel = stepIn;
                }
            }
        }

        // 外凸棱角自动包覆：越过墙顶或桌沿失去原支撑接触时，折向相邻侧面贴附。
        Vec3 moved = point.subtract(startPoint);
        if (!immobile && detach == 0 && support != null && prev.surface() == support
                && clear(player, point.add(vec(support).scale(.20)), width, height, false)
                && moved.lengthSqr() > 1e-5) {
            Direction wrapDir = dominantDirection(moved.scale(-1), support);
            if (wrapDir != null) {
                Vec3 edgeProbe = point.add(vec(support).scale(.26)).add(vec(wrapDir).scale(.26));
                if (!clear(player, edgeProbe, width, height, false)) {
                    Vec3 snap = point;
                    for (int s = 0; s < 4; s++) {
                        Vec3 probe = snap.add(vec(support).scale(.055));
                        if (clear(player, probe, width, height, true)) snap = probe;
                        else break;
                    }
                    for (int s = 0; s < 3; s++) {
                        Vec3 probe = snap.add(vec(wrapDir).scale(.035));
                        if (clear(player, probe, width, height, true)) snap = probe;
                        else break;
                    }
                    if (!clear(player, snap.add(vec(wrapDir).scale(.22)), width, height, false)) {
                        point = snap;
                        support = wrapDir;
                        Vec3 newNormal = vec(wrapDir);
                        vel = vel.subtract(newNormal.scale(vel.dot(newNormal)));
                    }
                }
            }
        }

        if (support != null && !jumped && detach == 0) {
            Vec3 toward = point.add(vec(support).scale(.065));
            if (clear(player, toward, width, height, true)) point = toward;
        }
        return new State(point, vel, support, detach);
    }

    @Nullable
    private static Direction dominantDirection(Vec3 v, Direction exclude) {
        Direction best = null;
        double max = 1e-4;
        for (Direction d : SURFACES) {
            if (d.getAxis() == exclude.getAxis()) continue;
            double proj = v.dot(vec(d));
            if (proj > max) {
                max = proj;
                best = d;
            }
        }
        return best;
    }

    /** 仅在地面水平移动受阻时尝试半格台阶；沿途仍走原有碰撞和门锁检查。 */
    private static Vec3 stepUp(Player player, Vec3 from, Vec3 blocked, double width, double height) {
        Vec3 raised = blocked.add(0, .51, 0);
        for (int i = 1; i <= 4; i++) {
            if (!clear(player, from.add(0, i * .51 / 4, 0), width, height, true)) return from;
        }
        if (!clear(player, raised, width, height, true)
                || clear(player, raised.add(0, -.10, 0), width, height, true)) return from;
        return raised;
    }

    public static boolean canFit(Player player, int form) {
        return clear(player, player.position(), width(form), height(form), true);
    }

    @Nullable
    public static Vec3 resolveStandingPos(Player player) {
        Vec3 base = player.position();
        if (standing(player, base)) return base;
        for (double[] off : OFFSETS_8) {
            Vec3 probe = base.add(off[0] * .28, 0, off[1] * .28);
            if (standing(player, probe) && noSolidWallBetween(player, base.add(0, .24, 0), probe.add(0, .24, 0))) {
                return probe;
            }
        }
        return null;
    }

    @Nullable
    public static Vec3 findLanding(Player player, float yaw, float pitch, double range) {
        Vec3 eye = player.getEyePosition();
        Vec3 look = Vec3.directionFromRotation(pitch, yaw);
        var hit = player.level().clip(new ClipContext(eye, eye.add(look.scale(range)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        if (hit.getType() != HitResult.Type.BLOCK) return null;
        Direction face = hit.getDirection();
        if (face == Direction.DOWN) return null;

        Vec3 candidate;
        if (face == Direction.UP) {
            candidate = hit.getLocation().add(0, .035, 0);
        } else {
            Vec3 wallOut = hit.getLocation().add(vec(face).scale(.34));
            var downHit = player.level().clip(new ClipContext(wallOut.add(0, .15, 0), wallOut.add(0, -2.2, 0),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
            if (downHit.getType() != HitResult.Type.BLOCK || downHit.getDirection() != Direction.UP) return null;
            candidate = downHit.getLocation().add(0, .035, 0);
        }

        if (standing(player, candidate) && noSolidWallBetween(player, eye, candidate.add(0, .12, 0))) {
            return candidate;
        }
        for (double[] off : OFFSETS_8) {
            Vec3 adjusted = candidate.add(off[0] * .32, 0, off[1] * .32);
            if (standing(player, adjusted) && noSolidWallBetween(player, eye, adjusted.add(0, .12, 0))) {
                return adjusted;
            }
        }
        return null;
    }

    private static boolean noSolidWallBetween(Player player, Vec3 start, Vec3 end) {
        return player.level().clip(new ClipContext(start, end,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getType() == HitResult.Type.MISS;
    }

    @Nullable
    public static <T extends Player> T findPossessTarget(Player seeker, Vec3 look, double maxDist, Predicate<Player> filter) {
        Vec3 eye = seeker.getEyePosition();
        Vec3 dir = look.normalize();
        Vec3 rayEnd = eye.add(dir.scale(maxDist));
        double maxDistSqr = maxDist * maxDist;

        T best = null;
        double bestScore = Double.POSITIVE_INFINITY;
        for (Player other : seeker.level().players()) {
            if (!filter.test(other)) continue;
            Vec3 bodyCenter = other.getBoundingBox().getCenter();
            Vec3 otherEye = other.getEyePosition();
            if (eye.distanceToSqr(bodyCenter) > maxDistSqr && eye.distanceToSqr(otherEye) > maxDistSqr) continue;
            if (!noSolidWallBetween(seeker, eye, otherEye) && !noSolidWallBetween(seeker, eye, bodyCenter)) continue;

            AABB inflated = other.getBoundingBox().inflate(.35);
            boolean rayHit = inflated.clip(eye, rayEnd).isPresent();
            Vec3 toBody = bodyCenter.subtract(eye);
            Vec3 toEye = otherEye.subtract(eye);
            double dot = Math.max(
                    toBody.lengthSqr() > 1e-6 ? dir.dot(toBody.normalize()) : 1.0,
                    toEye.lengthSqr() > 1e-6 ? dir.dot(toEye.normalize()) : 1.0
            );
            if (!rayHit && dot < CONE_MIN_DOT) continue;

            double dist = Math.sqrt(Math.min(eye.distanceToSqr(bodyCenter), eye.distanceToSqr(otherEye)));
            double anglePenalty = (1.0 - Mth.clamp(dot, -1.0, 1.0)) * 12.0;
            double score = dist + (rayHit ? 0.0 : anglePenalty + 0.5);
            if (score < bestScore) {
                bestScore = score;
                @SuppressWarnings("unchecked")
                T casted = (T) other;
                best = casted;
            }
        }
        return best;
    }
}
