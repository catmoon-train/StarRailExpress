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

import com.mojang.blaze3d.pipeline.RenderTarget;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.post.PostProcessController;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.PostPass;
import io.wifi.starrailexpress.client.post.ShaderRegistry;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role_data.killer.MaChenXuRoleData;

/**
 * 里世界的独立后处理；共享 PostProcessController 交换缓冲与回拷通道。
 */
public class OtherworldShader {
    public static OtherworldShader instance = new OtherworldShader();

    private PostPass realmPass;
    private boolean failed;

    /** 按需创建；保留旧接口供状态重置后重新初始化。 */
    public void initPostProcessor() {
        if (realmPass != null || failed || !SackGhostRealmFx.hasVisuals()) return;
        Minecraft mc = Minecraft.getInstance();
        try {
            RenderTarget main = mc.getMainRenderTarget();
            RenderTarget swap = PostProcessController.ensureSharedSwapTarget(main);
            realmPass = ShaderRegistry.createPass(mc, ShaderRegistry.Program.OTHERWORLD.path, main, swap);
            realmPass.setOrthoMatrix(PostProcessController.sharedOrthoMatrix(main));
        } catch (Exception error) {
            disable(error);
        } finally {
            mc.getMainRenderTarget().bindWrite(false);
        }
    }

    public void resize(int w, int h) {
        if (realmPass == null || w <= 0 || h <= 0) return;
        Minecraft mc = Minecraft.getInstance();
        RenderTarget main = mc.getMainRenderTarget();
        if (main != null) {
            realmPass.setOrthoMatrix(PostProcessController.sharedOrthoMatrix(main));
        }
    }

    /** 全图影响只读取本人的光环；施法者同步数据作为效果尚未抵达时的后备。 */
    public static boolean isAnyOtherworldActive() {
        if (SackGhostRealmFx.isPreviewActive()) return true;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || !mc.player.isAlive() || mc.player.isSpectator()
                || SREClient.gameComponent == null || !SREClient.gameComponent.isRunning()) return false;
        if (SackGhostClient.hasActiveRealm()) return true;
        if (mc.player.hasEffect(ModEffects.OTHERWORLD_AURA)) return true;
        MaChenXuRoleData data = getLocalMaChenXuComponent();
        return data != null && data.otherworldActive;
    }

    public static MaChenXuRoleData getLocalMaChenXuComponent() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || SREClient.gameComponent == null) return null;
        if (SREClient.gameComponent.isRole(mc.player, ModRoles.MA_CHEN_XU)) {
            return RoleData.getNullable(MaChenXuRoleData.class, mc.player);
        }
        return null;
    }

    public boolean renderPostProcess(float partialTicks) {
        if (!SackGhostRealmFx.hasVisuals() || failed) return false;
        initPostProcessor();
        if (realmPass == null || failed) return false;
        Minecraft mc = Minecraft.getInstance();
        try {
            RenderTarget main = mc.getMainRenderTarget();
            realmPass.setOrthoMatrix(PostProcessController.sharedOrthoMatrix(main));
            var effect = realmPass.getEffect();
            effect.safeGetUniform("Strength").set(SackGhostRealmFx.strength(partialTicks));
            effect.safeGetUniform("Time").set(SackGhostRealmFx.time(partialTicks));
            effect.safeGetUniform("Pressure").set(SackGhostRealmFx.pressure(partialTicks));
            effect.safeGetUniform("Condemned").set(SackGhostRealmFx.markStrength(partialTicks));
            effect.safeGetUniform("Entry").set(SackGhostRealmFx.entry(partialTicks));
            effect.safeGetUniform("WaveProgress").set(SackGhostRealmFx.waveProgress(partialTicks));
            effect.safeGetUniform("WaveDirection").set(SackGhostRealmFx.waveDirection());
            ShaderRegistry.process(realmPass, partialTicks);
            PostProcessController.blitSharedSwapToMain(mc, main, partialTicks);
            return true;
        } catch (Exception error) {
            mc.getMainRenderTarget().bindWrite(true);
            disable(error);
            return false;
        }
    }

    /** 退出、断线与换世界共用清理，既清视觉状态也释放显存。 */
    public void reset() {
        SackGhostRealmFx.reset();
    }

    /** 资源重载后才允许重试失败的着色器，避免每帧重复编译与刷日志。 */
    public void reload() {
        clearPostProcessor();
        failed = false;
    }

    public void clearPostProcessor() {
        if (realmPass != null) {
            realmPass.close();
            realmPass = null;
        }
    }

    private void disable(Exception error) {
        clearPostProcessor();
        failed = true;
        SRE.LOGGER.warn("Otherworld post effect disabled until resource reload; HUD remains available", error);
    }
}
