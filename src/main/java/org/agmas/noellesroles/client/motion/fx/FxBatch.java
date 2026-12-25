package org.agmas.noellesroles.client.motion.fx;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import io.wifi.starrailexpress.client.post.ShaderRegistry;
import io.wifi.starrailexpress.compat.IrisHelper;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.world.phys.Vec3;

/** 同一批次保持提交顺序；不借实体缓冲。低档、光影包和热加载失败均走实体色几何。 */
public class FxBatch extends FxMesh {
    private static ShaderInstance program;
    private BufferBuilder out;

    protected FxBatch() { super(false, false, false, 0, 0); }

    public FxBatch(double time, boolean low, boolean quiet, int budget) {
        super(!low && program != null && !IrisHelper.isIrisShaderPackInUse(), low, quiet, time, budget);
    }

    static void register() {
        ShaderRegistry.Core.MOTION_INK.bind(loaded -> program = loaded);
    }

    @Override protected void vertex(Vec3 p, int color, float u, float v) {
        if (out == null) out = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES,
                shaded ? DefaultVertexFormat.POSITION_TEX_COLOR : DefaultVertexFormat.POSITION_COLOR);
        out.addVertex((float)p.x, (float)p.y, (float)p.z);
        if (shaded) out.setUv(u, v);
        out.setColor(color);
    }

    public void flush() {
        if (out == null) return;
        var data = out.build();
        out = null;
        if (data == null) return;
        if (shaded) {
            RenderSystem.setShader(() -> program);
            program.safeGetUniform("Motion").set((float)(time * .05), quiet ? .36f : 1f);
        } else RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferUploader.drawWithShader(data);
    }
}
