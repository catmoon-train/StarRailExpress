package io.wifi.starrailexpress.client.cinematic;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * 室内与通风管道向光悬浮微尘（纯客户端装饰微粒，极低每 tick 开销）：
 * 受光区呈暖金丁达尔浮尘，幽暗区呈冷灰浮尘；管道内高速移动时带头顶震落尘屑。
 */
@Environment(EnvType.CLIENT)
public final class IndoorDustMotesClient {
    private static final DustParticleOptions WARM_MOTE =
            new DustParticleOptions(new Vector3f(0.88f, 0.82f, 0.66f), 0.36f);
    private static final DustParticleOptions COOL_MOTE =
            new DustParticleOptions(new Vector3f(0.42f, 0.45f, 0.50f), 0.30f);

    private static int probeCooldown = 0;
    private static boolean indoors = false;
    private static int roofDist = 12;

    private IndoorDustMotesClient() {
    }

    public static void clear() {
        probeCooldown = 0;
        indoors = false;
        roofDist = 12;
    }

    public static void tick(Minecraft mc) {
        ClientLevel level = mc.level;
        LocalPlayer player = mc.player;
        if (level == null || player == null || mc.isPaused() || !CinematicFeelClient.isEnabled()
                || CinematicFeelClient.isSuppressedByDirector()) {
            return;
        }

        if (--probeCooldown <= 0) {
            probeCooldown = 10;
            probeRoof(level, player);
        }
        if (!indoors) {
            return;
        }

        Vec3 eye = player.getEyePosition(1.0f);
        Vec3 forward = player.getLookAngle();
        double baseAngle = Math.atan2(forward.z, forward.x);

        // 1. 室内空间向光浮尘（每 tick 1 颗，偏向视线前方扇区）
        double angle = baseAngle + (level.random.nextDouble() - 0.5) * 2.1;
        double dist = 0.8 + level.random.nextDouble() * 3.7;
        double sx = eye.x + Math.cos(angle) * dist;
        double sy = eye.y - 0.8 + level.random.nextDouble() * 2.2;
        double sz = eye.z + Math.sin(angle) * dist;
        BlockPos samplePos = BlockPos.containing(sx, sy, sz);
        if (level.hasChunkAt(samplePos) && level.getBlockState(samplePos).getCollisionShape(level, samplePos).isEmpty()) {
            int blockLight = level.getBrightness(LightLayer.BLOCK, samplePos);
            DustParticleOptions mote = blockLight >= 7 ? WARM_MOTE : COOL_MOTE;
            double vx = (level.random.nextDouble() - 0.5) * 0.004;
            double vy = (level.random.nextDouble() - 0.35) * 0.004;
            double vz = (level.random.nextDouble() - 0.5) * 0.004;
            level.addParticle(mote, sx, sy, sz, vx, vy, vz);
        }

        // 2. 通风管道内移动震落尘屑
        if (roofDist <= 2 && player.getDeltaMovement().horizontalDistanceSqr() > 0.004
                && level.random.nextFloat() < 0.35f) {
            double dx = (level.random.nextDouble() - 0.5) * 0.9;
            double dz = (level.random.nextDouble() - 0.5) * 0.9;
            level.addParticle(COOL_MOTE, player.getX() + dx, eye.y + 0.55, player.getZ() + dz, 0.0, -0.015, 0.0);
        }
    }

    private static void probeRoof(ClientLevel level, LocalPlayer player) {
        BlockPos eye = BlockPos.containing(player.getEyePosition(1.0f));
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int dy = 1; dy <= 12; dy++) {
            cursor.set(eye.getX(), eye.getY() + dy, eye.getZ());
            if (!level.hasChunkAt(cursor)) {
                indoors = false;
                roofDist = 12;
                return;
            }
            if (!level.getBlockState(cursor).getCollisionShape(level, cursor).isEmpty()) {
                indoors = true;
                roofDist = dy;
                return;
            }
        }
        indoors = false;
        roofDist = 12;
    }
}
