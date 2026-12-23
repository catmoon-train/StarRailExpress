package org.agmas.noellesroles.client.hud;

import io.wifi.starrailexpress.cca.SREArmorPlayerComponent;
import io.wifi.starrailexpress.client.ui.SRETheme;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.game.roles.killer.dream.DreamHealthComponent;
import org.agmas.noellesroles.game.roles.neutral.rival_blades.RivalBladesRole;

/** 本人虚拟血量：残血显示、数值变化闪烁、掉血时四周红边淡出。 */
@Environment(EnvType.CLIENT)
public final class VirtualHealthHud {
    private static final VirtualHealthHudState STATE = new VirtualHealthHudState();
    private static Player trackedPlayer;

    private VirtualHealthHud() { }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(VirtualHealthHud::tick);
        HudRenderCallback.EVENT.register((graphics, delta) ->
                render(graphics, delta.getGameTimeDeltaPartialTick(true)));
    }

    private static void tick(Minecraft client) {
        Player player = client.player;
        if (player != trackedPlayer || !canRender(client)) {
            STATE.reset();
            trackedPlayer = player;
        }
        if (!canRender(client) || client.isPaused()) {
            return;
        }
        // 上限按组件计算：对立双刀每层护盾会把上限抬高 20 点，用全局上限会让血条比例出错
        DreamHealthComponent health = DreamHealthComponent.KEY.get(player);
        STATE.tick(health.currentHealth(), health.effectiveMaxHealth());
    }

    private static boolean canRender(Minecraft client) {
        if (org.agmas.noellesroles.game.roles.shinjuku.client.ShinjukuClient.state() != null) return false;
        return client.level != null && client.player != null
                && !org.agmas.noellesroles.game.modes.breach.client.BreachClient.active()
                && client.player.isAlive() && !client.player.isSpectator();
    }

    private static void render(GuiGraphics g, float partialTick) {
        Minecraft client = Minecraft.getInstance();
        if (!canRender(client) || client.player != trackedPlayer || client.options.hideGui
                || io.wifi.starrailexpress.client.gui.OpeningPresentationCoordinator.shouldSuppressGameplayHud()) {
            return;
        }
        int width = g.guiWidth();
        int height = g.guiHeight();
        drawDamageEdges(g, width, height, STATE.damageStrength(partialTick));
        // 即便刚发生回血闪烁，回满后也立即隐藏，不能为了动画继续显示满血条。
        if (!STATE.visible()) {
            return;
        }
        DreamHealthComponent selfHealth = DreamHealthComponent.KEY.get(client.player);
        int current = selfHealth.currentHealth();
        int max = selfHealth.effectiveMaxHealth();
        if (current >= max) {
            return;
        }
        int shields = RivalBladesRole.isRivalBlade(client.player)
                ? SREArmorPlayerComponent.KEY.get(client.player).getArmor()
                : -1;
        Component label = Component.translatable("hud.noellesroles.virtual_health", current, max);
        if (shields >= 0) {
            // 对立双刃：虚拟血量右侧补一段剩余护盾层数，方便一眼看到自己还有几层盾。
            ChatFormatting shieldColor = shields > 0 ? ChatFormatting.AQUA : ChatFormatting.GRAY;
            label = Component.empty()
                    .append(label)
                    .append(Component.literal("  "))
                    .append(Component.translatable("hud.noellesroles.virtual_health.shields", shields)
                            .withStyle(shieldColor));
        }
        int barWidth = Math.min(width - 16, Math.max(140, client.font.width(label) + 12));
        int x = (width - barWidth) / 2;
        // 顶部居中那一行是游戏时间（TimeRenderer 从 y=6 开始绘制、带滚动数字与阴影，可见高度约到 16），
        // 虚拟血量必须整体排到它下面：文字 20~29、血条 31~35，仍然在安全时间胶囊（y=36）之上。
        int y = 20;
        boolean flash = STATE.flashing();
        g.drawCenteredString(client.font, label, width / 2, y, flash ? 0xFFFFFFFF : SRETheme.TEXT);
        g.fill(x, y + 11, x + barWidth, y + 15, 0xAA000000);
        int fill = Mth.ceil(barWidth * Mth.clamp(current / (float) max, 0F, 1F));
        g.fill(x, y + 11, x + fill, y + 15, flash ? SRETheme.TEXT : SRETheme.RED);
    }

    /** 分层矩形环由外向内变淡，中心保持透明，不修改原版暗角或后处理状态。 */
    private static void drawDamageEdges(GuiGraphics g, int width, int height, float strength) {
        if (strength <= 0F) {
            return;
        }
        int band = Math.max(1, Math.min(width, height) / 7);
        int strips = Math.min(24, band);
        for (int i = 0; i < strips; i++) {
            int outer = i * band / strips;
            int inner = (i + 1) * band / strips;
            float fade = 1F - i / (float) strips;
            int alpha = (int) (150F * strength * fade * fade);
            int color = (alpha << 24) | 0x00C81818;
            g.fill(outer, outer, width - outer, inner, color);
            g.fill(outer, height - inner, width - outer, height - outer, color);
            g.fill(outer, inner, inner, height - inner, color);
            g.fill(width - inner, inner, width - outer, height - inner, color);
        }
    }
}
