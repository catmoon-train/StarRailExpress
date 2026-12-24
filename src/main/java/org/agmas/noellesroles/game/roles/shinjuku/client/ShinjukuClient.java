package org.agmas.noellesroles.game.roles.shinjuku.client;

import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.event.client.ClientGameplayEvents;
import io.wifi.starrailexpress.event.client.CommonInstinctEvents;
import io.wifi.starrailexpress.event.client.OnGameFinishedClient;
import io.wifi.starrailexpress.util.TrueFalseAndCustomResult;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.roles.shinjuku.ShinjukuNet;
import org.agmas.noellesroles.game.roles.shinjuku.ShinjukuNet.*;

/** 独立于列车背包的六格术式栏。所有输入都携带本场序号，重赛不继承旧按键。 */
public final class ShinjukuClient {
    private static State state;
    private static int selected, held = -1, previousSlot;
    private static boolean block;
    private ShinjukuClient() {}
    public static State state() { return state; }
    public static Actor actor(int id) {
        if (state == null) return null;
        return state.red().id() == id ? state.red() : state.blue().id() == id ? state.blue() : null;
    }
    static int selected() { return selected; }
    public static boolean lowFx() { return Minecraft.getInstance().options.particles().get() != ParticleStatus.ALL; }
    public static boolean reduceFlash() {
        var o = Minecraft.getInstance().options;
        return o.hideLightningFlash().get() || o.screenEffectScale().get() < .5 || SREClientConfig.screenShakeDisabled();
    }
    static void sound(String key, float pitch, float volume) {
        var event = SoundEvent.createVariableRangeEvent(Noellesroles.id("shinjuku." + key));
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(event, pitch, volume));
    }
    public static void register() {
        ShinjukuActors.register();
        ShinjukuDomainRenderer.register();
        ShinjukuEffects.register();
        ClientPlayNetworking.registerGlobalReceiver(State.ID, (msg, ctx) -> {
            var p = ctx.player();
            if (p.getId() != msg.red().id() && p.getId() != msg.blue().id()) return;
            if (state == null || state.round() != msg.round()) {
                ShinjukuCinema.release();
                previousSlot = p.getInventory().selected;
                p.getInventory().selected = selected = 0;
                held = -1; block = false;
            }
            ShinjukuHud.track(state, msg, p.getId());
            if (msg.finishing() && (state == null || !state.finishing())) {
                held = -1; block = false;
                ShinjukuEffects.clear();
            }
            state = msg;
        });
        ClientPlayNetworking.registerGlobalReceiver(Fx.ID, (msg, ctx) -> {
            if (msg.kind() == ShinjukuNet.END) { release(); return; }
            ShinjukuHud.event(msg);
            if (state != null || msg.kind() == 7 || msg.kind() == ShinjukuNet.TRAIN_CUT
                    || msg.kind() == ShinjukuNet.TRAIN_RED) ShinjukuEffects.add(msg);
        });
        CommonInstinctEvents.ALIVE_COMMON_BEFORE_EVENT.register((self, target, instinct) -> {
            if (state == null || actor(self.getId()) == null) return TrueFalseAndCustomResult.pass();
            var enemy = actor(target.getId());
            return enemy != null && target != self ? TrueFalseAndCustomResult.custom(enemy.sukuna() ? 0xFF244C : 0x32D9FF)
                    : TrueFalseAndCustomResult.disallow();
        });
        ClientGameplayEvents.ALLOW_AUXILIARY_HUD.register(p -> state == null);
        ClientGameplayEvents.TIME_VISIBILITY.register((p, visible) -> state == null && visible);
        ClientTickEvents.END_CLIENT_TICK.register(ShinjukuClient::tick);
        HudRenderCallback.EVENT.register((g, dt) -> ShinjukuHud.render(g, dt.getGameTimeDeltaPartialTick(false)));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> reset());
        OnGameFinishedClient.EVENT.register(ShinjukuClient::reset);
    }
    private static void release() {
        var p = Minecraft.getInstance().player;
        ShinjukuCinema.release();
        if (state != null && p != null) p.getInventory().selected = previousSlot;
        state = null; held = -1; block = false;
        ShinjukuEffects.clear(); ShinjukuHud.endFight();
    }
    private static void reset() { release(); ShinjukuHud.reset(); }
    private static void send(int action, int slot) {
        if (state != null) ClientPlayNetworking.send(new Input(state.round(), action, slot));
    }
    public static void keys(Minecraft mc) {
        if (state == null || mc.player == null) return;
        var o = mc.options;
        while (o.keyDrop.consumeClick()) {
            if (state.time() >= 0 && !state.finishing()) send(ShinjukuNet.DASH, ShinjukuNet.direction(
                    o.keyUp.isDown(), o.keyDown.isDown(), o.keyLeft.isDown(), o.keyRight.isDown()));
        }
    }
    private static void updateSlot(Minecraft mc) {
        var inv = mc.player.getInventory();
        int next = inv.selected == 8 ? 5 : inv.selected >= 6 ? 0 : inv.selected;
        inv.selected = next;
        if (next != selected) {
            if (selected == 0 && held == -1 && !block) send(ShinjukuNet.CANCEL, 0);
            cancel(); selected = next;
        }
    }
    private static void cancel() {
        if (held != -1 || block) send(ShinjukuNet.CANCEL, selected);
        held = -1; block = false;
    }
    public static boolean press(boolean right) {
        if (state == null) return false;
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null || state.time() < 0 || state.finishing()) return true;
        updateSlot(mc);
        if (right && !block) { send(ShinjukuNet.BLOCK, selected); block = true; }
        if (!right && held == -1) { held = selected; send(ShinjukuNet.PRESS, held); }
        return true;
    }
    private static void tick(Minecraft mc) {
        if (mc.player == null || mc.level == null) { if (state != null) reset(); return; }
        if (mc.isPaused()) return;
        ShinjukuHud.tick(mc); ShinjukuEffects.tick();
        if (state == null) return;
        ShinjukuCinema.tick(mc, state);
        if (state.finishing()) return;
        if (mc.screen != null) { cancel(); return; }
        updateSlot(mc);
        if (held != -1 && !mc.options.keyAttack.isDown()) { send(ShinjukuNet.RELEASE, held); held = -1; }
        if (block && !mc.options.keyUse.isDown()) { send(ShinjukuNet.UNBLOCK, selected); block = false; }
    }
}
