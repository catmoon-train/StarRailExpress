/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package org.agmas.noellesroles.client.hud.roles;

import org.agmas.noellesroles.client.hud.UnifiedSkillHud;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import org.agmas.noellesroles.content.entity.NiaoshoushouMissileEntity;
import org.agmas.noellesroles.role.ModRoles;

/** 巡飞弹操控提示 HUD。 */
public final class NiaoshoushouHud {
    private NiaoshoushouHud() {
    }

    public static void register() {
        RoleHudRenderCallback.EVENT.register(ModRoles.NIAOSHOU_SHOU_ID, (graphics, deltaTracker) -> {
            Minecraft client = Minecraft.getInstance();
            if (!(client.getCameraEntity() instanceof NiaoshoushouMissileEntity)) {
                return;
            }

            var font = client.font;
            int right = graphics.guiWidth() - 10;
            int bottomY = UnifiedSkillHud.getExtraContentBottomY(graphics.guiHeight(), font.lineHeight);
            int lineStep = font.lineHeight + 1;

            Component missile = Component.translatable("hud.noellesroles.niaoshoushou.missile");
            graphics.drawString(font, missile, right - font.width(missile), bottomY - lineStep, 0xFFFF8A45);
            Component controls = Component.translatable("hud.noellesroles.niaoshoushou.controls");
            graphics.drawString(font, controls, right - font.width(controls), bottomY, 0xFFFFFFFF);
        });
    }
}
