package org.agmas.noellesroles.game.modes.biohazard.client;

import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BioSoundVolumeTest {
    @Test
    void scalesExistingVolumeAndBoundsManualConfigEdits() {
        assertEquals(0.0F, BioSoundVolume.scale(0.8F, 0));
        assertEquals(0.4F, BioSoundVolume.scale(0.8F, 50));
        assertEquals(0.8F, BioSoundVolume.scale(0.8F, 100));
        assertEquals(0.0F, BioSoundVolume.scale(0.8F, -1));
        assertEquals(0.8F, BioSoundVolume.scale(0.8F, 101));
    }

    @Test
    void excludesHitFeedbackAndRoundCuesFromHurtSounds() {
        for (String event : new String[]{"iron_golem.hurt", "warden.hurt", "zombie.hurt", "husk.hurt", "slime.attack", "player.hurt"}) {
            assertTrue(BioSoundVolume.isPlayerHurt(ResourceLocation.parse("minecraft:entity." + event)));
        }
        assertFalse(BioSoundVolume.isPlayerHurt(ResourceLocation.parse("minecraft:entity.player.hurt_sweet_berry_bush")));
        assertFalse(BioSoundVolume.isPlayerHurt(ResourceLocation.parse("minecraft:entity.warden.heartbeat")));
        assertFalse(BioSoundVolume.isPlayerHurt(ResourceLocation.parse("other:entity.zombie.hurt")));
    }
}
