package org.agmas.noellesroles.client.chalk;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.roles.innocence.chalk_master.ChalkMark;
import org.agmas.noellesroles.game.roles.innocence.chalk_master.ChalkPhysics;
import org.agmas.noellesroles.game.roles.innocence.chalk_master.ChalkType;
import org.joml.Matrix4f;

import java.util.List;

@Environment(EnvType.CLIENT)
public final class ChalkMarkWorldRenderer {

    private static final ByteBufferBuilder BYTES = new ByteBufferBuilder(1 << 20);
    private static final float MAX_RENDER_DIST_SQ = 72.0F * 72.0F;

    private ChalkMarkWorldRenderer() {
    }

    public static void register() {
        WorldRenderEvents.AFTER_TRANSLUCENT.register(ChalkMarkWorldRenderer::render);
    }

    private static void render(WorldRenderContext context) {
        if (context.matrixStack() == null) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.player == null) {
            return;
        }

        float partialTick = context.tickCounter().getGameTimeDeltaPartialTick(true);
        // 渲染帧级采样确保快速转动视角时笔触连贯不折线
        ChalkClientManager.pollDrawInput(mc, partialTick);
        ChalkClientManager.LandingPreview preview = ChalkClientManager.computeLandingPreview(mc, partialTick);

        List<ChalkMark> marks = ChalkClientManager.marks();
        List<ChalkMark> pending = ChalkClientManager.pendingMarks();
        if (marks.isEmpty() && pending.isEmpty() && preview == null) {
            return;
        }

        long now = level.getGameTime();
        boolean firstPerson = mc.options.getCameraType().isFirstPerson();
        Vec3 cam = context.camera().getPosition();
        PoseStack pose = context.matrixStack();

        pose.pushPose();
        pose.translate(-cam.x, -cam.y, -cam.z);
        Matrix4f matrix = pose.last().pose();

        BufferBuilder builder = new BufferBuilder(BYTES, VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        int quads = 0;

        quads += renderMarkList(builder, matrix, level, mc, marks, now, partialTick, firstPerson, cam);
        quads += renderMarkList(builder, matrix, level, mc, pending, now, partialTick, firstPerson, cam);

        if (preview != null) {
            quads += renderLandingPreviewFrame(builder, matrix, preview, now, partialTick);
        }

        MeshData mesh = quads > 0 ? builder.build() : null;
        if (mesh != null) {
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableCull();
            // 显式检查场景深度，避免继承其他渲染器的透墙状态。
            RenderSystem.enableDepthTest();
            RenderSystem.depthFunc(org.lwjgl.opengl.GL11.GL_LEQUAL);
            RenderSystem.depthMask(false);
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            BufferUploader.drawWithShader(mesh);
            mesh.close();
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
        }
        BYTES.clear();
        pose.popPose();
    }

