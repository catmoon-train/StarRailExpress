package io.wifi.starrailexpress.client.command;
import io.wifi.utils.SreI18n;

import com.mojang.brigadier.CommandDispatcher;
import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.client.cinematic.BlackoutCinematicClient;
import io.wifi.starrailexpress.client.cinematic.CinematicFeelClient;
import io.wifi.starrailexpress.settlement.client.SettlementClient;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import org.agmas.noellesroles.client.SackGhostRealmFx;

/**
 * 客户端电影感示例巡礼与实时 A/B 开关命令：{@code /sre_cinematic}。
 */
public final class CinematicDemoClientCommand {
    private CinematicDemoClientCommand() {
    }

    public static void register() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> register(dispatcher));
    }

    public static void register(CommandDispatcher<FabricClientCommandSource> dispatcher) {
        dispatcher.register(ClientCommandManager.literal("sre_cinematic")
                .executes(ctx -> startTour(ctx.getSource()))
                .then(ClientCommandManager.literal("tour")
                        .executes(ctx -> startTour(ctx.getSource())))
                .then(ClientCommandManager.literal("toggle")
                        .executes(ctx -> toggle(ctx.getSource())))
                .then(ClientCommandManager.literal("land")
                        .executes(ctx -> previewLand(ctx.getSource())))
                .then(ClientCommandManager.literal("hit")
                        .executes(ctx -> previewHit(ctx.getSource())))
                .then(ClientCommandManager.literal("gun")
                        .executes(ctx -> previewGun(ctx.getSource())))
                .then(ClientCommandManager.literal("kill")
                        .executes(ctx -> previewKill(ctx.getSource())))
                .then(ClientCommandManager.literal("finisher")
                        .executes(ctx -> previewFinisher(ctx.getSource())))
                .then(ClientCommandManager.literal("blackout")
                        .executes(ctx -> previewBlackout(ctx.getSource())))
                .then(ClientCommandManager.literal("otherworld")
                        .executes(ctx -> previewOtherworld(ctx.getSource())))
                .then(ClientCommandManager.literal("join")
                        .executes(ctx -> previewJoin(ctx.getSource())))
                .then(ClientCommandManager.literal("crosshair")
                        .executes(ctx -> openCrosshairStudio(ctx.getSource())))
                .then(ClientCommandManager.literal("settlement")
                        .executes(ctx -> previewSettlement(ctx.getSource(), true))
                        .then(ClientCommandManager.literal("killer")
                                .executes(ctx -> previewSettlement(ctx.getSource(), true)))
                        .then(ClientCommandManager.literal("civilian")
                                .executes(ctx -> previewSettlement(ctx.getSource(), false)))));
    }

    private static int startTour(FabricClientCommandSource source) {
        ensureEnabledWithHint(source);
        CinematicFeelClient.startDemoTour();
        source.sendFeedback(Component.literal(SreI18n.tr("sre.auto.597a2dbcb2a6"))
                .withStyle(ChatFormatting.GOLD));
        return 1;
    }

    private static int toggle(FabricClientCommandSource source) {
        SREClientConfig cfg = SREClientConfig.instance();
        cfg.cinematicFeel = !cfg.cinematicFeel;
        SREClientConfig.HANDLER.save();
        if (cfg.cinematicFeel) {
            source.sendFeedback(Component.literal(SreI18n.tr("sre.auto.3a6682451790")).withStyle(ChatFormatting.GREEN));
        } else {
            source.sendFeedback(Component.literal(SreI18n.tr("sre.auto.aed4c8eec343"))
                    .withStyle(ChatFormatting.YELLOW));
        }
        return 1;
    }

    private static int previewLand(FabricClientCommandSource source) {
        ensureEnabledWithHint(source);
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.level != null) {
            CinematicFeelClient.triggerLanding(mc.player, mc.level, 0.95f, true);
        }
        source.sendFeedback(Component.literal(SreI18n.tr("sre.auto.6549afa592b1")).withStyle(ChatFormatting.AQUA));
        return 1;
    }

    private static int previewHit(FabricClientCommandSource source) {
        ensureEnabledWithHint(source);
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            mc.player.swing(InteractionHand.MAIN_HAND);
        }
        CinematicFeelClient.onMeleeHit(null);
        source.sendFeedback(Component.literal(SreI18n.tr("sre.auto.9ffe9a2eab07")).withStyle(ChatFormatting.RED));
        return 1;
    }

    private static int previewGun(FabricClientCommandSource source) {
        ensureEnabledWithHint(source);
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            CinematicFeelClient.onGunFire(mc.player);
        }
        source.sendFeedback(Component.literal(SreI18n.tr("sre.auto.f6c3d27d8011")).withStyle(ChatFormatting.AQUA));
        return 1;
    }

    private static int previewKill(FabricClientCommandSource source) {
        ensureEnabledWithHint(source);
        CinematicFeelClient.onKillConfirmed(0.95f);
        source.sendFeedback(Component.literal(SreI18n.tr("sre.auto.52771aea92a0")).withStyle(ChatFormatting.DARK_RED));
        return 1;
    }

    private static int previewFinisher(FabricClientCommandSource source) {
        ensureEnabledWithHint(source);
        CinematicFeelClient.onRoundFinishing();
        source.sendFeedback(Component.literal(SreI18n.tr("sre.auto.b4c41d76fb62")).withStyle(ChatFormatting.GOLD));
        return 1;
    }

    private static int previewBlackout(FabricClientCommandSource source) {
        ensureEnabledWithHint(source);
        BlackoutCinematicClient.triggerPreview(160);
        source.sendFeedback(Component.literal(SreI18n.tr("sre.auto.a72e080e7a65"))
                .withStyle(ChatFormatting.RED));
        return 1;
    }

    private static int previewOtherworld(FabricClientCommandSource source) {
        ensureEnabledWithHint(source);
        SackGhostRealmFx.triggerPreview(90);
        source.sendFeedback(Component.literal(SreI18n.tr("sre.auto.648859dceae3"))
                .withStyle(ChatFormatting.DARK_PURPLE));
        return 1;
    }

    private static int previewJoin(FabricClientCommandSource source) {
        ensureEnabledWithHint(source);
        net.exmo.sre.loading.WorldJoinProgressHud.triggerPreview();
        source.sendFeedback(Component.literal(SreI18n.tr("sre.auto.29df2af6d3f2")).withStyle(ChatFormatting.GOLD));
        return 1;
    }

    private static int openCrosshairStudio(FabricClientCommandSource source) {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        mc.tell(() -> mc.setScreen(new io.wifi.starrailexpress.client.gui.screen.crosshair.CrosshairEditorScreen(null)));
        return 1;
    }

    private static int previewSettlement(FabricClientCommandSource source, boolean killerMvp) {
        SettlementClient.startLocalPreview(killerMvp);
        source.sendFeedback(Component.literal(SreI18n.tr("sre.auto.aaa8d9b763d8"))
                .withStyle(ChatFormatting.GOLD));
        return 1;
    }

    private static void ensureEnabledWithHint(FabricClientCommandSource source) {
        SREClientConfig cfg = SREClientConfig.instance();
        if (!cfg.cinematicFeel) {
            cfg.cinematicFeel = true;
            SREClientConfig.HANDLER.save();
            source.sendFeedback(Component.literal(SreI18n.tr("sre.auto.275ed584b6c0")).withStyle(ChatFormatting.GRAY));
        }
    }
}
