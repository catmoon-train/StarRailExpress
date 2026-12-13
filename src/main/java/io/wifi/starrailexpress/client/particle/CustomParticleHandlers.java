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

package io.wifi.starrailexpress.client.particle;
import io.wifi.utils.SreI18n;

import io.wifi.starrailexpress.network.packet.CustomParticleS2CPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 客户端"自定义形状粒子"处理器注册表：服务端发来 {@link CustomParticleS2CPayload} 后，这里按
 * {@code id} 找到对应处理器生成形状。
 *
 * <p>为什么要有它：原版 {@code ServerLevel.sendParticles} 只能表达"在一个点上按高斯散布"，环形、
 * 螺旋、沿轨迹、跟随实体等形状没法用原版包表达；而在服务端循环里逐点发包会把包数放大成百上千倍。
 * 约定是：**服务端只发一个包（带 id + 位置 + 参数），形状由客户端在本地逐点 addParticle 生成**——
 * 客户端粒子不进网络，形状可以任意复杂。
 *
 * <p>注册位置：客户端初始化处（例如 {@code SREClient} 的 client 初始化流程，或该特效所属功能的
 * 客户端初始化方法）。同一个 id 不能注册两次，重复注册会立刻抛错，便于早发现冲突。
 *
 * <pre>{@code
 * CustomParticleHandlers.register(ResourceLocation.fromNamespaceAndPath("mymod", "shock_wave"),
 *         (level, origin, durationTicks, params) -> {
 *             double radius = params.length > 0 ? params[0] : 1.0D;
 *             for (int i = 0; i < 64; i++) {
 *                 double angle = Math.PI * 2.0 * i / 64;
 *                 level.addParticle(ParticleTypes.END_ROD,
 *                         origin.x + Math.cos(angle) * radius,
 *                         origin.y, origin.z + Math.sin(angle) * radius,
 *                         0, 0, 0);
 *             }
 *         });
 * }</pre>
 */
public final class CustomParticleHandlers {
    private CustomParticleHandlers() {
    }

    @FunctionalInterface
    public interface Handler {
        /**
         * 在客户端生成形状。在客户端主线程调用，未做距离判断（服务端已按半径筛选过接收者）。
         *
         * @param level         当前客户端世界
         * @param origin        服务端指定的原点
         * @param durationTicks 服务端给的期望时长（tick），0 表示一次性/由处理器自定
         * @param params        自定义参数，含义由本处理器定义，长度不超过
         *                      {@link CustomParticleS2CPayload#MAX_PARAMS}
         */
        void play(ClientLevel level, Vec3 origin, int durationTicks, float[] params);
    }

    private static final Map<ResourceLocation, Handler> HANDLERS = new HashMap<>();

    /** 注册一个 id 对应的客户端形状处理器。重复注册会抛错。 */
    public static void register(ResourceLocation id, Handler handler) {
        if (HANDLERS.putIfAbsent(id, handler) != null) {
            throw new IllegalStateException(SreI18n.tr("sre.auto.307dfd5494cb") + id);
        }
    }

    public static boolean isRegistered(ResourceLocation id) {
        return HANDLERS.containsKey(id);
    }

    /** 已注册的 id 快照，可用于调试/校验。 */
    public static Set<ResourceLocation> registeredIds() {
        return Set.copyOf(HANDLERS.keySet());
    }

