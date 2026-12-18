package org.agmas.noellesroles.game.modes.breach;

import net.minecraft.util.Mth;

/** 爆破的视野与灵敏度共用同一开镜倍率，第一人称和观战均不改变其他模式的设置。 */
public final class BreachOptics {
    private BreachOptics() {}
    public static float eased(float ads) {
        float t = Mth.clamp(ads, 0f, 1f);
        return 1 - (1-t)*(1-t)*(1-t);
    }
    public static double zoom(float ads, float target) {
        return Mth.lerp(eased(ads), 1f, Mth.clamp(target, .25f, 1f));
    }
    public static double look(float ads, float target) {
        return zoom(ads, target);
    }
}