    private static int renderMarkList(BufferBuilder builder, Matrix4f matrix, ClientLevel level, Minecraft mc,
            List<ChalkMark> list, long now, float partialTick, boolean firstPerson, Vec3 cam) {
        int quads = 0;
        for (ChalkMark mark : list) {
            if (mark.isExpired(now)) {
                continue;
            }
            float wx;
            float wy;
            float wz;
            float pwx = 0.0F;
            float pwy = 0.0F;
            float pwz = 0.0F;
            float nx;
            float ny;
            float nz;

            if (mark.entityAttached()) {
                Entity target = level.getEntity(mark.entityId());
                if (target == null || target.isRemoved() || target.isInvisibleTo(mc.player)) {
                    continue;
                }
                if (firstPerson && target == mc.player) {
                    continue;
                }
                ChalkPhysics.Vec3f pos = ChalkClientManager.resolveEntityWorldPos(target, mark.x(), mark.y(), mark.z(), partialTick);
                ChalkPhysics.Vec3f norm = ChalkClientManager.resolveEntityWorldNormal(target, mark, partialTick);
                wx = pos.x();
                wy = pos.y();
                wz = pos.z();
                nx = norm.x();
                ny = norm.y();
                nz = norm.z();
                if (mark.connected()) {
                    ChalkPhysics.Vec3f prevPos = ChalkClientManager.resolveEntityWorldPos(
                            target, mark.prevX(), mark.prevY(), mark.prevZ(), partialTick);
                    pwx = prevPos.x();
                    pwy = prevPos.y();
                    pwz = prevPos.z();
                }
            } else {
                wx = mark.x();
                wy = mark.y();
                wz = mark.z();
                pwx = mark.prevX();
                pwy = mark.prevY();
                pwz = mark.prevZ();
                nx = mark.nx();
                ny = mark.ny();
                nz = mark.nz();
            }

            double dx = wx - cam.x;
            double dy = wy - cam.y;
            double dz = wz - cam.z;
            if (dx * dx + dy * dy + dz * dz > MAX_RENDER_DIST_SQ) {
                continue;
            }

            float fade = 1.0F;
            long remTicks = mark.expireGameTime() - now;
            if (remTicks < 30L) {
                fade = Mth.clamp((remTicks - partialTick) / 30.0F, 0.0F, 1.0F);
            }
            if (fade <= 0.02F) {
                continue;
            }

            // 正值防 Z-fighting 抬高偏置（预测点 id 为负需取绝对值）
            float offset = (mark.entityAttached() ? 0.022F : 0.008F) + (Math.abs(mark.id()) % 7) * 0.0005F;
            float cx = wx + nx * offset;
            float cy = wy + ny * offset;
            float cz = wz + nz * offset;
            float pcx = pwx + nx * offset;
            float pcy = pwy + ny * offset;
            float pcz = pwz + nz * offset;

            float[] basis = buildTangentBasis(nx, ny, nz);
            float tx = basis[0], ty = basis[1], tz = basis[2];
            float bx = basis[3], by = basis[4], bz = basis[5];

            if (mark.type().isSpecialGlowing()) {
                float pulse = 0.88F + 0.12F * Mth.sin((now + partialTick) * 0.16F + Math.abs(mark.id()) * 0.45F);
                int glowRgb = mark.type().glowColor();
                float gr = ((glowRgb >> 16) & 0xFF) / 255.0F;
                float gg = ((glowRgb >> 8) & 0xFF) / 255.0F;
                float gb = (glowRgb & 0xFF) / 255.0F;

                int coreRgb = mark.colorRgb();
                float cr = ((coreRgb >> 16) & 0xFF) / 255.0F;
                float cg = ((coreRgb >> 8) & 0xFF) / 255.0F;
                float cb = (coreRgb & 0xFF) / 255.0F;

                if (mark.connected()) {
                    quads += emitRibbonSegment(builder, matrix, pcx, pcy, pcz, cx, cy, cz, nx, ny, nz,
                            0.25F * pulse, gr, gg, gb, 0.36F * fade);
                    quads += emitRibbonSegment(builder, matrix,
                            pcx + nx * 0.002F, pcy + ny * 0.002F, pcz + nz * 0.002F,
                            cx + nx * 0.002F, cy + ny * 0.002F, cz + nz * 0.002F,
                            nx, ny, nz, 0.16F, cr, cg, cb, 0.95F * fade);
                }
                emitOctagonPatch(builder, matrix, cx, cy, cz, tx, ty, tz, bx, by, bz,
                        0.25F * pulse, gr, gg, gb, 0.36F * fade);
                emitOctagonPatch(builder, matrix,
                        cx + nx * 0.002F, cy + ny * 0.002F, cz + nz * 0.002F,
                        tx, ty, tz, bx, by, bz,
                        0.16F, cr, cg, cb, 0.95F * fade);
                quads += 4;

                if (mark.type() == ChalkType.FORBID) {
                    if (mark.connected()) {
                        quads += emitRibbonSegment(builder, matrix,
                                pcx + nx * 0.045F, pcy + ny * 0.045F, pcz + nz * 0.045F,
                                cx + nx * 0.045F, cy + ny * 0.045F, cz + nz * 0.045F,
                                nx, ny, nz, 0.11F * pulse, 1.0F, 0.28F, 0.28F, 0.48F * fade);
                    }
                    emitOctagonPatch(builder, matrix,
                            cx + nx * 0.045F, cy + ny * 0.045F, cz + nz * 0.045F,
                            tx, ty, tz, bx, by, bz,
                            0.11F * pulse, 1.0F, 0.28F, 0.28F, 0.48F * fade);
                    quads += 2;
                }
            } else {
                int packedLight = LevelRenderer.getLightColor(level,
                        BlockPos.containing(wx + nx * 0.1D, wy + ny * 0.1D, wz + nz * 0.1D));
                int blockLight = LightTexture.block(packedLight);
                int skyLight = LightTexture.sky(packedLight);
                float lightFactor = Math.max(0.18F, Math.max(blockLight, skyLight) / 15.0F);

                int rgb = mark.colorRgb();
                float r = (((rgb >> 16) & 0xFF) / 255.0F) * lightFactor;
                float g = (((rgb >> 8) & 0xFF) / 255.0F) * lightFactor;
                float b = ((rgb & 0xFF) / 255.0F) * lightFactor;

                float radius = mark.entityAttached() ? 0.075F : 0.105F;
                if (mark.connected()) {
                    quads += emitRibbonSegment(builder, matrix, pcx, pcy, pcz, cx, cy, cz, nx, ny, nz,
                            radius, r, g, b, 0.96F * fade);
                }
                emitOctagonPatch(builder, matrix, cx, cy, cz, tx, ty, tz, bx, by, bz,
                        radius, r, g, b, 0.96F * fade);
                quads += 2;
            }
        }
        return quads;
    }