    /**
     * 由 S2C 接收器调用：逐条按 id 派发。未知 id 静默忽略，这样服务端可以先上新特效、
     * 客户端后续版本再补处理器。
     */
    public static void dispatch(CustomParticleS2CPayload payload) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || payload.isEmpty()) {
            return;
        }
        for (CustomParticleS2CPayload.Entry entry : payload.entries()) {
            Handler handler = HANDLERS.get(entry.id());
            if (handler == null) {
                continue;
            }
            handler.play(level, new Vec3(entry.x(), entry.y(), entry.z()),
                    entry.durationTicks(), toArray(entry.params()));
        }
    }

    private static float[] toArray(List<Float> params) {
        float[] out = new float[params.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = params.get(i);
        }
        return out;
    }

    // ==================================================================
    // 通用持续特效渲染器
    //
    // 既有做法（参考本仓库的烟雾弹 ServerSmokeAreaManager / CustomAreaParticlePayload
    // 与 EchoHuntFxClient）：服务端只在效果开始时发一个自定义粒子包，形状与持续渲染
    // 全部由客户端本地完成（客户端逐点 addParticle 不走网络）。
    //
    // 这一个通用处理器覆盖全部「跟随实体 / 固定点」的持续特效，服务端只需在效果开始时
    // 调用 {@code ParticleFx.sendPersistentFollow / sendPersistentAt} 一次即可。
    // ==================================================================

    /** 通用持续粒子效果。 */
    public static final class PersistentRenderer {

        /** 模式：在目标实体的位置生成。 */
        public static final int MODE_AT_PLAYER = 0;
        /** 模式：在固定点生成。 */
        public static final int MODE_AT_POINT = 1;
        /** 模式：在目标实体上方缓慢上升。 */
        public static final int MODE_RISE = 2;
        /** 模式：绕目标实体螺旋上升。 */
        public static final int MODE_HELIX = 3;
        /** 模式：沿目标实体的视线方向喷射。 */
        public static final int MODE_LOOK = 4;

        /** 种类：带颜色的 Dust。 */
        public static final int KIND_DUST = 0;
        /** 种类：末地棒。 */
        public static final int KIND_END_ROD = 1;
        /** 种类：火焰。 */
        public static final int KIND_FLAME = 2;
        /** 种类：营火烟雾。 */
        public static final int KIND_SMOKE = 3;
        /** 种类：小型火焰。 */
        public static final int KIND_SMALL_FLAME = 4;
        /** 种类：灵魂火。 */
        public static final int KIND_SOUL_FIRE = 5;
        /** 种类：七彩尘。 */
        public static final int KIND_RAINBOW_DUST = 6;

        /** 一个正在播放的持续特效。 */
        private static final class Fx {
            final int mode;
            final int entityId;
            final int kind;
            final float hue;
            final int perTick;
            final double spread;
            final Vec3 anchor;
            int remaining;
            int age;

            Fx(int mode, int entityId, int kind, float hue, int perTick, double spread, Vec3 anchor, int remaining) {
                this.mode = mode;
                this.entityId = entityId;
                this.kind = kind;
                this.hue = hue;
                this.perTick = perTick;
                this.spread = spread;
                this.anchor = anchor;
                this.remaining = remaining;
            }
        }

        private static final int MAX_ACTIVE = 256;
        private static final Map<Integer, Fx> ACTIVE = new LinkedHashMap<>();
        private static int nextId = 1;

        private PersistentRenderer() {
        }

        /** 注册通用持续特效处理器与 tick 渲染。 */
        public static void register(ResourceLocation id) {
            register(id, true);
        }

        /** 注册通用持续特效处理器；{@code withTick} 为 false 时只注册处理器不接管 tick。 */
        public static synchronized void register(ResourceLocation id, boolean withTick) {
            CustomParticleHandlers.register(id, (level, origin, durationTicks, params) -> {
                if (params.length < 6 || level == null) {
                    return;
                }
                int mode = (int) params[0];
                int entityId = (int) params[1];
                int kind = (int) params[2];
                float hue = params[3];
                int perTick = Math.max(0, (int) params[4]);
                double spread = params[5];
                int duration = durationTicks > 0 ? durationTicks : 40;
                int slot = nextId++;
                if (ACTIVE.size() >= MAX_ACTIVE) {
                    Iterator<Integer> it = ACTIVE.keySet().iterator();
                    if (it.hasNext()) {
                        it.next();
                        it.remove();
                    }
                }
                ACTIVE.put(slot, new Fx(mode, entityId, kind, hue, perTick, spread,
                        origin == null ? Vec3.ZERO : origin, duration));
            });
            if (withTick) {
                net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK
                        .register(PersistentRenderer::tick);
                net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT
                        .register((handler, client) -> ACTIVE.clear());
            }
        }

        private static void tick(Minecraft client) {
            if (ACTIVE.isEmpty()) {
                return;
            }
            ClientLevel level = client.level;
            if (level == null) {
                ACTIVE.clear();
                return;
            }
            Iterator<Fx> iterator = ACTIVE.values().iterator();
            while (iterator.hasNext()) {
                Fx fx = iterator.next();
                if (--fx.remaining <= 0) {
                    iterator.remove();
                    continue;
                }
                fx.age++;
                render(level, fx);
            }
        }

        private static void render(ClientLevel level, Fx fx) {
            int count = fx.perTick;
            if (count <= 0) {
                return;
            }
            Vec3 center;
            Vec3 eye = null;
            Vec3 look = null;
            if (fx.mode == MODE_AT_POINT) {
                center = fx.anchor;
            } else {
                var entity = level.getEntity(fx.entityId);
                if (entity == null) {
                    return;
                }
                center = entity.position();
                if (fx.mode == MODE_LOOK && entity instanceof net.minecraft.world.entity.Entity en) {
                    eye = en.getEyePosition();
                    look = en.getLookAngle().normalize();
                }
            }
            for (int i = 0; i < count; i++) {
                double dx = level.random.nextDouble() * 2.0D - 1.0D;
                double dy = level.random.nextDouble() * 2.0D - 1.0D;
                double dz = level.random.nextDouble() * 2.0D - 1.0D;
                double x = center.x + dx * fx.spread;
                double y = center.y;
                double z = center.z + dz * fx.spread;
                switch (fx.mode) {
                    case MODE_RISE -> y = center.y + fx.age * 0.08D + dy * fx.spread * 0.5D;
                    case MODE_HELIX -> {
                        double angle = fx.age * 0.35D;
                        double radius = fx.spread <= 0 ? 0.7D : fx.spread;
                        x = center.x + Math.cos(angle) * radius;
                        z = center.z + Math.sin(angle) * radius;
                        y = center.y + 1.2D + Math.sin(fx.age * 0.2D) * 0.4D;
                    }
                    case MODE_LOOK -> {
                        if (look == null || eye == null) {
                            break;
                        }
                        double t = 0.6D + (i / (double) Math.max(1, count)) * 3.5D;
                        Vec3 p = eye.add(look.scale(t));
                        x = p.x + dx * 0.12D;
                        y = p.y - 0.10D + dy * 0.12D;
                        z = p.z + dz * 0.12D;
                    }
                    default -> y = center.y + 0.9D + dy * fx.spread * 0.5D;
                }
                spawn(level, fx.kind, fx.hue, x, y, z, dx, dy, dz);
            }
        }

        private static void spawn(ClientLevel level, int kind, float hue, double x, double y, double z,
                double dx, double dy, double dz) {
            // 注意：1.21.1 的 Level#addParticle 没有独立的 speed 参数，
            // 8 参重载的第 2 个参数是 alwaysRender（这里固定 false，交给客户端按距离剔除）。
            switch (kind) {
                case KIND_END_ROD -> level.addParticle(ParticleTypes.END_ROD, false, x, y, z,
                        dx * 0.05D, dy * 0.05D, dz * 0.05D);
                case KIND_FLAME -> level.addParticle(ParticleTypes.FLAME, false, x, y, z,
                        dx * 0.05D, dy * 0.05D, dz * 0.05D);
                case KIND_SMOKE -> level.addParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, false, x, y, z,
                        dx * 0.08D, dy * 0.08D, dz * 0.08D);
                case KIND_SMALL_FLAME -> level.addParticle(ParticleTypes.SMALL_FLAME, false, x, y, z,
                        dx * 0.04D, dy * 0.04D, dz * 0.04D);
                case KIND_SOUL_FIRE -> level.addParticle(ParticleTypes.SOUL_FIRE_FLAME, false, x, y, z,
                        dx * 0.05D, dy * 0.05D, dz * 0.05D);
                case KIND_RAINBOW_DUST -> {
                    float h = (System.currentTimeMillis() % 3600L) / 3600.0F;
                    int rgb = net.minecraft.util.Mth.hsvToRgb(h, 0.9F, 1.0F);
                    level.addParticle(dust(((rgb >> 16) & 0xFF) / 255.0F, ((rgb >> 8) & 0xFF) / 255.0F,
                            (rgb & 0xFF) / 255.0F), false, x, y, z, dx * 0.15D, dy * 0.15D, dz * 0.15D);
                }
                default -> {
                    if (hue >= 0F) {
                        float h = (hue % 360F) / 360.0F;
                        int rgb = net.minecraft.util.Mth.hsvToRgb(h, 0.9F, 1.0F);
                        level.addParticle(dust(((rgb >> 16) & 0xFF) / 255.0F, ((rgb >> 8) & 0xFF) / 255.0F,
                                (rgb & 0xFF) / 255.0F), false, x, y, z,
                                dx * 0.15D, dy * 0.15D, dz * 0.15D);
                    } else {
                        level.addParticle(DEFAULT_DUST, false, x, y, z,
                                dx * 0.15D, dy * 0.15D, dz * 0.15D);
                    }
                }
            }
        }

        /** 默认的 Dust 颜色（淡白）。 */
        private static final DustParticleOptions DEFAULT_DUST =
                new DustParticleOptions(new Vector3f(0.85F, 0.85F, 0.85F), 1.0F);

        private static DustParticleOptions dust(float r, float g, float b) {
            return new DustParticleOptions(new Vector3f(r, g, b), 1.0F);
        }
    }
}
