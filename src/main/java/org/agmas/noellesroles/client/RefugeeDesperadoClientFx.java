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

package org.agmas.noellesroles.client;

import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.client.particle.CustomParticleHandlers;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.modifier.refugee.RefugeeDesperadoFx;
import org.agmas.noellesroles.utils.RoleUtils;
import org.joml.Vector3f;
import pro.fazeclan.river.stupid_express.client.StupidExpressClient;

/**
 * 难民亡命徒出场 / 剑气 / 枪束 / 压迫感视觉、心跳与微震。
 */
public final class RefugeeDesperadoClientFx {
    private static final DustParticleOptions RED_DUST = new DustParticleOptions(new Vector3f(0.92F, 0.08F, 0.08F), 1.15F);
    private static final DustParticleOptions CRIMSON_DUST = new DustParticleOptions(new Vector3f(0.55F, 0.04F, 0.08F), 1.4F);

    /** 登场演出滤镜的血色（暗红）与开场闪白偏红。 */
    private static final int RED_FILTER_RGB = 0xBE1414;
    private static final int DARK_CRIMSON_RGB = 0x2B0206;
    private static final int FLASH_RGB = 0xFFE6E6;
    private static final int KILL_FLASH_RGB = 0xD90E1A;
    /** 登场血色滤镜最浓时的不透明度。 */
    private static final float RED_FILTER_MAX_ALPHA = 0.72F;
    private static final float RED_FILTER_RAMP_END = 0.75F;
    private static final float RED_FILTER_FADE_START = 0.22F;
    private static final float SPAWN_FLASH_END = 0.12F;
    private static final double PROXIMITY_FAR = 24.0D;
    private static final double PROXIMITY_NEAR = 4.0D;
    private static final int VIGNETTE_BANDS = 8;

    private static ClientLevel lastLevel;
    private static ClientLevel spawnLevel;
    private static int spawnTicks;
    private static int spawnDuration;
    private static Vec3 spawnOrigin = Vec3.ZERO;
    private static int tremorTicks;
    private static int tremorDuration;
    private static int killPulseTicks;
    private static int killPulseDuration;
    private static float dreadStrength;
    private static float proximityDread;
    private static float heartbeatPhase;
    private static int dreadAmbientTicks;

    private RefugeeDesperadoClientFx() {
    }

    public static void register() {
        CustomParticleHandlers.register(RefugeeDesperadoFx.SPAWN_ID, (level, origin, durationTicks, params) -> {
            lastLevel = level;
            spawnLevel = level;
            startSpawn(origin, durationTicks <= 0 ? RefugeeDesperadoFx.SPAWN_FOCUS_TICKS : durationTicks);
            paintSpawnFrame(level, origin, 0, spawnDuration);
        });
        CustomParticleHandlers.register(RefugeeDesperadoFx.KILL_PULSE_ID, (level, origin, durationTicks, params) -> {
            lastLevel = level;
            int duration = Math.max(12, durationTicks);
            killPulseDuration = duration;
            killPulseTicks = duration;
            tremorDuration = Math.max(tremorDuration, 12);
            tremorTicks = Math.max(tremorTicks, 12);
        });
        CustomParticleHandlers.register(RefugeeDesperadoFx.SLASH_ID, RefugeeDesperadoClientFx::paintSlash);
        CustomParticleHandlers.register(RefugeeDesperadoFx.BEAM_ID, RefugeeDesperadoClientFx::paintBeam);
        ClientTickEvents.END_CLIENT_TICK.register(RefugeeDesperadoClientFx::tick);
    }

    public static boolean isTremorActive() {
        return tremorTicks > 0 || (dreadStrength > 0.25F && proximityDread > 0.25F);
    }

    public static float getPulseIntensity() {
        float killPulse = killPulseDuration > 0 && killPulseTicks > 0
                ? (float) killPulseTicks / killPulseDuration
                : 0.0F;
        float spawnFlash = 0.0F;
        if (spawnDuration > 0 && spawnTicks > 0) {
            float progress = Mth.clamp((spawnDuration - spawnTicks) / (float) spawnDuration, 0.0F, 1.0F);
            spawnFlash = progress < SPAWN_FLASH_END ? (1.0F - progress / SPAWN_FLASH_END) : 0.0F;
        }
        return Mth.clamp(killPulse + proximityDread * 0.65F + spawnFlash * 0.85F, 0.0F, 1.0F);
    }

