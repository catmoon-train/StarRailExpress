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

package io.wifi.starrailexpress.client;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.api.AreasSettings.BackgroundAmbienceSound;
import io.wifi.starrailexpress.client.audio.SREClientAudioChannel;
import io.wifi.starrailexpress.client.util.MyBackgroundAmbientLoop;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMSounds;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import org.agmas.noellesroles.init.NRSounds;
import org.agmas.noellesroles.init.events.BreachMapHooks;

import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

public class OutsideSoundManager {
    public static final AtomicReference<SoundInstance> playingSounds = new AtomicReference<>();
    public static final AtomicBoolean isNowPlayingInside = new AtomicBoolean();
    public static final CopyOnWriteArrayList<SoundInstance> PENDING_STOP = new CopyOnWriteArrayList<>();

    public static void registerEvents() {
        // 清理已停止的音效（安全兜底）
        ClientTickEvents.END_CLIENT_TICK.register(c -> {
            SoundManager soundManager = c.getSoundManager();
            if (PENDING_STOP.isEmpty())
                return;
            if (soundManager == null) {
                PENDING_STOP.clear();
                return;
            }
            if (c.player == null || c.level == null) {
                for (SoundInstance sound : PENDING_STOP) {
                    if (soundManager.isActive(sound))
                        soundManager.stop(sound);
                }
                PENDING_STOP.clear();
            } else {
                PENDING_STOP.removeIf(sound -> {
                    boolean canStop = !(sound instanceof MyBackgroundAmbientLoop loop) || loop.isStopped();
                    if (canStop) {
                        if (soundManager.isActive(sound))
                            soundManager.stop(sound);
                        return true;
                    }
                    return false;
                });
            }
        });

        // 主循环：内外切换
        ClientTickEvents.START_WORLD_TICK.register(world -> {
            Minecraft client = Minecraft.getInstance();
            SoundManager soundManager = client.getSoundManager();
            if (soundManager == null)
                return;

            if (!shouldPlaySound(client)) {
                stopAllSounds(soundManager);
                return;
            }

            boolean inside = isInside(client);
            boolean currentlyInside = isNowPlayingInside.get();
            SoundInstance current = playingSounds.get();

            // 需要新建音效的情形：无音效、内外变化、音效已结束（或被意外停止）
            if (current == null || inside != currentlyInside
                    || !soundManager.isActive(current)
                    || (current instanceof MyBackgroundAmbientLoop loop && loop.isStopped())) {
                if (inside) {
                    playInsideSound(client, soundManager);
                } else {
                    playOutsideSound(client, soundManager);
                }
            }
        });
    }

    // ---------- 播放控制 ----------

    /** 停止所有背景音效（通过 tryStop 触发淡出） */
    private static void stopAllSounds(SoundManager soundManager) {
        SoundInstance old = playingSounds.getAndSet(null);
        if (old instanceof MyBackgroundAmbientLoop loop) {
            loop.tryStop();
        }
        // 淡出完成后会自动停止，或由 END_CLIENT_TICK 清理
    }

    /** 切换音效：旧音效淡出，新音效立刻播放 */
    private static void switchToNewSound(SoundManager soundManager, SoundInstance newSound) {
        SoundInstance old = playingSounds.getAndSet(newSound);
        if (old instanceof MyBackgroundAmbientLoop loop) {
            loop.tryStop(); // 旧音效开始淡出，不会立即停止
        }
        soundManager.play(newSound);
    }

    // ---------- 条件判断 ----------

    public static boolean shouldPlaySound(Minecraft client) {
        return SREClient.gameComponent != null
                && SREClient.isGameRunning()
                && !BreachMapHooks.usesIndependentArena(SREClient.gameComponent)
                && SREClient.areaComponent != null
                && SREClient.areaComponent.areasSettings != null
                && SREClient.areaComponent.areasSettings.haveOutsideSound
                // 玩家装配了音乐盒时，音乐盒接管场景背景音，地图背景音让位（淡出后停止）
                && !MusicBoxAmbientSound.overridesSceneSound()
                && client.player != null
                && (GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(client.player)
                        || SREClientConfig.instance().bgsoundForSpectator);
    }

