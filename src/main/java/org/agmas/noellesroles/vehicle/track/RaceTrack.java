package org.agmas.noellesroles.vehicle.track;

import dev.doctor4t.ratatouille.util.registrar.BlockRegistrar;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.init.ModSceneBlocks;
import org.agmas.noellesroles.vehicle.VehicleEntity;
import org.agmas.noellesroles.vehicle.VehicleModel;
import org.agmas.noellesroles.vehicle.track.RacePad.Effect;

import java.util.Map;
import java.util.WeakHashMap;

/** 服务端在车辆物理前结算上一步的轮迹，不依赖原版实体移动回调。 */
public final class RaceTrack {
    private static final Effect[] PRIORITY = {Effect.JUMP, Effect.OIL, Effect.BRAKE, Effect.BOOST};
    private static final Map<VehicleEntity, Pass> PASSES = new WeakHashMap<>();
    private static final Block RUBBER = new Block(rubber());
    private static final Block RUBBER_FENCE = new FenceBlock(rubber());

    private RaceTrack() {}

    private static BlockBehaviour.Properties rubber() {
        return BlockBehaviour.Properties.of().mapColor(net.minecraft.world.level.material.MapColor.COLOR_BLACK)
                .sound(SoundType.WOOL).strength(-1, 3600000.8f).noLootTable().pushReaction(PushReaction.BLOCK);
    }

    public static boolean isRubber(BlockState state) {
        return state.is(RUBBER) || state.is(RUBBER_FENCE);
    }

    public static void register() {
        BlockRegistrar blocks = new BlockRegistrar(Noellesroles.MOD_ID);
        for (Effect effect : Effect.values()) {
            var properties = BlockBehaviour.Properties.of().mapColor(effect.color).sound(SoundType.METAL)
                    .strength(-1, 3600000.8f).noLootTable().pushReaction(PushReaction.BLOCK);
            blocks.createWithItem(effect.getSerializedName(), new RacePad(effect, properties), ModSceneBlocks.SCENE_CREATIVE_GROUP);
        }
        blocks.createWithItem("rubber_block", RUBBER, ModSceneBlocks.SCENE_CREATIVE_GROUP);
        blocks.createWithItem("rubber_fence", RUBBER_FENCE, ModSceneBlocks.SCENE_CREATIVE_GROUP);
        blocks.registerEntries();
    }

    public static void touch(VehicleEntity car) {
        if (!(car.level() instanceof ServerLevel level) || !car.isAlive() || car.fuse() > 0
                || car.model().wheels() == 0 || !car.onGround() || Math.abs(car.speed()) < .08f) return;
        Pass pass = PASSES.get(car);
        if (pass == null || pass.model != car.model() || pass.dimension != level.dimension()) {
            pass = new Pass(car.model(), level.dimension());
            PASSES.put(car, pass);
        }
        pass.update(level, car);
    }

    // 值不持有实体或世界，卸载后不阻止弱键回收。
    private static final class Pass {
        private final VehicleModel model;
        private final ResourceKey<Level> dimension;
        private final Vec3[] wheels;
        private final long[] ready = new long[PRIORITY.length];
        private final double[] release = new double[PRIORITY.length];
        private final double clearance;
        private Vec3 position;
        private long tick = Long.MIN_VALUE;
        private double distance;

        Pass(VehicleModel model, ResourceKey<Level> dimension) {
            this.model = model;
            this.dimension = dimension;
            wheels = new Vec3[model.wheels()];
            clearance = model.wheel(0).z - model.wheel(wheels.length - 1).z + .75;
        }

        void update(ServerLevel level, VehicleEntity car) {
            long now = level.getGameTime();
            if (now == tick) return;
            Vec3 delta = position == null ? Vec3.ZERO : car.position().subtract(position);
            double length = delta.horizontalDistance();
            float speed = car.speed();
            // 停驶、腾空、传送或漏刻后只检测当前落点，不从旧位置扫过整段道路。
            boolean continuous = now == tick + 1 && Math.abs(delta.y) <= 1.05
                    && length <= Math.min(8, 1 + Math.abs(speed) * 1.5);
            Vec3 travel = continuous && length > .001 ? new Vec3(delta.x / length, 0, delta.z / length)
                    : Vec3.directionFromRotation(0, car.getYRot());
            tick = now;
            position = car.position();
            // 本段中途也可能压着机关，不能把本段全长当成已驶离的距离。
            double entryDistance = continuous ? distance : distance + length;
            distance += length;
            int contacts = 0;
            for (int i = 0; i < wheels.length; i++) {
                Vec3 foot = car.world(model.wheel(i)).subtract(0, model.wheelRadius(), 0);
                contacts |= sweep(level, continuous ? wheels[i] : foot, foot, speed, travel);
                wheels[i] = foot;
            }
            // 同类连续铺设视为一个机关。驶离一整个轴距才解锁，避免低速时后轮又触发一次。
            Effect chosen = null;
            for (Effect effect : PRIORITY) {
                int i = effect.ordinal();
                if ((contacts & (1 << i)) == 0) continue;
                if (chosen == null && now >= ready[i] && entryDistance >= release[i]) chosen = effect;
                release[i] = distance + clearance;
            }
            if (chosen != null) {
                ready[chosen.ordinal()] = now + chosen.cooldown;
                chosen.apply.accept(car);
            }
        }
    }

    /** 沿 X/Z 格线切段，斜穿格角也不会因定距采样漏掉单格机关。 */
    private static int sweep(ServerLevel level, Vec3 from, Vec3 to, float speed, Vec3 travel) {
        int x = Mth.floor(from.x), z = Mth.floor(from.z);
        int endX = Mth.floor(to.x), endZ = Mth.floor(to.z);
        int mask = contact(level, endX, endZ, to.y, speed, travel);
        double enter = 0;
        while (x != endX || z != endZ) {
            double tx = x == endX ? Double.POSITIVE_INFINITY : ((x < endX ? x + 1 : x) - from.x) / (to.x - from.x);
            double tz = z == endZ ? Double.POSITIVE_INFINITY : ((z < endZ ? z + 1 : z) - from.z) / (to.z - from.z);
            double exit = Math.min(tx, tz);
            if (exit > enter) {
                double y = Mth.lerp((enter + exit) * .5, from.y, to.y);
                mask |= contact(level, x, z, y, speed, travel);
            }
            if (tx <= tz) x += Integer.compare(endX, x);
            if (tz <= tx) z += Integer.compare(endZ, z);
            enter = exit;
        }
        return mask;
    }

    private static int contact(ServerLevel level, int x, int z, double footY, float speed, Vec3 travel) {
        int top = Mth.floor(footY + .5);
        if (Math.abs(top - footY) > .045) return 0;
        BlockPos pos = new BlockPos(x, top - 1, z);
        if (!level.hasChunkAt(pos)) return 0;
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof RacePad pad)) return 0;
        BlockPos above = pos.above();
        if (!level.getBlockState(above).getCollisionShape(level, above).isEmpty()) return 0;
        return pad.contact(state, speed, travel);
    }
}
