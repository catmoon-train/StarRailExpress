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

package io.wifi.starrailexpress.content.anniversary.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import io.wifi.starrailexpress.content.anniversary.AnniversaryCandySyncPayload;
import io.wifi.starrailexpress.content.anniversary.AnniversaryCandySyncPayload.PlayerCandyState;
import io.wifi.starrailexpress.content.anniversary.AnniversaryCandySyncPayload.PoopPileState;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 周年庆糖果客户端表现管理器：
 * <ul>
 *     <li>接收并缓存玩家状态与地面大便列表</li>
 *     <li>橙色糖果对视闪瞎白金强光遮罩</li>
 *     <li>第 3 颗糖果断手流血暗红边缘闪屏</li>
 *     <li>3D 地面大便模型与臭气粒子渲染</li>
 *     <li>注册玩家小翅膀 &amp; 亮光 Feature Layer</li>
 * </ul>
 */
@Environment(EnvType.CLIENT)
public final class AnniversaryCandyClient {

    private static final DustParticleOptions STINK_DUST =
            new DustParticleOptions(new Vector3f(0.46F, 0.30F, 0.14F), 0.9F);

    private static final Map<UUID, PlayerCandyState> PLAYER_STATES = new ConcurrentHashMap<>();
    private static volatile List<PoopPileState> POOP_PILES = List.of();

    private static float flashBlindAlpha = 0.0F;
    private static int clientTicks = 0;

    private AnniversaryCandyClient() {
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(AnniversaryCandySyncPayload.ID, (payload, context) ->
                context.client().execute(() -> {
                    PLAYER_STATES.clear();
                    for (PlayerCandyState state : payload.players()) {
                        PLAYER_STATES.put(state.playerId(), state);
                    }
                    POOP_PILES = new ArrayList<>(payload.poops());
                }));

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> clear());
        ClientTickEvents.END_CLIENT_TICK.register(AnniversaryCandyClient::onClientTick);
        HudRenderCallback.EVENT.register((graphics, deltaTracker) -> renderHudOverlays(graphics));
        WorldRenderEvents.AFTER_ENTITIES.register(AnniversaryCandyClient::renderPoopPiles);

