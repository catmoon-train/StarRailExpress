package org.agmas.noellesroles.game.halloween.ambience;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import org.agmas.noellesroles.init.NRSounds;

/** 万圣节环境音；音频资源与音效事件登记统一走 {@link NRSounds}（音频在前置资源库 SRELib 中），本类只保留对外常量。不加载任何客户端类。 */
public final class HalloweenAmbience {
    public static final ResourceLocation TOWN_MUSIC_ID = NRSounds.HALLOWEEN_TOWN_MUSIC_ID;
    public static final SoundEvent TOWN_MUSIC = NRSounds.HALLOWEEN_TOWN_MUSIC;

    private HalloweenAmbience() {}

    public static void register() {
        // 音效事件已在 NRSounds.initialize() 中统一登记，此处无需再注册
    }
}
