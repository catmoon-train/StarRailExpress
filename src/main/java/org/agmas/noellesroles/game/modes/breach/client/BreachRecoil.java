package org.agmas.noellesroles.game.modes.breach.client;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.game.modes.breach.Arsenal;
import org.agmas.noellesroles.game.modes.breach.BreachNet.Phase;

/** 爆破只偏移相机；鼠标原始旋转照常同步，由服务端独立叠加同一条曲线。 */
public final class BreachRecoil {
    private static Arsenal gun;
    private static int shots;
    private static long fired;
    private static Arsenal.Recoil start = Arsenal.Recoil.ZERO;
    private static Arsenal.Recoil end = Arsenal.Recoil.ZERO;

    static void clear() {
        gun = null;
        shots = 0;
        start = end = Arsenal.Recoil.ZERO;
    }

    static void shot(Arsenal next, int chain) {
        long now = System.nanoTime();
        start = gun == next ? sample(now) : Arsenal.Recoil.ZERO;
        gun = next;
        fired = now;
        shots = chain + 1;
        end = next.recoil(shots);
    }

    private static Arsenal.Recoil sample(long now) {
        double age = (now-fired)/50_000_000d;
        float k = gun.recovery(shots,age);
        if (k <= 0) return Arsenal.Recoil.ZERO;
        float t = (float)Math.clamp(age/.85,0,1);
        float ease = 1-(1-t)*(1-t);
        return new Arsenal.Recoil(Mth.lerp(ease,start.pitch(),end.pitch())*k,
                Mth.lerp(ease,start.yaw(),end.yaw())*k);
    }

    public static Arsenal.Recoil camera() {
        var mc = Minecraft.getInstance();
        if (gun == null || !BreachClient.active() || mc.player == null || mc.player.isSpectator()
                || mc.getCameraEntity() != mc.player || mc.player.getInventory().selected != gun.slot()
                || SmokeAim.active() || (BreachClient.phase()!=Phase.LIVE && BreachClient.phase()!=Phase.ARMED)) {
            clear();
            return Arsenal.Recoil.ZERO;
        }
        var result = sample(System.nanoTime());
        if (result == Arsenal.Recoil.ZERO) clear();
        return result;
    }
}
