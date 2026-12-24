package org.agmas.noellesroles.game.roles.shinjuku.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.event.client.ClientGameplayEvents;
import io.wifi.starrailexpress.event.client.CommonInstinctEvents;
import io.wifi.starrailexpress.event.client.OnGameFinishedClient;
import io.wifi.starrailexpress.util.TrueFalseAndCustomResult;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import org.agmas.noellesroles.init.NRSounds;
import org.agmas.noellesroles.game.roles.shinjuku.ShinjukuNet;
import org.agmas.noellesroles.game.roles.shinjuku.ShinjukuNet.*;

/** 独立于列车背包的六格术式栏。所有输入都携带本场序号，重赛不继承旧按键。 */
public final class ShinjukuClient {
    private static State state;
    private static View feed;
    private static ClientLevel feedLevel;
    private static int waitingForCamera;
    private static int selected, held = -1, previousSlot;
    private static boolean block;
    private static InputConstants.Key dashKey;
    private ShinjukuClient() {}
    public static State state() { return state; }
    /** 渲染可读转播快照；按键、背包和本能始终只读本人的 state。 */
    static State scene() { return state != null ? state : watching() ? feed.state() : null; }
    static View view() { return watching() ? feed : null; }
    static boolean watching() {
        return feed != null && state == null && io.wifi.starrailexpress.client.SecurityCameraClientState.isArenaViewer();
    }
    public static boolean highlightsBody(int entityId) { return ShinjukuHud.guided(entityId); }
    public static Actor actor(int id) {
        State view = scene();
        return view == null ? null : view.actor(id);
    }
    static int selected() { return selected; }
    public static boolean lowFx() { return Minecraft.getInstance().options.particles().get() != ParticleStatus.ALL; }
    public static boolean reduceFlash() {
        var o = Minecraft.getInstance().options;
        return o.hideLightningFlash().get() || o.screenEffectScale().get() < .5 || SREClientConfig.screenShakeDisabled();
    }
    static void sound(String key, float pitch, float volume) {
        var event = NRSounds.shinjukuSound(key);
        if (event == null) return;
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(event, pitch, volume));
    }
    public static void register() {
        DismantleRenderer.register();
        ShinjukuActors.register();
        ShinjukuDomainRenderer.register();
        ShinjukuEffects.register();
        ClientPlayNetworking.registerGlobalReceiver(View.ID, (frame, ctx) -> {
            State next = frame.state();
            if (state != null || frame.actor(ctx.player().getUUID()) != null || frame.angle() > 3) return;
            if (feed == null || feedLevel != ctx.client().level || feed.state().round() != next.round()) {
                clearView();
                feedLevel = ctx.client().level;
                waitingForCamera = 20;
                ShinjukuHud.track(null, next, ctx.player().getId());
            }
            if (next.finishing() && (feed == null || !feed.state().finishing())) ShinjukuEffects.clear();
            // 监控模式包可能尚未生效。先保存整帧，进入监控后即可显示，不因一刻的先后差丢弃绑定。
            feed = frame;
        });
        ClientPlayNetworking.registerGlobalReceiver(State.ID, (msg, ctx) -> {
            var p = ctx.player();
            if (msg.actor(p.getId()) == null) return;
            if (state == null || state.round() != msg.round()) {
                clearView();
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
            if (msg.kind() == ShinjukuNet.STOP_WATCH) {
                if (feed != null && feed.state().round() == msg.actor()) clearView();
                return;
            }
            if (feed != null && feed.state().actor(msg.actor()) != null) {
                ShinjukuEffects.add(msg);
                return;
            }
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
        ClientGameplayEvents.ALLOW_AUXILIARY_HUD.register(p -> scene() == null);
        ClientGameplayEvents.TIME_VISIBILITY.register((p, visible) -> scene() == null && visible);
        ClientTickEvents.END_CLIENT_TICK.register(ShinjukuClient::tick);
        HudRenderCallback.EVENT.register((g, dt) -> ShinjukuHud.render(g, dt.getGameTimeDeltaPartialTick(false)));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> reset());
        OnGameFinishedClient.EVENT.register(ShinjukuClient::reset);
    }
    private static void clearView() {
        feed = null;
        feedLevel = null;
        waitingForCamera = 0;
        ShinjukuMonitor.reset();
        if (state == null) {
            ShinjukuCinema.release(); ShinjukuEffects.clear(); ShinjukuHud.endFight();
        }
    }
    private static void release() {
        var p = Minecraft.getInstance().player;
        ShinjukuCinema.release();
        clearView();
        if (state != null && p != null) p.getInventory().selected = previousSlot;
        state = null; held = -1; block = false;
        dashKey = null;
        ShinjukuEffects.clear(); ShinjukuHud.endFight();
    }
    private static void reset() { release(); ShinjukuHud.reset(); }
    private static void send(int action, int slot) {
        if (state != null) ClientPlayNetworking.send(new Input(state.round(), action, slot));
    }
    /** 在丢弃权限过滤之前读按键边沿；不放开物品丢弃，也不让长按重复消费充能。 */
    public static boolean dashClick(InputConstants.Key key) {
        if (state == null) return false;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null || mc.player.isSpectator()) return false;
        var o = mc.options;
        if (o.keyDrop.isUnbound() || !key.equals(KeyBindingHelper.getBoundKeyOf(o.keyDrop))) return false;
        if (key.equals(dashKey)) return true;
        dashKey = key;
        if (state.time() >= 0 && !state.finishing()) send(ShinjukuNet.DASH, ShinjukuNet.direction(
                o.keyUp.isDown(), o.keyDown.isDown(), o.keyLeft.isDown(), o.keyRight.isDown()));
        return true;
    }
    public static void dashRelease(InputConstants.Key key) {
        if (key.equals(dashKey)) dashKey = null;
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
        if (mc.player == null || mc.level == null) { reset(); return; }
        if (feed != null && feedLevel != mc.level) clearView();
        if (mc.screen != null || !mc.isWindowActive()) dashKey = null;
        if (mc.isPaused()) return;
        ShinjukuHud.tick(mc); ShinjukuEffects.tick();
        if (feed != null) {
            if (watching()) {
                waitingForCamera = 0;
                ShinjukuCinema.tick(mc, feed.state());
            } else if (waitingForCamera-- <= 0) clearView();
            return;
        }
        if (state == null) return;
        ShinjukuCinema.tick(mc, state);
        if (state.finishing()) return;
        if (mc.screen != null) { cancel(); return; }
        updateSlot(mc);
        if (held != -1 && !mc.options.keyAttack.isDown()) { send(ShinjukuNet.RELEASE, held); held = -1; }
        if (block && !mc.options.keyUse.isDown()) { send(ShinjukuNet.UNBLOCK, selected); block = false; }
    }
}