        LivingEntityFeatureRendererRegistrationCallback.EVENT.register(
                (entityType, entityRenderer, registrationHelper, context) -> {
                    if (entityRenderer instanceof PlayerRenderer pr) {
                        registrationHelper.register(new AnniversaryCandyFeatureLayer(pr));
                    }
                });
    }

    public static void clear() {
        PLAYER_STATES.clear();
        POOP_PILES = List.of();
        flashBlindAlpha = 0.0F;
    }

    @Nullable
    public static PlayerCandyState getState(UUID uuid) {
        return PLAYER_STATES.get(uuid);
    }

    public static boolean hasYellowForcedSprint(@Nullable Player player) {
        if (player == null) {
            return false;
        }
        PlayerCandyState s = PLAYER_STATES.get(player.getUUID());
        return s != null && s.yellowSprintTicks() > 0;
    }

    public static boolean hasBlueInvertedControls(@Nullable Player player) {
        if (player == null) {
            return false;
        }
        PlayerCandyState s = PLAYER_STATES.get(player.getUUID());
        return s != null && s.blueEspInvertTicks() > 0;
    }

    public static boolean hasBlueEsp(@Nullable Player player) {
        return hasBlueInvertedControls(player);
    }

    private static void onClientTick(Minecraft mc) {
        clientTicks++;
        if (mc.level == null || mc.player == null) {
            flashBlindAlpha = 0.0F;
            return;
        }

        // 橙色糖果：看着正在发光的玩家时，屏幕被闪瞎
        LocalPlayer self = mc.player;
        boolean dazzled = false;
        if (!self.isSpectator()) {
            Vec3 selfEye = self.getEyePosition();
            Vec3 look = self.getLookAngle().normalize();
            for (Player other : mc.level.players()) {
                if (other == self || other.isSpectator()) {
                    continue;
                }
                PlayerCandyState state = PLAYER_STATES.get(other.getUUID());
                if (state == null || state.orangeGlowTicks() <= 0) {
                    continue;
                }
                if (other.distanceToSqr(self) > 18.0D * 18.0D) {
                    continue;
                }
                Vec3 otherTarget = other.getEyePosition().subtract(0.0, 0.25, 0.0);
                Vec3 dir = otherTarget.subtract(selfEye).normalize();
                if (look.dot(dir) > 0.76D) {
                    HitResult hit = mc.level.clip(new ClipContext(
                            selfEye, otherTarget, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, self));
                    if (hit.getType() == HitResult.Type.MISS) {
                        dazzled = true;
                        break;
                    }
                }
            }
        }
        if (dazzled) {
            flashBlindAlpha = Math.min(0.98F, flashBlindAlpha + 0.24F);
        } else {
            flashBlindAlpha = Math.max(0.0F, flashBlindAlpha - 0.02F);
        }

        // 地面大便周期性冒出棕色粒子
        if (clientTicks % 8 == 0 && !POOP_PILES.isEmpty()) {
            for (PoopPileState pile : POOP_PILES) {
                mc.level.addParticle(STINK_DUST,
                        pile.x() + (mc.level.random.nextDouble() - 0.5) * 0.4,
                        pile.y() + 0.22,
                        pile.z() + (mc.level.random.nextDouble() - 0.5) * 0.4,
                        0.0, 0.03, 0.0);
            }
        }
    }

    private static void renderHudOverlays(GuiGraphics graphics) {
        Minecraft mc = Minecraft.getInstance();
        int w = graphics.guiWidth();
        int h = graphics.guiHeight();

        // 橙色糖果闪瞎白金强光遮罩
        if (flashBlindAlpha > 0.01F) {
            int a = Mth.clamp((int) (flashBlindAlpha * 255.0F), 0, 255);
            graphics.fill(0, 0, w, h, (a << 24) | 0xFFF7E4);
        }

        // 第 3 次拿糖断手流血暗红边框闪烁
        if (mc.player != null) {
            PlayerCandyState selfState = PLAYER_STATES.get(mc.player.getUUID());
            if (selfState != null && selfState.bleedTicks() > 0) {
                float pulse = 0.55F + 0.45F * Mth.sin(clientTicks * 0.55F);
                int a = Mth.clamp((int) (pulse * 155.0F), 0, 220);
                int col = (a << 24) | 0x99060A;
                int border = Math.max(18, Math.min(w, h) / 7);
                graphics.fillGradient(0, 0, w, border, col, 0x0099060A);
                graphics.fillGradient(0, h - border, w, h, 0x0099060A, col);
                graphics.fill(0, 0, border / 2, h, ((a / 2) << 24) | 0x99060A);
                graphics.fill(w - border / 2, 0, w, h, ((a / 2) << 24) | 0x99060A);
            }
        }
    }

    private static void renderPoopPiles(WorldRenderContext context) {
        List<PoopPileState> piles = POOP_PILES;
        if (piles.isEmpty() || context.matrixStack() == null) {
            return;
        }
        Vec3 cam = context.camera().getPosition();
        PoseStack poseStack = context.matrixStack();
        poseStack.pushPose();
        poseStack.translate(-cam.x, -cam.y, -cam.z);
        Matrix4f m = poseStack.last().pose();

        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (PoopPileState pile : piles) {
            float x = (float) pile.x();
            float y = (float) pile.y();
            float z = (float) pile.z();
            // 底层大坨
            addShadedBox(buf, m, x - 0.28F, y, z - 0.28F, x + 0.28F, y + 0.12F, z + 0.28F, 0.36F, 0.22F, 0.09F);
            // 中层
            addShadedBox(buf, m, x - 0.20F, y + 0.12F, z - 0.20F, x + 0.20F, y + 0.23F, z + 0.20F, 0.43F, 0.27F, 0.11F);
            // 顶层螺旋尖
            addShadedBox(buf, m, x - 0.11F, y + 0.23F, z - 0.11F, x + 0.11F, y + 0.33F, z + 0.11F, 0.50F, 0.32F, 0.14F);
            addShadedBox(buf, m, x - 0.04F, y + 0.33F, z - 0.05F, x + 0.06F, y + 0.39F, z + 0.05F, 0.52F, 0.34F, 0.15F);
        }
        BufferUploader.drawWithShader(buf.buildOrThrow());

        poseStack.popPose();
    }

    private static void addShadedBox(BufferBuilder b, Matrix4f m,
            float x0, float y0, float z0, float x1, float y1, float z1,
            float r, float g, float bl) {
        // Top (+Y)
        quad(b, m, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, r * 1.05F, g * 1.05F, bl * 1.05F);
        // Bottom (-Y)
        quad(b, m, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, r * 0.65F, g * 0.65F, bl * 0.65F);
        // Front (-Z)
        quad(b, m, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, r * 0.85F, g * 0.85F, bl * 0.85F);
        // Back (+Z)
        quad(b, m, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, r * 0.90F, g * 0.90F, bl * 0.90F);
        // Left (-X)
        quad(b, m, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, r * 0.78F, g * 0.78F, bl * 0.78F);
        // Right (+X)
        quad(b, m, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, r * 0.92F, g * 0.92F, bl * 0.92F);
    }

    private static void quad(BufferBuilder b, Matrix4f m,
            float x0, float y0, float z0, float x1, float y1, float z1,
            float x2, float y2, float z2, float x3, float y3, float z3,
            float r, float g, float bl) {
        float cr = Mth.clamp(r, 0.0F, 1.0F);
        float cg = Mth.clamp(g, 0.0F, 1.0F);
        float cb = Mth.clamp(bl, 0.0F, 1.0F);
        b.addVertex(m, x0, y0, z0).setColor(cr, cg, cb, 1.0F);
        b.addVertex(m, x1, y1, z1).setColor(cr, cg, cb, 1.0F);
        b.addVertex(m, x2, y2, z2).setColor(cr, cg, cb, 1.0F);
        b.addVertex(m, x3, y3, z3).setColor(cr, cg, cb, 1.0F);
    }
}
