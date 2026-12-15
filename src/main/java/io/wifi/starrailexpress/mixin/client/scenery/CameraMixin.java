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

package io.wifi.starrailexpress.mixin.client.scenery;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.api.AreasSettings.BackgroundAmbienceSound;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.render.weather.WeatherBlend;
import net.exmo.sre.planecrash.client.PlaneCrashClientEffects;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.levelgen.synth.ImprovedNoise;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
public class CameraMixin {
    @Shadow
    private Quaternionf rotation;

    @Unique
    private static final ImprovedNoise sampler = new ImprovedNoise(RandomSource.create());

    /** 抖动强度从室内到室外、从无风到有风的时间常数（秒）：指数逼近，不随帧率跳变。 */
    @Unique
    private static final float sre$shakeOutdoorTau = 0.25F;
    @Unique
    private static final float sre$shakeWindTau = 0.45F;
    @Unique
    private static float sre$shakeOutdoorBlend;
    @Unique
    private static float sre$shakeWindBlend;
    /** 上一次推进相位的时间戳与累计相位：取代原来按 tickCount 计算的相位。 */
    @Unique
    private static long sre$shakeLastNanos;
    @Unique
    private static float sre$shakePhase;

    @Unique
    private static float randomizeOffset(int offset) {
        float intensity = 0.2f;

        float min = -intensity * 2;
        float max = intensity * 2;
        float sampled = (float) sampler.noise((Minecraft.getInstance().level.getGameTime() % 24000L
                + Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false)) / intensity, offset, 0) * 1.5f;
        return min >= max ? min : sampled * max;
    }

    @Inject(method = "setup", at = @At("RETURN"))
    private void tmm$doScreenshake(BlockGetter area, Entity focusedEntity, boolean thirdPerson, boolean inverseView,
            float tickDelta, CallbackInfo ci) {
        if (SREClient.isTrainMoving() && !SREClientConfig.instance().disableScreenShake && SREClient.gameComponent.isRunning()
                && SREClient.gameComponent.isOutsideSoundsAvailable()
                && BackgroundAmbienceSound.train.equals(SREClient.areaComponent.areasSettings.sceneOutsideSound)
                && SREClient.isPlayerAliveAndInSurvivalIgnoreShitSplit()) {
            Camera camera = (Camera) (Object) this;

            LocalPlayer player = Minecraft.getInstance().player;
            boolean outside = SRE.isSkyVisible(player);
            boolean wind = outside && SRE.isExposedToWind(player);

            long now = System.nanoTime();
            long previous = sre$shakeLastNanos;
            sre$shakeLastNanos = now;
            // 卡顿后 dt 可能很大：钳到 0.25s，避免过渡一步到位
            float deltaSeconds = previous == 0L ? 0.0F : (float) Math.min((now - previous) / 1.0E9D, 0.25D);

            if (previous == 0L) {
                // 首帧直接对齐目标强度，避免刚进入局内时抖动淡入
                sre$shakeOutdoorBlend = outside ? 1.0F : 0.0F;
                sre$shakeWindBlend = wind ? 1.0F : 0.0F;
            } else {
                sre$shakeOutdoorBlend = WeatherBlend.approachSeconds(sre$shakeOutdoorBlend, outside ? 1.0F : 0.0F,
                        deltaSeconds, sre$shakeOutdoorTau);
                sre$shakeWindBlend = WeatherBlend.approachSeconds(sre$shakeWindBlend, wind ? 1.0F : 0.0F,
                        deltaSeconds, sre$shakeWindTau);
            }

            float moodScale = (1 + (1 - SREClient.moodComponent.getMood())) * 2.5f;
            float amplitude = Mth.lerp(sre$shakeOutdoorBlend, 0.0025f, 0.004f) * moodScale;
            float strength = Mth.lerp(sre$shakeOutdoorBlend, 0.5f, 1f);

            // 风力抖动按风力强度淡入淡出，进出车厢时不会突然开始/停止摆头
            float yawOffset = 0;
            float pitchOffset = 0;
            if (sre$shakeWindBlend > 0.01f) {
                yawOffset = 1.5f * randomizeOffset(10) * sre$shakeWindBlend;
                pitchOffset = 1.5f * randomizeOffset(-10) * sre$shakeWindBlend;
            }

            // 相位按真实经过时间推进：等价于原来的「tickCount + tickDelta」，但帧率与卡顿无关
            sre$shakePhase += deltaSeconds * 20.0f * strength;
            float phase = sre$shakePhase;

            camera.setRotation(camera.getYRot() + yawOffset, camera.getXRot() + pitchOffset);
            camera.setPosition(camera.getPosition().add(0, Math.sin(phase) / 2f * amplitude,
                    Math.cos(phase) * amplitude));
        } else {
            sre$shakeOutdoorBlend = 0.0f;
            sre$shakeWindBlend = 0.0f;
            sre$shakeLastNanos = 0L;
            sre$shakePhase = 0.0f;
        }
        if (PlaneCrashClientEffects.isTremorActive()) {
            Camera camera = (Camera) (Object) this;
            var jitter = PlaneCrashClientEffects.computeCamera(camera, tickDelta);
            camera.setRotation(camera.getYRot() + jitter.yaw(), camera.getXRot() + jitter.pitch());
            camera.setPosition(camera.getPosition().add(jitter.x(), jitter.y(), jitter.z()));
            PlaneCrashClientEffects.applyRoll(this.rotation, jitter.roll());
        }
        if (org.agmas.noellesroles.client.RefugeeDesperadoClientFx.isTremorActive()) {
            Camera camera = (Camera) (Object) this;
            var jitter = org.agmas.noellesroles.client.RefugeeDesperadoClientFx.computeCamera(tickDelta);
            camera.setRotation(camera.getYRot() + jitter.yaw(), camera.getXRot() + jitter.pitch());
            camera.setPosition(camera.getPosition().add(jitter.x(), jitter.y(), jitter.z()));
        }
        if (org.agmas.noellesroles.client.CommandBlockImpactClient.isTremorActive()) {
            Camera camera = (Camera) (Object) this;
            var jitter = org.agmas.noellesroles.client.CommandBlockImpactClient.computeCamera(tickDelta);
            camera.setRotation(camera.getYRot() + jitter.yaw(), camera.getXRot() + jitter.pitch());
            camera.setPosition(camera.getPosition().add(jitter.x(), jitter.y(), 0.0D));
        }
        if (org.agmas.noellesroles.client.CommandBlockFinaleClient.isActive()) {
            org.agmas.noellesroles.client.CommandBlockFinaleClient.applyRoll(this.rotation, tickDelta);
        }
        io.wifi.starrailexpress.client.cinematic.CinematicFeelClient.applyCamera(
                (Camera) (Object) this, this.rotation, thirdPerson, tickDelta);
        io.wifi.starrailexpress.client.cinematic.SpectatorCameraDirector.applyCamera(
                (Camera) (Object) this, this.rotation, thirdPerson, tickDelta);
    }
}
