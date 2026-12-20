package org.agmas.noellesroles.game.modes.biohazard.client;

import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.index.TMMSounds;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.modes.biohazard.combat.BiohazardGunSpec;
import org.agmas.noellesroles.game.modes.breach.client.BreachClient;

@Environment(EnvType.CLIENT)
public final class BioGunAudioClient {
    private enum Channel { SHOT, HIT, HANDLING }

    private static long lastDryFireMs = 0L;
    private static long lastImpactMs;
    private static int lastImpactPriority;

    private BioGunAudioClient() {}

    public static void ensureInitialized() {
        // 统一交由 Minecraft 原生 SoundManager 驱动，避免独立线程上下文或 F3+T 资源重载后 OpenAL 源失效
    }

    public static void playGunshot(BiohazardGunSpec spec, Vec3 pos, boolean isSelf) {
        // 每次只保留一层主声，近场再补一层短促细节，防止连射时低频尾音堆积。
        float gain = computeAtten(pos, isSelf);
        if (gain <= 0.02F) return;
        float jitter = 0.975F + java.util.concurrent.ThreadLocalRandom.current().nextFloat() * 0.05F;
        SoundEvent body = switch (spec.profile) {
            case LMG, SHOTGUN, HEAVY_RIFLE -> TMMSounds.ITEM_SNIPER_RIFLE_SHOOT;
            case PLASMA_RIFLE -> SoundEvents.WARDEN_SONIC_BOOM;
            default -> TMMSounds.ITEM_REVOLVER_SHOOT;
        };
        float pitch = switch (spec.profile) {
            case PISTOL -> 1.06F;
            case SMG -> 1.24F;
            case M4A1 -> 0.98F;
            case AK47 -> 0.82F;
            case MAGNUM -> 0.72F;
            case LMG -> 1.13F;
            case SHOTGUN -> 0.85F;
            case HEAVY_RIFLE -> 0.69F;
            case PLASMA_RIFLE -> 1.65F;
            default -> 1.0F;
        };
        float volume = switch (spec.profile) {
            case SMG, PLASMA_RIFLE -> 0.48F;
            case LMG, M4A1, PISTOL -> 0.58F;
            case HEAVY_RIFLE -> 0.88F;
            default -> 0.72F;
        };
        playLayer(Channel.SHOT, body, pos, isSelf, volume * gain * (spec.isSuppressed() && spec.profile != spec ? 0.60F : 1.0F), pitch * jitter);
        if (gain < 0.45F) return;
        SoundEvent detail = switch (spec.profile) {
            case MAGNUM, AK47 -> TMMSounds.ITEM_SNIPER_RIFLE_SHOOT;
            case HEAVY_RIFLE, SHOTGUN -> TMMSounds.ITEM_REVOLVER_SHOOT;
            case PLASMA_RIFLE -> SoundEvents.RESPAWN_ANCHOR_CHARGE;
            default -> TMMSounds.ITEM_REVOLVER_CLICK;
        };
        playLayer(Channel.SHOT, detail, pos, isSelf, (spec.fullAuto ? 0.12F : 0.21F) * gain * gain, 1.38F * jitter);
    }

    public static void playReload(BiohazardGunSpec spec, Vec3 pos, boolean finish, boolean isSelf) {
        if (finish && isSelf && BreachClient.active()) {
            BreachClient.handling("reload_in");
            return;
        }
        float gain = computeAtten(pos, isSelf);
        if (gain <= 0.02F) return;
        boolean heavy = spec.hasScopeOverlay() || spec.isDrumFed();
        SoundEvent sound = finish ? TMMSounds.ITEM_REVOLVER_CLICK
                : heavy ? TMMSounds.ITEM_SNIPER_RIFLE_RELOAD : TMMSounds.ITEM_DERRINGER_RELOAD;
        playLayer(Channel.HANDLING, sound, pos, isSelf, (finish ? 0.38F : 0.54F) * gain, heavy ? 0.9F : 1.08F);
    }

