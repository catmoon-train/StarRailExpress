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

package net.exmo.mixin.client.side;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import io.wifi.starrailexpress.compat.SodiumShaderInterface;
import io.wifi.starrailexpress.scenery.client.SceneAssetClient;
import net.caffeinemc.mods.sodium.client.gl.buffer.GlBufferUsage;
import net.caffeinemc.mods.sodium.client.gl.buffer.GlMutableBuffer;
import net.caffeinemc.mods.sodium.client.gl.device.CommandList;
import net.caffeinemc.mods.sodium.client.gl.device.MultiDrawBatch;
import net.caffeinemc.mods.sodium.client.render.chunk.ChunkRenderMatrices;
import net.caffeinemc.mods.sodium.client.render.chunk.DefaultChunkRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.LocalSectionIndex;
import net.caffeinemc.mods.sodium.client.render.chunk.data.SectionRenderDataStorage;
import net.caffeinemc.mods.sodium.client.render.chunk.lists.ChunkRenderList;
import net.caffeinemc.mods.sodium.client.render.chunk.lists.ChunkRenderListIterable;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
import net.caffeinemc.mods.sodium.client.render.chunk.shader.ChunkShaderInterface;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.TerrainRenderPass;
import net.caffeinemc.mods.sodium.client.render.viewport.CameraTransform;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import org.joml.FrustumIntersection;
import org.joml.Matrix4f;
import org.lwjgl.system.MemoryUtil;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * sodium 0.8.x：场景资产（移动布景）的区块网格顶点偏移渲染。
 *
 * 相对 0.6.x 的适配点：
 * <ul>
 * <li>{@code _draw_id} 是 section 在 region 内的本地索引（0..255，见 LocalSectionIndex），
 * 偏移 UBO 按该索引写入，数组长度 {@link RenderRegion#REGION_SIZE}，须与
 * ShaderLoaderMixin / SodiumTransformerMixin 注入的 GLSL 数组长度一致；</li>
 * <li>{@code MultiDrawBatch} 现按 region+pass 缓存（batch.isFilled），fillCommandBuffer
 * 不再每帧执行——存在活跃场景资产时清空缓存强制每帧重填，保证 isActiveSection
 * 的偏移与裁剪即时生效；</li>
 * <li>偏移数据在 fillCommandBuffer 逐 section 写入（getDataPointer 调用点），
 * render() 的 executeDrawBatch 之前只需上传；</li>
 * </ul>
 *
 * 顶点偏移带来的两处开销由本类收紧：
 * <ul>
 * <li><b>背面剔除</b>：网格被偏移挪走后面剔除不能再用原位置判断，此前只能退化成
 * {@code ModelQuadFacing.ALL}（丢掉全部背面剔除）。改为把 getVisibleFaces 的相机
 * 相对坐标反向偏移，等价于"在偏移后的位置做正常面剔除"；</li>
 * <li><b>可见性裁剪</b>：场景 section 被强制塞进可见集合，此前无论朝向/距离都会进顶点阶段。
 * 现在按"偏移后包围盒 + 本趟渲染矩阵的视锥"把不可见 section 的 slice mask 置 0，
 * 整段几何直接不进绘制命令。视锥由 render() 传入的投影/模型视图矩阵构建，
 * 主通道与 Iris 阴影通道各自成立，因此不需要额外的阴影通道判定。</li>
 * </ul>
 */
@Mixin(value = DefaultChunkRenderer.class)
public abstract class DefaultChunkRendererMixin {
    /** 偏移后包围盒的外扩量（格）：偏移量按浮点写入着色器，取整做面剔除，留余量避免边缘闪裁。 */
    @Unique
    private static final float sre$sceneCullMargin = 2.0F;

    @Unique
    private static ByteBuffer sre$offsetBuffer;
    @Unique
    private static GlMutableBuffer sre$glBuffer;
    /** 常驻 buffer 当前内容是否为全零。无活跃资产时避免每 region 再 upload。 */
    @Unique
    private static boolean sre$zeroed;

    // ---- 每趟渲染（每个 pass）开始时刷新一次的只读快照，热点循环只读这些字段 ----
    /** 本趟是否需要写偏移（有活跃场景资产）。 */
    @Unique
    private static boolean sre$passActive;
    @Unique
    private static double sre$passOffsetX;
    @Unique
    private static double sre$passOffsetY;
    @Unique
    private static double sre$passOffsetZ;
    @Unique
    private static double sre$passCameraX;
    @Unique
    private static double sre$passCameraY;
    @Unique
    private static double sre$passCameraZ;
    @Unique
    private static boolean sre$passCullReady;
    @Unique
    private static final Matrix4f sre$clipMatrix = new Matrix4f();
    @Unique
    private static final FrustumIntersection sre$frustum = new FrustumIntersection();

    // ---- 逐 section 状态，由 fillCommandBuffer 的 getDataPointer 调用点写入 ----
    @Unique
    private static boolean sre$sectionActive;
    @Unique
    private static boolean sre$sectionVisible;
    /** 当前 region 本趟是否已经写过偏移（决定要不要上传）。 */
    @Unique
    private static boolean sre$regionHasActive;

    /** 每趟渲染开始：把场景状态做成快照，避免后面每个 section 都查一遍配置/timer。 */
    @Inject(method = "render", at = @At("HEAD"), remap = false)
    private void sre$beginRenderPass(ChunkRenderMatrices matrices, CommandList commandList,
            ChunkRenderListIterable renderLists, TerrainRenderPass renderPass, CameraTransform camera,
            boolean indexedRenderingEnabled, CallbackInfo ci) {
        sre$passActive = SceneAssetClient.hasActiveAsset();
        sre$passCullReady = false;
        sre$regionHasActive = false;
        sre$sectionActive = false;
        sre$sectionVisible = false;

        if (!sre$passActive) {
            return;
        }

        sre$ensureCpuBuffer();
        Vec3 offset = SceneAssetClient.renderOffset(
                Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true));
        sre$passOffsetX = offset.x;
        sre$passOffsetY = offset.y;
        sre$passOffsetZ = offset.z;
        sre$passCameraX = camera.x;
        sre$passCameraY = camera.y;
        sre$passCameraZ = camera.z;
        // 本趟的投影×模型视图：模型视图已是相机相对空间，与下面按 section 构造的包围盒同一坐标系。
        sre$frustum.set(sre$clipMatrix.set(matrices.projection()).mul(matrices.modelView()));
        sre$passCullReady = true;
    }

    /** 存在活跃场景资产时不吃批缓存：偏移与裁剪逐帧变化，批次必须每帧重填。 */
    @WrapOperation(
            method = "render",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/region/RenderRegion;getCachedBatch(Lnet/caffeinemc/mods/sodium/client/render/chunk/terrain/TerrainRenderPass;)Lnet/caffeinemc/mods/sodium/client/gl/device/MultiDrawBatch;"),
            remap = false)
    private MultiDrawBatch sre$refillWhileSceneActive(RenderRegion region, TerrainRenderPass pass,
            Operation<MultiDrawBatch> original) {
        MultiDrawBatch batch = original.call(region, pass);
        // 每次访问 region 都先复位：即使本 region 这次没有重填（缓存命中/批为空），
        // 也不会沿用上一个 region 留下的"有场景 section"标记，避免上传过期的偏移数据。
        sre$regionHasActive = false;
        if (batch != null && sre$passActive) {
            batch.clear();
        }
        return batch;
    }

    /** 每趟重填前复位 region 状态，避免上一 region 的结果被沿用。 */
    @Inject(method = "fillCommandBuffer", at = @At("HEAD"), remap = false)
    private static void sre$resetRegionState(MultiDrawBatch batch, RenderRegion region,
            SectionRenderDataStorage storage, ChunkRenderList renderList, CameraTransform camera,
            TerrainRenderPass pass, boolean useFaceCulling, boolean indexedRendering,
            CallbackInfo ci) {
        sre$regionHasActive = false;
    }

    /**
     * 逐 section 写入顶点偏移并判定可见性。
     *
     * 偏移必须给<b>每个</b>被绘制的 section 都写一次（普通地形写 0）：着色器无条件按
     * _draw_id 取偏移，槽位里残留别的 region 的数据会把普通方块挪走。
     */
    @ModifyArg(
            method = "fillCommandBuffer",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/data/SectionRenderDataStorage;getDataPointer(I)J"),
            index = 0,
            remap = false)
    private static int sre$prepareSceneSection(int index, @Local(argsOnly = true, ordinal = 0) RenderRegion region) {
        if (!sre$passActive || sre$offsetBuffer == null
                || index < 0 || index >= RenderRegion.REGION_SIZE) {
            sre$sectionActive = false;
            sre$sectionVisible = false;
            return index;
        }

        int sectionX = region.getChunkX() + LocalSectionIndex.unpackX(index);
        int sectionY = region.getChunkY() + LocalSectionIndex.unpackY(index);
        int sectionZ = region.getChunkZ() + LocalSectionIndex.unpackZ(index);

        sre$sectionActive = SceneAssetClient.isActiveSectionFast(sectionX, sectionY, sectionZ);
        sre$sectionVisible = sre$sectionActive && sre$sceneSectionVisible(sectionX, sectionY, sectionZ);

        int base = index * 16;
        if (sre$sectionActive) {
            sre$regionHasActive = true;
            sre$offsetBuffer.putFloat(base, (float) sre$passOffsetX);
            sre$offsetBuffer.putFloat(base + 4, (float) sre$passOffsetY);
            sre$offsetBuffer.putFloat(base + 8, (float) sre$passOffsetZ);
        } else {
            sre$offsetBuffer.putFloat(base, 0.0F);
            sre$offsetBuffer.putFloat(base + 4, 0.0F);
            sre$offsetBuffer.putFloat(base + 8, 0.0F);
        }
        return index;
    }

    /** 偏移后的包围盒落在视锥之外：本趟不产生该 section 的绘制命令。 */
    @ModifyExpressionValue(
            method = "fillCommandBuffer",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/data/SectionRenderDataUnsafe;getSliceMask(J)I"),
            remap = false)
    private static int sre$cullHiddenSceneSection(int mask) {
        return sre$sectionActive && !sre$sectionVisible ? 0 : mask;
    }

    /**
     * 面剔除按偏移后的位置计算。getVisibleFaces 前三个参数是相机（相机相对坐标系的整数部分），
     * 后三个是 section 坐标；网格整体偏移 (dx,dy,dz) 等价于相机反向偏移 (-dx,-dy,-dz)。
     */
    @WrapOperation(
            method = "fillCommandBuffer",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/DefaultChunkRenderer;getVisibleFaces(IIIIII)I"),
            remap = false)
    private static int sre$shiftSceneFaces(int cameraX, int cameraY, int cameraZ, int sectionX, int sectionY,
            int sectionZ, Operation<Integer> original) {
        if (!sre$sectionActive) {
            return original.call(cameraX, cameraY, cameraZ, sectionX, sectionY, sectionZ);
        }

        return original.call(
                cameraX - (int) Math.round(sre$passOffsetX),
                cameraY - (int) Math.round(sre$passOffsetY),
                cameraZ - (int) Math.round(sre$passOffsetZ),
                sectionX, sectionY, sectionZ);
    }

    /** 上传并绑定偏移 UBO；本 region 本趟没有场景 section 时直接走全零常驻 buffer。 */
    @Inject(
            method = "render",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/DefaultChunkRenderer;executeDrawBatch(Lnet/caffeinemc/mods/sodium/client/gl/device/CommandList;Lnet/caffeinemc/mods/sodium/client/gl/tessellation/GlTessellation;Lnet/caffeinemc/mods/sodium/client/gl/device/MultiDrawBatch;)V"),
            remap = false)
    private void sre$bindOffsets(
            ChunkRenderMatrices matrices,
            CommandList commandList,
            ChunkRenderListIterable renderLists,
            TerrainRenderPass renderPass,
            CameraTransform camera,
            boolean indexedRenderingEnabled,
            CallbackInfo ci,
            @Local(ordinal = 0) ChunkShaderInterface shader) {
        boolean hasScene = sre$passActive && sre$regionHasActive;
        // bind 之后再处理下一个 region 的 fill，这里立刻复位，杜绝跨 region 串状态。
        sre$regionHasActive = false;

        if (!hasScene) {
            sre$bindZeroOffsetBuffer(commandList, shader);
            return;
        }

        if (sre$glBuffer == null) {
            sre$glBuffer = commandList.createMutableBuffer();
        }
        commandList.uploadData(sre$glBuffer, sre$offsetBuffer, GlBufferUsage.STREAM_DRAW);
        sre$zeroed = false;
        ((SodiumShaderInterface) shader).tmm$set(sre$glBuffer);
    }

    /** 渲染器销毁：释放 GL buffer 与堆外 CPU 缓冲，避免切图/重载资源时泄漏。 */
    @Inject(method = "delete", at = @At("HEAD"), remap = false)
    private void sre$releaseBuffers(CommandList commandList, CallbackInfo ci) {
        if (sre$glBuffer != null) {
            commandList.deleteBuffer(sre$glBuffer);
            sre$glBuffer = null;
        }
        if (sre$offsetBuffer != null) {
            MemoryUtil.memFree(sre$offsetBuffer);
            sre$offsetBuffer = null;
        }
        sre$zeroed = false;
        sre$passActive = false;
        sre$passCullReady = false;
        sre$regionHasActive = false;
        sre$sectionActive = false;
        sre$sectionVisible = false;
    }

    /** 全零偏移快路径：只在内容真的不是全零时上传一次。 */
    @Unique
    private static void sre$bindZeroOffsetBuffer(CommandList commandList, ChunkShaderInterface shader) {
        sre$ensureCpuBuffer();
        if (sre$glBuffer == null || !sre$zeroed) {
            MemoryUtil.memSet(sre$offsetBuffer, 0);
            if (sre$glBuffer == null) {
                sre$glBuffer = commandList.createMutableBuffer();
            }
            commandList.uploadData(sre$glBuffer, sre$offsetBuffer, GlBufferUsage.STATIC_DRAW);
            sre$zeroed = true;
        }
        ((SodiumShaderInterface) shader).tmm$set(sre$glBuffer);
    }

    /** 偏移后包围盒是否落在本趟视锥内（含外扩余量）。 */
    @Unique
    private static boolean sre$sceneSectionVisible(int sectionX, int sectionY, int sectionZ) {
        if (!sre$passCullReady) {
            // 快照缺失（理论上不会发生）：宁可全画，也不要把布景裁掉。
            return true;
        }

        double minX = (sectionX << 4) + sre$passOffsetX - sre$passCameraX;
        double minY = (sectionY << 4) + sre$passOffsetY - sre$passCameraY;
        double minZ = (sectionZ << 4) + sre$passOffsetZ - sre$passCameraZ;

        return sre$frustum.testAab(
                (float) (minX - sre$sceneCullMargin),
                (float) (minY - sre$sceneCullMargin),
                (float) (minZ - sre$sceneCullMargin),
                (float) (minX + 16.0D + sre$sceneCullMargin),
                (float) (minY + 16.0D + sre$sceneCullMargin),
                (float) (minZ + 16.0D + sre$sceneCullMargin));
    }

    /**
     * 堆外 CPU 缓冲。显式指定 native 字节序：UBO 是按字节原样上传的，
     * 一旦字节序反了所有偏移都会变成 ~1e-41，布景会静默回到虚拟坐标处。
     */
    @Unique
    private static void sre$ensureCpuBuffer() {
        if (sre$offsetBuffer == null) {
            sre$offsetBuffer = MemoryUtil.memCalloc(RenderRegion.REGION_SIZE * 16)
                    .order(ByteOrder.nativeOrder());
        }
    }
}
