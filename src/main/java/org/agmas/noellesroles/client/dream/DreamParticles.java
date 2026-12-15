package org.agmas.noellesroles.client.dream;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleOptions;

/** 只在创建梦境粒子的同步调用期间放行，不能按粒子类型判断来源。 */
@Environment(EnvType.CLIENT)
public final class DreamParticles {
    private static int depth;
    private DreamParticles() {}

    public static boolean creating() { return depth > 0; }

    static void add(ClientLevel level, ParticleOptions type, double x, double y, double z,
                    double vx, double vy, double vz) {
        depth++;
        try {
            level.addParticle(type, true, x, y, z, vx, vy, vz);
        } finally {
            depth--;
        }
    }
}
