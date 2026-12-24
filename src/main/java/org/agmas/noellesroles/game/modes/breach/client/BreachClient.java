package org.agmas.noellesroles.game.modes.breach.client;

import io.wifi.starrailexpress.event.AllowOtherCameraType;
import io.wifi.starrailexpress.event.client.ClientGameplayEvents;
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
import org.agmas.noellesroles.init.NRSounds;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.modes.biohazard.client.BioGunClientAnimState;
import org.agmas.noellesroles.game.modes.biohazard.content.BioGunItem;
import org.agmas.noellesroles.client.gunfx.GunTracerRenderer;
import org.agmas.noellesroles.game.modes.breach.Arsenal;
import org.agmas.noellesroles.game.modes.breach.BreachMovement;
import org.agmas.noellesroles.game.modes.breach.BreachNet.*;

import java.util.Locale;
import java.util.UUID;
import org.agmas.noellesroles.game.modes.breach.SkillStock.Skill;

public final class BreachClient {
    static CompoundTag state;
    static CompoundTag lineup = new CompoundTag();
    static int[] radar = {};
    static int[] lanes = {};
    private static final Arsenal[] GUNS = Arsenal.values();
    private static boolean using, aiming;
    private static final Skill[] SKILLS = Skill.values();
    public static Skill prepared(UUID actor) {
        if (!active() || !state.contains("hands")) return null;
        var hands = state.getCompound("hands");
        String key = actor.toString();
        if (!hands.contains(key)) return null;
        int id = hands.getInt(key);
        return id >= 0 && id < SKILLS.length ? SKILLS[id] : null;
    }
    private static int pressedSlot = -1, pressUntil, nextDry;
    private static KeyMapping binding(String action, int code) {
        return new KeyMapping("key.breach."+action, code, "category.noellesroles.breach");
    }
    static final KeyMapping MAP = binding("map", GLFW.GLFW_KEY_M);
    static final KeyMapping PING = new KeyMapping("key.breach.ping", com.mojang.blaze3d.platform.InputConstants.Type.MOUSE,
            GLFW.GLFW_MOUSE_BUTTON_MIDDLE, "category.noellesroles.breach");
    private static final KeyMapping[] KEYS = {
            binding("main", GLFW.GLFW_KEY_G), binding("first", GLFW.GLFW_KEY_C), binding("second", GLFW.GLFW_KEY_X),
            binding("shop", GLFW.GLFW_KEY_B), binding("drop", GLFW.GLFW_KEY_Y), binding("interact", GLFW.GLFW_KEY_4),
            binding("reload", GLFW.GLFW_KEY_R), binding("inspect", GLFW.GLFW_KEY_V), binding("gear", GLFW.GLFW_KEY_Q), MAP, PING
    };
    static boolean mainHeld() { return KEYS[0].isDown(); }
    private static int holdSlot = -1;
    private static boolean waitRelease;
    static String key(int slot) { return KEYS[slot].getTranslatedKeyMessage().getString().toUpperCase(Locale.ROOT); }
    public static boolean blade(net.minecraft.client.player.LocalPlayer p, int action) {
        if (SkillInput.intercept(action)) return true;
        if (!active() || !p.getMainHandItem().is(org.agmas.noellesroles.game.modes.breach.BreachItems.BLADE)) return false;
        if (action >= 0 && !drawing(p) && !using && !SmokeAim.active() && (phase() == Phase.LIVE || phase() == Phase.ARMED)) {
            // 第一视角动作与刀声先本地播放；服务端只把这一击广播给其他玩家，回执不会重置本机动画。
            BladeRenderer.swing(p.getUUID(), action == 1);
            BreachSound.play(Minecraft.getInstance(), action == 1 ? "heavy_swipe" : "swipe",
                    new Vec3(p.getX(), p.getEyeY(), p.getZ()));
            send(Action.SWING, action);
        }
        return true;
    }
    public static boolean active() { return state != null; }
    public static boolean canAim() {
        return active() && !using && !SmokeAim.active() && !watching() && state.getInt("hp") > 0 && state.getInt("reload") == 0
                && !SkillInput.occupied() && !SkillInput.usingKey()
                && state.getInt("blind") <= 0 && state.getInt("stun") <= 0
                && (phase() == Phase.BUY || phase() == Phase.LIVE || phase() == Phase.ARMED);
    }
    public static boolean drawing(net.minecraft.client.player.LocalPlayer player) {
        return active() && player != null && (player.getInventory().selected != state.getInt("slot") || state.getInt("draw") > 0);
    }
    /** 镜片在抬枪后段出现，稳枪指示另按实际瞄准时间和步幅判断。 */
    public static boolean sniperScopeVisible() {
        if (!active() || state.getInt("hp") <= 0 || state.getInt("reload") > 0 || state.getInt("draw") > 0
                || phase() == Phase.END || phase() == Phase.DRAFT || SmokeAim.active()) return false;
        int id = state.getInt("gun");
        if (id < 0 || id >= GUNS.length || GUNS[id].kind != Arsenal.Kind.SCOPE) return false;
        if (watching()) return state.getBoolean("watchAds");
        var p = Minecraft.getInstance().player;
        return p != null && !p.isSpectator() && !drawing(p)
                && p.getMainHandItem().getItem() instanceof org.agmas.noellesroles.game.modes.biohazard.content.BioGunItem gun
                && gun.spec() == GUNS[id].model() && BioGunClientAnimState.localAdsProgress() > .72f;
    }
    public static boolean spectatorWithoutInstinct() {
        var player = Minecraft.getInstance().player;
        if (player == null || !player.isSpectator()) return false;
        // 局外旁观者只收到棱芯数据，没有参赛者的状态包。
        var game = io.wifi.starrailexpress.client.SREClient.gameComponent;
        return active() || (game != null && game.isRunning()
                && game.getGameMode() instanceof org.agmas.noellesroles.game.modes.breach.BreachMode);
    }
    static Phase phase() { return Phase.values()[state.getInt("phase")]; }
    static void send(Action action, int value) { ClientPlayNetworking.send(new Input(action, value)); }
    public static void register() {
        BreachChat.register();
        SkillEffects.register();
        ClientGameplayEvents.ALLOW_AUXILIARY_HUD.register(p -> !active());
        ClientGameplayEvents.ALLOW_CROSSHAIR_RENDER.register(p -> !active());
        ClientGameplayEvents.INSTINCT_OVERRIDE.register(p -> spectatorWithoutInstinct()
                ? io.wifi.starrailexpress.util.TrueFalseResult.FALSE : io.wifi.starrailexpress.util.TrueFalseResult.PASS);
        AllowOtherCameraType.EVENT.register((original, p) -> watching()
                ? AllowOtherCameraType.ReturnCameraType.FIRST_PERSON : AllowOtherCameraType.ReturnCameraType.NO_CHANGE);
        for (var mapping : KEYS) KeyBindingHelper.registerKeyBinding(mapping);
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STARTED.register(mc -> KeyMapping.resetMapping());
        BladeRenderer.register();
        ClientPlayNetworking.registerGlobalReceiver(Update.ID, (update, ctx) -> receive(ctx.client(), update));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> clear(client));
        ClientTickEvents.END_CLIENT_TICK.register(BreachClient::tick);
        HudRenderCallback.EVENT.register((g, delta) -> { if (active()) { BreachHud.draw(g); BreachCast.render(g); BreachSound.draw(g); BreachScoreboard.render(g); } });
        AgentRenderer.register();
        WorldRenderEvents.AFTER_ENTITIES.register(CoreRenderer::render);
        WorldRenderEvents.AFTER_ENTITIES.register(BreachAfterimage::render);
        WorldRenderEvents.AFTER_ENTITIES.register(SmokeRenderer::render);
        WorldRenderEvents.AFTER_ENTITIES.register(TeamSight::markers);
        WorldRenderEvents.AFTER_ENTITIES.register(TeamPings::render);
        WorldRenderEvents.AFTER_ENTITIES.register(SkillPreview::render);
    }
    private static boolean watching() {
        return active() && phase().allowsFollow() && state.hasUUID("watch");
    }

    // 原版相机包可能先于比赛状态包到达。解绑时只归还本模式接管的玩家视角。
    private static void releaseWatch(Minecraft mc) {
        if (mc.player != null && mc.getCameraEntity() instanceof net.minecraft.world.entity.player.Player target
                && target != mc.player && active() && state.hasUUID("watch")) {
            mc.setCameraEntity(mc.player);
        }
    }

    private static void clear(Minecraft mc) {
        SmokeAim.exit();
        if (mc.screen instanceof BuyScreen || mc.screen instanceof DraftScreen || mc.screen instanceof TacticalMapScreen
                || mc.screen instanceof SmokeMapScreen) mc.setScreen(null);
        if (active()) {
            releaseWatch(mc);
            BioGunClientAnimState.clear();
            state = null;
            BreachChat.reset();
            KeyMapping.releaseAll();
            KeyMapping.resetMapping();
        }
        BladeRenderer.clear();
        BreachCast.clear();
        BreachRecoil.clear();
        if (mc.player != null) BreachMovement.of(mc.player).reset();
        CoreRenderer.observer = null;
        waitRelease = false;
        SkillInput.reset();
        lineup = new CompoundTag();
        radar = new int[0];
        lanes = new int[0];
        using = aiming = false;
        pressedSlot = -1;
        nextDry = 0;
        BreachHud.reset();
        TeamPings.clear();
        BreachSound.clear();
        BreachCast.clear();
        GunTracerRenderer.clearBreach();
    }
    static SoundEvent sound(String name) {
        return NRSounds.of("breach", name);
    }
    public static void handling(String name) {
        cue(Minecraft.getInstance(), name);
    }
    private static void cue(Minecraft mc, String name) {
        SoundEvent event = sound(name);
        // 资源包未提供该事件时回退到原版点击音，避免提示音整条静音
        if (mc.getSoundManager().getSoundEvent(event.getLocation()) == null) {
            event = SoundEvents.UI_BUTTON_CLICK.value();
        }
        mc.getSoundManager().play(SimpleSoundInstance.forUI(event, 1, .78f));
    }
    private static void receive(Minecraft mc, Update packet) {
        CompoundTag data = packet.data();
        String event = packet.event();
        switch (event) {
            case "clear" -> clear(mc);
            case "smoke_start" -> {
                pressedSlot = -1;
                BreachRecoil.lower();
                SmokeAim.enter(mc, data.getInt("token"));
            }
            case "smoke_map" -> {
                pressedSlot = -1;
                BreachRecoil.lower();
                using = aiming = false;
                if (mc.screen != null) mc.setScreen(null);
                mc.setScreen(new SmokeMapScreen(data.getInt("token"), data.getBoolean("curtain"),
                        mc.player != null ? mc.player.getYRot() : 0));
            }
            case "smoke_stop" -> {
                SmokeAim.exit();
                if (mc.screen instanceof SmokeMapScreen) mc.setScreen(null);
            }
            case "step" -> BreachSound.step(mc, data);
            case "invalid_target" -> BreachHud.alert("skill.invalid", 0xffff697c);
            case "cast" -> {
                int skill = data.getInt("skill");
                var at = new Vec3(data.getDouble("x"), data.getDouble("y"), data.getDouble("z"));
                BreachCast.start(data.getUUID("actor"), skill, data.getInt("ticks"));
                if (skill >= 0 && skill < SKILLS.length)
                    BreachSound.play(mc, "skill_" + SKILLS[skill].name().toLowerCase(Locale.ROOT), at);
            }
            case "device" -> {
                String kind = data.getString("kind");
                var at = new Vec3(data.getDouble("x"), data.getDouble("y"), data.getDouble("z"));
                BreachHud.alert("device." + kind, kind.equals("sensor") ? 0xffffce72 : 0xffff8fba);
                if (kind.equals("sensor") || kind.equals("tether")) BreachSound.play(mc, kind, at);
            }
            case "observer_core" -> CoreRenderer.observer = data;
            case "ping" -> TeamPings.receive(data);
            case "map" -> {
                TeamPings.clear();
                radar = data.getIntArray("rects");
                lanes = data.getIntArray("lanes");
                SmokeAim.heights = data.getIntArray("heights");
            }
            case "lineup" -> lineup = data;
            case "state" -> {
                boolean entering = !active();
                boolean regainControl = !data.contains("watch") && data.getInt("hp") > 0
                        && (entering || watching() || state.getInt("hp") <= 0 || data.getInt("round") != state.getInt("round"));
                if (entering || data.getInt("round") != state.getInt("round")) {
                    BreachRecoil.clear();
                    pressedSlot = -1;
                    using = aiming = false;
                    nextDry = 0;
                } else if (data.getInt("gun") != state.getInt("gun") || data.contains("watch") || data.getInt("draw") > 0
                        || data.getInt("hp") <= 0 || data.getInt("reload") > 0 || data.getInt("phase") == Phase.END.ordinal()) {
                    BreachRecoil.lower();
                }
                BreachRecoil.sync(data);
                if (!data.hasUUID("watch") || !Phase.values()[data.getInt("phase")].allowsFollow()) releaseWatch(mc);
                state = data;
                if (entering || regainControl) SkillInput.reset();
                SkillInput.receive(data);
                if (mc.player != null && !data.contains("watch"))
                    BreachMovement.of(mc.player).controls(data.getFloat("slow"), data.getInt("stun") > 0);
                if (mc.screen instanceof SmokeMapScreen && (data.getInt("hp") <= 0 || phase() == Phase.END
                        || phase() == Phase.DRAFT)) mc.setScreen(null);
                if (data.contains("smoke")) SmokeRenderer.update(mc, data.getIntArray("smoke"));
                if (phase() == Phase.END || data.getInt("hp") <= 0 || watching()) BioGunClientAnimState.resetAds();
                CoreRenderer.observer = null;
                if (entering || regainControl) {
                    KeyMapping.releaseAll();
                    KeyMapping.resetMapping();
                }
                if (mc.screen instanceof DraftScreen && phase() != Phase.DRAFT) mc.setScreen(null);
                if (mc.screen instanceof BuyScreen && phase() != Phase.BUY) mc.setScreen(null);
                if (mc.screen instanceof TacticalMapScreen && !canMap()) mc.setScreen(null);
                if (phase() == Phase.END || phase() == Phase.DRAFT) TeamPings.clear();
            }
            case "buy" -> {
                GunTracerRenderer.clearBreach();
                if (mc.player != null) BreachMovement.of(mc.player).reset();
                BladeRenderer.clear(); BioGunClientAnimState.resetAds(); BreachHud.reset(); cue(mc, event);
            }
            case "purchase", "refund", "dry" -> cue(mc, event);
            case "plant_work", "defuse_work", "swipe", "heavy_swipe" -> {
                if (mc.player == null || mc.level == null) return;
                var actor = data.getUUID("actor");
                if (event.endsWith("swipe")) BladeRenderer.swing(actor, event.equals("heavy_swipe"));
                var origin = data.contains("x") ? new Vec3(data.getDouble("x"), data.getDouble("y"), data.getDouble("z"))
                        : new Vec3(mc.player.getX(), mc.player.getEyeY(), mc.player.getZ());
                var player = mc.level.getPlayerByUUID(actor);
                if (player != null) origin = new Vec3(player.getX(), player.getEyeY(), player.getZ());
                BreachSound.play(mc, event, origin);
            }
            case "shot", "reload" -> {
                if (mc.player == null || mc.level == null) return;
                var id = data.getUUID("actor");
                var gun = GUNS[data.getInt("gun")];
                boolean local = id.equals(mc.player.getUUID());
                boolean firing = event.equals("shot");
                if (firing) {
                    GunTracerRenderer.breachShot(id, data, gun.pellets);
                    if (local) {
                        BreachRecoil.confirm(gun, data);
                        return;
                    }
                    BioGunClientAnimState.onShot(id, gun.model(), false);
                } else {
                    BioGunClientAnimState.onReload(id, gun.model(), gun.reloadTicks());
                    if (local) {
                        pressedSlot = -1;
                        BreachRecoil.lower();
                        BioGunClientAnimState.resetAds();
                        state.putInt("reload", gun.reloadTicks());
                    }
                }
                String name = firing ? gun.kind.name().toLowerCase(Locale.ROOT) : event;
                if (local) {
                    cue(mc, name);
                } else {
                    var entity = mc.level.getPlayerByUUID(id);
                    var origin = entity != null ? new Vec3(entity.getX(), entity.getEyeY(), entity.getZ())
                            : new Vec3(mc.player.getX(), mc.player.getY(), mc.player.getZ());
                    BreachSound.play(mc, name, origin);
                }
            }
            case "hit" -> {
                BreachHud.hit = 6;
                BreachHud.head = data.getBoolean("head");
                BreachHud.damage = data.getInt("damage");
                BreachHud.broken = data.getBoolean("broken");
                if (BreachHud.broken) cue(mc,"armor_break");
                if (mc.level != null) {
                    var type = BreachHud.broken ? net.minecraft.core.particles.ParticleTypes.ELECTRIC_SPARK
                            : BreachHud.head ? net.minecraft.core.particles.ParticleTypes.FIREWORK
                            : net.minecraft.core.particles.ParticleTypes.CRIT;
                    int count = BreachHud.head || BreachHud.broken ? 6 : 3;
                    for (int i = 0; i < count; i++) {
                        double angle = i * Math.PI * 2 / count;
                        mc.level.addParticle(type, data.getDouble("x"),data.getDouble("y"),data.getDouble("z"),
                                Math.cos(angle)*.13, .045+mc.level.random.nextDouble()*.12, Math.sin(angle)*.13);
                    }
                }
                cue(mc, BreachHud.head ? "head" : "hit");
            }
            case "hurt" -> {
                if (mc.player != null && data.contains("tag") && BreachFeedback.local())
                    BreachMovement.of(mc.player).tag(data.getFloat("tag"));
                BreachFeedback.hurt(data);
            }
            case "death" -> BreachHud.death(data);
            case "kill" -> {
                boolean self = mc.player != null && mc.player.getUUID().equals(data.getUUID("actor"));
                BreachHud.kill(data, self);
                if (self) cue(mc, "kill" + Math.min(5, data.getInt("streak")));
            }
            case "live", "win", "loss" -> cue(mc, event);
            case "pulse", "plant", "defuse", "burst" -> {
                if (mc.level == null) return;
                BreachSound.play(mc, event, new Vec3(data.getDouble("x"), data.getDouble("y"), data.getDouble("z")),
                        event.equals("burst") ? .68f : 1f);
            }
        }
    }
    /** 原版单击发生在移动包之前。只记按下边沿，本刻末与长按一起结算，避免用上一帧的朝向。 */
    public static void fire(boolean pressed) {
        var mc = Minecraft.getInstance();
        if (!pressed || !active() || mc.player == null || mc.screen != null || using || SmokeAim.active()
                || (phase()!=Phase.LIVE && phase()!=Phase.ARMED) || state.getInt("reload") > 0) return;
        pressedSlot = mc.player.getInventory().selected;
        pressUntil = mc.player.tickCount + 2;
    }

    private static void trigger(Minecraft mc, boolean enabled) {
        var player = mc.player;
        int tick = player.tickCount, id = state.getInt("gun");
        if (pressedSlot != player.getInventory().selected || tick > pressUntil) pressedSlot = -1;
        if (!enabled || using || !BreachFeedback.local() || state.getInt("progress") > 0 || state.getInt("reload") > 0
                || SkillInput.occupied()
                || io.wifi.starrailexpress.cca.SREGameTimeComponent.KEY.get(player.level()).isTimeFrozen()) {
            pressedSlot = -1;
            return;
        }
        if (drawing(player) || id < 0 || id >= GUNS.length) return;
        Arsenal gun = GUNS[id];
        if (!(player.getMainHandItem().getItem() instanceof BioGunItem item) || item.spec() != gun.model()) return;
        if (pressedSlot < 0 && !(gun.automatic && mc.options.keyAttack.isDown())) return;
        if (BreachRecoil.ammo() == 0) {
            // 最后一发尚未得到确认，不能提前发换弹包取消服务端正等待的射击。
            if (state.getInt("ammo") > 0) return;
            pressedSlot = -1;
            if (tick >= nextDry) {
                nextDry = tick + 8;
                reload();
            }
            return;
        }
        var shot = BreachRecoil.fire.trigger(gun, tick, player.isShiftKeyDown() && player.onGround());
        if (shot == null) return;
        pressedSlot = -1;
        ClientPlayNetworking.send(Input.fire(gun, BreachRecoil.predict(gun)));
        // 枪声、枪模和准星立即响应，弹道终点、命中、破甲与击杀只认服务端。
        BioGunClientAnimState.onShot(player.getUUID(), gun.model(), false);
        float tone = switch (gun) {
            case RIFT, CROWN, TITAN, ECLIPSE -> .89f;
            case MIST, VEIL, WHISPER -> 1.06f;
            case ZIP, FLUX -> 1.13f;
            default -> 1;
        };
        float pitch = tone + (player.getRandom().nextFloat() - .5f) * .035f;
        mc.getSoundManager().play(SimpleSoundInstance.forUI(sound(gun.kind.name().toLowerCase(Locale.ROOT)),
                pitch, gun.automatic ? .58f : .75f));
        if (BreachRecoil.ammo() == 1 || gun.capacity >= 12 && BreachRecoil.ammo() == gun.capacity/5)
            cue(mc, "low_ammo");
        BreachHud.kick = gun.pellets > 1 ? 3 : 2;
    }
    private static boolean canMap() {
        return radar.length >= 5 && !SmokeAim.active() && (phase()==Phase.BUY || phase()==Phase.LIVE || phase()==Phase.ARMED);
    }
    public static void reload() { if (active() && !SkillInput.occupied() && !drawing(Minecraft.getInstance().player)) send(Action.RELOAD, 0); }
    private static void tick(Minecraft mc) {
        if (!active() || mc.player == null) return;
        BreachHud.tick();
        TeamPings.tick();
        if (mc.screen instanceof SmokeMapScreen) return;
        // 远处队友可能晚于相机包进入追踪范围，等实体加载后再绑定。
        if (watching() && mc.player.isSpectator() && mc.level != null) {
            var target = mc.level.getPlayerByUUID(state.getUUID("watch"));
            if (target != null && mc.getCameraEntity() != target) mc.setCameraEntity(target);
        }
        if (phase() == Phase.DRAFT && mc.screen == null) mc.setScreen(new DraftScreen());
        boolean shop = KEYS[3].consumeClick(), drop = KEYS[4].consumeClick();
        boolean skill = KEYS[0].consumeClick(), first = KEYS[1].consumeClick(), second = KEYS[2].consumeClick();
        boolean reload = KEYS[6].consumeClick(), inspect = KEYS[7].consumeClick();
        boolean gear = KEYS[8].consumeClick();
        while (KEYS[5].consumeClick()) { /* 交互只读长按 */ }
        boolean openMap = MAP.consumeClick(), ping = PING.consumeClick();
        if (openMap && mc.screen == null && mc.isWindowActive() && canMap()) mc.setScreen(new TacticalMapScreen());
        boolean ready = mc.screen == null && mc.isWindowActive() && !mc.player.isSpectator();
        if (ready && ping && canMap()) send(Action.PING, mc.player.isShiftKeyDown()
                ? org.agmas.noellesroles.game.modes.breach.TacticalPing.QUICK_DANGER
                : org.agmas.noellesroles.game.modes.breach.TacticalPing.QUICK);
        if (ready && phase() == Phase.BUY && shop) mc.setScreen(new BuyScreen());
        boolean live = ready && (phase() == Phase.LIVE || phase() == Phase.ARMED);
        if (SmokeAim.active()) {
            SmokeAim.tick(mc, live, skill);
            using = aiming = false;
            return;
        }
        if (live && !using && (skill || first || second) && SkillInput.request(skill ? 0 : first ? 1 : 2)) {
            aiming = false;
            BreachRecoil.fire.aim(false, mc.player.tickCount);
            pressedSlot = -1;
            return;
        }
        SkillInput.tick(mc, live);
        if (SkillInput.occupied()) {
            using = aiming = false;
            pressedSlot = -1;
            BreachRecoil.fire.aim(false, mc.player.tickCount);
            return;
        }
        if (live || ready && phase() == Phase.BUY) {
            if (drop && !using) {
                if (state.contains("swapId")) send(Action.SWAP, state.getInt("swapId"));
                else if (state.getBoolean("carrier")) send(Action.DROP, 0);
            }
            if (gear) send(Action.DROP_GEAR, 0);
        }
        if (live && reload) reload();
        if (ready && inspect && state.getInt("gun") >= 0) BioGunClientAnimState.triggerInspect(mc.player.getUUID());
        boolean pressed = KEYS[5].isDown();
        if (!pressed) waitRelease = false;
        if (using && mc.player.getInventory().selected != holdSlot) waitRelease = pressed;
        boolean eligible = phase() == Phase.LIVE ? state.getBoolean("carrier") && state.getInt("site") != 0
                : phase() == Phase.ARMED && !state.getBoolean("attack") && state.getBoolean("near");
        boolean hold = live && eligible && pressed && !waitRelease;
        if (hold && !using) holdSlot = mc.player.getInventory().selected;
        boolean ads = ready && !hold && canAim() && !drawing(mc.player) && BioGunClientAnimState.isLocalAdsHeld();
        BreachRecoil.fire.aim(ads, mc.player.tickCount);
        if (hold != using || (hold && mc.player.tickCount % 3 == 0)) send(Action.INTERACT, hold ? 1 : 0);
        if (ads != aiming || (ads && mc.player.tickCount % 4 == 0)) send(Action.AIM, ads ? 1 : 0);
        using = hold;
        aiming = ads;
        trigger(mc, live && !reload && !gear && !drop && mc.screen == null
                && !org.agmas.noellesroles.vehicle.client.MechClient.usingWeapons());
    }
}
