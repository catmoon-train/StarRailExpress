package io.wifi.starrailexpress.client.audio;

import net.minecraft.resources.ResourceLocation;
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
}
