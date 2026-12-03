/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package org.agmas.noellesroles.client.fx;

import io.wifi.starrailexpress.client.particle.CustomParticleHandlers;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.laser.LaserStrikeFx;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * 激光轰击的客户端表现：预警光圈 + 从天而降的红色激光柱 + 落点冲击。
 *
 * <p>服务端只发 <strong>一个</strong>自定义形状包（id + 原点 + 时长 + 半径），这里在本地按 tick 反复摆点，
 * 不产生任何额外网络流量；所有粒子都走 {@code addAlwaysVisibleParticle}，隔着墙体也能看见激光（穿透感）。
 *
 * <p>性能：预警光圈每 5 tick 重画一次（约 60 颗），激光柱每 2 tick 重画一次并只持续 1.2 秒左右，
 * 单次事件的总粒子量在 ~2k 量级，且只在 64 格内的客户端本地生成。
 */
public final class LaserStrikeClientFx {

    /** 激光颜色（亮红色的 dust）。 */
    private static final Vector3f LASER_COLOR = new Vector3f(1.0F, 0.16F, 0.11F);
    private static final DustParticleOptions CORE = new DustParticleOptions(LASER_COLOR, 1.2F);
    private static final DustParticleOptions GLOW = new DustParticleOptions(new Vector3f(1.0F, 0.55F, 0.45F), 0.7F);
    private static final DustParticleOptions WARN = new DustParticleOptions(new Vector3f(1.0F, 0.22F, 0.16F), 0.9F);

    /** 圆柱侧面的竖线条数（把激光柱的圆形截面勾勒出来）。 */
    private static final int CYLINDER_SEGMENTS = 6;
    /** 圆柱上横向圆环的层数。 */
    private static final int CYLINDER_RINGS = 5;

    /** 预警光圈半径上限（避免巨量刷点）。 */
    private static final int MAX_RING_POINTS = 72;
    /** 激光柱从落点往上画多高。 */
    private static final double BEAM_HEIGHT = 40.0D;

    private static final List<Effect> EFFECTS = new ArrayList<>();

    private LaserStrikeClientFx() {
    }

    public static void register() {
        CustomParticleHandlers.register(LaserStrikeFx.WARNING, LaserStrikeClientFx::playWarning);
        CustomParticleHandlers.register(LaserStrikeFx.BEAM, LaserStrikeClientFx::playBeam);
        ClientTickEvents.END_CLIENT_TICK.register(LaserStrikeClientFx::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> EFFECTS.clear());
    }

    private static void playWarning(ClientLevel level, Vec3 origin, int durationTicks, float[] params) {
        float radius = params.length > 0 ? params[0] : 3.0F;
        Effect effect = new Effect(level, origin, Math.max(1, durationTicks), Math.max(1.0F, radius), true);
        EFFECTS.add(effect);
        paintWarning(effect);
    }

    private static void playBeam(ClientLevel level, Vec3 origin, int durationTicks, float[] params) {
        float radius = params.length > 0 ? params[0] : 3.0F;
        Effect effect = new Effect(level, origin, Math.max(8, durationTicks == 0 ? 24 : durationTicks),
                Math.max(1.0F, radius), false);
        EFFECTS.add(effect);
        paintBeam(effect);
    }

    private static void tick(Minecraft client) {
        if (client.level == null) {
            EFFECTS.clear();
            return;
        }
        EFFECTS.removeIf(effect -> effect.level != client.level || ++effect.age > effect.duration);
        for (Effect effect : EFFECTS) {
            if (effect.warning) {
                // 预警：每 5 tick 重画一圈，脉冲式提示，粒子量可控。
                if (effect.age % 5 == 1) {
                    paintWarning(effect);
                }
            } else if (effect.age % 3 == 1) {
                paintBeam(effect);
            }
        }
    }

    /** 地面预警圈：只描真实判定半径，外加中心十字，不做多余的体积粒子。 */
    private static void paintWarning(Effect effect) {
        ClientLevel level = effect.level;
        Vec3 at = effect.origin;
        int points = Math.min(MAX_RING_POINTS, (int) Math.round(16 + effect.radius * 10));
        for (int i = 0; i < points; i++) {
            double angle = Math.PI * 2.0D * i / points;
            double x = at.x + Math.cos(angle) * effect.radius;
            double z = at.z + Math.sin(angle) * effect.radius;
            level.addAlwaysVisibleParticle(i % 2 == 0 ? CORE : WARN, true, x, at.y + 0.1D, z, 0.0D, 0.01D, 0.0D);
        }
        // 中心十字：即使在远处也能立刻定位落点
        for (int i = -2; i <= 2; i++) {
            double offset = i * 0.35D;
            level.addAlwaysVisibleParticle(GLOW, true, at.x + offset, at.y + 0.15D, at.z, 0.0D, 0.01D, 0.0D);
            level.addAlwaysVisibleParticle(GLOW, true, at.x, at.y + 0.15D, at.z + offset, 0.0D, 0.01D, 0.0D);
        }
    }

