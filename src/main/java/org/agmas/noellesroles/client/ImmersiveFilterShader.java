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
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.material.FogType;
import org.agmas.noellesroles.init.ModEffects;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;

import java.util.List;
import java.util.function.BooleanSupplier;

public class ImmersiveFilterShader {
    public static final ImmersiveFilterShader instance = new ImmersiveFilterShader();
    private static final ResourceLocation AFTERLIFE_NOISE = ResourceLocation.withDefaultNamespace("textures/gui/shaders/rnoise.png");
    private static final ResourceLocation AFTERLIFE_DIRECTION_NOISE = ResourceLocation.withDefaultNamespace("textures/gui/shaders/rnoisedir.png");
    private static final ResourceLocation AFTERLIFE_SUPER_NOISE = ResourceLocation.withDefaultNamespace("textures/gui/shaders/super_noise.png");
    private static final ResourceLocation AFTERLIFE_DITHER = ResourceLocation.withDefaultNamespace("textures/gui/shaders/dither.png");
    private static final ResourceLocation AFTERLIFE_CONTRAST_NOISE = ResourceLocation.withDefaultNamespace("textures/gui/shaders/contrast_noise.png");
    private static final ResourceLocation BACKROOMS_VHS_NOISE = ResourceLocation.withDefaultNamespace("textures/gui/shaders/vhs_noise.png");

    private final Matrix4f artProjection = new Matrix4f();
    private final Matrix4f artProjectionInverse = new Matrix4f();
    private PostProcessor post;
    private PostProcessor artStylePost;
    private PostProcessor mirrorPost;
    private PostProcessor commandBlockFinalePost;
    private float totalTime = 0.0f;
    private float mirrorStrength = 0.0f;
    private float artHandPass = 0.0f;

    public void initPostProcessor() {
        if (post == null) {
            post = new PostProcessor();
            initPasses();
        }
        if (artStylePost == null) {
            artStylePost = new PostProcessor();
            initArtStylePasses(Minecraft.getInstance());
        }
        if (mirrorPost == null) {
            mirrorPost = new PostProcessor();
            addMirrorReunionPass(Minecraft.getInstance(), mirrorPost);
        }
        if (commandBlockFinalePost == null) {
            commandBlockFinalePost = new PostProcessor();
            addCommandBlockFinalePass(Minecraft.getInstance(), commandBlockFinalePost);
        }
    }

    public void resize(int w, int h) {
        if (post != null) post.resize(w, h);
        if (artStylePost != null) artStylePost.resize(w, h);
        if (mirrorPost != null) mirrorPost.resize(w, h);
        if (commandBlockFinalePost != null) commandBlockFinalePost.resize(w, h);
    }

    public boolean renderPostProcess(float partialTicks) {
        initPostProcessor();
        boolean ran = false;
        if (post != null) ran |= post.renderAndReport(partialTicks);
        if (mirrorPost != null) ran |= mirrorPost.renderAndReportAllowCreative(partialTicks);
        if (commandBlockFinalePost != null) ran |= commandBlockFinalePost.renderAndReportAlways(partialTicks);
        return ran;
    }

    /** 在世界深度清空前执行，借助 DepthSampler 计算几何轮廓与景深云岚。 */
    public boolean renderArtStyleWorld(float partialTicks) {
        initPostProcessor();
        if (artStylePost == null) return false;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return false;
        artHandPass = 0.0f;
        totalTime += 0.016f;
        artProjection.set(mc.gameRenderer.getProjectionMatrix(mc.options.fov().get()));
        artProjection.invert(artProjectionInverse);
        return artStylePost.renderAndReportAlways(partialTicks);
    }

    /** 在第一人称手部渲染完成后执行，仅对前景手持物品像素着色描边。 */
    public boolean renderArtStyleHand(float partialTicks) {
        initPostProcessor();
        if (artStylePost == null) return false;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return false;
        artHandPass = 1.0f;
        artProjection.set(mc.gameRenderer.getProjectionMatrix(mc.options.fov().get()));
        artProjection.invert(artProjectionInverse);
        return artStylePost.renderAndReportAlways(partialTicks);
    }