    public static CameraJitter computeCamera(float tickDelta) {
        if (SREClientConfig.screenShakeDisabled()) {
            return CameraJitter.NONE;
        }
        float yaw = 0.0F;
        float pitch = 0.0F;
        double x = 0.0D;
        double y = 0.0D;
        double z = 0.0D;

        if (tremorTicks > 0) {
            float t = tremorDuration - tremorTicks + tickDelta;
            float base = Mth.clamp((float) tremorTicks / Math.max(1, tremorDuration), 0.15F, 1.0F) * 0.42F;
            float slamBoost = 1.0F;
            if (spawnTicks > 0 && spawnDuration > 0) {
                int elapsed = spawnDuration - spawnTicks;
                if (elapsed < 12) {
                    slamBoost = 1.0F + 0.8F * (1.0F - elapsed / 12.0F);
                }
            }
            float intensity = base * slamBoost;
            yaw += Mth.sin(t * 1.55F) * 0.55F * intensity;
            pitch += Mth.cos(t * 1.9F) * 0.38F * intensity;
            x += Mth.sin(t * 2.2F) * 0.045D * intensity;
            y += Mth.cos(t * 1.7F) * 0.03D * intensity;
            z += Mth.sin(t * 1.25F) * 0.045D * intensity;
        }

        if (dreadStrength > 0.25F && proximityDread > 0.25F) {
            float t = dreadAmbientTicks + tickDelta;
            float amp = Mth.clamp((dreadStrength - 0.25F) * (proximityDread - 0.25F) * 0.22F, 0.0F, 0.14F);
            yaw += Mth.sin(t * 1.15F) * amp;
            pitch += Mth.cos(t * 1.45F) * amp * 0.75F;
        }

        if (yaw == 0.0F && pitch == 0.0F && x == 0.0D && y == 0.0D && z == 0.0D) {
            return CameraJitter.NONE;
        }
        return new CameraJitter(yaw, pitch, x, y, z);
    }

    public record CameraJitter(float yaw, float pitch, double x, double y, double z) {
        static final CameraJitter NONE = new CameraJitter(0, 0, 0, 0, 0);
    }

    /**
     * 亡命徒登场冲击、持续压迫暗角、心跳黑边与击杀血闪。
     */
    public static void renderOverlay(GuiGraphics guiGraphics, DeltaTracker deltaTracker) {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null) {
            return;
        }
        if (spawnTicks <= 0 && killPulseTicks <= 0 && dreadStrength <= 0.01F) {
            return;
        }
        int width = guiGraphics.guiWidth();
        int height = guiGraphics.guiHeight();
        float partial = deltaTracker == null ? 0.0F
                : Mth.clamp(deltaTracker.getGameTimeDeltaPartialTick(true), 0.0F, 1.0F);

        float killRatio = killPulseDuration > 0 && killPulseTicks > 0
                ? Mth.clamp((killPulseTicks - partial) / (float) killPulseDuration, 0.0F, 1.0F)
                : 0.0F;
        float killFlash = killRatio * killRatio;

