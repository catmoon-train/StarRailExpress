package io.wifi.starrailexpress.client.audio;

import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.mixin.client.audio.SREClientAudioSoundEngineAccessor;
import io.wifi.starrailexpress.mixin.client.audio.SREClientAudioSoundManagerAccessor;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.mixin.client.general.BlindnessLevelRendererAccessor;

import java.util.Set;

/**
 * 客户端额外分类音量。
 *
 * <p>在原版声音分类音量之外，为时刻音乐、角色音乐、音响、地图环境音、事件环境音与
 * 开场音乐分别提供 0~100% 的独立缩放。缩放统一在原版限幅之后应用，见
 * {@code SREClientAudioSoundEngineMixin}。</p>
 *
 * <p>自行创建的循环音源通过实现 {@link SREClientAudioCategorized} 标记分类；
 * 服务端下发的简单音效按音效 ID 分类。</p>
 */
@Environment(EnvType.CLIENT)
public final class SREClientAudioVolume {
    /** 牢大死亡音乐，对应 NRSounds.ROLES_LAODA_SEE_YOU_AGAIN。 */
    private static final ResourceLocation LAODA_MUSIC_ID =
            ResourceLocation.fromNamespaceAndPath("noellesroles", "roles.see_you_again");
    /** 迪奥 / 教父开场音乐，对应 NRSounds.DIO_SPAWN 与 NRSounds.MAFIA。 */
    private static final Set<ResourceLocation> OPENING_MUSIC_IDS = Set.of(
            ResourceLocation.fromNamespaceAndPath("noellesroles", "noellesroles.dio_spawn"),
            ResourceLocation.fromNamespaceAndPath("noellesroles", "noellesroles.mafia"));
    /** 万圣节事件背景音乐，对应 HalloweenAmbience.TOWN_MUSIC_ID。 */
    private static final ResourceLocation HALLOWEEN_EVENT_MUSIC_ID =
            ResourceLocation.fromNamespaceAndPath("halloween", "music.town");

    private static boolean sre$savePending;
    private static int sre$saveDelay;

    private SREClientAudioVolume() {
    }

