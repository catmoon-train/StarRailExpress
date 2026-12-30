package io.wifi.starrailexpress.mixin.client.ui;

import io.wifi.starrailexpress.client.gui.OpeningPresentationCoordinator;
import io.wifi.starrailexpress.client.hud.NianBeastHud;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.player.Inventory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 只替换年兽本人的战斗快捷栏，不拦截使用键、生命或体力渲染。 */
public final class NianBeastHotbarMixins {
    private NianBeastHotbarMixins() {}

    @Mixin(Gui.class)
    public abstract static class Hud {
        @Inject(method = "renderItemHotbar", at = @At("HEAD"), cancellable = true)
        private void sre$hideBeastHotbar(GuiGraphics graphics, DeltaTracker delta, CallbackInfo ci) {
            if (NianBeastHud.beastActive()) ci.cancel();
        }

        @Inject(method = "renderSelectedItemName", at = @At("HEAD"), cancellable = true)
        private void sre$hideBeastItemName(GuiGraphics graphics, CallbackInfo ci) {
            if (NianBeastHud.beastActive()) ci.cancel();
        }
    }

    @Mixin(Inventory.class)
    public abstract static class Scroll {
        @Inject(method = "swapPaint", at = @At("HEAD"), cancellable = true)
        private void sre$scrollBeastSkills(double direction, CallbackInfo ci) {
            var player = Minecraft.getInstance().player;
            if (player == null || player.getInventory() != (Object) this || !NianBeastHud.beastActive()) return;
            NianBeastHud.selectBeastSkill(player.getInventory(), direction);
            ci.cancel();
        }
    }

    @Mixin(KeyMapping.class)
    public abstract static class Keys {
        @Shadow private int clickCount;

        @Inject(method = "consumeClick", at = @At("HEAD"), cancellable = true)
        private void sre$filterBeastKeys(CallbackInfoReturnable<Boolean> cir) {
            if (clickCount == 0 || !NianBeastHud.beastActive()) return;
            var client = Minecraft.getInstance();
            var options = client.options;
            Object key = this;
            // 按映射实例判断，改键后仍交给原版选槽。保留开场规则的换手键跳过操作。
            boolean blocked = key == options.keyPickItem
                    || (key == options.keySwapOffhand && !OpeningPresentationCoordinator.isRulesVisible());
            for (int i = 0; i < options.keyHotbarSlots.length; i++) {
                if (key == options.keyHotbarSlots[i]) {
                    blocked = !NianBeastHud.beastSkillSlot(client.player.getInventory(), i);
                    break;
                }
            }
            if (!blocked) return;
            clickCount = 0;
            cir.setReturnValue(false);
        }
    }
}
