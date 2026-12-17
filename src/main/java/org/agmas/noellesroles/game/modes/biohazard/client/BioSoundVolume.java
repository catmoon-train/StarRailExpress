package org.agmas.noellesroles.game.modes.biohazard.client;

import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.index.TMMSounds;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;

public final class BioSoundVolume {
    private BioSoundVolume() {}

    static float scale(float volume, int percent) {
        return volume * (Math.clamp(percent, 0, 100) / 100.0F);
    }

    static boolean isPlayerHurt(ResourceLocation id) {
        return id.getNamespace().equals("minecraft") && switch (id.getPath()) {
            case "entity.iron_golem.hurt", "entity.warden.hurt", "entity.zombie.hurt",
                    "entity.husk.hurt", "entity.slime.attack", "entity.player.hurt" -> true;
            default -> false;
        };
    }

    public static float adjustHurt(float volume, SoundInstance sound) {
        if (volume <= 0 || !BiohazardClientState.isActive()) return volume;
        boolean hurt = switch (sound.getSource()) {
            case PLAYERS -> isPlayerHurt(sound.getLocation());
            case MASTER -> TMMSounds.ITEM_PSYCHO_ARMOUR.getLocation().equals(sound.getLocation());
            default -> false;
        };
        return hurt ? scale(volume, SREClientConfig.instance().bioHurtVolume) : volume;
    }
}
