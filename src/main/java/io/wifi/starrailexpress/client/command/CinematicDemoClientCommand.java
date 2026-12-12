package io.wifi.starrailexpress.client.command;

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
        source.sendFeedback(Component.literal("已启动 4 秒巡礼；另可用 /sre_cinematic settlement | blackout | otherworld | gun 预览高阶演出")
                .withStyle(ChatFormatting.GOLD));
        return 1;
    }

    private static int toggle(FabricClientCommandSource source) {
        SREClientConfig cfg = SREClientConfig.instance();
        cfg.cinematicFeel = !cfg.cinematicFeel;
        SREClientConfig.HANDLER.save();
        if (cfg.cinematicFeel) {
            source.sendFeedback(Component.literal("电影感表现增强：已开启").withStyle(ChatFormatting.GREEN));
        } else {
            source.sendFeedback(Component.literal("电影感表现增强：已关闭（已恢复原版反馈，便于A/B对比）")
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
        source.sendFeedback(Component.literal("已预览：高处落地缓冲与尘埃").withStyle(ChatFormatting.AQUA));
        return 1;
    }

    private static int previewHit(FabricClientCommandSource source) {
        ensureEnabledWithHint(source);
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            mc.player.swing(InteractionHand.MAIN_HAND);
        }
        CinematicFeelClient.onMeleeHit(null);
        source.sendFeedback(Component.literal("已预览：近战 45ms 顿帧 + 血雾重击").withStyle(ChatFormatting.RED));
        return 1;
    }

    private static int previewGun(FabricClientCommandSource source) {
        ensureEnabledWithHint(source);
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            CinematicFeelClient.onGunFire(mc.player);
        }
        source.sendFeedback(Component.literal("已预览：开枪瞬时脉冲、残烟与 15 级枪口瞬态动态点光源").withStyle(ChatFormatting.AQUA));
        return 1;
    }

    private static int previewKill(FabricClientCommandSource source) {
        ensureEnabledWithHint(source);
        CinematicFeelClient.onKillConfirmed(0.95f);
        source.sendFeedback(Component.literal("已预览：处决斜向刀光与深绯红暗角").withStyle(ChatFormatting.DARK_RED));
        return 1;
    }

    private static int previewFinisher(FabricClientCommandSource source) {
        ensureEnabledWithHint(source);
        CinematicFeelClient.onRoundFinishing();
        source.sendFeedback(Component.literal("已预览：终局绝杀宽银幕推镜").withStyle(ChatFormatting.GOLD));
        return 1;
    }

    private static int previewBlackout(FabricClientCommandSource source) {
        ensureEnabledWithHint(source);
        BlackoutCinematicClient.triggerPreview(160);
        source.sendFeedback(Component.literal("已预览 8 秒【停电】演出：双段跳闸闪烁 + 电火花 + 应急红灯呼吸动态微光")
                .withStyle(ChatFormatting.RED));
        return 1;
    }

    private static int previewOtherworld(FabricClientCommandSource source) {
        ensureEnabledWithHint(source);
        SackGhostRealmFx.triggerPreview(90);
        source.sendFeedback(Component.literal("已预览 4.5 秒【里世界】演出：径向空间撕裂波纹进场 + OpenAL 低通闷音 + 坍缩退出")
                .withStyle(ChatFormatting.DARK_PURPLE));
        return 1;
    }

    private static int previewJoin(FabricClientCommandSource source) {
        ensureEnabledWithHint(source);
        net.exmo.sre.loading.WorldJoinProgressHud.triggerPreview();
        source.sendFeedback(Component.literal("已预览：顶部悬浮星轨进服进度条").withStyle(ChatFormatting.GOLD));
        return 1;
    }

    private static int openCrosshairStudio(FabricClientCommandSource source) {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        mc.tell(() -> mc.setScreen(new io.wifi.starrailexpress.client.gui.screen.crosshair.CrosshairEditorScreen(null)));
        return 1;
    }

    private static int previewSettlement(FabricClientCommandSource source, boolean killerMvp) {
        SettlementClient.startLocalPreview(killerMvp);
        source.sendFeedback(Component.literal("已启动重做后的【午夜列车暗场聚光灯结算舞台】预览（长按 Enter 可提前退出）")
                .withStyle(ChatFormatting.GOLD));
        return 1;
    }

    private static void ensureEnabledWithHint(FabricClientCommandSource source) {
        SREClientConfig cfg = SREClientConfig.instance();
        if (!cfg.cinematicFeel) {
            cfg.cinematicFeel = true;
            SREClientConfig.HANDLER.save();
            source.sendFeedback(Component.literal("已自动开启电影感表现增强以便预览").withStyle(ChatFormatting.GRAY));
        }
    }
}
