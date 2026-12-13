package org.agmas.noellesroles.mixin.client.general;

import com.mojang.blaze3d.audio.Channel;
import org.agmas.noellesroles.client.dream.TrueDreamChannelAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** 静音期间仍记录引擎请求的音量，包括循环音效更新和玩家调节分类音量。 */
@Mixin(Channel.class)
public abstract class TrueDreamChannelMixin implements TrueDreamChannelAccess {
    @Shadow public abstract void setVolume(float volume);

    @Unique private boolean noellesroles$dreamMuted;
    @Unique private float noellesroles$requestedVolume = 1.0F;

    @ModifyVariable(method = "setVolume", at = @At("HEAD"), argsOnly = true)
    private float noellesroles$filterDreamVolume(float volume) {
        noellesroles$requestedVolume = volume;
        return noellesroles$dreamMuted ? 0.0F : volume;
    }

    @Override
    public void noellesroles$setDreamMuted(boolean muted) {
        if (noellesroles$dreamMuted == muted) return;
        noellesroles$dreamMuted = muted;
        setVolume(noellesroles$requestedVolume);
    }
}
