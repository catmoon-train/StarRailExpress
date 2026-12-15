/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package org.agmas.noellesroles.client.render;

import io.wifi.starrailexpress.api.AreasSettings;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.util.MyBackgroundAmbientLoop;
import io.wifi.starrailexpress.index.TMMSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.sounds.SoundSource;
import org.agmas.noellesroles.init.events.BreachMapHooks;

/** 列车行驶时的轰鸣声：复用「列车音效 / 户外音效」，附近没有列车时淡出停止。 */
public final class TrainRumbleSound {
    private static SoundInstance current;

    private TrainRumbleSound() {
    }

    public static void update(boolean shouldPlay) {
        Minecraft client = Minecraft.getInstance();
        SoundManager manager = client.getSoundManager();
        if (client.player == null || manager == null || BreachMapHooks.usesIndependentArena(SREClient.gameComponent)) {
            stop();
            return;
        }
        // 地图本身已经设置了列车户外环境音时不再叠加一份，避免同一音效播两遍。
        if (shouldPlay && io.wifi.starrailexpress.client.SREClient.areaComponent != null
                && io.wifi.starrailexpress.client.SREClient.areaComponent.areasSettings != null
                && io.wifi.starrailexpress.client.SREClient.areaComponent.areasSettings.haveOutsideSound
                && io.wifi.starrailexpress.client.SREClient.areaComponent.areasSettings.sceneOutsideSound
                == AreasSettings.BackgroundAmbienceSound.train) {
            shouldPlay = false;
        }
        if (shouldPlay) {
            if (current == null || !manager.isActive(current)
                    || (current instanceof MyBackgroundAmbientLoop loop && loop.isStopped())) {
                current = new MyBackgroundAmbientLoop(client.player, TMMSounds.AMBIENT_TRAIN_OUTSIDE,
                        SoundSource.MASTER, 0.55F, player -> true, 20, 10);
                manager.play(current);
            }
        } else if (current != null) {
            if (current instanceof MyBackgroundAmbientLoop loop) {
                loop.tryStop();
            }
            current = null;
        }
    }

    public static void stop() {
        if (current instanceof MyBackgroundAmbientLoop loop) {
            loop.tryStop();
        }
        current = null;
    }
}
