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

import com.mojang.blaze3d.platform.GlStateManager;
import io.wifi.starrailexpress.client.PostProcessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.EffectInstance;
import net.minecraft.client.renderer.PostPass;
import net.minecraft.world.effect.MobEffectInstance;
import org.agmas.noellesroles.content.effects.StatusAilmentPolicy;
import org.agmas.noellesroles.init.ModEffects;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;

/**
 * Depth-based myopia: distant geometry goes soft, nearby geometry stays readable.
 */
public final class MyopiaShader {
    public static final MyopiaShader INSTANCE = new MyopiaShader();

    private final Matrix4f projection = new Matrix4f();
    private final Matrix4f projectionInverse = new Matrix4f();
    private PostProcessor post;

    private MyopiaShader() {
    }

    public void initPostProcessor() {
        if (post != null) {
            return;
        }
        Minecraft client = Minecraft.getInstance();
        post = new PostProcessor();
        post.addLazySinglePassEntry(
                "myopia",
                () -> client.player != null && (client.player.hasEffect(ModEffects.MYOPIA)
                        || org.agmas.noellesroles.client.dream.TrueDreamClient.getShatteringBlurStrength() > 0.005F),
                pass -> pass.addAuxAsset("DepthSampler", () -> {
                    int id = client.getMainRenderTarget().getDepthTextureId();
                    GlStateManager._bindTexture(id);
                    GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
                    GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
                    GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL14.GL_TEXTURE_COMPARE_MODE, GL11.GL_NONE);
                    return id;
                }, client.getMainRenderTarget().width, client.getMainRenderTarget().height),
                this::preparePass);
    }

    private boolean preparePass(PostPass pass) {
        Minecraft client = Minecraft.getInstance();
        LocalPlayer player = client.player;
        if (player == null) {
            return false;
        }
        MobEffectInstance effectInstance = player.getEffect(ModEffects.MYOPIA);
        float dreamBlur = org.agmas.noellesroles.client.dream.TrueDreamClient.getShatteringBlurStrength();
        if (effectInstance == null && dreamBlur <= 0.005F) {
            return false;
        }
        EffectInstance effect = pass.getEffect();
        if (effect == null) {
            return false;
        }
        projection.set(client.gameRenderer.getProjectionMatrix(client.options.fov().get()));
        projection.invert(projectionInverse);
        float strength = 0.0F;
        float focusBlocks = 64.0F;
        if (effectInstance != null) {
            int amplifier = effectInstance.getAmplifier();
            strength = StatusAilmentPolicy.myopiaStrength(amplifier);
            focusBlocks = StatusAilmentPolicy.myopiaFocusBlocks(amplifier);
        }
        if (dreamBlur > 0.005F) {
            strength = Math.max(strength, dreamBlur);
            focusBlocks = Math.min(focusBlocks,
                    org.agmas.noellesroles.client.dream.TrueDreamClient.getShatteringBlurFocusBlocks());
        }
        set(effect, "Strength", strength);
        set(effect, "FocusDistance", focusBlocks);
        set(effect, "ProjectionInv", projectionInverse);
        return true;
    }

    private static void set(EffectInstance effect, String name, float value) {
        var uniform = effect.safeGetUniform(name);
        if (uniform != null) {
            uniform.set(value);
        }
    }

    private static void set(EffectInstance effect, String name, Matrix4f value) {
        var uniform = effect.safeGetUniform(name);
        if (uniform != null) {
            uniform.set(value);
        }
    }

    public boolean renderPostProcess(float partialTicks) {
        initPostProcessor();
        if (post == null) {
            return false;
        }
        return post.renderAndReportAlways(partialTicks);
    }

    public void clearPostProcessor() {
        if (post != null) {
            post.close();
        }
    }

    public void resize(int width, int height) {
        if (post != null) {
            post.resize(width, height);
        }
    }
}