    public void clearPostProcessor() {
        if (post != null) post.close();
        if (artStylePost != null) artStylePost.close();
        if (mirrorPost != null) mirrorPost.close();
        if (commandBlockFinalePost != null) commandBlockFinalePost.close();
    }

    private boolean process(LocalPlayer player, BooleanSupplier action) {
        return player != null && action.getAsBoolean();
    }

    private void initPasses() {
        Minecraft mc = Minecraft.getInstance();
        addPass(mc, "fairyland", ModEffects.FAIRYLAND_FILTER, 0.65f, null);
        addPass(mc, "afterlife", ModEffects.AFTERLIFE_FILTER, 0.8f, pass -> bindAfterlifeTextures(mc, pass));
        addDreamcorePass(mc);
        addPass(mc, "backrooms", ModEffects.BACKROOMS_FILTER, 1.0f,
                pass -> pass.addAuxAsset("VhsNoiseSampler",
                        () -> mc.getTextureManager().getTexture(BACKROOMS_VHS_NOISE).getId(), 256, 256));
        addMadeInHeavenPass(mc);
    }

    private void initArtStylePasses(Minecraft mc) {
        List<Holder<MobEffect>> group = List.of(
                ModEffects.CARTOON_FILTER,
                ModEffects.GUOFENG_FILTER,
                ModEffects.INK_WASH_FILTER
        );
        addArtStylePass(mc, "cartoon_world", ModEffects.CARTOON_FILTER, group, 0.90f);
        addArtStylePass(mc, "guofeng_landscape", ModEffects.GUOFENG_FILTER, group, 0.90f);
        addArtStylePass(mc, "ink_wash", ModEffects.INK_WASH_FILTER, group, 0.92f);
    }

