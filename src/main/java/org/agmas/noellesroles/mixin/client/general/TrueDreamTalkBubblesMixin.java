package org.agmas.noellesroles.mixin.client.general;

import org.agmas.noellesroles.client.dream.TrueDreamClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 可选兼容 TalkBubbles 1.0.8。仅跳过梦外气泡绘制，不修改聊天记录或梦境台词。 */
@Pseudo
@Mixin(targets = "net.talkbubbles.util.RenderBubble", remap = false)
public abstract class TrueDreamTalkBubblesMixin {
    @Inject(method = "renderBubble", at = @At("HEAD"), cancellable = true, require = 0, expect = 0, remap = false)
    private static void noellesroles$hideBubbles(CallbackInfo ci) {
        if (TrueDreamClient.isImmersed()) ci.cancel();
    }
}
