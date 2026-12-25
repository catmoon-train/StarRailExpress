package org.agmas.noellesroles.client.emote;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.wifi.starrailexpress.cca.SREPlayerSkinsComponent;
import io.wifi.starrailexpress.event.client.OnGameFinishedClient;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.agmas.noellesroles.client.motion.Ease;
import org.agmas.noellesroles.client.motion.PlayerMotion;
import org.agmas.noellesroles.client.motion.PoseClip;
import org.agmas.noellesroles.client.screen.EmoteWheelScreen;
import org.agmas.noellesroles.emote.EmoteCatalog;
import org.agmas.noellesroles.emote.EmoteCooldowns;
import org.agmas.noellesroles.emote.EmoteNetwork;
import org.agmas.noellesroles.emote.EmoteWheel;
import org.lwjgl.glfw.GLFW;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;

public final class EmoteClient {
    public static final KeyMapping KEY = new KeyMapping("key.noellesroles.emote_wheel", GLFW.GLFW_KEY_PERIOD,
            "category.starrailexpress.keybinds");
    private record Sticker(EmoteCatalog.Entry entry, long start) {}
    private static final int LIFE = 40;
    private static final Map<AbstractClientPlayer, Sticker> STICKERS = new IdentityHashMap<>();
    private static final Map<String, PoseClip> CLIPS = new HashMap<>();
    private static final EmoteCooldowns COOLDOWNS = new EmoteCooldowns();
    private static long clock;
    private static boolean worldPass;

    private EmoteClient() {}

    public static void register() {
        KeyBindingHelper.registerKeyBinding(KEY);
        for (var entry : EmoteCatalog.all()) {
            if (entry.kind() == EmoteCooldowns.Kind.ACTION) CLIPS.put(entry.id(), EmoteClips.build(entry));
        }
        ClientPlayNetworking.registerGlobalReceiver(EmoteNetwork.Played.TYPE, (msg, ctx) -> play(ctx.client(), msg));
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (!mc.isPaused()) clock++;
            if (!STICKERS.isEmpty()) STICKERS.entrySet().removeIf(e -> clock - e.getValue().start >= LIFE
                    || e.getKey().level() != mc.level || !EmoteNetwork.canPlay(e.getKey()));
            while (KEY.consumeClick()) {
                if (mc.screen == null && mc.getOverlay() == null && EmoteNetwork.canPlay(mc.player)
                        && ClientPlayNetworking.canSend(EmoteNetwork.Request.TYPE)) mc.setScreen(new EmoteWheelScreen());
            }
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> {
            STICKERS.clear();
            COOLDOWNS.clear();
        });
        OnGameFinishedClient.EVENT.register(STICKERS::clear);
        WorldRenderEvents.BEFORE_ENTITIES.register(ctx -> worldPass = true);
        WorldRenderEvents.AFTER_ENTITIES.register(ctx -> worldPass = false);
        // 第一人称看不到自己的头顶，只在收到服务端确认后给本人显示同一张小贴图。
        HudRenderCallback.EVENT.register((g, delta) -> {
            if (STICKERS.isEmpty()) return;
            Minecraft mc = Minecraft.getInstance();
            var own = STICKERS.get(mc.player);
            if (own != null && !mc.options.hideGui && mc.getCameraEntity() == mc.player && mc.options.getCameraType().isFirstPerson()) {
                g.blit(own.entry.texture(), g.guiWidth() / 2 - 10, g.guiHeight() / 2 - 46, 0, 0, 20, 20, 20, 20);
            }
        });
    }

    public static EmoteWheel wheel() {
        var player = Minecraft.getInstance().player;
        return player == null ? EmoteWheel.DEFAULT : EmoteWheel.load(SREPlayerSkinsComponent.KEY.get(player).getEquippedSkin(EmoteWheel.KEY));
    }

    public static long remaining(EmoteCooldowns.Kind kind) {
        var player = Minecraft.getInstance().player;
        return player == null ? 0 : COOLDOWNS.remaining(player.getUUID(), kind, clock);
    }

    static PoseClip clip(String id) { return CLIPS.get(id); }

    public static void request(boolean equip, int slot, String id) {
        var player = Minecraft.getInstance().player;
        if (player == null || !ClientPlayNetworking.canSend(EmoteNetwork.Request.TYPE)) return;
        if (!id.isEmpty() && !EmoteCatalog.owned(player, id)) return;
        if (!equip && (id.isEmpty() || !EmoteNetwork.canPlay(player) || remaining(EmoteCatalog.get(id).kind()) > 0)) return;
        ClientPlayNetworking.send(new EmoteNetwork.Request(equip, slot, id));
    }

    private static void play(Minecraft mc, EmoteNetwork.Played msg) {
        var entry = EmoteCatalog.get(msg.id());
        if (entry == null || mc.level == null || !(mc.level.getEntity(msg.actor()) instanceof AbstractClientPlayer actor)) return;
        if (actor == mc.player) COOLDOWNS.use(actor.getUUID(), entry.kind(), clock);
        if (!EmoteNetwork.canPlay(actor) || mc.player == null || actor.isInvisibleTo(mc.player)) return;
        if (entry.kind() == EmoteCooldowns.Kind.ACTION) PlayerMotion.play(msg.actor(), clip(msg.id()), 1);
        else STICKERS.put(actor, new Sticker(entry, clock));
    }

    /** 只跟随已被实际绘制的玩家，保留深度测试，不进入物品栏、皮肤预览和轮廓描边。 */
    public static void aboveHead(AbstractClientPlayer player, float partial, PoseStack stack, MultiBufferSource buffers) {
        if (!worldPass || STICKERS.isEmpty()) return;
        var sticker = STICKERS.get(player);
        if (sticker == null) return;
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || !EmoteNetwork.canPlay(player) || player.isInvisibleTo(mc.player)) return;
        float age = clock - sticker.start + partial;
        float size = .34f * Ease.OUT_BACK.between(0, 5, age) * (1 - Ease.SMOOTH.between(LIFE - 6, LIFE, age));
        if (size <= 0) return;
        stack.pushPose();
        try {
            // 头顶渲染高度较初版整体压低 15%。
            stack.translate(0, player.getBbHeight() + (.91 + .08 * age / LIFE) * .85, 0);
            stack.mulPose(mc.gameRenderer.getMainCamera().rotation());
            var out = buffers.getBuffer(RenderType.entityTranslucentEmissive(sticker.entry.texture(), false));
            vertex(out, stack.last(), -size, size, 0, 0);
            vertex(out, stack.last(), -size, -size, 0, 1);
            vertex(out, stack.last(), size, -size, 1, 1);
            vertex(out, stack.last(), size, size, 1, 0);
        } finally {
            stack.popPose();
        }
    }

    private static void vertex(VertexConsumer out, PoseStack.Pose pose, float x, float y, int u, int v) {
        out.addVertex(pose, x, y, 0).setColor(-1).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, 0, 1);
    }
}