    private static int renderLandingPreviewFrame(BufferBuilder builder, Matrix4f matrix,
            ChalkClientManager.LandingPreview preview, long now, float partialTick) {
        Vec3 p = preview.pos();
        Vec3 n = preview.normal();
        float nx = (float) n.x;
        float ny = (float) n.y;
        float nz = (float) n.z;

        float offset = 0.014F;
        float cx = (float) p.x + nx * offset;
        float cy = (float) p.y + ny * offset;
        float cz = (float) p.z + nz * offset;

        float[] basis = buildTangentBasis(nx, ny, nz);
        float tx = basis[0], ty = basis[1], tz = basis[2];
        float bx = basis[3], by = basis[4], bz = basis[5];

        float pulse = 1.0F + 0.045F * Mth.sin((now + partialTick) * 0.25F);
        float half = preview.radius() * pulse;

        int rgb = preview.colorRgb();
        float r = ((rgb >> 16) & 0xFF) / 255.0F;
        float g = ((rgb >> 8) & 0xFF) / 255.0F;
        float b = (rgb & 0xFF) / 255.0F;
        float mainAlpha = preview.valid() ? 0.94F : 0.78F;

        int quads = 0;
        // 衬底深色外描边，保证浅色表面与深色表面都有清晰对比度
        quads += emitHollowBox(builder, matrix, cx, cy, cz, tx, ty, tz, bx, by, bz,
                half + 0.008F, 0.022F, 0.05F, 0.05F, 0.08F, 0.48F);
        // 主色锐利方框
        quads += emitHollowBox(builder, matrix,
                cx + nx * 0.002F, cy + ny * 0.002F, cz + nz * 0.002F,
                tx, ty, tz, bx, by, bz,
                half, 0.013F, r, g, b, mainAlpha);

        if (preview.valid()) {
            emitRotatedQuad(builder, matrix,
                    cx + nx * 0.003F, cy + ny * 0.003F, cz + nz * 0.003F,
                    tx, ty, tz, bx, by, bz,
                    0.017F, r, g, b, 0.92F);
            quads += 1;
        } else {
            // 不可绘制时绘制交叉 X 标识
            float diagHalf = half * 0.55F;
            float invSqrt2 = 0.70710677F;
            float d1x = (tx + bx) * invSqrt2;
            float d1y = (ty + by) * invSqrt2;
            float d1z = (tz + bz) * invSqrt2;
            float d2x = (bx - tx) * invSqrt2;
            float d2y = (by - ty) * invSqrt2;
            float d2z = (bz - tz) * invSqrt2;
            float fx = cx + nx * 0.003F;
            float fy = cy + ny * 0.003F;
            float fz = cz + nz * 0.003F;
            quads += emitLineQuad(builder, matrix, fx, fy, fz, d1x, d1y, d1z, d2x, d2y, d2z, diagHalf, 0.012F, r, g, b, mainAlpha);
            quads += emitLineQuad(builder, matrix, fx, fy, fz, d2x, d2y, d2z, d1x, d1y, d1z, diagHalf, 0.012F, r, g, b, mainAlpha);
        }
        return quads;
    }

