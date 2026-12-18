package org.agmas.noellesroles.game.modes.breach.client;

import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import org.agmas.noellesroles.game.modes.breach.Arsenal;
import org.agmas.noellesroles.game.modes.breach.BreachFire;
import org.agmas.noellesroles.game.modes.breach.BreachNet.Phase;

/** 本地只预测自己开枪的表现。相机采样不修改朝向，也不会改变下一发的时间。 */
public final class BreachRecoil {
    static final BreachFire fire = new BreachFire();
    private static Arsenal held;
    private static int serial, resolved, confirmed;

    static void clear() {
        fire.reset();
        held = null;
        serial = resolved = confirmed = 0;
    }

    static void lower() {
        held = null;
        resolved = serial;
        fire.lower();
    }

    static int predict(Arsenal gun) {
        held = gun;
        return ++serial;
    }

    static void confirm(Arsenal gun, CompoundTag data) {
        int id = data.getInt("serial");
        if (held != gun || id <= resolved) return;
        confirmed = resolved = id;
        BreachClient.state.putInt("ammo", data.getInt("ammo"));
        if (serial == id) fire.confirm(gun, data.getInt("chain"),
                new Arsenal.Recoil(data.getFloat("pitch"), data.getFloat("yaw")));
    }

    static void sync(CompoundTag data) {
        // 同一连接上确认先于状态。已处理但未收到对应开枪事件的最后一发是被拒绝的预测。
        int ack = data.getInt("ack");
        if (held != null && ack >= serial && confirmed < serial) {
            fire.reset();
            lower();
        }
        serial = Math.max(serial, ack);
        resolved = Math.max(resolved, ack);
    }

    static int ammo() {
        return Math.max(0, BreachClient.state.getInt("ammo") - (serial-resolved));
    }

    public static Arsenal.Recoil camera() {
        var mc = Minecraft.getInstance();
        if (held == null || !BreachFeedback.local() || mc.player.getInventory().selected != held.slot()
                || SmokeAim.active() || (BreachClient.phase()!=Phase.LIVE && BreachClient.phase()!=Phase.ARMED))
            return Arsenal.Recoil.ZERO;
        return fire.offset(mc.player.tickCount + mc.getTimer().getGameTimeDeltaPartialTick(false));
    }
}