        if (dreadStrength > 0.01F || killFlash > 0.01F) {
            float phase = Mth.frac(heartbeatPhase);
            float beat1 = (float) Math.pow(Math.max(0.0D, Math.sin(phase * Math.PI)), 6.0D);
            float beat2 = 0.55F * (float) Math.pow(Math.max(0.0D, Math.sin((phase - 0.22F) * Math.PI)), 8.0D);
            float beat = Mth.clamp(beat1 + beat2, 0.0F, 1.0F);

            float vigAlpha = dreadStrength * (0.28F + proximityDread * 0.32F + beat * (0.14F + proximityDread * 0.20F))
                    + killFlash * 0.32F;
            drawVignette(guiGraphics, width, height, Mth.clamp(vigAlpha, 0.0F, 0.85F));

            float barRatio = (0.045F + proximityDread * 0.03F) * Math.max(dreadStrength, killFlash * 0.6F);
            int barHeight = Math.round(height * barRatio);
            if (barHeight > 0) {
                int barAlpha = Mth.clamp((int) ((0.68F * dreadStrength + 0.25F * killFlash) * 255.0F), 0, 220);
                if (barAlpha > 1) {
                    int barColor = (barAlpha << 24) | DARK_CRIMSON_RGB;
                    guiGraphics.fill(0, 0, width, barHeight, barColor);
                    guiGraphics.fill(0, height - barHeight, width, height, barColor);
                }
            }

            float borderPeak = Math.max(killFlash, proximityDread * beat * dreadStrength);
            if (borderPeak > 0.42F) {
                int borderAlpha = Mth.clamp((int) ((borderPeak - 0.42F) * 1.4F * 255.0F), 0, 180);
                int borderColor = (borderAlpha << 24) | RED_FILTER_RGB;
                guiGraphics.fill(0, 0, width, 2, borderColor);
                guiGraphics.fill(0, height - 2, width, height, borderColor);
                guiGraphics.fill(0, 0, 2, height, borderColor);
                guiGraphics.fill(width - 2, 0, width, height, borderColor);
            }
        }

        if (killFlash > 0.01F) {
            int a = Mth.clamp((int) (killFlash * 0.34F * 255.0F), 0, 255);
            if (a > 1) {
                guiGraphics.fill(0, 0, width, height, (a << 24) | KILL_FLASH_RGB);
            }
        }