    public static void playHit(boolean headshot, boolean shieldBreak, byte flags) {
        long now = System.currentTimeMillis();
        int priority = shieldBreak ? 3 : headshot ? 2 : 1;
        if (now - lastImpactMs < 65L && priority <= lastImpactPriority) return;
        lastImpactMs = now;
        lastImpactPriority = priority;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        Vec3 pos = mc.player.getEyePosition(1.0F);
        if (headshot) {
            playLayer(Channel.HIT, SoundEvents.ARROW_HIT_PLAYER, pos, true, 0.75F, 1.48F);
            playLayer(Channel.HIT, SoundEvents.PLAYER_ATTACK_CRIT, pos, true, 0.55F, 1.25F);
        } else if (shieldBreak) {
            playLayer(Channel.HIT, SoundEvents.SHIELD_BREAK, pos, true, 0.70F, 1.15F);
        } else if ((flags & org.agmas.noellesroles.game.modes.biohazard.network.BiohazardPayloads.BioHitFeedbackS2CPayload.FLAG_CLAW) != 0) {
            playLayer(Channel.HIT, SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, pos, true, 0.28F, 1.55F);
        } else if ((flags & org.agmas.noellesroles.game.modes.biohazard.network.BiohazardPayloads.BioHitFeedbackS2CPayload.FLAG_MELEE) != 0) {
            playLayer(Channel.HIT, SoundEvents.PLAYER_ATTACK_STRONG, pos, true, 0.55F, 1.1F);
        } else {
            playLayer(Channel.HIT, SoundEvents.PLAYER_HURT_SWEET_BERRY_BUSH, pos, true, 0.42F, 1.25F);
        }
    }

    public static void playDryFire() {
        long now = System.currentTimeMillis();
        if (now - lastDryFireMs < 220L) {
            return;
        }
        lastDryFireMs = now;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        playLayer(Channel.HANDLING, TMMSounds.ITEM_REVOLVER_CLICK, mc.player.getEyePosition(1.0F), true, 0.65F, 1.15F);
    }

    public static void playLowAmmoTick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        playLayer(Channel.HANDLING, TMMSounds.ITEM_REVOLVER_CLICK, mc.player.getEyePosition(1.0F), true, 0.35F, 1.55F);
    }

    public static void playKillConfirm(boolean permKill) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        Vec3 pos = mc.player.getEyePosition(1.0F);
        if (permKill) {
            playLayer(Channel.HIT, SoundEvents.PLAYER_ATTACK_CRIT, pos, true, 0.85F, 0.90F);
            playLayer(Channel.HIT, SoundEvents.ANVIL_LAND, pos, true, 0.25F, 1.65F);
        } else {
            playLayer(Channel.HIT, SoundEvents.EXPERIENCE_ORB_PICKUP, pos, true, 0.55F, 1.18F);
        }
    }

    public static void playEquipFoley() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        if (BreachClient.active()) {
            BreachClient.handling("equip");
            return;
        }
        playLayer(Channel.HANDLING, SoundEvents.ARMOR_EQUIP_IRON.value(), mc.player.getEyePosition(1.0F), true,
                0.30F, 1.32F + (System.nanoTime() % 5L) * 0.02F);
    }

    public static void playAdsToggle(boolean enter) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        if (BreachClient.active()) {
            BreachClient.handling(enter ? "ads_in" : "ads_out");
            return;
        }
        playLayer(Channel.HANDLING, enter ? TMMSounds.ITEM_SCOPE_ATTACH : TMMSounds.ITEM_SCOPE_DETACH,
                mc.player.getEyePosition(1.0F), true, 0.38F, enter ? 1.08F : 0.94F);
    }

    private static float computeAtten(Vec3 pos, boolean isSelf) {
        if (isSelf) {
            return 1.0F;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return 0.0F;
        }
        double dist = mc.player.getEyePosition(1.0F).distanceTo(pos);
        if (dist > 64.0D) {
            return 0.0F;
        }
        return (float) Math.max(0.08D, 1.0D / (1.0D + dist * 0.12D));
    }

    private static void playLayer(Channel channel, SoundEvent event, Vec3 pos, boolean isSelf, float volume, float pitch) {
        Minecraft mc = Minecraft.getInstance();
        if (event == null || mc.level == null) {
            return;
        }
        if (BiohazardClientState.isActive()) {
            SREClientConfig config = SREClientConfig.instance();
            int percent = switch (channel) {
                case SHOT -> isSelf ? config.bioSelfShotVolume : config.bioOtherShotVolume;
                case HIT -> config.bioHitVolume;
                case HANDLING -> config.bioHandlingVolume;
            };
            volume = BioSoundVolume.scale(volume, percent);
            if (volume <= 0.0F) return;
        }
        if (isSelf) {
            mc.getSoundManager().play(SimpleSoundInstance.forUI(event, pitch, volume));
        } else {
            mc.level.playLocalSound(pos.x, pos.y, pos.z, event, SoundSource.PLAYERS, volume, pitch, false);
        }
    }
}
