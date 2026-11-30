package org.agmas.noellesroles.client.fx;

import io.wifi.starrailexpress.client.particle.CustomParticleHandlers;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.content.item.GrappleHookItem;
import org.joml.Vector3f;

/**
 * 钩索绳索的客户端外观：服务端只发一个起点与终点的自定义形状包，这里在本地画出整条绳索。
 */
public final class GrappleRopeClientFx {
    private static final Vector3f ROPE_COLOR = new Vector3f(0.62F, 0.45F, 0.24F);
    private static final int POINTS = 40;

    private GrappleRopeClientFx() {
    }

    public static void register() {
        CustomParticleHandlers.register(GrappleHookItem.ROPE_FX, GrappleRopeClientFx::paintRope);
    }

    /** 参数约定：{@code params = [endX, endY, endZ]}，起点为服务端给出的原点。 */
    private static void paintRope(ClientLevel level, Vec3 origin, int durationTicks, float[] params) {
        if (params.length < 3) {
            return;
        }
        Vec3 end = new Vec3(params[0], params[1], params[2]);
        Vec3 delta = end.subtract(origin);
        if (delta.lengthSqr() < 0.0001D) {
            return;
        }
        for (int i = 0; i <= POINTS; i++) {
            double t = (double) i / POINTS;
            Vec3 point = origin.add(delta.scale(t));
            level.addParticle(new DustParticleOptions(ROPE_COLOR, 0.9F),
                    point.x, point.y, point.z, 0.0D, 0.0D, 0.0D);
        }
    }
}
