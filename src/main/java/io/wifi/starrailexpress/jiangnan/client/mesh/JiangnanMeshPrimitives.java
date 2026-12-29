package io.wifi.starrailexpress.jiangnan.client.mesh;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.wifi.starrailexpress.jiangnan.mesh.JiangnanMeshGeometry;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/** 客户端预烘焙曲面提交器与动态样条水墨物件绘制辅助类。 */
public final class JiangnanMeshPrimitives {
    public static final ResourceLocation WHITE_TEXTURE = ResourceLocation.withDefaultNamespace("textures/misc/white.png");
    public static final RenderType SOLID_PAINT = RenderType.entityTranslucent(WHITE_TEXTURE);

    public static final List<JiangnanMeshGeometry.Quad> EAVE_STRAIGHT = JiangnanMeshGeometry.buildCurvedEave(false, false, false);
    public static final List<JiangnanMeshGeometry.Quad> EAVE_OUTER = JiangnanMeshGeometry.buildCurvedEave(true, false, false);
    public static final List<JiangnanMeshGeometry.Quad> EAVE_INNER = JiangnanMeshGeometry.buildCurvedEave(false, true, false);
    public static final List<JiangnanMeshGeometry.Quad> EAVE_RIDGE = JiangnanMeshGeometry.buildCurvedEave(false, false, true);
    public static final List<JiangnanMeshGeometry.Quad> PAVILION_ROOF = JiangnanMeshGeometry.buildPavilionRoof();
    public static final List<JiangnanMeshGeometry.Quad>[] BRIDGE_PARTS = new List[]{
            JiangnanMeshGeometry.buildBridgeTrim(0),
            JiangnanMeshGeometry.buildBridgeTrim(1),
            JiangnanMeshGeometry.buildBridgeTrim(2),
            JiangnanMeshGeometry.buildBridgeTrim(3)
    };
    public static final List<JiangnanMeshGeometry.Quad> LATTICE_PANEL = JiangnanMeshGeometry.buildLatticePanel();
    public static final List<JiangnanMeshGeometry.Quad>[] TAIHU_ROCKS = new List[]{
            JiangnanMeshGeometry.buildTaihuRock(0),
            JiangnanMeshGeometry.buildTaihuRock(1),
            JiangnanMeshGeometry.buildTaihuRock(2)
    };
    public static final List<JiangnanMeshGeometry.Quad> BELL_STAND = JiangnanMeshGeometry.buildBellStand();
    public static final List<JiangnanMeshGeometry.Quad> BELL_BODY = JiangnanMeshGeometry.buildBronzeBellBody();
    public static final List<JiangnanMeshGeometry.Quad> TAISHI_CHAIR = JiangnanMeshGeometry.buildTaishiChair();
    public static final List<JiangnanMeshGeometry.Quad> DRUM_STOOL = JiangnanMeshGeometry.buildDrumStool();
    public static final List<JiangnanMeshGeometry.Quad> PALACE_LANTERN_LIT = JiangnanMeshGeometry.buildPalaceLanternShell(true);
    public static final List<JiangnanMeshGeometry.Quad> PALACE_LANTERN_OFF = JiangnanMeshGeometry.buildPalaceLanternShell(false);
    public static final List<JiangnanMeshGeometry.Quad> STONE_LANTERN_LIT = JiangnanMeshGeometry.buildStoneLanternShell(true);
    public static final List<JiangnanMeshGeometry.Quad> STONE_LANTERN_OFF = JiangnanMeshGeometry.buildStoneLanternShell(false);
    public static final List<JiangnanMeshGeometry.Quad> WUPENG_HULL = JiangnanMeshGeometry.buildWupengBoatHull();

    private JiangnanMeshPrimitives() {
    }

    public static void submitQuads(PoseStack poseStack, MultiBufferSource buffer, List<JiangnanMeshGeometry.Quad> quads, int packedLight) {
        submitQuads(poseStack, buffer.getBuffer(SOLID_PAINT), quads, packedLight);
    }

    public static void submitQuads(PoseStack poseStack, VertexConsumer vc, List<JiangnanMeshGeometry.Quad> quads, int packedLight) {
        PoseStack.Pose pose = poseStack.last();
        Matrix4f mat = pose.pose();
        for (int i = 0; i < quads.size(); i++) {
            JiangnanMeshGeometry.Quad q = quads.get(i);
            emitVertex(vc, pose, mat, q.x0(), q.y0(), q.z0(), q.nx(), q.ny(), q.nz(), q.r(), q.g(), q.b(), q.a(), packedLight);
            emitVertex(vc, pose, mat, q.x1(), q.y1(), q.z1(), q.nx(), q.ny(), q.nz(), q.r(), q.g(), q.b(), q.a(), packedLight);
            emitVertex(vc, pose, mat, q.x2(), q.y2(), q.z2(), q.nx(), q.ny(), q.nz(), q.r(), q.g(), q.b(), q.a(), packedLight);
            emitVertex(vc, pose, mat, q.x3(), q.y3(), q.z3(), q.nx(), q.ny(), q.nz(), q.r(), q.g(), q.b(), q.a(), packedLight);
        }
    }

