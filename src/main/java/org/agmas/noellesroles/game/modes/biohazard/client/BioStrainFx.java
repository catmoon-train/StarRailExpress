package org.agmas.noellesroles.game.modes.biohazard.client;

import io.wifi.starrailexpress.client.particle.CustomParticleHandlers;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.modes.biohazard.BioStrain;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.Deque;

/** 一次施放只接收一次坐标和方向，不跟随玩家，也不持续暴露位置。 */
@Environment(EnvType.CLIENT)
final class BioStrainFx {
    private static final Deque<Cast> casts = new ArrayDeque<>();
    private static final int MAX_CASTS = 16;

    private BioStrainFx() {}

    static void register() {
        CustomParticleHandlers.register(Noellesroles.id("bio_strain_cast"), (level, origin, ticks, params) -> {
            if (params.length != 4) return;
            BioStrain strain = BioStrain.byId((int) params[0]);
            if (strain == null) return;
            int rgb = strain.color;
            var tint = new Vector3f((rgb >> 16 & 255) / 255F, (rgb >> 8 & 255) / 255F, (rgb & 255) / 255F);
            if (casts.size() >= MAX_CASTS) casts.removeFirst();
            casts.addLast(new Cast(level, level.getGameTime(), Math.clamp(ticks, 1, 12), strain, origin,
                    new Vec3(params[1], params[2], params[3]), new DustParticleOptions(tint, 1.1F)));
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> casts.removeIf(cast -> {
            if (client.level != cast.level || !BiohazardClientState.isActive()) return true;
            if (client.isPaused()) return false;
            long age = client.level.getGameTime() - cast.start;
            if (age < 0 || age >= cast.duration) return true;
            cast.draw((age + 1.0) / cast.duration);
            return false;
        }));
    }

    private record Cast(ClientLevel level, long start, int duration, BioStrain strain, Vec3 origin,
                        Vec3 direction, DustParticleOptions dust) {
        private void dot(ParticleOptions particle, double x, double y, double z) {
            level.addParticle(particle, origin.x + x, origin.y + y, origin.z + z, 0, 0, 0);
        }

        private void local(double ahead, double side, double y) {
            dot(dust, direction.x * ahead - direction.z * side, y, direction.z * ahead + direction.x * side);
        }

        private void draw(double t) {
            // 每个形态只绘制短暂的施法轨迹；按形态控制每刻的粒子预算。
            int count = switch (strain) {
                case WARDEN -> 12;
                case SEER, BASTION, HUSK -> 6;
                case MATRON, RAVAGER, SHADE -> 3;
                default -> 2;
            };
            for (int i = 0; i < count; i++) {
                double a = Math.PI * 2 * i / count;
                double x = Math.cos(a), z = Math.sin(a);
                switch (strain) {
                    case BASTION -> dot(dust, x * 0.78, 0.12 + t * 1.7, z * 0.78);
                    case MATRON -> {
                        double petal = a + 4 * t;
                        double radius = 0.35 + Math.sin(t * Math.PI) * 1.35;
                        dot(t > 0.8 ? ParticleTypes.HAPPY_VILLAGER : dust,
                                Math.cos(petal) * radius, t * 1.65, Math.sin(petal) * radius);
                    }
                    case TEMPEST -> {
                        double spin = a + 11 * t;
                        dot(dust, Math.cos(spin) * (1.3 - t), t * 2, Math.sin(spin) * (1.3 - t));
                    }
                    case SEER -> {
                        double angle = (i / 5.0 - 0.5) * Math.PI * 2 / 3;
                        double r = 7 - 6.5 * t;
                        local(r * Math.cos(angle), r * Math.sin(angle), 0.35 + t * 0.7);
                    }
                    case WARDEN -> dot(dust, x * t * 5, 0.12, z * t * 5);
                    case RAVAGER -> local(0.85, (i - 1) * 0.27 + t - 0.5, 1.65 - 1.25 * t);
                    case SKITTER -> local(t * 3, (i == 0 ? -1 : 1) * (0.45 - 0.35 * t), 0.16 + t * 0.18);
                    case SHADE -> dot(t < 0.35 ? dust : ParticleTypes.SMOKE, x * (1 - t), t * 1.2, z * (1 - t));
                    case LEECH -> {
                        double wave = Math.sin(9 * t + a) * 0.13;
                        dot(dust, direction.x * (1 - t), 1 + direction.y * (1 - t) + wave, direction.z * (1 - t));
                    }
                    case HUSK -> dot(t < 0.5 ? dust : ParticleTypes.CRIT, x * (0.4 + t),
                            1.5 * (1 - t * t), z * (0.4 + t));
                }
            }
        }
    }
}