    private static float[] buildTangentBasis(float nx, float ny, float nz) {
        float tx;
        float ty;
        float tz;
        if (Math.abs(ny) < 0.9F) {
            tx = nz;
            ty = 0.0F;
            tz = -nx;
        } else {
            tx = 0.0F;
            ty = -nz;
            tz = ny;
        }
        float tLen = Mth.sqrt(tx * tx + ty * ty + tz * tz);
        if (tLen < 1.0E-4F) {
            tx = 1.0F;
            ty = 0.0F;
            tz = 0.0F;
        } else {
            tx /= tLen;
            ty /= tLen;
            tz /= tLen;
        }
        float bx = ny * tz - nz * ty;
        float by = nz * tx - nx * tz;
        float bz = nx * ty - ny * tx;
        return new float[]{tx, ty, tz, bx, by, bz};
    }

    private static int emitHollowBox(BufferBuilder builder, Matrix4f matrix,
            float cx, float cy, float cz,
            float tx, float ty, float tz,
            float bx, float by, float bz,
            float half, float thickness, float r, float g, float b, float a) {
        float ht = thickness * 0.5F;
        float outer = half + ht;
        int quads = 0;
        // 上下两边（沿 B 偏置 ±half，沿 T 长度 outer）
        quads += emitLineQuad(builder, matrix, cx + bx * half, cy + by * half, cz + bz * half,
                tx, ty, tz, bx, by, bz, outer, thickness, r, g, b, a);
        quads += emitLineQuad(builder, matrix, cx - bx * half, cy - by * half, cz - bz * half,
                tx, ty, tz, bx, by, bz, outer, thickness, r, g, b, a);
        // 左右两边（沿 T 偏置 ±half，沿 B 长度 half - ht 避免四角重叠加深）
        float innerSpan = Math.max(0.01F, half - ht);
        quads += emitLineQuad(builder, matrix, cx + tx * half, cy + ty * half, cz + tz * half,
                bx, by, bz, tx, ty, tz, innerSpan, thickness, r, g, b, a);
        quads += emitLineQuad(builder, matrix, cx - tx * half, cy - ty * half, cz - tz * half,
                bx, by, bz, tx, ty, tz, innerSpan, thickness, r, g, b, a);
        return quads;
    }

    private static int emitLineQuad(BufferBuilder builder, Matrix4f matrix,
            float cx, float cy, float cz,
            float lx, float ly, float lz,
            float wx, float wy, float wz,
            float halfLen, float width, float r, float g, float b, float a) {
        float hw = width * 0.5F;
        float x1 = cx - lx * halfLen - wx * hw;
        float y1 = cy - ly * halfLen - wy * hw;
        float z1 = cz - lz * halfLen - wz * hw;

        float x2 = cx + lx * halfLen - wx * hw;
        float y2 = cy + ly * halfLen - wy * hw;
        float z2 = cz + lz * halfLen - wz * hw;

        float x3 = cx + lx * halfLen + wx * hw;
        float y3 = cy + ly * halfLen + wy * hw;
        float z3 = cz + lz * halfLen + wz * hw;

        float x4 = cx - lx * halfLen + wx * hw;
        float y4 = cy - ly * halfLen + wy * hw;
        float z4 = cz - lz * halfLen + wz * hw;

        builder.addVertex(matrix, x1, y1, z1).setColor(r, g, b, a);
        builder.addVertex(matrix, x2, y2, z2).setColor(r, g, b, a);
        builder.addVertex(matrix, x3, y3, z3).setColor(r, g, b, a);
        builder.addVertex(matrix, x4, y4, z4).setColor(r, g, b, a);
        return 1;
    }

