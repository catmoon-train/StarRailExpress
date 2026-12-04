package org.agmas.noellesroles.game.roles.neutral.rival_blades.client;

import io.wifi.starrailexpress.api.data.RoleData;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role_data.neutral.RivalBladesRoleData;
import org.jetbrains.annotations.Nullable;

/**
 * 「对立双刃」对决专属战斗音乐。
 *
 * <p>音乐只挂在本地玩家的声音引擎上（{@link AbstractTickableSoundInstance} + {@code relative}），
 * 因此同一场对决里只有两名当事人能听到，旁观者完全听不到；整段音频以 {@code loop} 顶点循环播放，
 * 不随距离衰减，双方无论相隔多远都保持同一节奏。</p>
 *
 * <p>曲目固定为 {@code supplementaries:music_disc.heave_ho}；若服务器没有装上 Supplementaries
 * 或版本里没有这张唱片，则静默跳过，不影响其它演出。</p>
 */
public final class RivalBladesMusic {
    private RivalBladesMusic() {
    }

    /** 对决战斗音乐：Supplementaries 的唱片《Heave Ho》。 */
    public static final ResourceLocation TRACK =
            ResourceLocation.fromNamespaceAndPath("supplementaries", "music_disc.heave_ho");
    private static final float VOLUME = 0.75F;

    private static boolean registered = false;
    private static @Nullable SoundInstance current = null;

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        ClientTickEvents.END_CLIENT_TICK.register(RivalBladesMusic::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> stop(client));
        RivalBladesFxClient.register();
    }

    /** 本局我方是否正处在对决阶段（只有双方会进入 {@code DUELING}）。 */
    public static boolean shouldPlay(Minecraft client) {
        if (client.player == null || client.level == null) {
            return false;
        }
        RivalBladesRoleData data = RoleData.getNullable(RivalBladesRoleData.class, client.player);
        return data != null
                && data.phase == RivalBladesRoleData.Phase.DUELING
                && ModRoles.RIVAL_BLADES != null;
    }

    /** 原版随机背景音乐在战斗音乐期间让位，避免两条旋律叠在一起。 */
    public static boolean suppressVanillaMusic() {
        Minecraft client = Minecraft.getInstance();
        return registered && shouldPlay(client) && trackSound() != null;
    }

    private static void tick(Minecraft client) {
        boolean play = shouldPlay(client) && trackSound() != null;
        if (!play) {
            stop(client);
            return;
        }
        SoundInstance sound = current;
        boolean stale = sound == null || !client.getSoundManager().isActive(sound);
        if (!stale) {
            return;
        }
        client.getMusicManager().stopPlaying();
        SoundEvent event = trackSound();
        if (event == null) {
            return;
        }
        DuelMusic music = new DuelMusic(event);
        current = music;
        client.getSoundManager().play(music);
    }

    private static void stop(Minecraft client) {
        SoundInstance sound = current;
        current = null;
        if (sound != null) {
            client.getSoundManager().stop(sound);
        }
    }

    /** 解析 Supplementaries 唱片音效；缺失时返回 {@code null}。 */
    @Nullable
    private static SoundEvent trackSound() {
        SoundEvent event = BuiltInRegistries.SOUND_EVENT.get(TRACK);
        return event != null ? event : null;
    }

    /** 本地循环播放的对决战歌：相对定位、不衰减、按 MASTER/MUSIC 音量输出。 */
    private static final class DuelMusic extends AbstractTickableSoundInstance {
        private DuelMusic(SoundEvent event) {
            super(event, SoundSource.MUSIC, RandomSource.create());
            this.volume = VOLUME;
            this.pitch = 1.0F;
            this.looping = true;
            this.delay = 0;
            this.relative = true;
            this.attenuation = Attenuation.NONE;
        }

        @Override
        public void tick() {
            Minecraft client = Minecraft.getInstance();
            if (!shouldPlay(client) || trackSound() == null) {
                stop();
            }
        }
    }
}
