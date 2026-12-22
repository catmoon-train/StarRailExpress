package org.agmas.noellesroles.vehicle.track.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.vehicle.VehicleEntity;
import org.agmas.noellesroles.vehicle.VehicleModel;

import java.util.ArrayDeque;
import java.util.IdentityHashMap;
import java.util.Map;

/** 只在客户端按刻采样后轴，帧渲染不生成新胎印。 */
@Environment(EnvType.CLIENT)
public final class TyreMarks {
    private static final int MAX_MARKS = 2048, MAX_CARS = 32, LIFE = 160;
    private static final double EPS = .00001;
    private static final ArrayDeque<Mark> MARKS = new ArrayDeque<>();
    private static final Map<VehicleEntity, Axle> PREVIOUS = new IdentityHashMap<>();
    private static ClientLevel world;
    private static int tick;

    private TyreMarks() {}

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(TyreMarks::tick);
        WorldRenderEvents.AFTER_ENTITIES.register(TyreMarks::render);
    }

    private record Axle(VehicleModel model, Vec3 left, Vec3 right, int time) {}

    private static void tick(Minecraft mc) {
        if (world != mc.level) {
            MARKS.clear();
            PREVIOUS.clear();
            world = mc.level;
            tick = 0;
        }
        if (world == null || mc.player == null || mc.isPaused()) return;
        tick++;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        MARKS.removeIf(mark -> tick - mark.born >= LIFE || !mark.supported(cursor));
        Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
        int cars = 0;
        for (VehicleEntity car : world.getEntitiesOfClass(VehicleEntity.class, AABB.ofSize(eye, 128, 128, 128))) {
            if (!car.isAlive() || car.fuse() > 0 || car.model().wheels() == 0 || !car.grounded()
                    || car.mech() != null && !car.mechVehicle()
                    || Math.abs(car.speed()) < .08f || car.distanceToSqr(eye) > 64 * 64) continue;
            if (cars++ == MAX_CARS) break;
            VehicleModel model = car.model();
            int rear = model.wheels() - 2;
            Vec3 left = car.world(model.wheel(rear)).subtract(0, model.wheelRadius(), 0);
            Vec3 right = car.world(model.wheel(rear + 1)).subtract(0, model.wheelRadius(), 0);
            Axle last = PREVIOUS.put(car, new Axle(model, left, right, tick));
            if (last == null || last.model != model || last.time != tick - 1) continue;
            if (!model.bike()) trace(car, last.left, left, cursor);
            trace(car, last.right, right, cursor);
        }
        PREVIOUS.values().removeIf(axle -> axle.time != tick);
    }

    private static void trace(VehicleEntity car, Vec3 from, Vec3 to, BlockPos.MutableBlockPos cursor) {
        float speed = Math.abs(car.speed());
        Vec3 delta = to.subtract(from);
        double distance = delta.horizontalDistance();
        if (distance < .015 || distance > Math.min(6, 1.65 * speed + .65) || Math.abs(delta.y) > 1.05) return;
        // 同步纠偏可能穿过障碍物。先在较高一端的轮心高度检测，正常上下台阶不断线。
        double axleY = Math.max(from.y, to.y) + car.model().wheelRadius();
        if (world.clip(new ClipContext(new Vec3(from.x, axleY, from.z), new Vec3(to.x, axleY, to.z),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, car)).getType() != HitResult.Type.MISS) return;

        boolean skid = car.skidding() || speed >= .42f && car.active(VehicleEntity.BRAKING);
        double width = Mth.clamp(car.model().wheelRadius() * .32, .085, .155);
        double wx = -delta.z * width / distance, wz = delta.x * width / distance;
        int steps = Mth.ceil(distance / .23);
        double dx = delta.x / (2 * steps), dz = delta.z / (2 * steps);
        for (int i = 0; i < steps; i++) {
            Vec3 point = from.lerp(to, (i + .5) / steps);
            BlockHitResult hit = world.clip(new ClipContext(point.add(0, .18, 0), point.add(0, -.18, 0),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, car));
            if (hit.getType() != HitResult.Type.BLOCK || hit.isInside() || hit.getDirection() != Direction.UP) continue;
            BlockState state = world.getBlockState(hit.getBlockPos());
            // 薄雪的可见表面比碰撞面高一层，单层雪没有碰撞。
            BlockState cover = world.getBlockState(hit.getBlockPos().above());
            if (cover.is(Blocks.SNOW)) state = cover;
            boolean snow = state.is(Blocks.SNOW) || state.is(Blocks.SNOW_BLOCK);
            boolean soft = snow || state.is(BlockTags.SAND) || state.is(BlockTags.DIRT) || state.is(Blocks.GRAVEL)
                    || state.is(Blocks.DIRT_PATH) || state.is(Blocks.FARMLAND) || state.is(Blocks.SOUL_SAND);
            if (!skid && !soft) continue;
            double top = hit.getLocation().y + (state.is(Blocks.SNOW) ? .125 : 0);
            int rgb = snow ? 0x45536a : soft ? 0x301e10 : 0x080a10;
            int alpha = (skid ? 132 : 72) + (int) Math.min(60, 36 * speed + 26 * Math.abs(car.steering()));
            Mark mark = new Mark(point.x, top, point.z, dx, dz, wx, wz, tick, rgb, alpha);
            if (!mark.supported(cursor)) continue;
            if (MARKS.size() == MAX_MARKS) MARKS.removeFirst();
            MARKS.addLast(mark);
        }
    }

    private static void render(WorldRenderContext context) {
        if (MARKS.isEmpty() || context.world() != world) return;
        var poses = context.matrixStack();
        var buffers = context.consumers();
        if (poses == null || buffers == null) return;
        Vec3 eye = context.camera().getPosition();
        float partial = context.tickCounter().getGameTimeDeltaPartialTick(true);
        VertexConsumer out = buffers.getBuffer(RenderType.debugQuads());
        for (Mark mark : MARKS) {
            double distance = eye.distanceToSqr(mark.x, mark.y, mark.z);
            if (distance > 64 * 64) continue;
            float fade = Math.min(1f, (LIFE - (tick - mark.born) - partial) / 100f);
            fade *= (float) Math.min(1, (64 * 64 - distance) / (64 * 64 - 48 * 48));
            int alpha = (int) (mark.alpha * fade);
            if (alpha == 0) continue;
            int color = alpha << 24 | mark.rgb;
            // 胎面中脊连续，两侧斜纹断开。先减相机坐标再转浮点，远离原点也不抖动。
            mark.band(poses.last(), out, eye, -.42, .42, 1, color);
            mark.band(poses.last(), out, eye, -1, -.54, .74, color);
            mark.band(poses.last(), out, eye, .54, 1, .74, color);
        }
    }

    private record Mark(double x, double y, double z, double dx, double dz, double wx, double wz,
                        int born, int rgb, int alpha) {
        /** 每小段只落在同一水平顶面，跨格检查整个胎宽；方块拆除或区块卸载后不留悬空印。 */
        boolean supported(BlockPos.MutableBlockPos pos) {
            double rx = Math.abs(dx) + Math.abs(wx), rz = Math.abs(dz) + Math.abs(wz);
            int base = Mth.floor(y - EPS);
            double height = y - base;
            for (int bx = Mth.floor(x - rx + EPS); bx <= Mth.floor(x + rx - EPS); bx++) {
                for (int bz = Mth.floor(z - rz + EPS); bz <= Mth.floor(z + rz - EPS); bz++) {
                    pos.set(bx, base, bz);
                    if (!world.hasChunkAt(pos)) return false;
                    BlockState state = world.getBlockState(pos);
                    if (state.getRenderShape() == RenderShape.INVISIBLE || !state.getFluidState().isEmpty()) return false;
                    if (state.isCollisionShapeFullBlock(world, pos)) {
                        if (Math.abs(height - 1) > EPS) return false;
                    } else {
                        // 楼梯上下两级不能共用全形状的最高点。
                        var shape = state.is(Blocks.SNOW) ? state.getShape(world, pos) : state.getCollisionShape(world, pos);
                        boolean floor = false;
                        double x0 = Math.max(0, x - rx - bx), x1 = Math.min(1, x + rx - bx);
                        double z0 = Math.max(0, z - rz - bz), z1 = Math.min(1, z + rz - bz);
                        for (AABB box : shape.toAabbs()) {
                            if (box.minX >= x1 || box.maxX <= x0 || box.minZ >= z1 || box.maxZ <= z0) continue;
                            if (box.maxY > height + EPS) return false;
                            if (box.maxY >= height - EPS && box.minX <= x0 && box.maxX >= x1
                                    && box.minZ <= z0 && box.maxZ >= z1) floor = true;
                        }
                        if (!floor) return false;
                    }
                    pos.set(bx, base + 1, bz);
                    BlockState above = world.getBlockState(pos);
                    if (!above.getFluidState().isEmpty() || !above.getCollisionShape(world, pos).isEmpty()) return false;
                }
            }
            return true;
        }

        void band(PoseStack.Pose pose, VertexConsumer out, Vec3 eye, double a, double b, double length, int color) {
            double shift = length == 1 ? 0 : a < 0 ? -.21 : .21;
            vertex(pose, out, eye, -length - shift, a, color);
            vertex(pose, out, eye, -length + shift, b, color);
            vertex(pose, out, eye, length + shift, b, color);
            vertex(pose, out, eye, length - shift, a, color);
        }

        void vertex(PoseStack.Pose pose, VertexConsumer out, Vec3 eye, double u, double v, int color) {
            out.addVertex(pose, (float) (x - eye.x + dx * u + wx * v), (float) (y - eye.y + .004),
                    (float) (z - eye.z + dz * u + wz * v)).setColor(color);
        }
    }
}
