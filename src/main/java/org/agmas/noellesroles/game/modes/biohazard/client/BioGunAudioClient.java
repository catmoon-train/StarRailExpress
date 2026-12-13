package org.agmas.noellesroles.game.modes.biohazard.client;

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

@Environment(EnvType.CLIENT)
public final class BioGunAudioClient {
    private static long lastDryFireMs = 0L;

    private BioGunAudioClient() {}

    public static void ensureInitialized() {
        // 统一交由 Minecraft 原生 SoundManager 驱动，避免独立线程上下文或 F3+T 资源重载后 OpenAL 源失效
    }

    public static void playGunshot(BiohazardGunSpec spec, Vec3 pos, boolean isSelf) {
        float jitter = 0.96F + (System.nanoTime() % 9L) * 0.010F;
        float distAtten = computeAtten(pos, isSelf);
        if (distAtten <= 0.02F) {
            return;
        }
        switch (spec) {
            case PISTOL -> {
                playLayer(TMMSounds.ITEM_REVOLVER_SHOOT, pos, isSelf, 0.56F * distAtten, 0.68F * jitter);
                playLayer(SoundEvents.PISTON_CONTRACT, pos, isSelf, 0.26F * distAtten, 1.45F * jitter);
            }
            case M4A1 -> {
                playLayer(TMMSounds.ITEM_REVOLVER_SHOOT, pos, isSelf, 0.60F * distAtten, 0.62F * jitter);
                playLayer(TMMSounds.ITEM_DERRINGER_RELOAD, pos, isSelf, 0.30F * distAtten, 1.42F * jitter);
            }
            case SMG -> {
                playLayer(TMMSounds.ITEM_REVOLVER_SHOOT, pos, isSelf, 0.62F * distAtten, 0.78F * jitter);
                playLayer(SoundEvents.DISPENSER_DISPENSE, pos, isSelf, 0.28F * distAtten, 0.84F * jitter);
            }
            case AK47 -> {
                playLayer(TMMSounds.ITEM_REVOLVER_SHOOT, pos, isSelf, 0.90F * distAtten, 0.55F * jitter);
                playLayer(SoundEvents.FIREWORK_ROCKET_BLAST, pos, isSelf, 0.52F * distAtten, 0.56F * jitter);
                playLayer(TMMSounds.ITEM_DERRINGER_RELOAD, pos, isSelf, 0.26F * distAtten, 0.90F);
            }
            case LMG -> {
                playLayer(TMMSounds.ITEM_SNIPER_RIFLE_SHOOT, pos, isSelf, 0.78F * distAtten, 0.62F * jitter);
                playLayer(SoundEvents.GENERIC_EXPLODE.value(), pos, isSelf, 0.26F * distAtten, 0.68F * jitter);
            }
            case MAGNUM -> {
                playLayer(TMMSounds.ITEM_REVOLVER_SHOOT, pos, isSelf, 0.98F * distAtten, 0.57F * jitter);
                playLayer(TMMSounds.ITEM_SNIPER_RIFLE_SHOOT, pos, isSelf, 0.50F * distAtten, 0.72F * jitter);
            }
            case SHOTGUN -> {
                playLayer(TMMSounds.ITEM_SNIPER_RIFLE_SHOOT, pos, isSelf, 0.94F * distAtten, 0.54F * jitter);
                playLayer(SoundEvents.GENERIC_EXPLODE.value(), pos, isSelf, 0.44F * distAtten, 0.62F * jitter);
            }
            case HEAVY_RIFLE -> {
                playLayer(TMMSounds.ITEM_SNIPER_RIFLE_SHOOT, pos, isSelf, 1.05F * distAtten, 0.50F * jitter);
                playLayer(SoundEvents.GENERIC_EXPLODE.value(), pos, isSelf, 0.56F * distAtten, 0.50F * jitter);
                playLayer(TMMSounds.ITEM_SNIPER_RIFLE_RELOAD, pos, isSelf, 0.36F * distAtten, 0.82F);
            }
            case PLASMA_RIFLE -> {
                playLayer(SoundEvents.WARDEN_SONIC_BOOM, pos, isSelf, 0.48F * distAtten, 1.38F * jitter);
                playLayer(TMMSounds.ITEM_REVOLVER_SHOOT, pos, isSelf, 0.52F * distAtten, 0.72F * jitter);
                playLayer(SoundEvents.RESPAWN_ANCHOR_CHARGE, pos, isSelf, 0.32F * distAtten, 1.55F * jitter);
            }
        }
    }

    public static void playReload(BiohazardGunSpec spec, Vec3 pos, boolean finish) {
        float distAtten = computeAtten(pos, true);
        if (spec == BiohazardGunSpec.HEAVY_RIFLE || spec == BiohazardGunSpec.LMG) {
            playLayer(TMMSounds.ITEM_SNIPER_RIFLE_RELOAD, pos, true, 0.68F * distAtten, finish ? 1.06F : 0.84F);
        } else {
            playLayer(TMMSounds.ITEM_DERRINGER_RELOAD, pos, true, 0.72F * distAtten, finish ? 1.12F : 0.88F);
        }
    }

    public static void playHit(boolean headshot, boolean shieldBreak) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        Vec3 pos = mc.player.getEyePosition(1.0F);
        if (headshot) {
            playLayer(SoundEvents.ARROW_HIT_PLAYER, pos, true, 0.75F, 1.48F);
            playLayer(SoundEvents.PLAYER_ATTACK_CRIT, pos, true, 0.55F, 1.25F);
        } else if (shieldBreak) {
            playLayer(SoundEvents.SHIELD_BREAK, pos, true, 0.70F, 1.15F);
        } else {
            playLayer(SoundEvents.PLAYER_HURT_SWEET_BERRY_BUSH, pos, true, 0.42F, 1.25F);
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
        playLayer(TMMSounds.ITEM_REVOLVER_CLICK, mc.player.getEyePosition(1.0F), true, 0.65F, 1.15F);
    }

    public static void playLowAmmoTick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        playLayer(TMMSounds.ITEM_REVOLVER_CLICK, mc.player.getEyePosition(1.0F), true, 0.35F, 1.55F);
    }

    public static void playKillConfirm(boolean permKill) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        Vec3 pos = mc.player.getEyePosition(1.0F);
        if (permKill) {
            playLayer(SoundEvents.PLAYER_ATTACK_CRIT, pos, true, 0.85F, 0.90F);
            playLayer(SoundEvents.ANVIL_LAND, pos, true, 0.25F, 1.65F);
        } else {
            playLayer(SoundEvents.EXPERIENCE_ORB_PICKUP, pos, true, 0.55F, 1.18F);
        }
    }

    public static void playEquipFoley() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        playLayer(SoundEvents.ARMOR_EQUIP_IRON.value(), mc.player.getEyePosition(1.0F), true,
                0.30F, 1.32F + (System.nanoTime() % 5L) * 0.02F);
    }

    public static void playAdsToggle(boolean enter) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        playLayer(enter ? TMMSounds.ITEM_SCOPE_ATTACH : TMMSounds.ITEM_SCOPE_DETACH,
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

    private static void playLayer(SoundEvent event, Vec3 pos, boolean isSelf, float volume, float pitch) {
        Minecraft mc = Minecraft.getInstance();
        if (event == null || mc.level == null) {
            return;
        }
        if (isSelf) {
            mc.getSoundManager().play(SimpleSoundInstance.forUI(event, pitch, volume));
        } else {
            mc.level.playLocalSound(pos.x, pos.y, pos.z, event, SoundSource.PLAYERS, volume, pitch, false);
        }
    }
}
