package org.agmas.noellesroles.client.dream;

/** 仅在原版声音引擎的音频线程上切换单个通道的梦境静音状态。 */
public interface TrueDreamChannelAccess {
    void noellesroles$setDreamMuted(boolean muted);
}
