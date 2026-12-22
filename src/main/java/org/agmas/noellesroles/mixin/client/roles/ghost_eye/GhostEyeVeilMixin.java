package org.agmas.noellesroles.mixin.client.roles.ghost_eye;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.client.hud.roles.GhostEyeHud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 在世界与界面之间铺一层缓慢起伏的红晕，光影包接管光照贴图时也保留诡域色调。 */
@Mixin(Gui.class)
public abstract class GhostEyeVeilMixin {
    @Inject(method = "render", at = @At("HEAD"))
    private void noellesroles$crimsonVeil(GuiGraphics gui, DeltaTracker delta, CallbackInfo ci) {
        var player = Minecraft.getInstance().player;
        if (!GhostEyeHud.inDomain() || player == null) return;
        float time = player.tickCount + delta.getGameTimeDeltaPartialTick(false);
        int edge = (84 + (int) (12 * Mth.sin(time * 0.14F))) << 24 | 0x8A000B;
        int center = 0x24BB0409;
        int height = gui.guiHeight();
        gui.fillGradient(0, 0, gui.guiWidth(), height / 2, edge, center);
        gui.fillGradient(0, height / 2, gui.guiWidth(), height, center, edge);
    }
}
