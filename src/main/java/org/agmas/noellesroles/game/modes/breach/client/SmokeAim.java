package org.agmas.noellesroles.game.modes.breach.client;

import net.exmo.sre.camera.client.AdvancedCameraDirector;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.client.YouluFreeCamClient;
import org.agmas.noellesroles.game.modes.biohazard.client.BioGunClientAnimState;
import org.agmas.noellesroles.game.modes.breach.BreachNet;
import org.agmas.noellesroles.game.modes.breach.SmokeFields;

/** 爆破选点复用幽露的移动规则，只在确认时提交最终坐标。 */
public final class SmokeAim {
    static int[] heights = {};
    private static int token, remaining;
    private static Vec3 camera;
    private static SmokeFields.Shape preview;
    private static boolean released;

    private SmokeAim() {}
    public static boolean active() { return camera != null; }

    static void enter(Minecraft mc, int session) {
        if (mc.player == null || !BreachClient.active()) return;
        token = session;
        camera = mc.player.getEyePosition();
        remaining = SmokeFields.AIM_TICKS;
        released = !BreachClient.mainHeld();
        BioGunClientAnimState.resetAds();
    }

    static void exit() {
        if (!active()) return;
        camera = null;
        preview = null;
        AdvancedCameraDirector.clearFixedOverride();
    }

    static void tick(Minecraft mc, boolean live, boolean confirm) {
        var p = mc.player;
        int[] bounds = BreachClient.radar;
        if (!live || mc.level == null || p == null || bounds.length < 5 || heights.length != 2
                || BreachClient.state.getInt("silenced") > 0 || --remaining <= 0) {
            ClientPlayNetworking.send(new BreachNet.SmokeTarget(token, 0, 0, 0, 0, true));
            exit();
            return;
        }
        if (!BreachClient.mainHeld()) released = true;
        Vec3 eye = p.getEyePosition();
        Vec3 move = YouluFreeCamClient.movement(mc, p);
        Vec3 next = camera.add(move);
        next = new Vec3(Mth.clamp(next.x, bounds[1]+.01, bounds[3]+.99),
                Mth.clamp(next.y, heights[0]+.01, heights[1]+.99), Mth.clamp(next.z, bounds[2]+.01, bounds[4]+.99));
        Vec3 delta = next.subtract(eye);
        camera = delta.lengthSqr() > SmokeFields.RANGE * SmokeFields.RANGE
                ? eye.add(delta.normalize().scale(SmokeFields.RANGE-.001)) : next;
        float yaw = p.getYRot();
        boolean wall = BreachClient.state.getInt("agent") == BreachNet.Agent.VORTEX.ordinal();
        preview = SmokeFields.shape(p, camera, yaw, wall);
        AdvancedCameraDirector.setFixedOverride(camera, yaw, Mth.clamp(p.getXRot(), -89f, 89f), 0);
        if (released && confirm && preview != null) {
            ClientPlayNetworking.send(new BreachNet.SmokeTarget(token, camera.x, camera.y, camera.z, yaw, false));
            exit();
        }
    }

    static void hud(GuiGraphics g, int x, int y) {
        var mc = Minecraft.getInstance();
        int distance = (int)Math.round(camera.distanceTo(mc.player.getEyePosition()));
        int color = preview == null ? 0xffff6377 : 0xff66ffdf;
        g.fill(x-104,y+13,x+104,y+40,0xdf091926);
        var tip = preview == null ? Component.translatable("breach.smoke.invalid")
                : Component.translatable("breach.smoke.confirm", BreachClient.key(0));
        g.drawCenteredString(mc.font, tip, x, y+17, color);
        g.drawCenteredString(mc.font, distance+" / "+SmokeFields.RANGE+" m    |    Y "+(int)Math.floor(camera.y)
                +"    |    "+(remaining+19)/20+"s", x, y+29, -1);
    }

    static void radar(GuiGraphics g, int left, int top, double scale) {
        int x = 6+(int)((camera.x-left)*scale), z = 6+(int)((camera.z-top)*scale);
        if (preview == null) {
            g.renderOutline(x-3,z-3,7,7,0xffff6377);
            return;
        }
        Vec3 a = preview.a(), b = preview.b();
        int steps = (int)Math.ceil(a.distanceTo(b)*scale);
        int radius = Math.max(1,(int)Math.round(preview.radius()*scale));
        for (int i=0; i<=steps; i++) {
            Vec3 center = a.lerp(b, (double)i / Math.max(1,steps));
            int cx = 6+(int)((center.x-left)*scale), cz = 6+(int)((center.z-top)*scale);
            for (int j=-radius; j<=radius; j++) {
                int w = (int)Math.sqrt(radius*radius-j*j);
                g.fill(cx-w,cz+j,cx+w+1,cz+j+1,0x9966ffdf);
            }
        }
        g.fill(x-1,z-1,x+2,z+2,-1);
    }
}
