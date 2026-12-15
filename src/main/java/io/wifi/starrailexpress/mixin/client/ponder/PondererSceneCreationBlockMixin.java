package io.wifi.starrailexpress.mixin.client.ponder;

import com.nododiiiii.ponderer.application.command.PondererClientCommands;
import io.wifi.starrailexpress.SREConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 按 SRE 配置阻止玩家用 Ponderer 功能页或命令新建自己的场景。 */
@Mixin(value = PondererClientCommands.class, remap = false)
public class PondererSceneCreationBlockMixin {
    @Inject(method = "newSceneForBinding", at = @At("HEAD"),
            cancellable = true, remap = false)
    private static void sre$blockNewScene(String rawBinding, CompoundTag nbt,
                                          CallbackInfoReturnable<Integer> cir) {
        if (!SREConfig.instance().blockPondererCreateScene) return;
        var player = Minecraft.getInstance().player;
        if (player != null) {
            player.displayClientMessage(Component.translatable(
                    "message.starrailexpress.ponderer.scene_creation_blocked"), false);
        }
        cir.setReturnValue(0);
    }
}
