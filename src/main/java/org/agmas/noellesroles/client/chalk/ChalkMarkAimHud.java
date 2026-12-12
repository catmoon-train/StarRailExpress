package org.agmas.noellesroles.client.chalk;

import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.utils.client.betterrender.FakeGuiGraphics;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.client.event.CommonHudRenderCallback;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import org.agmas.noellesroles.client.hud.UnifiedSkillHud;
import org.agmas.noellesroles.game.roles.innocence.chalk_master.ChalkColor;
import org.agmas.noellesroles.game.roles.innocence.chalk_master.ChalkMark;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role_data.innocence.ChalkMasterRoleData;

import java.util.Locale;

@Environment(EnvType.CLIENT)
public final class ChalkMarkAimHud {

    private ChalkMarkAimHud() {
    }

    public static void register() {
        CommonHudRenderCallback.EVENT.register((graphics, delta) -> renderAimHud(graphics));
        RoleHudRenderCallback.EVENT.register(ModRoles.CHALK_MASTER_ID, (graphics, delta) -> renderRoleColorHud(graphics));
    }

    private static void renderAimHud(FakeGuiGraphics graphics) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.screen != null
                || !mc.options.getCameraType().isFirstPerson()
                || mc.player.isSpectator()) {
            return;
        }
        ChalkMark mark = ChalkClientManager.findAimedSpecialMark(mc);
        if (mark == null) {
            return;
        }
        long now = mc.level.getGameTime();
        String remainText = String.format(Locale.ROOT, "%.1f", mark.remainingSeconds(now));
        Component title = Component.translatable(
                "hud.noellesroles.chalk.aim_title",
                Component.translatable("item.noellesroles." + mark.type().itemId()),
                remainText).withColor(mark.type().glowColor());
        Component effectDesc = Component.translatable(mark.type().aimEffectKey())
                .withStyle(ChatFormatting.GRAY);

        int cx = graphics.guiWidth() / 2;
        int cy = graphics.guiHeight() / 2 + 18;
        graphics.drawCenteredString(mc.font, title, cx, cy, 0xFFFFFFFF);
        graphics.drawCenteredString(mc.font, effectDesc, cx, cy + mc.font.lineHeight + 2, 0xFFCCCCCC);
    }

    private static void renderRoleColorHud(FakeGuiGraphics graphics) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.player.isSpectator()) {
            return;
        }
        ChalkMasterRoleData data = RoleData.getNullable(ChalkMasterRoleData.class, mc.player);
        if (data == null) {
            return;
        }
        ChalkColor current = data.getSelectedColor();
        Component status = Component.translatable(
                "hud.noellesroles.chalk_master.status",
                current.displayName(),
                String.valueOf(data.unlockedCount()),
                String.valueOf(ChalkColor.values().length));
        Component switchTip = Component.translatable("hud.noellesroles.chalk_master.switch_tip")
                .withStyle(ChatFormatting.GRAY);

        int screenW = graphics.guiWidth();
        int screenH = graphics.guiHeight();
        int bottomY = UnifiedSkillHud.getExtraContentBottomY(screenH, mc.font.lineHeight);

        graphics.drawString(mc.font, switchTip, screenW - mc.font.width(switchTip) - 10, bottomY, 0xFFAAAAAA);
        graphics.drawString(mc.font, status, screenW - mc.font.width(status) - 10,
                bottomY - mc.font.lineHeight - 2, 0xFFFFFFFF);
    }
}
