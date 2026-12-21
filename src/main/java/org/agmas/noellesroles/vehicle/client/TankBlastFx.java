package org.agmas.noellesroles.vehicle.client;

import io.wifi.starrailexpress.client.particle.CustomParticleHandlers;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.agmas.noellesroles.vehicle.TankShell;

/** 服务端只广播爆心。尘浪沿地表扩散，碎屑取当地材质，不改变方块。 */
final class TankBlastFx {
    static void register() {
        CustomParticleHandlers.register(TankShell.BLAST_FX, (level, origin, ticks, params) -> explode(level, origin));
    }

    private static void explode(ClientLevel level, Vec3 at) {
        Minecraft mc = Minecraft.getInstance();
        var random = level.random;
        double distance = mc.gameRenderer.getMainCamera().getPosition().distanceToSqr(at);
        int rays = switch (mc.options.particles().get()) {
            case MINIMAL -> 0;
            case DECREASED -> 10;
            default -> distance > 32 * 32 ? 10 : 24;
        };
        level.addParticle(ParticleTypes.EXPLOSION, at.x, at.y + .25, at.z, 0, 0, 0);
        if (rays == 0) return;
        level.addParticle(ParticleTypes.FLASH, at.x, at.y + .3, at.z, 0, 0, 0);
        float phase = random.nextFloat() * Mth.TWO_PI;
        for (int i = 0; i < rays; i++) {
            float angle = phase + Mth.TWO_PI * (i + random.nextFloat() * .5f) / rays;
            double x = Mth.cos(angle), z = Mth.sin(angle);
            double speed = .15 + random.nextDouble() * .41;
            level.addParticle(ParticleTypes.FLAME, at.x + x * .25, at.y + .24, at.z + z * .25,
                    x * speed, .08 + random.nextDouble() * .36, z * speed);
            if (i % 2 == 0) {
                level.addParticle(ParticleTypes.LARGE_SMOKE, at.x + x * .5, at.y + .3, at.z + z * .5,
                        x * .07, .12 + random.nextDouble() * .19, z * .07);
            }
            // 只从附近真实的地表扬尘，空爆不凭空生成泥土。短射线也能适配台阶和斜坡。
            double radius = .35 + random.nextDouble() * 1.35;
            Vec3 start = at.add(x * radius, .6, z * radius);
            var ground = level.clip(new ClipContext(start, start.add(0, -3.1, 0), ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.ANY, CollisionContext.empty()));
            if (ground.getType() == HitResult.Type.MISS || ground.isInside()) continue;
            var pos = ground.getBlockPos();
            var state = level.getBlockState(pos);
            Vec3 p = ground.getLocation().add(0, .08, 0);
            if (state.getFluidState().is(FluidTags.WATER)) {
                level.addParticle(ParticleTypes.SPLASH, p.x, p.y, p.z, x * speed, .4, z * speed);
                continue;
            }
            if (state.getRenderShape() == RenderShape.INVISIBLE) continue;
            var chip = new BlockParticleOption(ParticleTypes.BLOCK, state);
            for (int n = 0; n < 2; n++) {
                var fragment = mc.particleEngine.createParticle(chip, p.x, p.y, p.z, 0, 0, 0);
                if (fragment != null) fragment.setParticleSpeed(x * speed * .55, .19 + random.nextDouble() * .5, z * speed * .55);
            }
            var dust = mc.particleEngine.createParticle(ParticleTypes.CLOUD, p.x, p.y, p.z, 0, 0, 0);
            if (dust != null) {
                int rgb = state.getMapColor(level, pos).col;
                dust.setColor(.38f + (rgb >> 16 & 255) / 650f, .31f + (rgb >> 8 & 255) / 650f, .24f + (rgb & 255) / 650f);
                dust.setParticleSpeed(x * .28, .035 + random.nextDouble() * .07, z * .28);
                dust.scale(1.15f + random.nextFloat() * .75f);
                dust.setLifetime(13 + random.nextInt(12));
            }
        }
    }
}