    public static void drawBoxImmediate(PoseStack poseStack, VertexConsumer vc,
            float x0, float y0, float z0, float x1, float y1, float z1,
            float r, float g, float b, float a, int packedLight) {
        List<JiangnanMeshGeometry.Quad> tmp = new ArrayList<>(6);
        JiangnanMeshGeometry.addBox(tmp, x0, y0, z0, x1, y1, z1, r, g, b, a);
        submitQuads(poseStack, vc, tmp, packedLight);
    }

    public static void drawQuadImmediate(PoseStack poseStack, VertexConsumer vc,
            float x0, float y0, float z0, float x1, float y1, float z1,
            float x2, float y2, float z2, float x3, float y3, float z3,
            float r, float g, float b, float a, int packedLight) {
        float ux = x1 - x0, uy = y1 - y0, uz = z1 - z0;
        float vx = x2 - x0, vy = y2 - y0, vz = z2 - z0;
        float nx = uy * vz - uz * vy;
        float ny = uz * vx - ux * vz;
        float nz = ux * vy - uy * vx;
        float len = Mth.sqrt(nx * nx + ny * ny + nz * nz);
        if (len > 1e-5f) {
            nx /= len;
            ny /= len;
            nz /= len;
        } else {
            nx = 0f;
            ny = 1f;
            nz = 0f;
        }
        PoseStack.Pose pose = poseStack.last();
        Matrix4f mat = pose.pose();
        emitVertex(vc, pose, mat, x0, y0, z0, nx, ny, nz, r, g, b, a, packedLight);
        emitVertex(vc, pose, mat, x1, y1, z1, nx, ny, nz, r, g, b, a, packedLight);
        emitVertex(vc, pose, mat, x2, y2, z2, nx, ny, nz, r, g, b, a, packedLight);
        emitVertex(vc, pose, mat, x3, y3, z3, nx, ny, nz, r, g, b, a, packedLight);
    }

    /** 水平水墨光环或声波涟漪。 */
    public static void drawWaveRing(PoseStack poseStack, VertexConsumer vc, float y, float rIn, float rOut,
            float r, float g, float b, float a, int segments) {
        PoseStack.Pose pose = poseStack.last();
        Matrix4f mat = pose.pose();
        for (int i = 0; i < segments; i++) {
            double a0 = (Math.PI * 2.0 * i) / segments;
            double a1 = (Math.PI * 2.0 * (i + 1)) / segments;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            emitVertex(vc, pose, mat, c0 * rIn, y, s0 * rIn, 0f, 1f, 0f, r, g, b, a, LightTexture.FULL_BRIGHT);
            emitVertex(vc, pose, mat, c0 * rOut, y, s0 * rOut, 0f, 1f, 0f, r, g, b, a, LightTexture.FULL_BRIGHT);
            emitVertex(vc, pose, mat, c1 * rOut, y, s1 * rOut, 0f, 1f, 0f, r, g, b, a, LightTexture.FULL_BRIGHT);
            emitVertex(vc, pose, mat, c1 * rIn, y, s1 * rIn, 0f, 1f, 0f, r, g, b, a, LightTexture.FULL_BRIGHT);
        }
    }

    /**
     * 贴图渲染类型：alpha 裁剪、双面可见的实体贴图，供民俗任务点方块的像素贴图使用。
     */
    public static RenderType texturedCutout(ResourceLocation texture) {
        return RenderType.entityCutoutNoCull(texture);
    }

    /**
     * 六面贴图立方体：每个面铺满整张贴图（0..1 UV）。
     */
    public static void drawTexturedBox(PoseStack poseStack, VertexConsumer vc,
            float x0, float y0, float z0, float x1, float y1, float z1, int packedLight) {
        PoseStack.Pose pose = poseStack.last();
        Matrix4f mat = pose.pose();
        // up / down / north / south / west / east
        texturedFace(vc, pose, mat, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, 0f, 1f, 0f, packedLight);
        texturedFace(vc, pose, mat, x0, y0, z1, x1, y0, z1, x1, y0, z0, x0, y0, z0, 0f, -1f, 0f, packedLight);
        texturedFace(vc, pose, mat, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, 0f, 0f, -1f, packedLight);
        texturedFace(vc, pose, mat, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, 0f, 0f, 1f, packedLight);
        texturedFace(vc, pose, mat, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, -1f, 0f, 0f, packedLight);
        texturedFace(vc, pose, mat, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, 1f, 0f, 0f, packedLight);
    }