    /** 客户端初始化时注册：滑块配置改动延迟写回磁盘。 */
    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (!sre$savePending) {
                return;
            }
            if (--sre$saveDelay <= 0) {
                sre$savePending = false;
                SREClientConfig.HANDLER.save();
            }
        });
    }

    /** 滑块改动后标记配置待保存；约 0.5 秒没有新改动后写盘。 */
    public static void markConfigDirty() {
        sre$savePending = true;
        sre$saveDelay = 10;
    }

    /**
     * 把当前配置音量立刻重刷到所有正在播放的音效上。
     *
     * <p>原版滑块改完音量会走 {@code SoundManager#updateSourceVolume} 立刻刷新，而 SRE 滑块只改配置，
     * 新值要等下一 tick 的 {@code SoundEngine#tickNonPaused} 才会应用——游戏暂停时（单人按 ESC）
     * 那一 tick 根本不会跑，滑块看起来就像没反应。这里对齐原版行为：改完立刻重算并写回每个在播音效。</p>
     *
     * <p>与 {@code SoundEngine#updateCategoryVolume} 不同，这里只调用 {@code Channel#setVolume}，
     * 不会把算出来音量为 0 的通道停掉，避免时刻音乐这类循环音源被停掉后再也回不来。</p>
     */
    public static void refreshPlayingSounds() {
        Minecraft client = Minecraft.getInstance();
        if (client == null) {
            return;
        }
        SoundManager soundManager = client.getSoundManager();
        if (!(soundManager instanceof SREClientAudioSoundManagerAccessor managerAccessor)) {
            return;
        }
        SoundEngine soundEngine = managerAccessor.sre$getSoundEngine();
        if (!(soundEngine instanceof SREClientAudioSoundEngineAccessor engineAccessor)) {
            return;
        }
        engineAccessor.sre$getInstanceToChannel().forEach((sound, handle) -> {
            float volume = engineAccessor.sre$calculateVolume(sound);
            handle.execute(channel -> channel.setVolume(volume));
        });
    }

    /** 音量乘以百分比（0~100，越界夹紧）。 */
    public static float scale(float volume, int percent) {
        return volume * (Math.clamp(percent, 0, 100) / 100.0F);
    }

    /** 是否属于「角色音乐」音效 ID：唱片师的唱片、歌手的唱片与牢大死亡音乐。 */
    public static boolean isRoleMusicId(ResourceLocation id) {
        if (id == null) {
            return false;
        }
        if (LAODA_MUSIC_ID.equals(id)) {
            return true;
        }
        String namespace = id.getNamespace();
        return ("minecraft".equals(namespace) || "noellesroles".equals(namespace))
                && id.getPath().startsWith("music_disc.");
    }

    /** 是否属于「开场音乐」音效 ID：迪奥 / 教父入场音乐。 */
    public static boolean isOpeningMusicId(ResourceLocation id) {
        return id != null && OPENING_MUSIC_IDS.contains(id);
    }

    /** SoundEngine 算出的最终音量按分类再次缩放；无分类时原样返回。 */
    public static float adjust(float volume, SoundInstance sound) {
        if (sound == null || volume <= 0.0F) {
            return volume;
        }
        SREClientAudioChannel channel = classify(sound);
        if (channel == null || channel == SREClientAudioChannel.NONE) {
            return volume;
        }
        SREClientConfig config = SREClientConfig.instance();
        if (config == null) {
            return volume;
        }
        return scale(volume, percent(config, channel));
    }

    /** 给声音实例分类；无分类返回 {@link SREClientAudioChannel#NONE}。 */
    public static SREClientAudioChannel classify(SoundInstance sound) {
        if (sound == null) {
            return SREClientAudioChannel.NONE;
        }
        if (sound instanceof SREClientAudioCategorized categorized) {
            SREClientAudioChannel channel = categorized.sre$audioChannel();
            return channel == null ? SREClientAudioChannel.NONE : channel;
        }
        ResourceLocation id = sound.getLocation();
        if (id == null) {
            return SREClientAudioChannel.NONE;
        }
        if (OPENING_MUSIC_IDS.contains(id)) {
            return SREClientAudioChannel.OPENING_MUSIC;
        }
        if (HALLOWEEN_EVENT_MUSIC_ID.equals(id)) {
            return SREClientAudioChannel.EVENT_AMBIENT;
        }
        if (isRoleMusicId(id) && !isJukeboxSong(sound)) {
            return SREClientAudioChannel.ROLE_MUSIC;
        }
        return SREClientAudioChannel.NONE;
    }

    private static int percent(SREClientConfig config, SREClientAudioChannel channel) {
        return switch (channel) {
            case MOMENT_MUSIC -> config.momentMusicVolume;
            case ROLE_MUSIC -> config.roleMusicVolume;
            case SPEAKER_MUSIC -> config.speakerMusicVolume;
            case MAP_AMBIENT -> config.mapAmbientVolume;
            case EVENT_AMBIENT -> config.eventAmbientVolume;
            case OPENING_MUSIC -> config.openingMusicVolume;
            case NONE -> 100;
        };
    }

    /** 唱片机方块播放的唱片不属于角色音乐；按 LevelRenderer 当前播放唱片音效实例排除。 */
    private static boolean isJukeboxSong(SoundInstance sound) {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.levelRenderer == null) {
            return false;
        }
        if (!(client.levelRenderer instanceof BlindnessLevelRendererAccessor accessor)) {
            return false;
        }
        var playing = accessor.starrailexpress$getPlayingJukeboxSongs();
        if (playing == null) {
            return false;
        }
        for (SoundInstance jukeboxSound : playing.values()) {
            if (jukeboxSound == sound) {
                return true;
            }
        }
        return false;
    }
}
