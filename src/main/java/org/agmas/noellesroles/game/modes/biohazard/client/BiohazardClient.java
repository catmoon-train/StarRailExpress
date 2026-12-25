package org.agmas.noellesroles.game.modes.biohazard.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.event.client.ClientGameplayEvents;
import io.wifi.starrailexpress.event.client.CommonInstinctEvents;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.rules.ChatHudRules;
import io.wifi.starrailexpress.util.TrueFalseAndCustomResult;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.KeyMapping;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.game.modes.biohazard.BiohazardGameMode;
import org.agmas.noellesroles.game.modes.breach.client.BreachClient;
import org.agmas.noellesroles.game.modes.biohazard.content.BioGunItem;
import org.agmas.noellesroles.game.modes.biohazard.network.BiohazardPayloads;
import org.agmas.noellesroles.game.modes.biohazard.role.BiohazardRoles;
import org.lwjgl.glfw.GLFW;

@Environment(EnvType.CLIENT)
public final class BiohazardClient {
    private static boolean initialized = false;
    private static KeyMapping keyOpenDraft;
    private static KeyMapping keyReloadGun;
    private static KeyMapping keyInspectGun;

    private BiohazardClient() {}

    public static void initialize() {
        if (initialized) {
            return;
        }
        initialized = true;

        BiohazardClientState.installBridges();
        ChatHudRules.canUseChatHudPlayer.add(player -> player != null
                && SREGameWorldComponent.KEY.get(player.level()).getGameMode() instanceof BiohazardGameMode);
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
        keyInspectGun = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.noellesroles.bio_inspect",
                InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_V,
                "category.noellesroles.biohazard"));

        registerNetworkReceivers();
        registerHudAndTick();
        registerInstinctHighlights();
        registerSreRenderOverrides();
    }

    /**
     * 生化枪自带准星与冷却音效，因此让出本模组的准星、并抑制本模组的冷却结束提示音。
     *
     * <p>
     * 走 {@link ClientGameplayEvents} 扩展点而不是往本模组类里注入 mixin：
     * 注入自有代码会让两边耦合成硬依赖，改一处签名就可能炸另一边。
     */
    private static void registerSreRenderOverrides() {
        ClientGameplayEvents.ALLOW_CROSSHAIR_RENDER.register(player ->
                !(player != null && !player.isSpectator()
                        && player.getMainHandItem().getItem() instanceof BioGunItem));

        ClientGameplayEvents.SUPPRESS_COOLDOWN_END_SOUND.register((player, current, previous) ->
                (current != null && current.getItem() instanceof BioGunItem)
                        || (previous != null && previous.getItem() instanceof BioGunItem));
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

        ClientPlayNetworking.registerGlobalReceiver(BiohazardPayloads.BioTacticalCueS2CPayload.ID, (payload, ctx) ->
                ctx.client().execute(() -> BiohazardClientState.onTacticalCue(payload)));
    }

    private static void registerHudAndTick() {
        HudRenderCallback.EVENT.register(BiohazardHudRenderer::render);

        ClientGameplayEvents.WORLD_FOV.register((player, fov, partial) -> {
            if (player == null || !(player.getMainHandItem().getItem() instanceof BioGunItem gunItem)) {
                return fov;
            }
            float ads = BioGunClientAnimState.localAdsProgress();
            if (ads <= 0.002F) {
                return fov;
            }
            float inv = 1.0F - ads;
            float eased = 1.0F - inv * inv * inv;
            float zoom = BreachClient.active() ? 1F : gunItem.spec().adsZoomFovMult();
            return fov * Mth.lerp(eased, 1.0F, zoom);
        });

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null) {
                BioGunClientAnimState.resetAds();
                return;
            }
            ItemStack held = client.player.getMainHandItem();
            if (held.getItem() instanceof BioGunItem gunItem && client.screen == null && client.isWindowActive()
                    && client.player.isAlive() && !client.player.isSpectator()
                    && !org.agmas.noellesroles.vehicle.client.MechClient.usingWeapons()) {
                BioGunClientAnimState.tickAds(gunItem.spec(), client.player.getInventory().selected, client.options.keyUse.isDown());
                if (BioGunClientAnimState.isLocalAdsHeld() && client.player.isSprinting()) {
                    client.player.setSprinting(false);
                }
                if (!BreachClient.active() && gunItem.spec().fullAuto && client.options.keyAttack.isDown()) {
                    BiohazardClientState.handleLeftClickFire(client.player, held, gunItem, false);
                }
            } else {
                BioGunClientAnimState.resetAds();
            }

            while (keyReloadGun.consumeClick()) {
                if (!BreachClient.active()) BiohazardClientState.requestManualReload();
            }
            while (keyInspectGun.consumeClick()) {
                if (!BreachClient.active()) BiohazardClientState.requestWeaponInspect();
            }

            if (BreachClient.active()) {
                if (client.screen instanceof BioStrainScreen || client.screen instanceof BiohazardDraftScreen) {
                    client.setScreen(null);
                }
                return;
            }
            boolean choosing = BiohazardClientState.strainSeconds() > 0 && !client.player.isSpectator();
            if (!choosing && client.screen instanceof BioStrainScreen) client.setScreen(null);
            if (choosing && (client.screen == null || client.screen instanceof BiohazardDraftScreen)) {
                int players = switch (BiohazardClientState.scaleTier()) {
                    case 1 -> 24;
                    case 2 -> 32;
                    default -> 12;
                };
                client.setScreen(new BioStrainScreen(BiohazardClientState.mother(), players));
            }
            if (!BiohazardClientState.isActive()) {
                return;
            }
            while (keyOpenDraft.consumeClick()) {
                BiohazardPayloads.BioDraftOfferS2CPayload offer = BiohazardClientState.currentOffer();
                if (offer != null && client.screen == null) {
                    client.setScreen(new BiohazardDraftScreen(offer));
                }
            }
        });

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            BiohazardClientState.reset();
            BiohazardIntroClient.reset();
        });
    }

    static final int CIVILIAN_COLOR = 0xFF42E5E1;
    static final int HERO_COLOR = 0xFFFFCC54;

    public static boolean hiddenFromInstinct(Player target) {
        return BiohazardClientState.isActive()
                && (target.isInvisible() || target.hasEffect(net.minecraft.world.effect.MobEffects.INVISIBILITY));
    }

    private static void registerInstinctHighlights() {
        CommonInstinctEvents.ALIVE_COMMON_BEFORE_EVENT.register((self, target, isInstinctEnabled) -> {
            if (!BiohazardClientState.isActive() || self == null || !(target instanceof Player tp)) {
                return TrueFalseAndCustomResult.pass();
            }
            if (tp == self) return TrueFalseAndCustomResult.pass();
            SREGameWorldComponent gwc = SREGameWorldComponent.KEY.get(self.level());
            boolean selfInf = gwc.isRole(self, BiohazardRoles.BIO_INFECTED) || gwc.isRole(self, BiohazardRoles.BIO_TERMINATOR);
            boolean targetInf = gwc.isRole(tp, BiohazardRoles.BIO_INFECTED) || gwc.isRole(tp, BiohazardRoles.BIO_TERMINATOR);
            if (targetInf && (gwc.isRole(self, BiohazardRoles.BIO_HUMAN)
                    || gwc.isRole(self, BiohazardRoles.BIO_GHOST_HUNTER)
                    || gwc.isRole(self, BiohazardRoles.BIO_ARMOR_HERO))) {
                return TrueFalseAndCustomResult.disallow();
            }
            if (selfInf && !targetInf && GameUtils.isPlayerAliveAndSurvival(tp)
                    && (isInstinctEnabled || BiohazardClientState.phase() == 3 || BiohazardClientState.isBlackoutPulse())) {
                if (gwc.isRole(tp, BiohazardRoles.BIO_HUMAN)) return TrueFalseAndCustomResult.custom(CIVILIAN_COLOR);
                if (gwc.isRole(tp, BiohazardRoles.BIO_GHOST_HUNTER) || gwc.isRole(tp, BiohazardRoles.BIO_ARMOR_HERO)) return TrueFalseAndCustomResult.custom(HERO_COLOR);
            }
            return TrueFalseAndCustomResult.pass();
        });
    }
}