    /**
     * 竖直双面贴图薄片。分段摆动时，每片只采样整幅布上的一段。
     */
    public static void drawTexturedCard(PoseStack poseStack, VertexConsumer vc,
            float x0, float x1, float yTop, float yBottom, float zTop, float zBottom, int packedLight) {
        drawTexturedCard(poseStack, vc, x0, x1, yTop, yBottom, zTop, zBottom, 0f, 1f, packedLight);
    }

    public static void drawTexturedCard(PoseStack poseStack, VertexConsumer vc,
            float x0, float x1, float yTop, float yBottom, float zTop, float zBottom,
            float vTop, float vBottom, int packedLight) {
        PoseStack.Pose pose = poseStack.last();
        Matrix4f mat = pose.pose();
        emitTextured(vc, pose, mat, x0, yTop, zTop, 0f, 0f, 1f, 0f, vTop, packedLight);
        emitTextured(vc, pose, mat, x1, yTop, zTop, 0f, 0f, 1f, 1f, vTop, packedLight);
        emitTextured(vc, pose, mat, x1, yBottom, zBottom, 0f, 0f, 1f, 1f, vBottom, packedLight);
        emitTextured(vc, pose, mat, x0, yBottom, zBottom, 0f, 0f, 1f, 0f, vBottom, packedLight);
    }

    /**
     * 径向 UV 贴图圆盘（锣面等）：整张贴图按半径铺开。
     */
    public static void drawTexturedDisc(PoseStack poseStack, VertexConsumer vc,
            float y, float rInner, float rOuter, int segments, int packedLight) {
        PoseStack.Pose pose = poseStack.last();
        Matrix4f mat = pose.pose();
        float innerRatio = rInner / rOuter;
        for (int i = 0; i < segments; i++) {
            double a0 = Math.PI * 2.0 * i / segments;
            double a1 = Math.PI * 2.0 * (i + 1) / segments;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            emitTextured(vc, pose, mat, c0 * rInner, y, s0 * rInner, 0f, 1f, 0f,
                    0.5f + 0.5f * c0 * innerRatio, 0.5f + 0.5f * s0 * innerRatio, packedLight);
            emitTextured(vc, pose, mat, c0 * rOuter, y, s0 * rOuter, 0f, 1f, 0f,
                    0.5f + 0.5f * c0, 0.5f + 0.5f * s0, packedLight);
            emitTextured(vc, pose, mat, c1 * rOuter, y, s1 * rOuter, 0f, 1f, 0f,
                    0.5f + 0.5f * c1, 0.5f + 0.5f * s1, packedLight);
            emitTextured(vc, pose, mat, c1 * rInner, y, s1 * rInner, 0f, 1f, 0f,
                    0.5f + 0.5f * c1 * innerRatio, 0.5f + 0.5f * s1 * innerRatio, packedLight);
        }
    }

    private static void texturedFace(VertexConsumer vc, PoseStack.Pose pose, Matrix4f mat,
            float x0, float y0, float z0, float x1, float y1, float z1,
            float x2, float y2, float z2, float x3, float y3, float z3,
            float nx, float ny, float nz, int packedLight) {
        emitTextured(vc, pose, mat, x0, y0, z0, nx, ny, nz, 0f, 1f, packedLight);
        emitTextured(vc, pose, mat, x1, y1, z1, nx, ny, nz, 1f, 1f, packedLight);
        emitTextured(vc, pose, mat, x2, y2, z2, nx, ny, nz, 1f, 0f, packedLight);
        emitTextured(vc, pose, mat, x3, y3, z3, nx, ny, nz, 0f, 0f, packedLight);
    }

    private static void emitTextured(VertexConsumer vc, PoseStack.Pose pose, Matrix4f mat,
            float x, float y, float z, float nx, float ny, float nz, float u, float v, int light) {
        vc.addVertex(mat, x, y, z)
                .setColor(1f, 1f, 1f, 1f)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light)
                .setNormal(pose, nx, ny, nz);
    }

    private static void emitVertex(VertexConsumer vc, PoseStack.Pose pose, Matrix4f mat,
            float x, float y, float z, float nx, float ny, float nz,
            float r, float g, float b, float a, int light) {
        vc.addVertex(mat, x, y, z)
                .setColor(Mth.clamp(r, 0f, 1f), Mth.clamp(g, 0f, 1f), Mth.clamp(b, 0f, 1f), Mth.clamp(a, 0f, 1f))
                .setUv(0.5f, 0.5f)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light)
                .setNormal(pose, nx, ny, nz);
    }
}
