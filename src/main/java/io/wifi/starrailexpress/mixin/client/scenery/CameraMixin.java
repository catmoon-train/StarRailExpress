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
import net.exmo.sre.planecrash.client.PlaneCrashClientEffects;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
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
            int age = player.tickCount;
            float v = (1 + (1 - SREClient.moodComponent.getMood())) * 2.5f;
            float amplitude = .0025f;
            float strength = 0.5f;

            float yawOffset = 0;
            float pitchOffset = 0;

            if (SRE.isSkyVisible(player)) {
                amplitude = .004f;
                strength = 1f;

                if (SRE.isExposedToWind(player)) {
                    yawOffset = 1.5f * randomizeOffset(10);
                    pitchOffset = 1.5f * randomizeOffset(-10);
                }
            }

            amplitude *= v;

            camera.setRotation(camera.getYRot() + yawOffset, camera.getXRot() + pitchOffset);
            camera.setPosition(camera.getPosition().add(0, Math.sin((age + tickDelta) * strength) / 2f * amplitude,
                    Math.cos((age + tickDelta) * strength) * amplitude));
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