    /**
     * 激光柱 + 落点冲击环。
     *
     * <p>激光柱不是一根线，而是一个<strong>圆柱面</strong>：圆周方向若干条竖线 + 若干层横向圆环，
     * 把半径内的柱体完整勾勒出来；再加上中心的高亮主光束和落点扩散的冲击波。
     */
    private static void paintBeam(Effect effect) {
        ClientLevel level = effect.level;
        Vec3 at = effect.origin;
        double radius = effect.radius;
        double top = at.y + BEAM_HEIGHT;

        // 1. 圆柱侧面：几条竖线沿圆周排布（略带旋转，看起来像能量流动）
        double spin = effect.age * 0.045D;
        for (int segment = 0; segment < CYLINDER_SEGMENTS; segment++) {
            double angle = Math.PI * 2.0D * segment / CYLINDER_SEGMENTS + spin;
            double x = at.x + Math.cos(angle) * radius;
            double z = at.z + Math.sin(angle) * radius;
            for (double y = at.y; y <= top; y += 1.6D) {
                level.addAlwaysVisibleParticle(WARN, true, x, y, z, 0.0D, 0.0D, 0.0D);
            }
        }

        // 2. 圆柱截面的横向圆环：把"圆柱"的形状明确画出来
        int ringPoints = Math.min(28, Math.max(12, (int) Math.round(radius * 7.0D)));
        for (int ring = 0; ring <= CYLINDER_RINGS; ring++) {
            double ringY = at.y + BEAM_HEIGHT * ring / (double) CYLINDER_RINGS;
            for (int i = 0; i < ringPoints; i++) {
                double angle = Math.PI * 2.0D * i / ringPoints + spin;
                double x = at.x + Math.cos(angle) * radius;
                double z = at.z + Math.sin(angle) * radius;
                level.addAlwaysVisibleParticle(ring == 0 ? CORE : GLOW, true,
                        x, ringY, z, 0.0D, 0.0D, 0.0D);
            }
        }

        // 3. 中心主光束：越靠下越亮
        for (double y = at.y; y <= top; y += 1.2D) {
            double heightRatio = (y - at.y) / BEAM_HEIGHT;
            level.addAlwaysVisibleParticle(heightRatio < 0.3D ? CORE : GLOW, true,
                    at.x, y, at.z, 0.0D, 0.0D, 0.0D);
        }

        // 4. 落点冲击：随时间向外扩散的两圈
        double progress = Math.min(1.0D, effect.age / (double) effect.duration);
        for (int ring = 0; ring < 2; ring++) {
            double ringRadius = radius * Math.min(1.0D, progress * 1.2D + ring * 0.25D);
            if (ringRadius <= 0.05D) {
                continue;
            }
            int points = Math.min(MAX_RING_POINTS, (int) Math.round(12 + ringRadius * 8));
            for (int i = 0; i < points; i++) {
                double angle = Math.PI * 2.0D * i / points;
                double x = at.x + Math.cos(angle) * ringRadius;
                double z = at.z + Math.sin(angle) * ringRadius;
                level.addAlwaysVisibleParticle(ring == 0 ? CORE : GLOW, true,
                        x, at.y + 0.12D, z, 0.0D, 0.02D, 0.0D);
            }
        }

        // 冲击火花：只在头几 tick 追加少量原版粒子增强爆点
        if (effect.age <= 2) {
            level.addAlwaysVisibleParticle(ParticleTypes.EXPLOSION_EMITTER, true, at.x, at.y + 0.6D, at.z,
                    0.0D, 0.0D, 0.0D);
        }
    }

    /** 一条正在播放的特效。 */
    private static final class Effect {
        private final ClientLevel level;
        private final Vec3 origin;
        private final int duration;
        private final float radius;
        private final boolean warning;
        private int age;

        private Effect(ClientLevel level, Vec3 origin, int duration, float radius, boolean warning) {
            this.level = level;
            this.origin = origin;
            this.duration = duration;
            this.radius = radius;
            this.warning = warning;
        }
    }
}
