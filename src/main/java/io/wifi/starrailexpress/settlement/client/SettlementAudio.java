package io.wifi.starrailexpress.settlement.client;

import io.wifi.starrailexpress.client.MusicBoxAmbientSound;
import io.wifi.starrailexpress.index.TMMSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

/** 只放行明确创建的提示音对象；绝不借用 ThreadLocal 放行异步现场音。 */
public final class SettlementAudio {
    private static final Set<SoundInstance> ALLOWED = Collections.synchronizedSet(
            Collections.newSetFromMap(new IdentityHashMap<>()));
    /** 演出期间唯一的结算音乐实例；PREPARE/结束时整段停止。 */
    private static SoundInstance music;
    private static int lastCueTick = -100;
    private static int lastPageTick = -100;
    private static int lastThudTick = -100;
    private SettlementAudio() { }

    public static boolean allowed(SoundInstance sound) { return ALLOWED.contains(sound); }

    static void clear() {
        stopSettlementMusic();
        ALLOWED.clear();
        lastCueTick = -100;
        lastPageTick = -100;
        lastThudTick = -100;
    }

    /** 结算音乐：装配了带结算音效的音乐盒就放该音乐盒的胜利/失败曲，否则回落到默认钢琴结算音。 */
    static void playSettlementMusic(boolean win) {
        stopSettlementMusic();
        SoundEvent event = MusicBoxAmbientSound.equippedSettlementSound(win);
        if (event == null) event = win ? TMMSounds.UI_PIANO_WIN : TMMSounds.UI_PIANO_LOSE;
        SimpleSoundInstance sound = SimpleSoundInstance.forUI(event, 1f, 1f);
        // 长音只在 SoundEngine 校验一次，但仍留在放行集合里，避免任何重复 play 被过滤掉。
        ALLOWED.add(sound);
        music = sound;
        Minecraft.getInstance().getSoundManager().play(sound);
    }

    static void stopSettlementMusic() {
        SoundInstance old = music;
        music = null;
        if (old == null) return;
        ALLOWED.remove(old);
        Minecraft.getInstance().getSoundManager().stop(old);
    }

    /** MVP 海报期分层音效：定音钢琴重击 → 拔刀/上膛蓄势 → 招式爆发 → 升调铺垫揭幕。 */
    static void posterCue(int playTick, SettlementComic.PortraitStyle style) {
        if (playTick == 1) {
            playCue(TMMSounds.UI_PIANO_STINGER, 1.0f, .68f);
            playCue(SoundEvents.BOOK_PAGE_TURN, .85f, .65f);
        } else if (playTick == 8) {
            switch (style) {
                case BLADE -> playCue(TMMSounds.ITEM_KNIFE_PREPARE, 1.05f, .52f);
                case GUN -> playCue(TMMSounds.ITEM_REVOLVER_CLICK, 1.15f, .55f);
                case THROWABLE -> playCue(TMMSounds.ITEM_GRENADE_THROW, 1.1f, .45f);
                case ARCANE -> playCue(SoundEvents.AMETHYST_BLOCK_CHIME, 1.1f, .55f);
                case HEROIC -> playCue(SoundEvents.NOTE_BLOCK_CHIME.value(), .95f, .42f);
            }
        } else if (playTick == 19) {
            switch (style) {
                case BLADE -> {
                    playCue(SoundEvents.PLAYER_ATTACK_SWEEP, 1.05f, .52f);
                    playCue(TMMSounds.ITEM_KNIFE_STAB, 1.15f, .44f);
                }
                case GUN -> playCue(TMMSounds.ITEM_REVOLVER_SHOOT, 1.02f, .42f);
                case THROWABLE -> playCue(SoundEvents.PLAYER_ATTACK_CRIT, 1.15f, .48f);
                case ARCANE -> playCue(SoundEvents.ENCHANTMENT_TABLE_USE, 1.2f, .52f);
                case HEROIC -> playCue(SoundEvents.WARDEN_HEARTBEAT, .92f, .55f);
            }
        } else if (playTick == 92) {
            playCue(TMMSounds.UI_RISER, 1.05f, .46f);
        }
    }

