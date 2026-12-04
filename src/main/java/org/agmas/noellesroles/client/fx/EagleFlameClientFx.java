package org.agmas.noellesroles.client.fx;

import io.wifi.starrailexpress.client.particle.CustomParticleHandlers;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.roles.neutral.eagle.EagleRole;

/** 老鹰喷火的锥形外观：服务端每 tick 只发一个包，形状在客户端本地生成。 */
public final class EagleFlameClientFx {
    private EagleFlameClientFx() {
    }

    public static void register() {
        CustomParticleHandlers.register(EagleRole.FLAME_FX, EagleFlameClientFx::play);
    }

    private static void play(ClientLevel level, Vec3 origin, int durationTicks, float[] params) {
        if (params.length < 3) {
            return;
        }
        Vec3 look = Vec3.directionFromRotation(params[1], params[0]).normalize();
        Vec3 right = look.cross(new Vec3(0.0D, 1.0D, 0.0D));
        if (right.lengthSqr() < 0.0001D) {
            right = new Vec3(1.0D, 0.0D, 0.0D);
        } else {
            right.normalize();
        }
        Vec3 up = right.cross(look).normalize();
        Vec3 muzzle = origin.add(look.scale(0.55D));

        int setting = Minecraft.getInstance().options.particles().get().ordinal();
        int count = setting == 0 ? 20 : setting == 1 ? 12 : 6;
        for (int i = 0; i < count; i++) {
            double t = (i + level.random.nextFloat()) / count;
            double distance = 0.35D + t * params[2];
            double radius = 0.10D + t * 0.90D;
            double angle = level.random.nextDouble() * Math.PI * 2.0D;
            Vec3 p = muzzle.add(look.scale(distance))
                    .add(right.scale(Math.cos(angle) * radius))
                    .add(up.scale(Math.sin(angle) * radius));
            level.addParticle(i % 4 == 0 ? ParticleTypes.SMOKE : ParticleTypes.FLAME,
                    p.x, p.y, p.z, 0.0D, 0.0D, 0.0D);
        }
    }
}
