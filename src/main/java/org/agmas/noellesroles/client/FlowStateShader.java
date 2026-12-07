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

import io.wifi.starrailexpress.cca.SREPlayerTaskComponent;
import io.wifi.starrailexpress.client.PostProcessor;
import io.wifi.starrailexpress.client.SREClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.EffectInstance;
import net.minecraft.client.renderer.PostPass;
import net.minecraft.world.entity.Pose;

/**
 * Flow mode ("心流模式") post-processing shader:
 * When the player has the MEDITATE ("蹲下思考") task and crouches,
 * the surrounding world gradually darkens while keeping HUD and task info crisp.
 * Prone/crawling ({@link Pose#SWIMMING}) never activates the effect.
 */
public final class FlowStateShader {
    public static final FlowStateShader INSTANCE = new FlowStateShader();

    private PostProcessor post;
    private float flowIntensity = 0.0f;
    private long lastUpdateNanos = 0L;

    private FlowStateShader() {
    }

    public void initPostProcessor() {
        if (post != null) {
            return;
        }
        post = new PostProcessor();
        post.addSinglePassEntry("flow_state", this::preparePass);
    }

    public static boolean shouldActivate(LocalPlayer player) {
        if (player == null || SREClient.isPlayerSpectator()) {
            return false;
        }
        // 只有蹲下姿态才触发；趴下/匍匐用的是 SWIMMING 姿态，必须排除
        if (player.getPose() != Pose.CROUCHING) {
            return false;
        }
        SREPlayerTaskComponent taskComponent = SREPlayerTaskComponent.KEY.get(player);
        return taskComponent != null
                && taskComponent.tasks.containsKey(SREPlayerTaskComponent.Task.MEDITATE);
    }

    public float getFlowIntensity() {
        return flowIntensity;
    }

    public boolean isFlowActive() {
        return flowIntensity > 0.05f;
    }

    private void updateIntensity(LocalPlayer player) {
        long now = System.nanoTime();
        if (lastUpdateNanos == 0L) {
            lastUpdateNanos = now;
            return;
        }
        float dt = Math.min(0.1f, Math.max(0.0f, (now - lastUpdateNanos) / 1_000_000_000.0f));
        lastUpdateNanos = now;

        // 趴下/匍匐时立即撤掉滤镜，避免从蹲下切换过去后还残留
        if (player.getPose() == Pose.SWIMMING) {
            flowIntensity = 0.0f;
            return;
        }

        if (shouldActivate(player)) {
            flowIntensity = Math.min(1.0f, flowIntensity + 0.7f * dt);
        } else {
            flowIntensity = Math.max(0.0f, flowIntensity - 2.5f * dt);
        }
    }

    private boolean preparePass(PostPass pass) {
        if (flowIntensity <= 0.002f) {
            return false;
        }
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.level == null) {
            return false;
        }
        EffectInstance effect = pass.getEffect();
        if (effect == null) {
            return false;
        }
        set(effect, "Strength", flowIntensity);
        set(effect, "Time", (client.level.getGameTime() + client.getTimer().getGameTimeDeltaPartialTick(true)) / 20.0f);
        return true;
    }

    private static void set(EffectInstance effect, String name, float value) {
        var uniform = effect.safeGetUniform(name);
        if (uniform != null) {
            uniform.set(value);
        }
    }

    public void renderPostProcess(float partialTicks) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.level == null) {
            flowIntensity = 0.0f;
            lastUpdateNanos = 0L;
            return;
        }
        updateIntensity(client.player);
        if (post == null || flowIntensity <= 0.002f) {
            return;
        }
        for (PostProcessor.PostPassEntry entry : post.passEntries) {
            if (entry.getInPass() == null || entry.getOutPass() == null
                    || entry.getInProcessor() != null && !entry.getInProcessor().apply(entry.getInPass())
                    || entry.getOutProcessor() != null && !entry.getOutProcessor().apply(entry.getOutPass())) {
                continue;
            }
            entry.getInPass().process(partialTicks);
            entry.getOutPass().process(partialTicks);
        }
    }

    public void resize(int width, int height) {
        if (post != null) {
            post.resize(width, height);
        }
    }
}