    private static int emitRibbonSegment(BufferBuilder builder, Matrix4f matrix,
            float px, float py, float pz,
            float cx, float cy, float cz,
            float nx, float ny, float nz,
            float halfWidth, float r, float g, float b, float a) {
        halfWidth *= 0.8F;
        float dx = cx - px;
        float dy = cy - py;
        float dz = cz - pz;
        if (dx * dx + dy * dy + dz * dz < 1.0E-5F) {
            return 0;
        }
        // S = N × D，得到垂直于表面法线与笔触方向的侧向量
        float sx = ny * dz - nz * dy;
        float sy = nz * dx - nx * dz;
        float sz = nx * dy - ny * dx;
        float sLen = Mth.sqrt(sx * sx + sy * sy + sz * sz);
        if (sLen < 1.0E-5F) {
            return 0;
        }
        sx = (sx / sLen) * halfWidth;
        sy = (sy / sLen) * halfWidth;
        sz = (sz / sLen) * halfWidth;

        builder.addVertex(matrix, px - sx, py - sy, pz - sz).setColor(r, g, b, a);
        builder.addVertex(matrix, cx - sx, cy - sy, cz - sz).setColor(r, g, b, a);
        builder.addVertex(matrix, cx + sx, cy + sy, cz + sz).setColor(r, g, b, a);
        builder.addVertex(matrix, px + sx, py + sy, pz + sz).setColor(r, g, b, a);
        return 1;
    }

    private static void emitOctagonPatch(BufferBuilder builder, Matrix4f matrix,
            float cx, float cy, float cz,
            float tx, float ty, float tz,
            float bx, float by, float bz,
            float rSize, float r, float g, float b, float a) {
        rSize *= 0.8F;
        emitRotatedQuad(builder, matrix, cx, cy, cz, tx, ty, tz, bx, by, bz, rSize, r, g, b, a);
        float invSqrt2 = 0.70710677F;
        float tx2 = (tx + bx) * invSqrt2;
        float ty2 = (ty + by) * invSqrt2;
        float tz2 = (tz + bz) * invSqrt2;
        float bx2 = (bx - tx) * invSqrt2;
        float by2 = (by - ty) * invSqrt2;
        float bz2 = (bz - tz) * invSqrt2;
        emitRotatedQuad(builder, matrix, cx, cy, cz, tx2, ty2, tz2, bx2, by2, bz2, rSize * 0.96F, r, g, b, a);
    }

    private static void emitRotatedQuad(BufferBuilder builder, Matrix4f matrix,
            float cx, float cy, float cz,
            float tx, float ty, float tz,
            float bx, float by, float bz,
            float radius, float r, float g, float b, float a) {
        float x1 = cx - tx * radius - bx * radius;
        float y1 = cy - ty * radius - by * radius;
        float z1 = cz - tz * radius - bz * radius;

        float x2 = cx + tx * radius - bx * radius;
        float y2 = cy + ty * radius - by * radius;
        float z2 = cz + tz * radius - bz * radius;

        float x3 = cx + tx * radius + bx * radius;
        float y3 = cy + ty * radius + by * radius;
        float z3 = cz + tz * radius + bz * radius;

        float x4 = cx - tx * radius + bx * radius;
        float y4 = cy - ty * radius + by * radius;
        float z4 = cz - tz * radius + bz * radius;

        builder.addVertex(matrix, x1, y1, z1).setColor(r, g, b, a);
        builder.addVertex(matrix, x2, y2, z2).setColor(r, g, b, a);
        builder.addVertex(matrix, x3, y3, z3).setColor(r, g, b, a);
        builder.addVertex(matrix, x4, y4, z4).setColor(r, g, b, a);
    }
}