        if (spawnTicks > 0 && spawnDuration > 0 && spawnLevel == client.level) {
            float progress = Mth.clamp((spawnDuration - spawnTicks + partial) / (float) spawnDuration, 0.0F, 1.0F);
            float ramp = Mth.clamp(progress / RED_FILTER_RAMP_END, 0.0F, 1.0F);
            float fadeOut = Mth.clamp((1.0F - progress) / RED_FILTER_FADE_START, 0.0F, 1.0F);
            float alpha = RED_FILTER_MAX_ALPHA * ramp * ramp * fadeOut;
            int a = Mth.clamp((int) (alpha * 255.0F), 0, 255);
            if (a > 1) {
                guiGraphics.fill(0, 0, width, height, (a << 24) | RED_FILTER_RGB);
            }
            if (progress < SPAWN_FLASH_END) {
                float flashRatio = 1.0F - progress / SPAWN_FLASH_END;
                int flashAlpha = Mth.clamp((int) (flashRatio * flashRatio * 0.58F * 255.0F), 0, 255);
                if (flashAlpha > 1) {
                    guiGraphics.fill(0, 0, width, height, (flashAlpha << 24) | FLASH_RGB);
                }
            }
            float letterboxCurve = Mth.clamp(Math.min(progress / 0.15F, (1.0F - progress) / 0.22F), 0.0F, 1.0F);
            int letterboxH = Math.max(18, Math.round(height * 0.18F * letterboxCurve));
            int edgeAlpha = Mth.clamp((int) (letterboxCurve * 0.82F * 255.0F), 0, 220);
            if (edgeAlpha > 1 && letterboxH > 0) {
                int edgeColor = (edgeAlpha << 24) | DARK_CRIMSON_RGB;
                guiGraphics.fill(0, 0, width, letterboxH, edgeColor);
                guiGraphics.fill(0, height - letterboxH, width, height, edgeColor);
            }
        }
    }

    private static void drawVignette(GuiGraphics guiGraphics, int width, int height, float maxAlpha) {
        if (maxAlpha <= 0.01F) {
            return;
        }
        int maxThicknessY = Math.max(16, Math.round(height * 0.24F));
        int maxThicknessX = Math.max(16, Math.round(width * 0.20F));
        for (int i = 0; i < VIGNETTE_BANDS; i++) {
            float t = (VIGNETTE_BANDS - i) / (float) VIGNETTE_BANDS;
            float bandAlpha = maxAlpha * t * t * 0.42F;
            int a = Mth.clamp((int) (bandAlpha * 255.0F), 0, 255);
            if (a <= 1) {
                continue;
            }
            int color = (a << 24) | RED_FILTER_RGB;
            int ty = Math.max(2, Math.round(maxThicknessY * (i + 1) / (float) VIGNETTE_BANDS));
            int tx = Math.max(2, Math.round(maxThicknessX * (i + 1) / (float) VIGNETTE_BANDS));
            guiGraphics.fill(0, 0, width, ty, color);
            guiGraphics.fill(0, height - ty, width, height, color);
            guiGraphics.fill(0, 0, tx, height, color);
            guiGraphics.fill(width - tx, 0, width, height, color);
        }
    }

    private static void startSpawn(Vec3 origin, int durationTicks) {
        spawnOrigin = origin;
        spawnDuration = Math.max(20, durationTicks);
        spawnTicks = spawnDuration;
        tremorDuration = spawnDuration;
        tremorTicks = spawnDuration;
    }

    private static void resetState() {
        spawnLevel = null;
        spawnTicks = 0;
        spawnDuration = 0;
        tremorTicks = 0;
        tremorDuration = 0;
        killPulseTicks = 0;
        killPulseDuration = 0;
        dreadStrength = 0.0F;
        proximityDread = 0.0F;
        heartbeatPhase = 0.0F;
        dreadAmbientTicks = 0;
    }

    private static void tick(Minecraft client) {
        if (client.level == null || client.level != lastLevel) {
            lastLevel = client.level;
            resetState();
            return;
        }
        if (spawnLevel != null && spawnLevel != client.level) {
            spawnLevel = null;
            spawnTicks = 0;
        }
        if (tremorTicks > 0) {
            tremorTicks--;
        }
        if (killPulseTicks > 0) {
            killPulseTicks--;
        }

        float targetDread = Mth.clamp(StupidExpressClient.getWeavingShaderStrength(), 0.0F, 1.0F);
        dreadStrength += (targetDread - dreadStrength) * 0.18F;
        if (dreadStrength < 0.005F && targetDread == 0.0F) {
            dreadStrength = 0.0F;
        }

        float targetProximity = computeProximityDread(client);
        proximityDread += (targetProximity - proximityDread) * 0.2F;
        if (proximityDread < 0.005F && targetProximity == 0.0F) {
            proximityDread = 0.0F;
        }

        if (dreadStrength > 0.01F) {
            dreadAmbientTicks++;
            float prevPhase = heartbeatPhase;
            heartbeatPhase = Mth.frac(heartbeatPhase + 0.095F + proximityDread * 0.135F);
            if (heartbeatPhase < prevPhase
                    && dreadStrength > 0.2F
                    && proximityDread > 0.2F
                    && client.player != null
                    && client.player.isAlive()
                    && !client.player.isSpectator()) {
                client.player.playSound(SoundEvents.WARDEN_HEARTBEAT,
                        0.35F + proximityDread * 0.65F,
                        0.72F + proximityDread * 0.28F);
            }
            if (dreadStrength > 0.2F) {
                spawnDreadParticles(client);
            }
        }

        if (spawnTicks <= 0) {
            return;
        }
        int elapsed = spawnDuration - spawnTicks;
        paintSpawnFrame(client.level, spawnOrigin, elapsed, spawnDuration);
        spawnTicks--;
    }

    private static float computeProximityDread(Minecraft client) {
        if (dreadStrength <= 0.05F || client.player == null || client.level == null) {
            return 0.0F;
        }
        if (RoleUtils.isPlayerTheJob(client.player, TMMRoles.LOOSE_END)) {
            return 0.0F;
        }
        double nearestDist = Double.MAX_VALUE;
        for (Player other : client.level.players()) {
            if (other == client.player || !other.isAlive() || other.isSpectator()) {
                continue;
            }
            if (RoleUtils.isPlayerTheJob(other, TMMRoles.LOOSE_END)) {
                double d = other.distanceTo(client.player);
                if (d < nearestDist) {
                    nearestDist = d;
                }
            }
        }
        if (nearestDist >= PROXIMITY_FAR) {
            return 0.0F;
        }
        return Mth.clamp((float) ((PROXIMITY_FAR - nearestDist) / (PROXIMITY_FAR - PROXIMITY_NEAR)), 0.0F, 1.0F);
    }

    private static void spawnDreadParticles(Minecraft client) {
        ClientLevel level = client.level;
        Player local = client.player;
        if (level == null || local == null) {
            return;
        }
        if (dreadAmbientTicks % 3 == 0) {
            double rx = (level.random.nextDouble() - 0.5D) * 14.0D;
            double ry = (level.random.nextDouble() - 0.2D) * 6.0D;
            double rz = (level.random.nextDouble() - 0.5D) * 14.0D;
            level.addParticle(ParticleTypes.ASH,
                    local.getX() + rx, local.getY() + ry, local.getZ() + rz,
                    0.0D, -0.02D, 0.0D);
        }
        if (dreadAmbientTicks % 5 == 0) {
            double rx = (level.random.nextDouble() - 0.5D) * 12.0D;
            double ry = level.random.nextDouble() * 3.5D;
            double rz = (level.random.nextDouble() - 0.5D) * 12.0D;
            level.addParticle(ParticleTypes.CRIMSON_SPORE,
                    local.getX() + rx, local.getY() + ry, local.getZ() + rz,
                    0.0D, 0.01D, 0.0D);
        }
        if (dreadAmbientTicks % 2 == 0) {
            for (Player other : level.players()) {
                if (!other.isAlive() || other.isSpectator() || !RoleUtils.isPlayerTheJob(other, TMMRoles.LOOSE_END)) {
                    continue;
                }
                double a = level.random.nextDouble() * Math.PI * 2.0D;
                double r = 0.4D + level.random.nextDouble() * 0.85D;
                double py = other.getY() + 0.15D + level.random.nextDouble() * 1.6D;
                level.addParticle(CRIMSON_DUST,
                        other.getX() + Math.cos(a) * r, py, other.getZ() + Math.sin(a) * r,
                        0.0D, 0.03D, 0.0D);
                if (dreadAmbientTicks % 4 == 0) {
                    level.addParticle(ParticleTypes.SOUL_FIRE_FLAME,
                            other.getX() + Math.cos(a) * r * 0.7D, other.getY() + 0.1D,
                            other.getZ() + Math.sin(a) * r * 0.7D,
                            0.0D, 0.06D, 0.0D);
                }
            }
        }
    }

    private static void paintSpawnFrame(ClientLevel level, Vec3 origin, int elapsed, int duration) {
        float progress = duration <= 0 ? 1.0F : Mth.clamp(elapsed / (float) duration, 0.0F, 1.0F);
        double innerRadius = 0.55D + progress * 2.6D;
        double outerRadius = 1.15D + progress * 4.2D;
        int ringCount = 24;
        for (int i = 0; i < ringCount; i++) {
            double angle = (Math.PI * 2.0D * i) / ringCount + elapsed * 0.10D;
            double ix = origin.x + Math.cos(angle) * innerRadius;
            double iz = origin.z + Math.sin(angle) * innerRadius;
            level.addParticle(ParticleTypes.SOUL_FIRE_FLAME, ix, origin.y + 0.08D, iz, 0.0D, 0.05D, 0.0D);
            if (i % 2 == 0) {
                double ox = origin.x + Math.cos(-angle * 1.2D) * outerRadius;
                double oz = origin.z + Math.sin(-angle * 1.2D) * outerRadius;
                level.addParticle(CRIMSON_DUST, ox, origin.y + 0.12D, oz, 0.0D, 0.03D, 0.0D);
                level.addParticle(ParticleTypes.SMOKE, ix, origin.y + 0.04D, iz, 0.0D, 0.03D, 0.0D);
            }
        }
        // 中央猩红黑烟柱，强化降临辨识度。
        for (int h = 0; h < 4; h++) {
            double pillarY = origin.y + 0.3D + h * (0.9D + progress * 0.6D);
            level.addParticle(h % 2 == 0 ? CRIMSON_DUST : ParticleTypes.LARGE_SMOKE,
                    origin.x + (level.random.nextDouble() - 0.5D) * 0.45D,
                    pillarY,
                    origin.z + (level.random.nextDouble() - 0.5D) * 0.45D,
                    0.0D, 0.12D, 0.0D);
        }
        if (elapsed % 2 == 0) {
            for (int i = 0; i < 8; i++) {
                double a = level.random.nextDouble() * Math.PI * 2.0D;
                double r = level.random.nextDouble() * (0.5D + progress * 1.6D);
                level.addParticle(ParticleTypes.SOUL,
                        origin.x + Math.cos(a) * r,
                        origin.y + 0.12D,
                        origin.z + Math.sin(a) * r,
                        0.0D, 0.16D + progress * 0.22D, 0.0D);
            }
        }
        if (elapsed % 2 == 0) {
            level.addParticle(ParticleTypes.LAVA, origin.x, origin.y + 0.15D, origin.z, 0.0D, 0.02D, 0.0D);
        }
        if (progress > 0.45F) {
            double burst = 1.2D + (progress - 0.45F) * 3.0D;
            for (int i = 0; i < 12; i++) {
                double a = (Math.PI * 2.0D * i) / 12.0D;
                level.addParticle(i % 2 == 0 ? ParticleTypes.FLAME : ParticleTypes.LAVA,
                        origin.x + Math.cos(a) * burst,
                        origin.y + 0.9D,
                        origin.z + Math.sin(a) * burst,
                        Math.cos(a) * 0.08D, 0.04D, Math.sin(a) * 0.08D);
            }
        }
    }

    private static void paintSlash(ClientLevel level, Vec3 origin, int durationTicks, float[] params) {
        float yaw = params.length > 0 ? params[0] : 0.0F;
        float pitch = params.length > 1 ? params[1] : 0.0F;
        double length = params.length > 2 ? params[2] : 3.45D;
        float strength = params.length > 3 ? params[3] : 1.0F;
        Vec3 forward = lookFromYawPitch(yaw, pitch);
        Vec3 up = new Vec3(0.0D, 1.0D, 0.0D);
        Vec3 side = forward.cross(up);
        if (side.lengthSqr() < 1.0E-6D) {
            side = new Vec3(1.0D, 0.0D, 0.0D);
        } else {
            side = side.normalize();
        }
        int steps = 10;
        int arcs = strength > 0.6F ? 3 : 2;
        for (int i = 0; i <= steps; i++) {
            double t = i / (double) steps;
            Vec3 along = origin.add(forward.scale(t * length));
            double arc = Math.sin(t * Math.PI) * (0.28D + strength * 0.55D);
            for (int a = 0; a < arcs; a++) {
                double offset = arcs <= 1 ? 0.0D : (a / (double) (arcs - 1) - 0.5D) * 1.35D * arc;
                Vec3 pos = along.add(side.scale(offset)).add(0.0D, Math.sin(t * Math.PI) * 0.12D, 0.0D);
                if (i % 2 == 0) {
                    level.addParticle(ParticleTypes.SOUL_FIRE_FLAME, pos.x, pos.y, pos.z, 0.0D, 0.01D, 0.0D);
                } else {
                    level.addParticle(CRIMSON_DUST, pos.x, pos.y, pos.z, 0.0D, 0.0D, 0.0D);
                }
            }
        }
    }

    private static void paintBeam(ClientLevel level, Vec3 origin, int durationTicks, float[] params) {
        float yaw = params.length > 0 ? params[0] : 0.0F;
        float pitch = params.length > 1 ? params[1] : 0.0F;
        double length = params.length > 2 ? params[2] : 20.0D;
        Vec3 forward = lookFromYawPitch(yaw, pitch);
        int steps = 28;
        for (int i = 0; i <= steps; i++) {
            double t = i / (double) steps;
            Vec3 pos = origin.add(forward.scale(t * length));
            level.addParticle(RED_DUST, pos.x, pos.y, pos.z, 0.0D, 0.0D, 0.0D);
            if (i % 2 == 0) {
                level.addParticle(ParticleTypes.CRIMSON_SPORE, pos.x, pos.y, pos.z, 0.0D, 0.0D, 0.0D);
            }
        }
    }

    private static Vec3 lookFromYawPitch(float yaw, float pitch) {
        float yawRad = yaw * Mth.DEG_TO_RAD;
        float pitchRad = pitch * Mth.DEG_TO_RAD;
        float cosPitch = Mth.cos(pitchRad);
        return new Vec3(-Mth.sin(yawRad) * cosPitch, -Mth.sin(pitchRad), Mth.cos(yawRad) * cosPitch);
    }
}
