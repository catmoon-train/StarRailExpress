package org.agmas.noellesroles.game.modes.breach.client;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.KeyMapping;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import org.lwjgl.glfw.GLFW;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import org.agmas.noellesroles.client.NoellesrolesClient;
import org.agmas.noellesroles.game.modes.biohazard.client.BioGunClientAnimState;
import org.agmas.noellesroles.game.modes.breach.Arsenal;
import org.agmas.noellesroles.game.modes.breach.BreachNet.*;

import java.util.Locale;

public final class BreachClient {
    static CompoundTag state;
    static CompoundTag lineup = new CompoundTag();
    static int[] radar = {};
    private static boolean using, aiming;
    private static int sent = -1;
    private static final KeyMapping FIRST = new KeyMapping("key.breach.first", GLFW.GLFW_KEY_C, "category.starrailexpress.keybinds");
    private static final KeyMapping SECOND = new KeyMapping("key.breach.second", GLFW.GLFW_KEY_X, "category.starrailexpress.keybinds");
    static String key(int slot) {
        KeyMapping binding = switch (slot) {
            case 0 -> NoellesrolesClient.abilityBind;
            case 1 -> FIRST;
            default -> SECOND;
        };
        return binding.getTranslatedKeyMessage().getString().toUpperCase(Locale.ROOT);
    }
    public static boolean active() { return state != null; }
    static Phase phase() { return Phase.values()[state.getInt("phase")]; }
    static void send(Action action, int value) { ClientPlayNetworking.send(new Input(action, value)); }
    public static void register() {
        KeyBindingHelper.registerKeyBinding(FIRST);
        KeyBindingHelper.registerKeyBinding(SECOND);
        ClientPlayNetworking.registerGlobalReceiver(Update.ID, (update, ctx) -> receive(ctx.client(), update));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> clear(client));
        ClientTickEvents.END_CLIENT_TICK.register(BreachClient::tick);
        HudRenderCallback.EVENT.register((g, delta) -> { if (active()) BreachHud.draw(g); });
        AgentRenderer.register();
        WorldRenderEvents.AFTER_ENTITIES.register(CoreRenderer::render);
        WorldRenderEvents.AFTER_ENTITIES.register(SmokeRenderer::render);
    }
    private static void clear(Minecraft mc) {
        if (mc.screen instanceof BuyScreen || mc.screen instanceof DraftScreen) mc.setScreen(null);
        if (active()) BioGunClientAnimState.clear();
        state = null;
        lineup = new CompoundTag();
        radar = new int[0];
        using = aiming = false;
        sent = -1;
        BreachHud.reset();
    }
    private static SoundEvent sound(String name) {
        return SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath("breach", name));
    }
    private static void cue(Minecraft mc, String name) {
        mc.getSoundManager().play(SimpleSoundInstance.forUI(sound(name), 1, .78f));
    }
    private static void receive(Minecraft mc, Update packet) {
        CompoundTag data = packet.data();
        String event = packet.event();
        switch (event) {
            case "clear" -> clear(mc);
            case "map" -> radar = data.getIntArray("rects");
            case "lineup" -> lineup = data;
            case "state" -> {
                state = data;
                if (mc.screen instanceof DraftScreen && phase() != Phase.DRAFT) mc.setScreen(null);
                if (mc.screen instanceof BuyScreen && phase() != Phase.BUY) mc.setScreen(null);
            }
            case "buy" -> { BreachHud.reset(); cue(mc, event); }
            case "shot", "reload" -> {
                if (mc.player == null || mc.level == null) return;
                var id = data.getUUID("actor");
                var gun = Arsenal.values()[data.getInt("gun")];
                boolean local = id.equals(mc.player.getUUID());
                boolean firing = event.equals("shot");
                if (firing) BioGunClientAnimState.onShot(id, gun.model(), local);
                else BioGunClientAnimState.onReload(id, gun.model(), gun.reloadTicks());
                String name = firing ? gun.kind.name().toLowerCase(Locale.ROOT) : event;
                if (local) {
                    cue(mc, name);
                    if (firing) BreachHud.kick = Math.min(10, BreachHud.kick + 3);
                } else {
                    var entity = mc.level.getPlayerByUUID(id);
                    if (entity != null) mc.level.playLocalSound(entity.getX(), entity.getEyeY(), entity.getZ(),
                            sound(name), SoundSource.PLAYERS, firing ? 1.8f : .6f, 1, false);
                }
            }
            case "hit" -> {
                BreachHud.hit = 7;
                BreachHud.head = data.getBoolean("head");
                BreachHud.damage = data.getInt("damage");
                cue(mc, BreachHud.head ? "head" : "hit");
            }
            case "hurt" -> BreachHud.hurt = 6;
            case "kill" -> {
                boolean self = mc.player != null && mc.player.getUUID().equals(data.getUUID("actor"));
                BreachHud.kill(data, self);
                if (self) cue(mc, "kill" + Math.min(5, data.getInt("streak")));
            }
            case "live", "pulse", "plant", "defuse", "win", "loss" -> cue(mc, event);
        }
    }
    public static void fire(boolean pressed) {
        var mc = Minecraft.getInstance();
        if (!active() || mc.player == null || mc.screen != null || sent == mc.player.tickCount || using
                || (phase() != Phase.LIVE && phase() != Phase.ARMED) || state.getInt("reload") > 0) return;
        int id = state.getInt("gun");
        if (id < 0 || (!pressed && !Arsenal.values()[id].automatic)) return;
        sent = mc.player.tickCount;
        send(Action.FIRE, id);
    }
    public static void reload() { if (active()) send(Action.RELOAD, 0); }
    private static void tick(Minecraft mc) {
        boolean first = FIRST.consumeClick(), second = SECOND.consumeClick();
        if (!active() || mc.player == null) return;
        BreachHud.tick();
        if (phase() == Phase.DRAFT && mc.screen == null) mc.setScreen(new DraftScreen());
        boolean shop = NoellesrolesClient.taskInstinctBind.consumeClick();
        boolean skill = NoellesrolesClient.abilityBind.consumeClick();
        boolean drop = NoellesrolesClient.nextAbilityBind.consumeClick();
        boolean ready = mc.screen == null && mc.isWindowActive() && !mc.player.isSpectator();
        if (ready && phase() == Phase.BUY && shop) mc.setScreen(new BuyScreen());
        boolean live = ready && (phase() == Phase.LIVE || phase() == Phase.ARMED);
        if (live && (skill || first || second)) send(Action.SKILL, skill ? 0 : first ? 1 : 2);
        if (live && drop) send(Action.DROP, 0);
        boolean hold = live && mc.options.keyHotbarSlots[3].isDown();
        boolean ads = live && BioGunClientAnimState.isLocalAdsHeld();
        if (hold != using || (hold && mc.player.tickCount % 3 == 0)) send(Action.INTERACT, hold ? 1 : 0);
        if (ads != aiming || (ads && mc.player.tickCount % 4 == 0)) send(Action.AIM, ads ? 1 : 0);
        using = hold;
        aiming = ads;
    }
}