    /** 舞台揭幕与胜者落地、高光定格的节点音效。 */
    static void stageBeat(int playTick) {
        if (playTick == SettlementPresentation.POSTER_TICKS + 2) {
            playCue(TMMSounds.AMBIENT_TRAIN_HORN, .96f, .32f);
            playCue(SoundEvents.BOOK_PAGE_TURN, .72f, .72f);
        } else if (playTick == SettlementPresentation.ENTRANCE_END - 2) {
            playCue(SoundEvents.WARDEN_HEARTBEAT, .75f, .62f);
            playCue(SoundEvents.ANVIL_LAND, .58f, .24f);
        }
    }

    static void corpseLandCue(int playTick) {
        if (playTick - lastThudTick < 14) return;
        lastThudTick = playTick;
        playCue(SoundEvents.GENERIC_SMALL_FALL, .72f, .36f);
    }

    static void climaxFreezeCue() {
        playCue(TMMSounds.UI_PIANO_STINGER, 1.06f, .58f);
        playCue(SoundEvents.WARDEN_HEARTBEAT, .82f, .60f);
    }

    /** 28 套连环漫画按招式模板映射真实高张力音效，带冷却节流防密集事件炸麦。 */
    static void comicCue(SettlementComic.Template tpl, String eventType, boolean climax, int playTick) {
        if ((climax || tpl != SettlementComic.Template.EXPRESS_CHRONICLE) && playTick - lastPageTick >= 36) {
            lastPageTick = playTick;
            playCue(SoundEvents.BOOK_PAGE_TURN, climax ? .92f : 1.15f, climax ? .50f : .30f);
        }
        if (!climax && playTick - lastCueTick < 20) return;
        lastCueTick = playTick;

        switch (tpl) {
            case BLADE_AMBUSH, KATANA_IAI, DUAL_FLURRY -> {
                playCue(SoundEvents.PLAYER_ATTACK_SWEEP, tpl == SettlementComic.Template.KATANA_IAI ? 1.25f : 1.0f, .50f);
                playCue(TMMSounds.ITEM_KNIFE_STAB, 1.08f, .45f);
            }
            case HEAVY_CLEAVE -> {
                playCue(SoundEvents.PLAYER_ATTACK_CRIT, .72f, .58f);
                playCue(TMMSounds.ITEM_KNIFE_STAB, .78f, .48f);
            }
            case BLUNT_CRUSH -> playCue(TMMSounds.ITEM_BAT_HIT, .95f, .54f);
            case SPEAR_PIERCE, THROWING_EDGE -> {
                playCue(SoundEvents.TRIDENT_THROW.value(), 1.15f, .48f);
                playCue(SoundEvents.PLAYER_ATTACK_CRIT, 1.18f, .42f);
            }
            case ROPE_SNARE, TRAP_AMBUSH -> playCue(TMMSounds.ITEM_CROWBAR_PRY, .85f, .42f);
            case REVOLVER_NOON, DERRINGER_POINTBLANK -> playCue(TMMSounds.ITEM_REVOLVER_SHOOT,
                    tpl == SettlementComic.Template.DERRINGER_POINTBLANK ? 1.22f : 1.0f, .42f);
            case SNIPER_CROSSHAIR -> playCue(TMMSounds.ITEM_SNIPER_RIFLE_SHOOT, 1.0f, .44f);
            case SHOTGUN_BLAST -> {
                playCue(TMMSounds.ITEM_REVOLVER_SHOOT, .72f, .48f);
                playCue(SoundEvents.GENERIC_EXPLODE.value(), 1.25f, .24f);
            }
            case BOW_BARRAGE -> playCue(SoundEvents.CROSSBOW_SHOOT, 1.12f, .46f);
            case FLAME_INFERNO -> playCue(SoundEvents.FIRECHARGE_USE, .92f, .52f);
            case GRENADE_DETONATION -> playCue(TMMSounds.ITEM_GRENADE_EXPLODE, 1.02f, .38f);
            case VENOM_CHALICE -> playCue(SoundEvents.GLASS_BREAK, 1.22f, .36f);
            case TRAIN_ABYSS -> playCue(SoundEvents.PLAYER_ATTACK_SWEEP, .62f, .50f);
            case DARKNESS_TERROR -> playCue(TMMSounds.AMBIENT_BLACKOUT, .95f, .42f);
            case ARCANE_STARFALL -> playCue(SoundEvents.AMETHYST_BLOCK_CHIME, 1.05f, .55f);
            case THUNDER_JUDGMENT -> playCue(SoundEvents.TRIDENT_THUNDER.value(), 1.05f, .32f);
            case VOID_ANOMALY -> {
                playCue(SoundEvents.ENCHANTMENT_TABLE_USE, .68f, .52f);
                playCue(SoundEvents.GLASS_BREAK, .75f, .34f);
            }
            case PSYCHIC_MADNESS -> playCue(TMMSounds.ITEM_PSYCHO_ARMOUR, 1.08f, .42f);
            case ARMOR_SHATTER -> {
                playCue(SoundEvents.SHIELD_BLOCK, .85f, .55f);
                playCue(SoundEvents.GLASS_BREAK, 1.10f, .40f);
            }
            case BOMB_DEFUSAL -> playCue(SoundEvents.NOTE_BLOCK_PLING.value(), 1.38f, .46f);
            case AWAKEN_REVIVAL -> playCue(SoundEvents.TOTEM_USE, 1.05f, .34f);
            case BREACH_INFILTRATE -> playCue(TMMSounds.ITEM_CROWBAR_PRY, 1.12f, .42f);
            case EXPRESS_CHRONICLE -> {
                if ("STORE_BUY".equals(eventType)) playCue(TMMSounds.UI_SHOP_BUY, 1.0f, .38f);
                else if ("TASK_COMPLETE".equals(eventType)) playCue(SoundEvents.NOTE_BLOCK_PLING.value(), 1.2f, .36f);
                else playCue(SoundEvents.NOTE_BLOCK_HAT.value(), .95f, .28f);
            }
        }
        if (climax) {
            playCue(TMMSounds.UI_PIANO_STINGER, 1.08f, .52f);
            playCue(SoundEvents.WARDEN_HEARTBEAT, .86f, .56f);
        }
    }

