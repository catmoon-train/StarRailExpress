package org.agmas.noellesroles.game.christmas.gift;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.christmas.ChristmasNetwork;

import java.util.*;

/** 圣诞彩炮礼花枪与节日仪式音效/粒子调度器。 */
public final class ChristmasFx {
    public static final int STYLE_GIFT_GUN = 0;
    public static final int STYLE_TREE_MIRACLE = 1;
    public static final int STYLE_BELL_POP = 2;
    public static final int STYLE_TRICK = 3;

    private static final Map<ServerLevel, List<ScheduledSound>> PENDING_SOUNDS = new IdentityHashMap<>();

    private record ScheduledSound(long triggerTick, Vec3 pos, SoundEvent sound, float volume, float pitch) {}

    private ChristmasFx() {}

    public static void playConfettiGun(ServerLevel level, Vec3 origin, Vec3 dir, int style, int intensity) {
        ChristmasNetwork.sendBurst(level, origin, dir, style, intensity);
        long now = level.getGameTime();
        // 0 tick：彩票枪/彩炮扣扳机喷射音效
        playAt(level, origin, SoundEvents.FIREWORK_ROCKET_LAUNCH, 0.95f, 1.45f);
        playAt(level, origin, SoundEvents.FIREWORK_ROCKET_BLAST, 0.9f, 1.35f);
        playAt(level, origin, SoundEvents.EXPERIENCE_ORB_PICKUP, 0.7f, 1.35f);

        // +4 tick：漫天彩纸闪烁与清脆中奖铃音
        schedule(level, now + 4, origin, SoundEvents.FIREWORK_ROCKET_TWINKLE, 0.85f, 1.25f);
        schedule(level, now + 4, origin, SoundEvents.AMETHYST_BLOCK_CHIME, 1.0f, 1.2f);
        schedule(level, now + 4, origin, SoundEvents.NOTE_BLOCK_CHIME.value(), 0.9f, 1.5f);

        if (style == STYLE_TREE_MIRACLE) {
            schedule(level, now + 8, origin, SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, 1.1f, 1.15f);
            schedule(level, now + 8, origin, SoundEvents.NOTE_BLOCK_CHIME.value(), 1.0f, 1.25f);
            schedule(level, now + 12, origin, SoundEvents.NOTE_BLOCK_CHIME.value(), 1.0f, 1.5f);
            schedule(level, now + 16, origin, SoundEvents.NOTE_BLOCK_CHIME.value(), 1.0f, 1.8f);
            schedule(level, now + 16, origin, SoundEvents.PLAYER_LEVELUP, 0.75f, 1.35f);
        }
    }

    public static void playTrickPop(ServerLevel level, Vec3 pos) {
        ChristmasNetwork.sendBurst(level, pos, new Vec3(0, 1, 0), STYLE_TRICK, 1);
        playAt(level, pos, SoundEvents.FIREWORK_ROCKET_BLAST, 0.75f, 0.7f);
        playAt(level, pos, SoundEvents.WITCH_AMBIENT, 0.7f, 1.15f);
    }

    public static void tick(ServerLevel level) {
        List<ScheduledSound> list = PENDING_SOUNDS.get(level);
        if (list == null || list.isEmpty()) return;
        long now = level.getGameTime();
        Iterator<ScheduledSound> it = list.iterator();
        while (it.hasNext()) {
            ScheduledSound s = it.next();
            if (s.triggerTick <= now) {
                playAt(level, s.pos, s.sound, s.volume, s.pitch);
                it.remove();
            }
        }
    }

    public static void clear(ServerLevel level) {
        PENDING_SOUNDS.remove(level);
    }

    private static void schedule(ServerLevel level, long tick, Vec3 pos, SoundEvent sound, float volume, float pitch) {
        PENDING_SOUNDS.computeIfAbsent(level, k -> new ArrayList<>())
                .add(new ScheduledSound(tick, pos, sound, volume, pitch));
    }

    private static void playAt(ServerLevel level, Vec3 pos, SoundEvent sound, float volume, float pitch) {
        level.playSound(null, pos.x, pos.y, pos.z, sound, SoundSource.PLAYERS, volume, pitch);
    }
}
