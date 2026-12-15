package org.agmas.noellesroles.mixin.client.general;

import net.minecraft.client.gui.components.ChatComponent;
import org.agmas.noellesroles.client.dream.TrueDreamClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChatComponent.class)
public abstract class DreamChatMixin {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void noellesroles$hideChatInLoop(CallbackInfo ci) {
        if (TrueDreamClient.isPermanentDream()) ci.cancel();
    }
}
