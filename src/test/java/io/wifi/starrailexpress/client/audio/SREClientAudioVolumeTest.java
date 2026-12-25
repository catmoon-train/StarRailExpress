package io.wifi.starrailexpress.client.audio;

import io.wifi.starrailexpress.client.util.MyBackgroundAmbientLoop;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SREClientAudioVolumeTest {
    @Test
    void scalesVolumeByPercentAndClampsManualEdits() {
        assertEquals(0.0F, SREClientAudioVolume.scale(0.8F, 0));
        assertEquals(0.4F, SREClientAudioVolume.scale(0.8F, 50));
        assertEquals(0.8F, SREClientAudioVolume.scale(0.8F, 100));
        assertEquals(0.0F, SREClientAudioVolume.scale(0.8F, -1));
        assertEquals(0.8F, SREClientAudioVolume.scale(0.8F, 101));
    }

    @Test
    void classifiesRoleAndOpeningMusicIds() {
        assertTrue(SREClientAudioVolume.isRoleMusicId(ResourceLocation.parse("minecraft:music_disc.13")));
        assertTrue(SREClientAudioVolume.isRoleMusicId(ResourceLocation.parse("noellesroles:music_disc.pigstep_cut")));
        assertTrue(SREClientAudioVolume.isRoleMusicId(ResourceLocation.parse("noellesroles:roles.see_you_again")));
        assertFalse(SREClientAudioVolume.isRoleMusicId(ResourceLocation.parse("noellesroles:noellesroles.mafia")));
        assertFalse(SREClientAudioVolume.isRoleMusicId(ResourceLocation.parse("minecraft:entity.player.hurt")));

        assertTrue(SREClientAudioVolume.isOpeningMusicId(ResourceLocation.parse("noellesroles:noellesroles.dio_spawn")));
        assertTrue(SREClientAudioVolume.isOpeningMusicId(ResourceLocation.parse("noellesroles:noellesroles.mafia")));
        assertFalse(SREClientAudioVolume.isOpeningMusicId(ResourceLocation.parse("minecraft:music_disc.13")));
    }

    /** 时刻音乐（如黑警时刻的 noellesroles.fate）走分类接口，必须命中 MOMENT_MUSIC 才会被滑块缩放。 */
    @Test
    void classifiesMomentMusicLoopAsMomentMusic() {
        SoundEvent fate = SoundEvent.createVariableRangeEvent(ResourceLocation.parse("noellesroles:noellesroles.fate"));
        MyBackgroundAmbientLoop loop = new MyBackgroundAmbientLoop(null, fate, SoundSource.MASTER, 0.7F,
                player -> true, 10, 20, SREClientAudioChannel.MOMENT_MUSIC);
        assertEquals(SREClientAudioChannel.MOMENT_MUSIC, SREClientAudioVolume.classify(loop));

        // 未标记分类的循环音源不会被任何 SRE 滑块缩放（按音效 ID 兜底也匹配不到）。
        MyBackgroundAmbientLoop uncategorized = new MyBackgroundAmbientLoop(null, fate, SoundSource.MASTER, 0.7F,
                player -> true, 10, 20, SREClientAudioChannel.NONE);
        assertEquals(SREClientAudioChannel.NONE, SREClientAudioVolume.classify(uncategorized));
    }
}