    static void cue(String type) {
        SoundEvent event;
        float pitch = 1;
        switch (type) {
            case "INTRO" -> { event = SoundEvents.NOTE_BLOCK_CHIME.value(); pitch = .75f; }
            case "PLAYER_KILL" -> { event = SoundEvents.NOTE_BLOCK_BASS.value(); pitch = .65f; }
            case "PLAYER_REVIVAL", "REVIVE" -> { event = SoundEvents.NOTE_BLOCK_BELL.value(); pitch = 1.3f; }
            case "TASK_COMPLETE" -> { event = SoundEvents.NOTE_BLOCK_PLING.value(); pitch = 1.2f; }
            case "CHANGE_ROLE" -> event = SoundEvents.NOTE_BLOCK_CHIME.value();
            default -> { event = SoundEvents.NOTE_BLOCK_HAT.value(); pitch = .9f; }
        }
        playCue(event, pitch);
    }

    /** 播放一次结算专用提示音（供皮肤实现复用）。 */
    public static void playCue(SoundEvent event, float pitch) {
        playCue(event, pitch, .32f);
    }

    static void playCue(SoundEvent event, float pitch, float volume) {
        if (event == null) return;
        SimpleSoundInstance sound = SimpleSoundInstance.forUI(event, pitch, volume);
        ALLOWED.add(sound);
        try { Minecraft.getInstance().getSoundManager().play(sound); }
        finally { ALLOWED.remove(sound); }
    }
}