    /**
     * 风格化滤镜 pass（世界 + 手持双阶段，共享真实深度缓冲）。
     * 淡入淡出仅在世界阶段推进一次，避免手部阶段二次推进步长。
     */
    private void addArtStylePass(Minecraft mc, String passName, Holder<MobEffect> targetEffect,
                                 List<Holder<MobEffect>> mutuallyExclusiveGroup, float defaultStrength) {
        FilterFade fade = new FilterFade();
        artStylePost.addLazySinglePassEntry(
                passName,
                () -> mc.player != null && (mc.player.hasEffect(targetEffect) || fade.value() > 0.01F),
                pass -> pass.addAuxAsset("DepthSampler", () -> {
                    int id = mc.getMainRenderTarget().getDepthTextureId();
                    GlStateManager._bindTexture(id);
                    GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
                    GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
                    GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL14.GL_TEXTURE_COMPARE_MODE, GL11.GL_NONE);
                    return id;
                }, mc.getMainRenderTarget().width, mc.getMainRenderTarget().height),
                pass -> process(mc.player, () -> {
                    LocalPlayer player = mc.player;
                    if (artHandPass < 0.5f) {
                        if (!player.hasEffect(targetEffect)) {
                            fade.update(0.0F);
                            if (fade.value() <= 0.01F) {
                                fade.reset();
                                return false;
                            }
                        } else {
                            boolean isWinner = isDominantEffect(player, targetEffect, mutuallyExclusiveGroup);
                            boolean darkOverlay = hasVanillaDarkOverlay(mc, player);
                            fade.update((isWinner && !darkOverlay) ? 1.0F : 0.0F);
                            if (fade.value() <= 0.01F) {
                                return false;
                            }
                        }
                    } else if (fade.value() <= 0.01F) {
                        return false;
                    }
                    EffectInstance effect = pass.getEffect();
                    if (effect == null) return false;
                    setUniform(effect, "Strength", defaultStrength * fade.value());
                    setUniform(effect, "Time", totalTime);
                    setUniform(effect, "HandPass", artHandPass);
                    setUniform(effect, "ProjectionInv", artProjectionInverse);
                    return true;
                }));
    }

    private static boolean isDominantEffect(LocalPlayer player, Holder<MobEffect> candidate,
                                            List<Holder<MobEffect>> group) {
        MobEffectInstance mine = player.getEffect(candidate);
        if (mine == null) return false;
        int myDur = mine.isInfiniteDuration() ? Integer.MAX_VALUE : mine.getDuration();
        for (Holder<MobEffect> other : group) {
            if (other == candidate) continue;
            MobEffectInstance otherInst = player.getEffect(other);
            if (otherInst == null) continue;
            int otherDur = otherInst.isInfiniteDuration() ? Integer.MAX_VALUE : otherInst.getDuration();
            if (otherDur > myDur) {
                return false;
            }
        }
        return true;
    }

    private void addMadeInHeavenPass(Minecraft mc) {
        post.addLazySinglePassEntry("made_in_heaven",
                () -> PriestHeavenClient.shaderStrength() > 0.01f,
                null,
                pass -> process(mc.player, () -> {
            float want = PriestHeavenClient.shaderStrength();
            if (want <= 0.01f) {
                return false;
            }
            totalTime += 0.03f + want * 0.05f;
            var effect = pass.getEffect();
            if (effect == null) {
                return false;
            }
            setUniform(effect, "Strength", want);
            setUniform(effect, "Time", totalTime);
            return true;
        }));
    }

    private void addDreamcorePass(Minecraft mc) {
        FilterFade fade = new FilterFade();
        post.addLazySinglePassEntry(
                "dreamcore",
                () -> {
                    LocalPlayer player = mc.player;
                    float dreamWeight = org.agmas.noellesroles.client.dream.TrueDreamClient.getDreamShaderWeight();
                    boolean active = player != null && (player.hasEffect(ModEffects.DREAMCORE_FILTER) || dreamWeight > 0.01F);
                    if (!active) {
                        fade.reset();
                    }
                    return active;
                },
                null,
                pass -> process(mc.player, () -> {
                    LocalPlayer player = mc.player;
                    float dreamWeight = org.agmas.noellesroles.client.dream.TrueDreamClient.getDreamShaderWeight();
                    boolean hasEffect = player.hasEffect(ModEffects.DREAMCORE_FILTER);
                    if (!hasEffect && dreamWeight <= 0.01F) {
                        fade.reset();
                        return false;
                    }
                    boolean vanillaOverlay = hasVanillaDarkOverlay(mc, player);
                    fade.update(hasEffect && !vanillaOverlay ? 1.0F : 0.0F);
                    float strength = Math.max(0.7f * fade.value(),
                            vanillaOverlay ? 0.0F : 0.78f * dreamWeight);
                    if (strength <= 0.01F) {
                        return false;
                    }
                    float seconds = (player.tickCount + mc.getTimer().getGameTimeDeltaPartialTick(false)) / 20F;
                    var effect = pass.getEffect();
                    if (effect == null) return false;
                    setUniform(effect, "Strength", strength);
                    setUniform(effect, "Time", seconds);
                    setUniform(effect, "Memory", org.agmas.noellesroles.client.dream.TrueDreamClient.getMemoryTint());
                    return true;
                }));
    }

    private PostProcessor.PostPassEntry addPass(Minecraft mc, String passName,
            Holder<MobEffect> effectHolder, float defaultStrength,
            java.util.function.Consumer<PostPass> onCreate) {
        FilterFade fade = new FilterFade();
        return post.addLazySinglePassEntry(
                passName,
                () -> {
                    LocalPlayer player = mc.player;
                    if (player == null || !player.hasEffect(effectHolder)) {
                        fade.reset();
                        return false;
                    }
                    return true;
                },
                onCreate,
                pass -> process(mc.player, () -> {
                    LocalPlayer player = mc.player;
                    if (!player.hasEffect(effectHolder)) {
                        fade.reset();
                        return false;
                    }
                    boolean vanillaOverlay = hasVanillaDarkOverlay(mc, player);
                    fade.update(vanillaOverlay ? 0.0F : 1.0F);
                    if (fade.value() <= 0.01F) {
                        return false;
                    }
                    totalTime += 0.016f;
                    var effect = pass.getEffect();
                    if (effect == null) return false;
                    setUniform(effect, "Strength", defaultStrength * fade.value());
                    setUniform(effect, "Time", totalTime);
                    setUniform(effect, "EffectTime", totalTime);
                    setUniform(effect, "Darkness", 0.0f);
                    return true;
                }));
    }

    private static boolean hasVanillaDarkOverlay(Minecraft mc, LocalPlayer player) {
        if (player.hasEffect(MobEffects.BLINDNESS) || player.hasEffect(MobEffects.DARKNESS)) {
            return true;
        }
        return mc.gameRenderer.getMainCamera().getFluidInCamera() != FogType.NONE;
    }

    private static final class FilterFade {
        private float current;
        private boolean initialised;

        void update(float target) {
            if (!initialised) {
                current = target;
                initialised = true;
                return;
            }
            current = Mth.approach(current, target, 0.08F);
        }

        float value() {
            return current;
        }

        void reset() {
            current = 0.0F;
            initialised = false;
        }
    }

    private void addCommandBlockFinalePass(Minecraft mc, PostProcessor target) {
        target.addLazySinglePassEntry("command_block_finale",
                () -> CommandBlockFinaleClient.isActive(),
                null,
                pass -> process(mc.player, () -> {
            float partial = mc.getTimer().getGameTimeDeltaPartialTick(false);
            CommandBlockFinaleClient.ShaderState state = CommandBlockFinaleClient.computeShaderState(partial);
            if (!state.active()) {
                return false;
            }
            var effect = pass.getEffect();
            if (effect == null) {
                return false;
            }
            setUniform(effect, "Mode", state.mode());
            setUniform(effect, "Strength", state.strength());
            setUniform(effect, "Shatter", state.shatter());
            setUniform(effect, "Glitch", state.glitch());
            setUniform(effect, "Impact", state.impact());
            setUniform(effect, "Rays", state.rays());
            setUniform(effect, "ZoomBlur", state.zoomBlur());
            setUniform(effect, "Shock", state.shock());
            setUniform(effect, "Blackout", state.blackout());
            setUniform(effect, "Time", state.time());
            return true;
        }));
    }

    private static void setUniform(EffectInstance effect, String name, float value) {
        var uniform = effect.safeGetUniform(name);
        if (uniform != null) {
            uniform.set(value);
        }
    }

    private static void setUniform(EffectInstance effect, String name, Matrix4f value) {
        var uniform = effect.safeGetUniform(name);
        if (uniform != null) {
            uniform.set(value);
        }
    }

    private void addMirrorReunionPass(Minecraft mc, PostProcessor target) {
        target.addLazySinglePassEntry("mirror_reunion",
                () -> mirrorStrength > 0.01f || MirrorReunionSceneManager.INSTANCE.getFilterStrength() > 0.01f,
                null,
                pass -> process(mc.player, () -> {
            float want = MirrorReunionSceneManager.INSTANCE.getFilterStrength();
            if (want > mirrorStrength) {
                mirrorStrength = Math.min(want, mirrorStrength + 0.07f);
            } else {
                mirrorStrength = Math.max(0.0f, mirrorStrength - 0.09f);
            }
            if (mirrorStrength <= 0.01f) {
                return false;
            }
            totalTime += 0.016f;
            var effect = pass.getEffect();
            if (effect == null) {
                return false;
            }
            setUniform(effect, "Strength", mirrorStrength);
            setUniform(effect, "Time", totalTime);
            return true;
        }));
    }

    private void bindAfterlifeTextures(Minecraft mc, PostPass pass) {
        pass.addAuxAsset("NoiseSampler", () -> mc.getTextureManager().getTexture(AFTERLIFE_NOISE).getId(), 256, 256);
        pass.addAuxAsset("DirectionSampler", () -> mc.getTextureManager().getTexture(AFTERLIFE_DIRECTION_NOISE).getId(), 100, 100);
        pass.addAuxAsset("SuperNoiseSampler", () -> mc.getTextureManager().getTexture(AFTERLIFE_SUPER_NOISE).getId(), 256, 256);
        pass.addAuxAsset("DitherSampler", () -> mc.getTextureManager().getTexture(AFTERLIFE_DITHER).getId(), 256, 256);
        pass.addAuxAsset("ContrastSampler", () -> mc.getTextureManager().getTexture(AFTERLIFE_CONTRAST_NOISE).getId(), 250, 250);
    }
}
