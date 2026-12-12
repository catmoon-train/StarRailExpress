package io.wifi.starrailexpress.settlement.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderType;

/** 结算舞台专用渲染层：PAPER 为不透明写入深度层，GLOW 为不写深度的半透明追光/氛围层。 */
final class SettlementPaperRenderType extends RenderType {
    static final RenderType PAPER = create("sre_settlement_paper", DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS, 65536, false, false, CompositeState.builder()
                    .setShaderState(POSITION_COLOR_SHADER).setTransparencyState(NO_TRANSPARENCY)
                    .setDepthTestState(LEQUAL_DEPTH_TEST).setWriteMaskState(COLOR_DEPTH_WRITE)
                    .setCullState(NO_CULL).setOutputState(MAIN_TARGET).createCompositeState(false));

    static final RenderType GLOW = create("sre_settlement_glow", DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS, 65536, false, true, CompositeState.builder()
                    .setShaderState(POSITION_COLOR_SHADER).setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setDepthTestState(LEQUAL_DEPTH_TEST).setWriteMaskState(COLOR_WRITE)
                    .setCullState(NO_CULL).setOutputState(MAIN_TARGET).createCompositeState(false));

    private SettlementPaperRenderType() {
        super("unused", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 256, false, false, () -> {}, () -> {});
    }
}
