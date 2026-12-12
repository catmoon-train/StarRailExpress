package io.wifi.starrailexpress.content.vote.client;

import io.wifi.starrailexpress.client.gui.screen.gamemode.draft.BanPickScreen;
import io.wifi.starrailexpress.client.gui.screen.gamemode.draft.BlindAuctionScreen;
import io.wifi.starrailexpress.client.gui.screen.gamemode.draft.DualPocketScreen;
import io.wifi.starrailexpress.client.gui.screen.gamemode.draft.PassThePackScreen;
import io.wifi.starrailexpress.client.gui.screen.gamemode.draft.SpecialDraftScreen;
import io.wifi.starrailexpress.client.gui.screen.gamemode.draft.WhiteElephantScreen;
import io.wifi.starrailexpress.client.gui.screen.gamemode.role_rotation.RoleSelectionScreenFactory;
import io.wifi.starrailexpress.network.packet.BanPickSyncS2CPacket;
import io.wifi.starrailexpress.network.packet.BlindAuctionSyncS2CPacket;
import io.wifi.starrailexpress.network.packet.DualPocketSyncS2CPacket;
import io.wifi.starrailexpress.network.packet.PassThePackSyncS2CPacket;
import io.wifi.starrailexpress.network.packet.WhiteElephantSyncS2CPacket;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.PauseScreen;

import java.util.function.Supplier;

public final class SpecialDraftClientReceiver {

    private SpecialDraftClientReceiver() {
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(BanPickSyncS2CPacket.TYPE, (payload, context) -> {
            Minecraft mc = context.client();
            mc.execute(() -> {
                SpecialDraftClientCache.updateBanPick(payload);
                syncScreen(mc, payload.active(), BanPickScreen.class, BanPickScreen::new);
            });
        });

        ClientPlayNetworking.registerGlobalReceiver(PassThePackSyncS2CPacket.TYPE, (payload, context) -> {
            Minecraft mc = context.client();
            mc.execute(() -> {
                SpecialDraftClientCache.updatePassThePack(payload);
                syncScreen(mc, payload.active(), PassThePackScreen.class, PassThePackScreen::new);
            });
        });

        ClientPlayNetworking.registerGlobalReceiver(WhiteElephantSyncS2CPacket.TYPE, (payload, context) -> {
            Minecraft mc = context.client();
            mc.execute(() -> {
                SpecialDraftClientCache.updateWhiteElephant(payload);
                syncScreen(mc, payload.active(), WhiteElephantScreen.class, WhiteElephantScreen::new);
            });
        });

        ClientPlayNetworking.registerGlobalReceiver(BlindAuctionSyncS2CPacket.TYPE, (payload, context) -> {
            Minecraft mc = context.client();
            mc.execute(() -> {
                SpecialDraftClientCache.updateBlindAuction(payload);
                syncScreen(mc, payload.active(), BlindAuctionScreen.class, BlindAuctionScreen::new);
            });
        });

        ClientPlayNetworking.registerGlobalReceiver(DualPocketSyncS2CPacket.TYPE, (payload, context) -> {
            Minecraft mc = context.client();
            mc.execute(() -> {
                DualPocketClientCache.update(payload);
                if ((!payload.active() || payload.locked()) && mc.screen instanceof DualPocketScreen) {
                    mc.setScreen(null);
                }
            });
        });
    }

    private static <T extends SpecialDraftScreen> void syncScreen(Minecraft mc, boolean active,
            Class<T> expectedScreen, Supplier<T> factory) {
        if (active) {
            if (expectedScreen.isInstance(mc.screen)) {
                return;
            }
            if (!RoleSelectionScreenFactory.canShowNow()) {
                return;
            }
            if (mc.screen == null || mc.screen instanceof ChatScreen || mc.screen instanceof PauseScreen
                    || mc.screen instanceof SpecialDraftScreen) {
                mc.setScreen(factory.get());
            }
        } else if (expectedScreen.isInstance(mc.screen)) {
            mc.setScreen(null);
        }
    }
}
