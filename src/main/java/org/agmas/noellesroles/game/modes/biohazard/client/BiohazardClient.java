package org.agmas.noellesroles.game.modes.biohazard.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.event.client.CommonInstinctEvents;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.util.TrueFalseAndCustomResult;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.KeyMapping;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.game.modes.biohazard.network.BiohazardPayloads;
import org.agmas.noellesroles.game.modes.biohazard.roguelike.BiohazardCardId;
import org.agmas.noellesroles.game.modes.biohazard.role.BiohazardRoles;
import org.lwjgl.glfw.GLFW;

@Environment(EnvType.CLIENT)
public final class BiohazardClient {
    private static boolean initialized = false;
    private static KeyMapping keyOpenDraft;
    private static KeyMapping keyReloadGun;

    private BiohazardClient() {}

    public static void initialize() {
        if (initialized) {
            return;
        }
        initialized = true;

        BiohazardClientState.installBridges();
        BioGun3DRenderer.register();
        BiohazardWorldFxRenderer.register();

        keyOpenDraft = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.noellesroles.bio_draft",
                InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_H,
                "category.noellesroles.biohazard"));
        keyReloadGun = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.noellesroles.bio_reload",
                InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_R,
                "category.noellesroles.biohazard"));

        registerNetworkReceivers();
        registerHudAndTick();
        registerInstinctHighlights();
    }

    private static void registerNetworkReceivers() {
        ClientPlayNetworking.registerGlobalReceiver(BiohazardPayloads.BioGunShotFxS2CPayload.ID, (payload, ctx) ->
                ctx.client().execute(() -> BiohazardClientState.onGunShotFx(payload)));

        ClientPlayNetworking.registerGlobalReceiver(BiohazardPayloads.BioReloadStateS2CPayload.ID, (payload, ctx) ->
                ctx.client().execute(() -> BiohazardClientState.onReloadState(payload)));

        ClientPlayNetworking.registerGlobalReceiver(BiohazardPayloads.BioHitFeedbackS2CPayload.ID, (payload, ctx) ->
                ctx.client().execute(() -> BiohazardClientState.onHitFeedback(payload)));

        ClientPlayNetworking.registerGlobalReceiver(BiohazardPayloads.BioStateSyncS2CPayload.ID, (payload, ctx) ->
                ctx.client().execute(() -> BiohazardClientState.onStateSync(payload)));

        ClientPlayNetworking.registerGlobalReceiver(BiohazardPayloads.BioIntroCueS2CPayload.ID, (payload, ctx) ->
                ctx.client().execute(() -> BiohazardIntroClient.onIntroCue(payload)));

        ClientPlayNetworking.registerGlobalReceiver(BiohazardPayloads.BioDraftOfferS2CPayload.ID, (payload, ctx) ->
                ctx.client().execute(() -> BiohazardClientState.onDraftOffer(payload)));

        ClientPlayNetworking.registerGlobalReceiver(BiohazardPayloads.BioZoneMarkerS2CPayload.ID, (payload, ctx) ->
                ctx.client().execute(() -> BiohazardClientState.onZoneMarkers(payload)));
    }

    private static void registerHudAndTick() {
        HudRenderCallback.EVENT.register(BiohazardHudRenderer::render);

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null || !BiohazardClientState.isActive()) {
                return;
            }
            while (keyOpenDraft.consumeClick()) {
                BiohazardPayloads.BioDraftOfferS2CPayload offer = BiohazardClientState.currentOffer();
                if (offer != null && client.screen == null) {
                    client.setScreen(new BiohazardDraftScreen(offer));
                }
            }
            while (keyReloadGun.consumeClick()) {
                BiohazardClientState.requestManualReload();
            }
        });

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            BiohazardClientState.reset();
            BiohazardIntroClient.reset();
        });
    }

    private static void registerInstinctHighlights() {
        CommonInstinctEvents.ALIVE_COMMON_AFTER_EVENT.register((self, target, isInstinctEnabled) -> {
            if (!BiohazardClientState.isActive() || self == null || !(target instanceof Player tp) || tp == self) {
                return TrueFalseAndCustomResult.pass();
            }
            if (!GameUtils.isPlayerAliveAndSurvival(tp)) {
                return TrueFalseAndCustomResult.pass();
            }
            SREGameWorldComponent gwc = SREGameWorldComponent.KEY.get(self.level());
            boolean selfInf = gwc.isRole(self, BiohazardRoles.BIO_INFECTED) || gwc.isRole(self, BiohazardRoles.BIO_TERMINATOR);
            boolean targetInf = gwc.isRole(tp, BiohazardRoles.BIO_INFECTED) || gwc.isRole(tp, BiohazardRoles.BIO_TERMINATOR);

            if (selfInf && !targetInf) {
                boolean climax = BiohazardClientState.phase() == 3;
                boolean pulse = BiohazardClientState.isBlackoutPulse();
                boolean stalk = BiohazardClientState.ownedCards().contains(BiohazardCardId.Z_PHANTOM_STALK);
                if (climax || pulse || (stalk && self.distanceToSqr(tp) <= 22.0D * 22.0D)) {
                    return TrueFalseAndCustomResult.custom(0xFFE63946);
                }
            } else if (gwc.isRole(self, BiohazardRoles.BIO_GHOST_HUNTER) && targetInf
                    && self.distanceToSqr(tp) <= 18.0D * 18.0D) {
                return TrueFalseAndCustomResult.custom(0xFF38E8C6);
            }
            return TrueFalseAndCustomResult.pass();
        });
    }
}