    public static boolean isInside(Minecraft client) {
        if (client.player == null || SREClient.gameComponent == null) {
            return false;
        }
        if (!SRE.isSkyVisible(client.player)) {
            return true;
        }
        // 天空光可以穿过玻璃、半砖等车顶，连接处也可能留有窄缝。
        // 仅列车车外音效启用结构兜底，不改变其他环境音或任务的判定。
        if (SREClient.areaComponent == null || SREClient.areaComponent.areasSettings == null
                || SREClient.areaComponent.areasSettings.sceneOutsideSound != BackgroundAmbienceSound.train) {
            return false;
        }
        var level = client.player.level();
        BlockPos eyePos = BlockPos.containing(client.player.getEyePosition());
        BlockPos.MutableBlockPos sample = new BlockPos.MutableBlockPos();
        return TrainInteriorDetection.isCovered((x, y, z) -> {
            sample.set(eyePos.getX() + x, eyePos.getY() + y, eyePos.getZ() + z);
            // 不为音效查询加载区块；边界尚未加载时优先避免车外噪声漏入。
            return !level.hasChunkAt(sample)
                    || !level.getBlockState(sample).getCollisionShape(level, sample).isEmpty();
        });
    }

    /** 音效的存活条件（不再需要自引用） */
    private static boolean soundAlivePredicate(boolean isInside) {
        Minecraft client = Minecraft.getInstance();
        return shouldPlaySound(client) && (isInside(client) == isInside);
    }

    // ---------- 具体播放逻辑 ----------

    private static void playOutsideSound(Minecraft client, SoundManager soundManager) {
        ResourceLocation loc = getSoundLocation(
                SREClient.areaComponent.areasSettings.sceneOutsideSound,
                SREClient.areaComponent.areasSettings.customOutsideSoundId,
                false);
        if (loc == null) {
            stopAllSounds(soundManager);
            return;
        }

        float volume = clampVolume(SREClient.areaComponent.areasSettings.outdoorSoundVolume);
        SoundInstance instance = new MyBackgroundAmbientLoop(
                client.player,
                SoundEvent.createVariableRangeEvent(loc),
                SoundSource.MASTER,
                volume,
                t -> soundAlivePredicate(false),
                20, 10, SREClientAudioChannel.MAP_AMBIENT);
        switchToNewSound(soundManager, instance);
        isNowPlayingInside.set(false);
    }

    private static void playInsideSound(Minecraft client, SoundManager soundManager) {
        ResourceLocation loc = getSoundLocation(
                SREClient.areaComponent.areasSettings.sceneInsideSound,
                SREClient.areaComponent.areasSettings.customInsideSoundId,
                true);
        if (loc == null) {
            stopAllSounds(soundManager);
            return;
        }

        float volume = clampVolume(SREClient.areaComponent.areasSettings.indoorSoundVolume);
        SoundInstance instance = new MyBackgroundAmbientLoop(
                client.player,
                SoundEvent.createVariableRangeEvent(loc),
                SoundSource.MASTER,
                volume,
                t -> soundAlivePredicate(true),
                20, 10, SREClientAudioChannel.MAP_AMBIENT);
        switchToNewSound(soundManager, instance);
        isNowPlayingInside.set(true);
    }

    // ---------- 工具方法 ----------

    private static float clampVolume(float volume) {
        if (volume < 0)
            return 0;
        if (volume > 2)
            return 2;
        return volume;
    }

    public static ResourceLocation getSoundLocation(BackgroundAmbienceSound soundType, String customSoundId,
            boolean isIndoor) {
        return switch (soundType) {
            case circus -> (isIndoor ? NRSounds.CIRCUS_INDOOR : NRSounds.CIRCUS_BACKGROUND).getLocation();
            case custom -> ResourceLocation.tryParse(customSoundId);
            case flower_sea -> NRSounds.FLOWER_OUTDOOR.getLocation();
            case indoor_music -> NRSounds.MUSIC_INDOOR.getLocation();
            case sakura_moyu -> NRSounds.MUSIC_SAKURA_MOYU.getLocation();
            case sand_storm -> NRSounds.SAND_STORM.getLocation();
            case snow_storm -> NRSounds.SNOW_STORM.getLocation();
            case train -> (isIndoor ? TMMSounds.AMBIENT_TRAIN_INSIDE : TMMSounds.AMBIENT_TRAIN_OUTSIDE).getLocation();
            case unwelcome_school -> NRSounds.MUSIC_UNWELCOME_SCHOOL.getLocation();
            case wind -> NRSounds.WIND.getLocation();
            case zenrianbanka -> NRSounds.MUSIC_ZENRIANBANKA.getLocation();
            default -> null;
        };
    }
}