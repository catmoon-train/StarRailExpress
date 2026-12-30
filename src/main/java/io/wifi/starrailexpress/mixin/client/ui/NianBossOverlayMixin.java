package io.wifi.starrailexpress.mixin.client.ui;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.BossHealthOverlay;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import java.util.Map;
import java.util.UUID;

/** 原版首领条从 y=3 开始，会盖住列车倒计时和本人的虚拟血量（y=6..35）。 */
@Mixin(BossHealthOverlay.class)
abstract class NianBossOverlayMixin {
    @Shadow @Final private Map<UUID, LerpingBossEvent> events;

    @WrapMethod(method = "render")
    private void sre$placeNianBars(GuiGraphics graphics, Operation<Void> original) {
        boolean nian = false;
        for (var event : events.values()) {
            if (event.getName().getContents() instanceof TranslatableContents text
                    && text.getKey().equals("message.sre.nianshou.boss")) {
                nian = true;
                break;
            }
        }
        if (!nian) {
            original.call(graphics);
            return;
        }
        // 保留原版的首领条、平滑扣血与条数上限。小屏只在多行快压到准星时缩小。
        float scale = Math.clamp((graphics.guiHeight() / 2f - 48) / (19 * events.size()), .5f, 1f);
        var pose = graphics.pose();
        pose.pushPose();
        try {
            pose.translate(graphics.guiWidth() * (1 - scale) / 2, 38, 0);
            pose.scale(scale, scale, 1);
            original.call(graphics);
        } finally {
            pose.popPose();
        }
    }
}
