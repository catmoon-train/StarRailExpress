package io.wifi.starrailexpress.client.model.entity;

import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/** 由 NianBeast.bbmodel 的原版实体层导出。 */
final class NianBeastMesh {
    private NianBeastMesh() {}

    public static LayerDefinition createBodyLayer() {
        MeshDefinition meshdefinition = new MeshDefinition();
        PartDefinition partdefinition = meshdefinition.getRoot();
        PartDefinition beast = partdefinition.addOrReplaceChild("beast", CubeListBuilder.create(), PartPose.offset(0.0F, 24.0F, 0.0F));
        PartDefinition body = beast.addOrReplaceChild("body", CubeListBuilder.create().texOffs(293, 195).addBox(15.65F, -6.5F, -2.5F, 2.0F, 9.0F, 9.0F)
                .texOffs(293, 195).addBox(-17.65F, -6.5F, -2.5F, 2.0F, 9.0F, 9.0F), PartPose.offset(0.0F, -40.0F, 0.0F));
        body.addOrReplaceChild("shoulderTipL_r1", CubeListBuilder.create().texOffs(438, 195).addBox(-2.0F, -3.0F, -5.5F, 4.0F, 6.0F, 11.0F), PartPose.offsetAndRotation(-14.0F, -16.0F, -7.0F, 0.384F, -0.0349F, -0.1571F));
        body.addOrReplaceChild("shoulderLockL_r1", CubeListBuilder.create().texOffs(331, 143).addBox(-3.5F, -5.0F, -7.0F, 7.0F, 10.0F, 14.0F), PartPose.offsetAndRotation(-14.0F, -12.0F, -13.0F, -0.5236F, -0.0873F, -0.2094F));
        body.addOrReplaceChild("pauldronStoneL_r1", CubeListBuilder.create().texOffs(78, 249).addBox(-1.0F, -3.0F, -3.0F, 2.0F, 6.0F, 6.0F)
                .texOffs(316, 195).addBox(0.1F, -4.5F, -4.5F, 3.0F, 9.0F, 9.0F)
                .texOffs(78, 249).addBox(39.2F, -3.0F, -3.0F, 2.0F, 6.0F, 6.0F)
                .texOffs(316, 195).addBox(37.1F, -4.5F, -4.5F, 3.0F, 9.0F, 9.0F), PartPose.offsetAndRotation(-20.1F, -4.0F, -14.0F, -0.7854F, 0.0F, 0.0F));
        body.addOrReplaceChild("pauldronEdgeL_r1", CubeListBuilder.create().texOffs(36, 195).addBox(-4.5F, -1.5F, -8.5F, 9.0F, 3.0F, 17.0F), PartPose.offsetAndRotation(-15.4F, 1.6F, -15.5F, -0.3142F, 0.0F, -0.1745F));
        body.addOrReplaceChild("pauldronL_r1", CubeListBuilder.create().texOffs(247, 106).addBox(-4.5F, -7.5F, -8.0F, 9.0F, 15.0F, 16.0F), PartPose.offsetAndRotation(-14.5F, -4.0F, -14.0F, -0.3142F, 0.0F, -0.1745F));
        body.addOrReplaceChild("hindEdgeL_r1", CubeListBuilder.create().texOffs(151, 195).addBox(-4.0F, -1.0F, -8.5F, 8.0F, 2.0F, 17.0F), PartPose.offsetAndRotation(-11.0F, -1.0F, 24.0F, 0.2094F, 0.0F, -0.0873F));
        body.addOrReplaceChild("hindScaleL_r1", CubeListBuilder.create().texOffs(1, 143).addBox(-3.5F, -5.0F, -8.5F, 7.0F, 10.0F, 17.0F), PartPose.offsetAndRotation(-11.0F, -5.0F, 23.0F, 0.2094F, 0.0F, -0.0873F));
        body.addOrReplaceChild("fringeCap3L_r1", CubeListBuilder.create().texOffs(161, 273).addBox(-1.5F, -1.0F, -1.5F, 3.0F, 2.0F, 3.0F), PartPose.offsetAndRotation(-14.1F, 13.15F, 9.0F, -0.2094F, 0.0F, 0.0698F));
        body.addOrReplaceChild("fringe3L_r1", CubeListBuilder.create().texOffs(16, 262).addBox(-1.0F, -4.0F, -1.0F, 2.0F, 8.0F, 2.0F), PartPose.offsetAndRotation(-14.0F, 10.05F, 8.5F, -0.2094F, 0.0F, 0.0698F));
        body.addOrReplaceChild("fringeCap2L_r1", CubeListBuilder.create().texOffs(161, 273).addBox(-1.5F, -1.0F, -1.5F, 3.0F, 2.0F, 3.0F), PartPose.offsetAndRotation(-14.1F, 11.8F, 4.0F, -0.2094F, 0.0F, 0.0698F));
        body.addOrReplaceChild("fringe2L_r1", CubeListBuilder.create().texOffs(412, 262).addBox(-1.0F, -3.0F, -1.0F, 2.0F, 6.0F, 2.0F), PartPose.offsetAndRotation(-14.0F, 9.7F, 3.5F, -0.2094F, 0.0F, 0.0698F));
        body.addOrReplaceChild("fringeCap1L_r1", CubeListBuilder.create().texOffs(161, 273).addBox(-1.5F, -1.0F, -1.5F, 3.0F, 2.0F, 3.0F), PartPose.offsetAndRotation(-14.1F, 12.45F, -1.0F, -0.2094F, 0.0F, 0.0698F));
        body.addOrReplaceChild("fringe1L_r1", CubeListBuilder.create().texOffs(16, 262).addBox(-1.0F, -4.0F, -1.0F, 2.0F, 8.0F, 2.0F), PartPose.offsetAndRotation(-14.0F, 9.35F, -1.5F, -0.2094F, 0.0F, 0.0698F));
        body.addOrReplaceChild("fringeCap0L_r1", CubeListBuilder.create().texOffs(161, 273).addBox(-1.5F, -1.0F, -1.5F, 3.0F, 2.0F, 3.0F), PartPose.offsetAndRotation(-14.1F, 11.1F, -6.0F, -0.2094F, 0.0F, 0.0698F));
        body.addOrReplaceChild("fringe0L_r1", CubeListBuilder.create().texOffs(412, 262).addBox(-1.0F, -3.0F, -1.0F, 2.0F, 6.0F, 2.0F), PartPose.offsetAndRotation(-14.0F, 9.0F, -6.5F, -0.2094F, 0.0F, 0.0698F));
        body.addOrReplaceChild("coinL_r1", CubeListBuilder.create().texOffs(83, 171).addBox(-1.5F, -5.5F, -5.5F, 3.0F, 11.0F, 11.0F)
                .texOffs(83, 171).addBox(28.1F, -5.5F, -5.5F, 3.0F, 11.0F, 11.0F), PartPose.offsetAndRotation(-14.8F, -2.0F, 2.0F, -0.7854F, 0.0F, 0.0F));
        body.addOrReplaceChild("rearInlayL_r1", CubeListBuilder.create().texOffs(233, 273).addBox(-1.5F, -1.5F, -0.5F, 3.0F, 3.0F, 1.0F)
                .texOffs(395, 262).addBox(-3.0F, -3.0F, -2.15F, 6.0F, 6.0F, 2.0F), PartPose.offsetAndRotation(-7.0F, -1.0F, 35.35F, 0.0F, 0.0F, 0.7854F));
        body.addOrReplaceChild("trailingBraidL_r1", CubeListBuilder.create().texOffs(282, 233).addBox(-1.5F, -6.0F, -1.0F, 3.0F, 12.0F, 2.0F), PartPose.offsetAndRotation(-8.0F, -1.0F, 33.7F, 0.0524F, 0.0F, -0.2094F));
        body.addOrReplaceChild("saddleEdgeL_r1", CubeListBuilder.create().texOffs(407, 143).addBox(-1.0F, -1.0F, -10.5F, 2.0F, 2.0F, 21.0F)
                .texOffs(407, 143).addBox(28.4F, -1.0F, -10.5F, 2.0F, 2.0F, 21.0F), PartPose.offsetAndRotation(-14.7F, 6.0F, 1.0F, -0.0873F, 0.0F, 0.0F));
        body.addOrReplaceChild("flankL_r1", CubeListBuilder.create().texOffs(367, 61).addBox(-1.5F, -9.0F, -10.5F, 3.0F, 18.0F, 21.0F)
                .texOffs(367, 61).addBox(24.7F, -9.0F, -10.5F, 3.0F, 18.0F, 21.0F), PartPose.offsetAndRotation(-13.1F, -2.0F, 2.0F, -0.0873F, 0.0F, 0.0F));
        body.addOrReplaceChild("shoulderTipR_r1", CubeListBuilder.create().texOffs(438, 195).addBox(-2.0F, -3.0F, -5.5F, 4.0F, 6.0F, 11.0F), PartPose.offsetAndRotation(14.0F, -16.0F, -7.0F, 0.384F, 0.0349F, 0.1571F));
        body.addOrReplaceChild("shoulderLockR_r1", CubeListBuilder.create().texOffs(331, 143).addBox(-3.5F, -5.0F, -7.0F, 7.0F, 10.0F, 14.0F), PartPose.offsetAndRotation(14.0F, -12.0F, -13.0F, -0.5236F, 0.0873F, 0.2094F));
        body.addOrReplaceChild("pauldronEdgeR_r1", CubeListBuilder.create().texOffs(36, 195).addBox(-4.5F, -1.5F, -8.5F, 9.0F, 3.0F, 17.0F), PartPose.offsetAndRotation(15.4F, 1.6F, -15.5F, -0.3142F, 0.0F, 0.1745F));
        body.addOrReplaceChild("pauldronR_r1", CubeListBuilder.create().texOffs(247, 106).addBox(-4.5F, -7.5F, -8.0F, 9.0F, 15.0F, 16.0F), PartPose.offsetAndRotation(14.5F, -4.0F, -14.0F, -0.3142F, 0.0F, 0.1745F));
        body.addOrReplaceChild("hindEdgeR_r1", CubeListBuilder.create().texOffs(151, 195).addBox(-4.0F, -1.0F, -8.5F, 8.0F, 2.0F, 17.0F), PartPose.offsetAndRotation(11.0F, -1.0F, 24.0F, 0.2094F, 0.0F, 0.0873F));
        body.addOrReplaceChild("hindScaleR_r1", CubeListBuilder.create().texOffs(1, 143).addBox(-3.5F, -5.0F, -8.5F, 7.0F, 10.0F, 17.0F), PartPose.offsetAndRotation(11.0F, -5.0F, 23.0F, 0.2094F, 0.0F, 0.0873F));
        body.addOrReplaceChild("fringeCap3R_r1", CubeListBuilder.create().texOffs(161, 273).addBox(-1.5F, -1.0F, -1.5F, 3.0F, 2.0F, 3.0F), PartPose.offsetAndRotation(14.1F, 13.15F, 9.0F, -0.2094F, 0.0F, -0.0698F));
        body.addOrReplaceChild("fringe3R_r1", CubeListBuilder.create().texOffs(16, 262).addBox(-1.0F, -4.0F, -1.0F, 2.0F, 8.0F, 2.0F), PartPose.offsetAndRotation(14.0F, 10.05F, 8.5F, -0.2094F, 0.0F, -0.0698F));
        body.addOrReplaceChild("fringeCap2R_r1", CubeListBuilder.create().texOffs(161, 273).addBox(-1.5F, -1.0F, -1.5F, 3.0F, 2.0F, 3.0F), PartPose.offsetAndRotation(14.1F, 11.8F, 4.0F, -0.2094F, 0.0F, -0.0698F));
        body.addOrReplaceChild("fringe2R_r1", CubeListBuilder.create().texOffs(412, 262).addBox(-1.0F, -3.0F, -1.0F, 2.0F, 6.0F, 2.0F), PartPose.offsetAndRotation(14.0F, 9.7F, 3.5F, -0.2094F, 0.0F, -0.0698F));
        body.addOrReplaceChild("fringeCap1R_r1", CubeListBuilder.create().texOffs(161, 273).addBox(-1.5F, -1.0F, -1.5F, 3.0F, 2.0F, 3.0F), PartPose.offsetAndRotation(14.1F, 12.45F, -1.0F, -0.2094F, 0.0F, -0.0698F));
        body.addOrReplaceChild("fringe1R_r1", CubeListBuilder.create().texOffs(16, 262).addBox(-1.0F, -4.0F, -1.0F, 2.0F, 8.0F, 2.0F), PartPose.offsetAndRotation(14.0F, 9.35F, -1.5F, -0.2094F, 0.0F, -0.0698F));
        body.addOrReplaceChild("fringeCap0R_r1", CubeListBuilder.create().texOffs(161, 273).addBox(-1.5F, -1.0F, -1.5F, 3.0F, 2.0F, 3.0F), PartPose.offsetAndRotation(14.1F, 11.1F, -6.0F, -0.2094F, 0.0F, -0.0698F));
        body.addOrReplaceChild("fringe0R_r1", CubeListBuilder.create().texOffs(412, 262).addBox(-1.0F, -3.0F, -1.0F, 2.0F, 6.0F, 2.0F), PartPose.offsetAndRotation(14.0F, 9.0F, -6.5F, -0.2094F, 0.0F, -0.0698F));
        body.addOrReplaceChild("rearInlayR_r1", CubeListBuilder.create().texOffs(233, 273).addBox(-1.5F, -1.5F, -0.5F, 3.0F, 3.0F, 1.0F)
                .texOffs(395, 262).addBox(-3.0F, -3.0F, -2.15F, 6.0F, 6.0F, 2.0F), PartPose.offsetAndRotation(7.0F, -1.0F, 35.35F, 0.0F, 0.0F, -0.7854F));
        body.addOrReplaceChild("trailingBraidR_r1", CubeListBuilder.create().texOffs(282, 233).addBox(-1.5F, -6.0F, -1.0F, 3.0F, 12.0F, 2.0F), PartPose.offsetAndRotation(8.0F, -1.0F, 33.7F, 0.0524F, 0.0F, 0.2094F));
        body.addOrReplaceChild("bib_r1", CubeListBuilder.create().texOffs(30, 216).addBox(-8.5F, -4.5F, -3.5F, 17.0F, 9.0F, 7.0F), PartPose.offsetAndRotation(0.0F, 11.5F, -26.4F, 0.2094F, 0.0F, 0.0F));
        body.addOrReplaceChild("gorget_r1", CubeListBuilder.create().texOffs(443, 233).addBox(-11.5F, -2.5F, -3.5F, 23.0F, 5.0F, 7.0F), PartPose.offsetAndRotation(0.0F, 8.0F, -27.0F, 0.1222F, 0.0F, 0.0F));
        body.addOrReplaceChild("collar_r1", CubeListBuilder.create().texOffs(56, 106).addBox(-16.5F, -12.5F, -5.0F, 33.0F, 25.0F, 10.0F), PartPose.offsetAndRotation(0.0F, -1.0F, -22.0F, 0.1396F, 0.0F, 0.0F));
        body.addOrReplaceChild("ridgeCap6_r1", CubeListBuilder.create().texOffs(119, 233).addBox(-2.5F, -2.5F, -4.5F, 5.0F, 5.0F, 9.0F), PartPose.offsetAndRotation(0.0F, -12.0F, 28.4F, 0.384F, 0.0F, 0.0F));
        body.addOrReplaceChild("ridge6_r1", CubeListBuilder.create().texOffs(333, 233).addBox(-3.5F, -2.5F, -4.0F, 7.0F, 5.0F, 8.0F), PartPose.offsetAndRotation(0.0F, -10.5F, 24.4F, -0.7854F, 0.0F, 0.0F));
        body.addOrReplaceChild("ridgeCap5_r1", CubeListBuilder.create().texOffs(148, 233).addBox(-2.0F, -2.5F, -4.5F, 4.0F, 5.0F, 9.0F), PartPose.offsetAndRotation(0.0F, -13.5F, 22.0F, 0.384F, 0.0F, 0.0F));
        body.addOrReplaceChild("ridge5_r1", CubeListBuilder.create().texOffs(175, 233).addBox(-3.0F, -3.0F, -4.0F, 6.0F, 6.0F, 8.0F), PartPose.offsetAndRotation(0.0F, -11.75F, 18.0F, -0.7854F, 0.0F, 0.0F));
        body.addOrReplaceChild("ridgeCap4_r1", CubeListBuilder.create().texOffs(119, 233).addBox(-2.5F, -2.5F, -4.5F, 5.0F, 5.0F, 9.0F), PartPose.offsetAndRotation(0.0F, -15.0F, 15.6F, 0.384F, 0.0F, 0.0F));
        body.addOrReplaceChild("ridge4_r1", CubeListBuilder.create().texOffs(235, 216).addBox(-3.5F, -3.5F, -4.0F, 7.0F, 7.0F, 8.0F), PartPose.offsetAndRotation(0.0F, -13.0F, 11.6F, -0.7854F, 0.0F, 0.0F));
        body.addOrReplaceChild("ridgeCap3_r1", CubeListBuilder.create().texOffs(148, 233).addBox(-2.0F, -2.5F, -4.5F, 4.0F, 5.0F, 9.0F), PartPose.offsetAndRotation(0.0F, -16.5F, 9.2F, 0.384F, 0.0F, 0.0F));
        body.addOrReplaceChild("ridge3_r1", CubeListBuilder.create().texOffs(1, 216).addBox(-3.0F, -4.0F, -4.0F, 6.0F, 8.0F, 8.0F), PartPose.offsetAndRotation(0.0F, -14.25F, 5.2F, -0.7854F, 0.0F, 0.0F));
        body.addOrReplaceChild("ridgeCap2_r1", CubeListBuilder.create().texOffs(119, 233).addBox(-2.5F, -2.5F, -4.5F, 5.0F, 5.0F, 9.0F), PartPose.offsetAndRotation(0.0F, -18.0F, 2.8F, 0.384F, 0.0F, 0.0F));
        body.addOrReplaceChild("ridge2_r1", CubeListBuilder.create().texOffs(469, 195).addBox(-3.5F, -4.0F, -4.0F, 7.0F, 8.0F, 8.0F), PartPose.offsetAndRotation(0.0F, -15.5F, -1.2F, -0.7854F, 0.0F, 0.0F));
        body.addOrReplaceChild("ridgeCap1_r1", CubeListBuilder.create().texOffs(92, 233).addBox(-2.0F, -2.5F, -4.5F, 4.0F, 5.0F, 9.0F), PartPose.offsetAndRotation(0.0F, -19.5F, -3.6F, 0.384F, 0.0F, 0.0F));
        body.addOrReplaceChild("ridge1_r1", CubeListBuilder.create().texOffs(409, 195).addBox(-3.0F, -4.5F, -4.0F, 6.0F, 9.0F, 8.0F), PartPose.offsetAndRotation(0.0F, -16.75F, -7.6F, -0.7854F, 0.0F, 0.0F));
        body.addOrReplaceChild("ridgeCap0_r1", CubeListBuilder.create().texOffs(63, 233).addBox(-2.5F, -2.5F, -4.5F, 5.0F, 5.0F, 9.0F), PartPose.offsetAndRotation(0.0F, -21.0F, -10.0F, 0.384F, 0.0F, 0.0F));
        body.addOrReplaceChild("ridge0_r1", CubeListBuilder.create().texOffs(202, 195).addBox(-3.5F, -5.0F, -4.0F, 7.0F, 10.0F, 8.0F), PartPose.offsetAndRotation(0.0F, -18.0F, -14.0F, -0.7854F, 0.0F, 0.0F));
        body.addOrReplaceChild("dorsal_r1", CubeListBuilder.create().texOffs(126, 1).addBox(-4.5F, -2.5F, -22.5F, 9.0F, 5.0F, 45.0F), PartPose.offsetAndRotation(0.0F, -11.0F, 1.0F, -0.0873F, 0.0F, 0.0F));
        body.addOrReplaceChild("saddle_r1", CubeListBuilder.create().texOffs(50, 143).addBox(-13.5F, -2.5F, -10.5F, 27.0F, 5.0F, 21.0F), PartPose.offsetAndRotation(0.0F, -9.0F, 2.0F, -0.0698F, 0.0F, 0.0F));
        body.addOrReplaceChild("spine_r1", CubeListBuilder.create().texOffs(235, 1).addBox(-10.0F, -3.0F, -20.0F, 20.0F, 6.0F, 40.0F), PartPose.offsetAndRotation(0.0F, -8.0F, 4.0F, -0.0524F, 0.0F, 0.0F));
        body.addOrReplaceChild("haunch_r1", CubeListBuilder.create().texOffs(1, 61).addBox(-12.5F, -11.5F, -10.5F, 25.0F, 23.0F, 21.0F), PartPose.offsetAndRotation(0.0F, 2.0F, 23.0F, 0.0524F, 0.0F, 0.0F));
        body.addOrReplaceChild("waist_r1", CubeListBuilder.create().texOffs(189, 61).addBox(-10.5F, -9.5F, -11.5F, 21.0F, 19.0F, 23.0F), PartPose.offsetAndRotation(0.0F, 1.0F, 10.0F, 0.0698F, 0.0F, 0.0F));
        body.addOrReplaceChild("belly_r1", CubeListBuilder.create().texOffs(356, 1).addBox(-10.0F, -6.0F, -16.0F, 20.0F, 12.0F, 32.0F), PartPose.offsetAndRotation(0.0F, 7.0F, -5.0F, 0.1396F, 0.0F, 0.0F));
        body.addOrReplaceChild("breast_r1", CubeListBuilder.create().texOffs(94, 61).addBox(-14.5F, -12.5F, -9.0F, 29.0F, 25.0F, 18.0F), PartPose.offsetAndRotation(0.0F, 0.0F, -19.0F, 0.1745F, 0.0F, 0.0F));
        body.addOrReplaceChild("nape_r1", CubeListBuilder.create().texOffs(278, 61).addBox(-12.5F, -10.0F, -9.5F, 25.0F, 20.0F, 19.0F), PartPose.offsetAndRotation(0.0F, -8.0F, -19.0F, -0.2618F, 0.0F, 0.0F));
        body.addOrReplaceChild("ribcage_r1", CubeListBuilder.create().texOffs(1, 1).addBox(-13.0F, -11.5F, -18.0F, 26.0F, 23.0F, 36.0F), PartPose.offsetAndRotation(0.0F, 0.0F, -6.0F, -0.0698F, 0.0F, 0.0F));
        PartDefinition head = body.addOrReplaceChild("head", CubeListBuilder.create().texOffs(416, 61).addBox(-12.0F, -12.58F, -15.86F, 24.0F, 20.0F, 17.0F)
                .texOffs(141, 216).addBox(-7.5F, -1.78F, -21.98F, 15.0F, 7.0F, 9.0F)
                .texOffs(211, 273).addBox(-1.5F, 1.58F, -25.38F, 3.0F, 2.0F, 2.0F)
                .texOffs(189, 249).addBox(-8.0F, 3.66F, -21.48F, 16.0F, 3.0F, 8.0F)
                .texOffs(190, 216).addBox(-6.5F, 3.38F, -19.68F, 13.0F, 7.0F, 9.0F)
                .texOffs(293, 195).addBox(14.96F, -6.22F, -12.78F, 2.0F, 9.0F, 9.0F)
                .texOffs(222, 273).addBox(0.516F, 3.73F, -21.792F, 3.0F, 2.0F, 2.0F)
                .texOffs(293, 195).addBox(-16.96F, -6.22F, -12.78F, 2.0F, 9.0F, 9.0F)
                .texOffs(222, 273).addBox(-3.516F, 3.73F, -21.792F, 3.0F, 2.0F, 2.0F), PartPose.offset(0.0F, -10.0F, -26.0F));
        head.addOrReplaceChild("scarfPearlL_r1", CubeListBuilder.create().texOffs(185, 273).addBox(-1.5F, -1.5F, -1.0F, 3.0F, 3.0F, 2.0F), PartPose.offsetAndRotation(-15.12F, 6.88F, -11.5F, 0.0F, -0.1396F, 0.7854F));
        head.addOrReplaceChild("scarfPinL_r1", CubeListBuilder.create().texOffs(56, 273).addBox(-2.0F, -2.0F, -1.5F, 4.0F, 4.0F, 3.0F), PartPose.offsetAndRotation(-15.12F, 6.88F, -10.12F, 0.0F, -0.1396F, 0.7854F));
        head.addOrReplaceChild("cheekGleamL_r1", CubeListBuilder.create().texOffs(144, 273).addBox(-2.0F, -1.0F, -2.0F, 4.0F, 2.0F, 4.0F), PartPose.offsetAndRotation(-16.8F, 0.0F, -10.12F, 0.0F, -0.5411F, 0.3491F));
        head.addOrReplaceChild("oilLineL_r1", CubeListBuilder.create().texOffs(482, 249).addBox(-2.5F, -1.5F, -3.5F, 5.0F, 3.0F, 7.0F), PartPose.offsetAndRotation(-18.48F, -0.86F, -7.36F, 0.2967F, -0.5061F, -0.2793F));
        head.addOrReplaceChild("hornSealL_r1", CubeListBuilder.create().texOffs(174, 273).addBox(-1.5F, -1.5F, -1.0F, 3.0F, 3.0F, 2.0F), PartPose.offsetAndRotation(-12.852F, -17.63F, -8.556F, -0.1396F, -0.0349F, 0.7854F));
        head.addOrReplaceChild("hornSpurL_r1", CubeListBuilder.create().texOffs(39, 273).addBox(-2.0F, -1.5F, -2.0F, 4.0F, 3.0F, 4.0F), PartPose.offsetAndRotation(-18.06F, -20.64F, -0.92F, 0.0F, -0.1222F, 0.5411F));
        head.addOrReplaceChild("hornPeakL_r1", CubeListBuilder.create().texOffs(133, 273).addBox(-1.0F, -1.5F, -1.5F, 2.0F, 3.0F, 3.0F), PartPose.offsetAndRotation(-13.944F, -30.1F, 6.44F, -0.8727F, 0.0F, 0.5061F));
        head.addOrReplaceChild("hornTipL_r1", CubeListBuilder.create().texOffs(225, 262).addBox(-1.5F, -2.5F, -2.0F, 3.0F, 5.0F, 4.0F), PartPose.offsetAndRotation(-15.12F, -27.52F, 3.68F, -0.6458F, 0.0F, 0.384F));
        head.addOrReplaceChild("hornBladeL_r1", CubeListBuilder.create().texOffs(346, 249).addBox(-2.0F, -3.0F, -2.5F, 4.0F, 6.0F, 5.0F), PartPose.offsetAndRotation(-15.96F, -24.51F, 0.92F, -0.5411F, 0.0F, 0.1222F));
        head.addOrReplaceChild("hornRidgeL_r1", CubeListBuilder.create().texOffs(198, 262).addBox(-3.0F, -1.0F, -3.5F, 6.0F, 2.0F, 7.0F), PartPose.offsetAndRotation(-15.708F, -21.5F, -1.38F, -0.576F, 0.0F, -0.3316F));
        head.addOrReplaceChild("hornMiddleL_r1", CubeListBuilder.create().texOffs(420, 233).addBox(-2.5F, -3.5F, -3.0F, 5.0F, 7.0F, 6.0F), PartPose.offsetAndRotation(-15.12F, -20.64F, -1.84F, -0.576F, 0.0F, -0.3316F));
        head.addOrReplaceChild("hornBaseL_r1", CubeListBuilder.create().texOffs(404, 216).addBox(-3.5F, -4.0F, -3.5F, 7.0F, 8.0F, 7.0F), PartPose.offsetAndRotation(-11.76F, -17.2F, -5.06F, -0.4189F, 0.0F, -0.6807F));
        head.addOrReplaceChild("hornRingL_r1", CubeListBuilder.create().texOffs(43, 249).addBox(-4.0F, -1.5F, -4.5F, 8.0F, 3.0F, 9.0F), PartPose.offsetAndRotation(-9.24F, -14.62F, -6.44F, -0.3491F, 0.0F, -0.5236F));
        head.addOrReplaceChild("hornSocketL_r1", CubeListBuilder.create().texOffs(369, 216).addBox(-4.0F, -3.0F, -4.5F, 8.0F, 6.0F, 9.0F), PartPose.offsetAndRotation(-8.4F, -12.9F, -6.44F, -0.2269F, 0.0F, -0.4887F));
        head.addOrReplaceChild("fangPointL_r1", CubeListBuilder.create().texOffs(133, 273).addBox(-1.0F, -1.5F, -1.5F, 2.0F, 3.0F, 3.0F), PartPose.offsetAndRotation(-5.124F, 9.202F, -20.24F, -0.3142F, 0.0524F, -0.1571F));
        head.addOrReplaceChild("fangL_r1", CubeListBuilder.create().texOffs(183, 262).addBox(-1.5F, -2.5F, -2.0F, 3.0F, 5.0F, 4.0F), PartPose.offsetAndRotation(-5.292F, 5.848F, -21.16F, -0.1396F, 0.0524F, -0.1571F));
        head.addOrReplaceChild("whiskerEndL_r1", CubeListBuilder.create().texOffs(161, 273).addBox(-1.5F, -1.0F, -1.5F, 3.0F, 2.0F, 3.0F), PartPose.offsetAndRotation(-16.38F, -1.29F, -15.088F, 0.0F, -0.5934F, 0.9076F));
        head.addOrReplaceChild("whiskerL_r1", CubeListBuilder.create().texOffs(114, 273).addBox(-3.0F, -1.5F, -1.5F, 6.0F, 3.0F, 3.0F), PartPose.offsetAndRotation(-14.28F, 0.86F, -17.48F, 0.0F, -0.6283F, 0.5585F));
        head.addOrReplaceChild("moustacheL_r1", CubeListBuilder.create().texOffs(1, 273).addBox(-4.0F, -1.5F, -2.0F, 8.0F, 3.0F, 4.0F), PartPose.offsetAndRotation(-9.66F, 2.58F, -20.24F, 0.0F, -0.3316F, 0.1745F));
        head.addOrReplaceChild("muzzlePadL_r1", CubeListBuilder.create().texOffs(317, 249).addBox(-4.0F, -2.5F, -3.0F, 8.0F, 5.0F, 6.0F), PartPose.offsetAndRotation(-4.788F, 1.892F, -20.608F, 0.0F, -0.1571F, 0.1047F));
        head.addOrReplaceChild("browTipL_r1", CubeListBuilder.create().texOffs(164, 262).addBox(-1.5F, -1.5F, -3.0F, 3.0F, 3.0F, 6.0F), PartPose.offsetAndRotation(-14.784F, -13.76F, -13.8F, -0.1745F, -0.3491F, 0.5236F));
        head.addOrReplaceChild("browCurlL_r1", CubeListBuilder.create().texOffs(361, 262).addBox(-2.5F, -1.5F, -2.5F, 5.0F, 3.0F, 5.0F), PartPose.offsetAndRotation(-13.44F, -12.04F, -16.192F, 0.0F, -0.5061F, 0.7679F));
        head.addOrReplaceChild("browBladeL_r1", CubeListBuilder.create().texOffs(326, 262).addBox(-6.0F, -1.5F, -2.5F, 12.0F, 3.0F, 5.0F), PartPose.offsetAndRotation(-8.064F, -9.804F, -18.4F, 0.0F, -0.1222F, 0.4014F));
        head.addOrReplaceChild("browL_r1", CubeListBuilder.create().texOffs(127, 262).addBox(-6.5F, -2.0F, -2.5F, 13.0F, 4.0F, 5.0F), PartPose.offsetAndRotation(-7.896F, -8.428F, -17.848F, 0.0F, -0.0873F, 0.4014F));
        head.addOrReplaceChild("eyeL_r1", CubeListBuilder.create().texOffs(365, 249).addBox(-5.0F, -4.0F, -1.5F, 10.0F, 8.0F, 3.0F), PartPose.offsetAndRotation(-7.224F, -4.042F, -18.492F, 0.0F, -0.0873F, 0.2094F));
        head.addOrReplaceChild("eyeFrameL_r1", CubeListBuilder.create().texOffs(265, 249).addBox(-4.5F, -4.0F, -1.5F, 9.0F, 8.0F, 3.0F), PartPose.offsetAndRotation(-7.224F, -3.87F, -17.342F, 0.0F, -0.0873F, 0.2094F));
        head.addOrReplaceChild("socketL_r1", CubeListBuilder.create().texOffs(391, 233).addBox(-5.0F, -4.5F, -2.0F, 10.0F, 9.0F, 4.0F), PartPose.offsetAndRotation(-7.14F, -4.3F, -15.916F, 0.0F, -0.0698F, 0.1745F));
        head.addOrReplaceChild("cheekTuftLowL_r1", CubeListBuilder.create().texOffs(301, 262).addBox(-3.5F, -1.5F, -2.5F, 7.0F, 3.0F, 5.0F), PartPose.offsetAndRotation(-12.18F, 5.16F, -11.04F, 0.0F, -0.4538F, -0.1571F));
        head.addOrReplaceChild("cheekTuftL_r1", CubeListBuilder.create().texOffs(436, 249).addBox(-4.0F, -2.0F, -3.0F, 8.0F, 4.0F, 6.0F), PartPose.offsetAndRotation(-13.44F, 1.72F, -12.88F, 0.0F, -0.384F, 0.3665F));
        head.addOrReplaceChild("templeL_r1", CubeListBuilder.create().texOffs(266, 195).addBox(-2.0F, -4.5F, -4.5F, 4.0F, 9.0F, 9.0F)
                .texOffs(266, 195).addBox(25.72F, -4.5F, -4.5F, 4.0F, 9.0F, 9.0F), PartPose.offsetAndRotation(-13.86F, -1.72F, -8.28F, -0.7854F, 0.0F, 0.0F));
        head.addOrReplaceChild("cheekL_r1", CubeListBuilder.create().texOffs(1, 195).addBox(-3.5F, -5.0F, -5.0F, 7.0F, 10.0F, 10.0F), PartPose.offsetAndRotation(-10.92F, 1.72F, -10.12F, -0.1396F, -0.2967F, 0.2094F));
        head.addOrReplaceChild("ruffTipL_r1", CubeListBuilder.create().texOffs(22, 249).addBox(-2.0F, -3.0F, -3.0F, 4.0F, 6.0F, 6.0F), PartPose.offsetAndRotation(-10.5F, 13.76F, -4.6F, 0.5934F, 0.0F, 0.3142F));
        head.addOrReplaceChild("ruffL_r1", CubeListBuilder.create().texOffs(233, 195).addBox(-3.5F, -4.5F, -4.5F, 7.0F, 9.0F, 9.0F), PartPose.offsetAndRotation(-9.66F, 10.32F, -6.44F, 0.4363F, 0.0F, 0.3491F));
        head.addOrReplaceChild("maneEndL_r1", CubeListBuilder.create().texOffs(344, 216).addBox(-2.5F, -4.0F, -3.5F, 5.0F, 8.0F, 7.0F), PartPose.offsetAndRotation(-17.64F, 11.18F, 1.84F, 0.6981F, -0.2618F, 0.3665F));
        head.addOrReplaceChild("maneLockL_r1", CubeListBuilder.create().texOffs(309, 171).addBox(-4.0F, -5.5F, -5.0F, 8.0F, 11.0F, 10.0F), PartPose.offsetAndRotation(-15.96F, 7.74F, -1.84F, 0.5061F, -0.384F, 0.384F));
        head.addOrReplaceChild("maneLowL_r1", CubeListBuilder.create().texOffs(284, 143).addBox(-5.0F, -5.5F, -6.5F, 10.0F, 11.0F, 13.0F), PartPose.offsetAndRotation(-12.6F, 6.02F, -1.84F, 0.3491F, -0.2618F, 0.2967F));
        head.addOrReplaceChild("flareTipL_r1", CubeListBuilder.create().texOffs(364, 233).addBox(-2.0F, -2.0F, -4.5F, 4.0F, 4.0F, 9.0F), PartPose.offsetAndRotation(-21.84F, 0.86F, 6.44F, 0.2094F, -0.3491F, 0.3491F));
        head.addOrReplaceChild("flareL_r1", CubeListBuilder.create().texOffs(268, 171).addBox(-4.0F, -4.5F, -6.0F, 8.0F, 9.0F, 12.0F), PartPose.offsetAndRotation(-19.32F, 1.72F, 1.84F, 0.1396F, -0.4712F, 0.3316F));
        head.addOrReplaceChild("maneMidL_r1", CubeListBuilder.create().texOffs(147, 143).addBox(-5.5F, -5.5F, -7.5F, 11.0F, 11.0F, 15.0F), PartPose.offsetAndRotation(-15.96F, 0.86F, -0.92F, -0.0873F, -0.4538F, 0.2618F));
        head.addOrReplaceChild("maneTipL_r1", CubeListBuilder.create().texOffs(319, 216).addBox(-1.5F, -3.0F, -4.5F, 3.0F, 6.0F, 9.0F), PartPose.offsetAndRotation(-20.16F, -8.6F, 11.04F, -1.0472F, -0.1396F, -0.2443F));
        head.addOrReplaceChild("maneOuterL_r1", CubeListBuilder.create().texOffs(48, 171).addBox(-2.0F, -4.5F, -6.5F, 4.0F, 9.0F, 13.0F), PartPose.offsetAndRotation(-18.9F, -6.88F, 5.52F, -0.733F, -0.3142F, -0.3491F));
        head.addOrReplaceChild("maneUpperL_r1", CubeListBuilder.create().texOffs(378, 106).addBox(-4.0F, -6.5F, -7.5F, 8.0F, 13.0F, 15.0F), PartPose.offsetAndRotation(-15.96F, -5.16F, 1.84F, -0.4014F, -0.3491F, -0.3665F));
        head.addOrReplaceChild("crestL_r1", CubeListBuilder.create().texOffs(118, 195).addBox(-3.0F, -4.5F, -5.0F, 6.0F, 9.0F, 10.0F), PartPose.offsetAndRotation(-11.76F, -14.62F, 5.52F, -0.8552F, -0.1745F, -0.2793F));
        head.addOrReplaceChild("mantleL_r1", CubeListBuilder.create().texOffs(333, 106).addBox(-4.5F, -7.5F, -6.5F, 9.0F, 15.0F, 13.0F), PartPose.offsetAndRotation(-10.08F, -9.46F, 1.84F, -0.576F, -0.2094F, -0.384F));
        head.addOrReplaceChild("maneBaseL_r1", CubeListBuilder.create().texOffs(1, 106).addBox(-6.0F, -10.5F, -7.5F, 12.0F, 21.0F, 15.0F), PartPose.offsetAndRotation(-11.76F, -1.72F, 0.0F, -0.2094F, -0.2793F, 0.2094F));
        head.addOrReplaceChild("earPointL_r1", CubeListBuilder.create().texOffs(491, 262).addBox(-2.0F, -1.5F, -2.0F, 4.0F, 3.0F, 4.0F), PartPose.offsetAndRotation(-17.64F, -11.18F, 0.92F, 0.2094F, -0.4887F, 0.5236F));
        head.addOrReplaceChild("earFurL_r1", CubeListBuilder.create().texOffs(468, 262).addBox(-3.5F, -1.5F, -2.0F, 7.0F, 3.0F, 4.0F), PartPose.offsetAndRotation(-15.12F, -9.116F, -2.3F, 0.2094F, -0.4887F, 0.5236F));
        head.addOrReplaceChild("earOuterL_r1", CubeListBuilder.create().texOffs(238, 249).addBox(-4.0F, -3.0F, -2.5F, 8.0F, 6.0F, 5.0F), PartPose.offsetAndRotation(-14.28F, -8.6F, -0.92F, 0.2094F, -0.4887F, 0.5236F));
        head.addOrReplaceChild("scarfPearlR_r1", CubeListBuilder.create().texOffs(185, 273).addBox(-1.5F, -1.5F, -1.0F, 3.0F, 3.0F, 2.0F), PartPose.offsetAndRotation(15.12F, 6.88F, -11.5F, 0.0F, 0.1396F, -0.7854F));
        head.addOrReplaceChild("scarfPinR_r1", CubeListBuilder.create().texOffs(56, 273).addBox(-2.0F, -2.0F, -1.5F, 4.0F, 4.0F, 3.0F), PartPose.offsetAndRotation(15.12F, 6.88F, -10.12F, 0.0F, 0.1396F, -0.7854F));
        head.addOrReplaceChild("cheekGleamR_r1", CubeListBuilder.create().texOffs(144, 273).addBox(-2.0F, -1.0F, -2.0F, 4.0F, 2.0F, 4.0F), PartPose.offsetAndRotation(16.8F, 0.0F, -10.12F, 0.0F, 0.5411F, -0.3491F));
        head.addOrReplaceChild("oilLineR_r1", CubeListBuilder.create().texOffs(482, 249).addBox(-2.5F, -1.5F, -3.5F, 5.0F, 3.0F, 7.0F), PartPose.offsetAndRotation(18.48F, -0.86F, -7.36F, 0.2967F, 0.5061F, 0.2793F));
        head.addOrReplaceChild("hornSealR_r1", CubeListBuilder.create().texOffs(174, 273).addBox(-1.5F, -1.5F, -1.0F, 3.0F, 3.0F, 2.0F), PartPose.offsetAndRotation(12.852F, -17.63F, -8.556F, -0.1396F, 0.0349F, -0.7854F));
        head.addOrReplaceChild("hornSpurR_r1", CubeListBuilder.create().texOffs(39, 273).addBox(-2.0F, -1.5F, -2.0F, 4.0F, 3.0F, 4.0F), PartPose.offsetAndRotation(18.06F, -20.64F, -0.92F, 0.0F, 0.1222F, -0.5411F));
        head.addOrReplaceChild("hornPeakR_r1", CubeListBuilder.create().texOffs(133, 273).addBox(-1.0F, -1.5F, -1.5F, 2.0F, 3.0F, 3.0F), PartPose.offsetAndRotation(13.944F, -30.1F, 6.44F, -0.8727F, 0.0F, -0.5061F));
        head.addOrReplaceChild("hornTipR_r1", CubeListBuilder.create().texOffs(225, 262).addBox(-1.5F, -2.5F, -2.0F, 3.0F, 5.0F, 4.0F), PartPose.offsetAndRotation(15.12F, -27.52F, 3.68F, -0.6458F, 0.0F, -0.384F));
        head.addOrReplaceChild("hornBladeR_r1", CubeListBuilder.create().texOffs(346, 249).addBox(-2.0F, -3.0F, -2.5F, 4.0F, 6.0F, 5.0F), PartPose.offsetAndRotation(15.96F, -24.51F, 0.92F, -0.5411F, 0.0F, -0.1222F));
        head.addOrReplaceChild("hornRidgeR_r1", CubeListBuilder.create().texOffs(198, 262).addBox(-3.0F, -1.0F, -3.5F, 6.0F, 2.0F, 7.0F), PartPose.offsetAndRotation(15.708F, -21.5F, -1.38F, -0.576F, 0.0F, 0.3316F));
        head.addOrReplaceChild("hornMiddleR_r1", CubeListBuilder.create().texOffs(420, 233).addBox(-2.5F, -3.5F, -3.0F, 5.0F, 7.0F, 6.0F), PartPose.offsetAndRotation(15.12F, -20.64F, -1.84F, -0.576F, 0.0F, 0.3316F));
        head.addOrReplaceChild("hornBaseR_r1", CubeListBuilder.create().texOffs(404, 216).addBox(-3.5F, -4.0F, -3.5F, 7.0F, 8.0F, 7.0F), PartPose.offsetAndRotation(11.76F, -17.2F, -5.06F, -0.4189F, 0.0F, 0.6807F));
        head.addOrReplaceChild("hornRingR_r1", CubeListBuilder.create().texOffs(43, 249).addBox(-4.0F, -1.5F, -4.5F, 8.0F, 3.0F, 9.0F), PartPose.offsetAndRotation(9.24F, -14.62F, -6.44F, -0.3491F, 0.0F, 0.5236F));
        head.addOrReplaceChild("hornSocketR_r1", CubeListBuilder.create().texOffs(369, 216).addBox(-4.0F, -3.0F, -4.5F, 8.0F, 6.0F, 9.0F), PartPose.offsetAndRotation(8.4F, -12.9F, -6.44F, -0.2269F, 0.0F, 0.4887F));
        head.addOrReplaceChild("fangPointR_r1", CubeListBuilder.create().texOffs(133, 273).addBox(-1.0F, -1.5F, -1.5F, 2.0F, 3.0F, 3.0F), PartPose.offsetAndRotation(5.124F, 9.202F, -20.24F, -0.3142F, -0.0524F, 0.1571F));
        head.addOrReplaceChild("fangR_r1", CubeListBuilder.create().texOffs(183, 262).addBox(-1.5F, -2.5F, -2.0F, 3.0F, 5.0F, 4.0F), PartPose.offsetAndRotation(5.292F, 5.848F, -21.16F, -0.1396F, -0.0524F, 0.1571F));
        head.addOrReplaceChild("whiskerEndR_r1", CubeListBuilder.create().texOffs(161, 273).addBox(-1.5F, -1.0F, -1.5F, 3.0F, 2.0F, 3.0F), PartPose.offsetAndRotation(16.38F, -1.29F, -15.088F, 0.0F, 0.5934F, -0.9076F));
        head.addOrReplaceChild("whiskerR_r1", CubeListBuilder.create().texOffs(114, 273).addBox(-3.0F, -1.5F, -1.5F, 6.0F, 3.0F, 3.0F), PartPose.offsetAndRotation(14.28F, 0.86F, -17.48F, 0.0F, 0.6283F, -0.5585F));
        head.addOrReplaceChild("moustacheR_r1", CubeListBuilder.create().texOffs(1, 273).addBox(-4.0F, -1.5F, -2.0F, 8.0F, 3.0F, 4.0F), PartPose.offsetAndRotation(9.66F, 2.58F, -20.24F, 0.0F, 0.3316F, -0.1745F));
        head.addOrReplaceChild("muzzlePadR_r1", CubeListBuilder.create().texOffs(317, 249).addBox(-4.0F, -2.5F, -3.0F, 8.0F, 5.0F, 6.0F), PartPose.offsetAndRotation(4.788F, 1.892F, -20.608F, 0.0F, 0.1571F, -0.1047F));
        head.addOrReplaceChild("browTipR_r1", CubeListBuilder.create().texOffs(164, 262).addBox(-1.5F, -1.5F, -3.0F, 3.0F, 3.0F, 6.0F), PartPose.offsetAndRotation(14.784F, -13.76F, -13.8F, -0.1745F, 0.3491F, -0.5236F));
        head.addOrReplaceChild("browCurlR_r1", CubeListBuilder.create().texOffs(361, 262).addBox(-2.5F, -1.5F, -2.5F, 5.0F, 3.0F, 5.0F), PartPose.offsetAndRotation(13.44F, -12.04F, -16.192F, 0.0F, 0.5061F, -0.7679F));
        head.addOrReplaceChild("browBladeR_r1", CubeListBuilder.create().texOffs(326, 262).addBox(-6.0F, -1.5F, -2.5F, 12.0F, 3.0F, 5.0F), PartPose.offsetAndRotation(8.064F, -9.804F, -18.4F, 0.0F, 0.1222F, -0.4014F));
        head.addOrReplaceChild("browR_r1", CubeListBuilder.create().texOffs(127, 262).addBox(-6.5F, -2.0F, -2.5F, 13.0F, 4.0F, 5.0F), PartPose.offsetAndRotation(7.896F, -8.428F, -17.848F, 0.0F, 0.0873F, -0.4014F));
        head.addOrReplaceChild("eyeR_r1", CubeListBuilder.create().texOffs(290, 249).addBox(-5.0F, -4.0F, -1.5F, 10.0F, 8.0F, 3.0F), PartPose.offsetAndRotation(7.224F, -4.042F, -18.492F, 0.0F, 0.0873F, -0.2094F));
        head.addOrReplaceChild("eyeFrameR_r1", CubeListBuilder.create().texOffs(265, 249).addBox(-4.5F, -4.0F, -1.5F, 9.0F, 8.0F, 3.0F), PartPose.offsetAndRotation(7.224F, -3.87F, -17.342F, 0.0F, 0.0873F, -0.2094F));
        head.addOrReplaceChild("socketR_r1", CubeListBuilder.create().texOffs(391, 233).addBox(-5.0F, -4.5F, -2.0F, 10.0F, 9.0F, 4.0F), PartPose.offsetAndRotation(7.14F, -4.3F, -15.916F, 0.0F, 0.0698F, -0.1745F));
        head.addOrReplaceChild("cheekTuftLowR_r1", CubeListBuilder.create().texOffs(301, 262).addBox(-3.5F, -1.5F, -2.5F, 7.0F, 3.0F, 5.0F), PartPose.offsetAndRotation(12.18F, 5.16F, -11.04F, 0.0F, 0.4538F, 0.1571F));
        head.addOrReplaceChild("cheekTuftR_r1", CubeListBuilder.create().texOffs(436, 249).addBox(-4.0F, -2.0F, -3.0F, 8.0F, 4.0F, 6.0F), PartPose.offsetAndRotation(13.44F, 1.72F, -12.88F, 0.0F, 0.384F, -0.3665F));
        head.addOrReplaceChild("cheekR_r1", CubeListBuilder.create().texOffs(1, 195).addBox(-3.5F, -5.0F, -5.0F, 7.0F, 10.0F, 10.0F), PartPose.offsetAndRotation(10.92F, 1.72F, -10.12F, -0.1396F, 0.2967F, -0.2094F));
        head.addOrReplaceChild("ruffTipR_r1", CubeListBuilder.create().texOffs(22, 249).addBox(-2.0F, -3.0F, -3.0F, 4.0F, 6.0F, 6.0F), PartPose.offsetAndRotation(10.5F, 13.76F, -4.6F, 0.5934F, 0.0F, -0.3142F));
        head.addOrReplaceChild("ruffR_r1", CubeListBuilder.create().texOffs(233, 195).addBox(-3.5F, -4.5F, -4.5F, 7.0F, 9.0F, 9.0F), PartPose.offsetAndRotation(9.66F, 10.32F, -6.44F, 0.4363F, 0.0F, -0.3491F));
        head.addOrReplaceChild("maneEndR_r1", CubeListBuilder.create().texOffs(344, 216).addBox(-2.5F, -4.0F, -3.5F, 5.0F, 8.0F, 7.0F), PartPose.offsetAndRotation(17.64F, 11.18F, 1.84F, 0.6981F, 0.2618F, -0.3665F));
        head.addOrReplaceChild("maneLockR_r1", CubeListBuilder.create().texOffs(309, 171).addBox(-4.0F, -5.5F, -5.0F, 8.0F, 11.0F, 10.0F), PartPose.offsetAndRotation(15.96F, 7.74F, -1.84F, 0.5061F, 0.384F, -0.384F));
        head.addOrReplaceChild("maneLowR_r1", CubeListBuilder.create().texOffs(284, 143).addBox(-5.0F, -5.5F, -6.5F, 10.0F, 11.0F, 13.0F), PartPose.offsetAndRotation(12.6F, 6.02F, -1.84F, 0.3491F, 0.2618F, -0.2967F));
        head.addOrReplaceChild("flareTipR_r1", CubeListBuilder.create().texOffs(364, 233).addBox(-2.0F, -2.0F, -4.5F, 4.0F, 4.0F, 9.0F), PartPose.offsetAndRotation(21.84F, 0.86F, 6.44F, 0.2094F, 0.3491F, -0.3491F));
        head.addOrReplaceChild("flareR_r1", CubeListBuilder.create().texOffs(268, 171).addBox(-4.0F, -4.5F, -6.0F, 8.0F, 9.0F, 12.0F), PartPose.offsetAndRotation(19.32F, 1.72F, 1.84F, 0.1396F, 0.4712F, -0.3316F));
        head.addOrReplaceChild("maneMidR_r1", CubeListBuilder.create().texOffs(147, 143).addBox(-5.5F, -5.5F, -7.5F, 11.0F, 11.0F, 15.0F), PartPose.offsetAndRotation(15.96F, 0.86F, -0.92F, -0.0873F, 0.4538F, -0.2618F));
        head.addOrReplaceChild("maneTipR_r1", CubeListBuilder.create().texOffs(319, 216).addBox(-1.5F, -3.0F, -4.5F, 3.0F, 6.0F, 9.0F), PartPose.offsetAndRotation(20.16F, -8.6F, 11.04F, -1.0472F, 0.1396F, 0.2443F));
        head.addOrReplaceChild("maneOuterR_r1", CubeListBuilder.create().texOffs(48, 171).addBox(-2.0F, -4.5F, -6.5F, 4.0F, 9.0F, 13.0F), PartPose.offsetAndRotation(18.9F, -6.88F, 5.52F, -0.733F, 0.3142F, 0.3491F));
        head.addOrReplaceChild("maneUpperR_r1", CubeListBuilder.create().texOffs(378, 106).addBox(-4.0F, -6.5F, -7.5F, 8.0F, 13.0F, 15.0F), PartPose.offsetAndRotation(15.96F, -5.16F, 1.84F, -0.4014F, 0.3491F, 0.3665F));
        head.addOrReplaceChild("crestR_r1", CubeListBuilder.create().texOffs(118, 195).addBox(-3.0F, -4.5F, -5.0F, 6.0F, 9.0F, 10.0F), PartPose.offsetAndRotation(11.76F, -14.62F, 5.52F, -0.8552F, 0.1745F, 0.2793F));
        head.addOrReplaceChild("mantleR_r1", CubeListBuilder.create().texOffs(333, 106).addBox(-4.5F, -7.5F, -6.5F, 9.0F, 15.0F, 13.0F), PartPose.offsetAndRotation(10.08F, -9.46F, 1.84F, -0.576F, 0.2094F, 0.384F));
        head.addOrReplaceChild("maneBaseR_r1", CubeListBuilder.create().texOffs(1, 106).addBox(-6.0F, -10.5F, -7.5F, 12.0F, 21.0F, 15.0F), PartPose.offsetAndRotation(11.76F, -1.72F, 0.0F, -0.2094F, 0.2793F, -0.2094F));
        head.addOrReplaceChild("earPointR_r1", CubeListBuilder.create().texOffs(491, 262).addBox(-2.0F, -1.5F, -2.0F, 4.0F, 3.0F, 4.0F), PartPose.offsetAndRotation(17.64F, -11.18F, 0.92F, 0.2094F, 0.4887F, -0.5236F));
        head.addOrReplaceChild("earFurR_r1", CubeListBuilder.create().texOffs(468, 262).addBox(-3.5F, -1.5F, -2.0F, 7.0F, 3.0F, 4.0F), PartPose.offsetAndRotation(15.12F, -9.116F, -2.3F, 0.2094F, 0.4887F, -0.5236F));
        head.addOrReplaceChild("earOuterR_r1", CubeListBuilder.create().texOffs(238, 249).addBox(-4.0F, -3.0F, -2.5F, 8.0F, 6.0F, 5.0F), PartPose.offsetAndRotation(14.28F, -8.6F, -0.92F, 0.2094F, 0.4887F, -0.5236F));
        head.addOrReplaceChild("noseRidge_r1", CubeListBuilder.create().texOffs(434, 262).addBox(-2.5F, -1.5F, -2.0F, 5.0F, 3.0F, 4.0F), PartPose.offsetAndRotation(0.0F, 1.29F, -23.0F, -0.1571F, 0.0F, 0.0F));
        head.addOrReplaceChild("nose_r1", CubeListBuilder.create().texOffs(274, 262).addBox(-4.0F, -1.5F, -2.5F, 8.0F, 3.0F, 5.0F), PartPose.offsetAndRotation(0.0F, -0.344F, -22.54F, 0.2094F, 0.0F, 0.0F));
        head.addOrReplaceChild("forelock_r1", CubeListBuilder.create().texOffs(22, 249).addBox(-2.0F, -3.0F, -3.0F, 4.0F, 6.0F, 6.0F), PartPose.offsetAndRotation(0.0F, -15.48F, -11.96F, -0.3142F, 0.0F, 0.0F));
        head.addOrReplaceChild("crownTip_r1", CubeListBuilder.create().texOffs(204, 233).addBox(-2.5F, -2.0F, -5.0F, 5.0F, 4.0F, 10.0F), PartPose.offsetAndRotation(0.0F, -18.06F, -2.76F, 0.3316F, 0.0F, 0.0F));
        head.addOrReplaceChild("crownFlame_r1", CubeListBuilder.create().texOffs(225, 171).addBox(-4.0F, -4.0F, -6.5F, 8.0F, 8.0F, 13.0F), PartPose.offsetAndRotation(0.0F, -14.62F, -7.36F, -0.4712F, 0.0F, 0.0F));
        head.addOrReplaceChild("thirdEye_r1", CubeListBuilder.create().texOffs(101, 273).addBox(-2.0F, -2.0F, -1.0F, 4.0F, 4.0F, 2.0F)
                .texOffs(392, 249).addBox(-3.5F, -3.5F, 0.34F, 7.0F, 7.0F, 3.0F), PartPose.offsetAndRotation(0.0F, -9.46F, -19.32F, 0.0F, 0.0F, 0.7854F));
        head.addOrReplaceChild("browBridge_r1", CubeListBuilder.create().texOffs(114, 216).addBox(-3.5F, -5.0F, -3.0F, 7.0F, 10.0F, 6.0F), PartPose.offsetAndRotation(0.0F, -5.16F, -15.64F, 0.1396F, 0.0F, 0.0F));
        head.addOrReplaceChild("crown_r1", CubeListBuilder.create().texOffs(440, 171).addBox(-9.0F, -3.0F, -7.0F, 18.0F, 6.0F, 14.0F), PartPose.offsetAndRotation(0.0F, -11.18F, -6.44F, -0.1396F, 0.0F, 0.0F));
        PartDefinition jaw = head.addOrReplaceChild("jaw", CubeListBuilder.create(), PartPose.offset(0.0F, 7.74F, -10.12F));
        jaw.addOrReplaceChild("beardLockL_r1", CubeListBuilder.create().texOffs(465, 249).addBox(-1.5F, -2.5F, -2.5F, 3.0F, 5.0F, 5.0F), PartPose.offsetAndRotation(-4.956F, 3.44F, -5.52F, -0.4189F, -0.0698F, 0.2618F));
        jaw.addOrReplaceChild("tuskL_r1", CubeListBuilder.create().texOffs(26, 273).addBox(-1.5F, -2.0F, -1.5F, 3.0F, 4.0F, 3.0F), PartPose.offsetAndRotation(-7.308F, -0.43F, -7.912F, 0.1396F, 0.0F, -0.2094F));
        jaw.addOrReplaceChild("beardLockR_r1", CubeListBuilder.create().texOffs(465, 249).addBox(-1.5F, -2.5F, -2.5F, 3.0F, 5.0F, 5.0F), PartPose.offsetAndRotation(4.956F, 3.44F, -5.52F, -0.4189F, 0.0698F, -0.2618F));
        jaw.addOrReplaceChild("tuskR_r1", CubeListBuilder.create().texOffs(26, 273).addBox(-1.5F, -2.0F, -1.5F, 3.0F, 4.0F, 3.0F), PartPose.offsetAndRotation(7.308F, -0.43F, -7.912F, 0.1396F, 0.0F, 0.2094F));
        jaw.addOrReplaceChild("beardTip_r1", CubeListBuilder.create().texOffs(453, 262).addBox(-1.5F, -1.5F, -2.0F, 3.0F, 3.0F, 4.0F), PartPose.offsetAndRotation(0.0F, 8.17F, -6.44F, 0.1396F, 0.0F, 0.0F));
        jaw.addOrReplaceChild("beard_r1", CubeListBuilder.create().texOffs(413, 249).addBox(-3.0F, -2.5F, -2.5F, 6.0F, 5.0F, 5.0F), PartPose.offsetAndRotation(0.0F, 5.59F, -5.52F, -0.4014F, 0.0F, 0.0F));
        jaw.addOrReplaceChild("tongue_r1", CubeListBuilder.create().texOffs(96, 262).addBox(-4.0F, -1.0F, -3.5F, 8.0F, 2.0F, 7.0F), PartPose.offsetAndRotation(0.0F, 0.602F, -6.9F, 0.1571F, 0.0F, 0.0F));
        jaw.addOrReplaceChild("chinShadow_r1", CubeListBuilder.create().texOffs(235, 233).addBox(-6.0F, -1.5F, -5.5F, 12.0F, 3.0F, 11.0F), PartPose.offsetAndRotation(0.0F, 1.892F, -4.876F, 0.0873F, 0.0F, 0.0F));
        jaw.addOrReplaceChild("chin_r1", CubeListBuilder.create().texOffs(266, 216).addBox(-7.0F, -1.5F, -6.0F, 14.0F, 3.0F, 12.0F), PartPose.offsetAndRotation(0.0F, 3.096F, -4.6F, 0.0873F, 0.0F, 0.0F));
        PartDefinition tasselR = head.addOrReplaceChild("tasselR", CubeListBuilder.create(), PartPose.offset(15.12F, 6.88F, -10.12F));
        tasselR.addOrReplaceChild("threadR_r1", CubeListBuilder.create().texOffs(196, 273).addBox(-1.5F, -0.5F, -2.0F, 3.0F, 1.0F, 4.0F), PartPose.offsetAndRotation(0.84F, 11.696F, 0.184F, 0.1396F, 0.0F, -0.1047F));
        tasselR.addOrReplaceChild("tasselR_r1", CubeListBuilder.create().texOffs(1, 262).addBox(-1.5F, -3.0F, -2.0F, 3.0F, 6.0F, 4.0F), PartPose.offsetAndRotation(0.588F, 9.46F, -0.092F, 0.1396F, 0.0F, -0.1047F));
        tasselR.addOrReplaceChild("ballR_r1", CubeListBuilder.create().texOffs(71, 273).addBox(-1.5F, -1.5F, -2.0F, 3.0F, 3.0F, 4.0F), PartPose.offsetAndRotation(0.168F, 5.676F, -0.368F, 0.0698F, 0.0F, -0.0524F));
        tasselR.addOrReplaceChild("knotR_r1", CubeListBuilder.create().texOffs(382, 262).addBox(-1.5F, -2.5F, -1.5F, 3.0F, 5.0F, 3.0F), PartPose.offsetAndRotation(0.0F, 3.44F, -0.276F, 0.0698F, 0.0F, -0.0524F));
        PartDefinition tasselL = head.addOrReplaceChild("tasselL", CubeListBuilder.create(), PartPose.offset(-15.12F, 6.88F, -10.12F));
        tasselL.addOrReplaceChild("threadL_r1", CubeListBuilder.create().texOffs(196, 273).addBox(-1.5F, -0.5F, -2.0F, 3.0F, 1.0F, 4.0F), PartPose.offsetAndRotation(-0.84F, 11.696F, 0.184F, 0.1396F, 0.0F, 0.1047F));
        tasselL.addOrReplaceChild("tasselL_r1", CubeListBuilder.create().texOffs(1, 262).addBox(-1.5F, -3.0F, -2.0F, 3.0F, 6.0F, 4.0F), PartPose.offsetAndRotation(-0.588F, 9.46F, -0.092F, 0.1396F, 0.0F, 0.1047F));
        tasselL.addOrReplaceChild("ballL_r1", CubeListBuilder.create().texOffs(71, 273).addBox(-1.5F, -1.5F, -2.0F, 3.0F, 3.0F, 4.0F), PartPose.offsetAndRotation(-0.168F, 5.676F, -0.368F, 0.0698F, 0.0F, 0.0524F));
        tasselL.addOrReplaceChild("knotL_r1", CubeListBuilder.create().texOffs(382, 262).addBox(-1.5F, -2.5F, -1.5F, 3.0F, 5.0F, 3.0F), PartPose.offsetAndRotation(0.0F, 3.44F, -0.276F, 0.0698F, 0.0F, 0.0524F));
        PartDefinition bell = body.addOrReplaceChild("bell", CubeListBuilder.create().texOffs(1, 249).addBox(-2.5F, 1.0F, -4.3F, 5.0F, 7.0F, 5.0F)
                .texOffs(79, 216).addBox(-4.5F, 6.0F, -6.2F, 9.0F, 8.0F, 8.0F)
                .texOffs(150, 249).addBox(-5.0F, 12.35F, -6.7F, 10.0F, 2.0F, 9.0F)
                .texOffs(257, 262).addBox(-2.0F, 13.3F, -4.2F, 4.0F, 4.0F, 4.0F), PartPose.offset(0.0F, 7.0F, -29.0F));
        PartDefinition tail = body.addOrReplaceChild("tail", CubeListBuilder.create(), PartPose.offset(0.0F, -1.0F, 29.0F));
        tail.addOrReplaceChild("tailRing_r1", CubeListBuilder.create().texOffs(1, 233).addBox(-4.5F, -3.0F, -4.5F, 9.0F, 6.0F, 9.0F), PartPose.offsetAndRotation(0.0F, -7.0F, 24.0F, -0.4887F, 0.0F, 0.0F));
        tail.addOrReplaceChild("tailCoil_r1", CubeListBuilder.create().texOffs(157, 171).addBox(-3.5F, -7.0F, -4.0F, 7.0F, 14.0F, 8.0F), PartPose.offsetAndRotation(0.0F, -4.0F, 22.0F, -0.6632F, 0.0F, 0.0F));
        tail.addOrReplaceChild("tailArc_r1", CubeListBuilder.create().texOffs(112, 171).addBox(-4.0F, -4.0F, -7.0F, 8.0F, 8.0F, 14.0F), PartPose.offsetAndRotation(0.0F, 1.0F, 14.0F, 0.2443F, 0.0F, 0.0F));
        tail.addOrReplaceChild("tailBase_r1", CubeListBuilder.create().texOffs(1, 171).addBox(-5.0F, -5.0F, -6.5F, 10.0F, 10.0F, 13.0F), PartPose.offsetAndRotation(0.0F, 1.0F, 6.0F, -0.192F, 0.0F, 0.0F));
        PartDefinition tuft = tail.addOrReplaceChild("tuft", CubeListBuilder.create(), PartPose.offset(0.0F, -7.0F, 25.0F));
        tuft.addOrReplaceChild("flameL_r1", CubeListBuilder.create().texOffs(312, 233).addBox(-2.5F, -4.5F, -2.5F, 5.0F, 9.0F, 5.0F), PartPose.offsetAndRotation(-4.0F, -9.0F, -3.0F, 0.4189F, 0.0F, 0.1745F));
        tuft.addOrReplaceChild("emberTipL_r1", CubeListBuilder.create().texOffs(133, 249).addBox(-1.5F, -3.5F, -2.5F, 3.0F, 7.0F, 5.0F), PartPose.offsetAndRotation(-7.0F, -14.0F, 6.0F, -0.4363F, 0.0F, -0.1571F));
        tuft.addOrReplaceChild("emberL_r1", CubeListBuilder.create().texOffs(89, 195).addBox(-2.5F, -5.5F, -4.5F, 5.0F, 11.0F, 9.0F), PartPose.offsetAndRotation(-5.0F, -9.0F, 3.0F, -0.3316F, 0.0F, -0.3491F));
        tuft.addOrReplaceChild("flameR_r1", CubeListBuilder.create().texOffs(312, 233).addBox(-2.5F, -4.5F, -2.5F, 5.0F, 9.0F, 5.0F), PartPose.offsetAndRotation(4.0F, -9.0F, -3.0F, 0.4189F, 0.0F, -0.1745F));
        tuft.addOrReplaceChild("emberTipR_r1", CubeListBuilder.create().texOffs(133, 249).addBox(-1.5F, -3.5F, -2.5F, 3.0F, 7.0F, 5.0F), PartPose.offsetAndRotation(7.0F, -14.0F, 6.0F, -0.4363F, 0.0F, 0.1571F));
        tuft.addOrReplaceChild("emberR_r1", CubeListBuilder.create().texOffs(89, 195).addBox(-2.5F, -5.5F, -4.5F, 5.0F, 11.0F, 9.0F), PartPose.offsetAndRotation(5.0F, -9.0F, 3.0F, -0.3316F, 0.0F, 0.3491F));
        tuft.addOrReplaceChild("wisp_r1", CubeListBuilder.create().texOffs(81, 262).addBox(-1.5F, -3.0F, -2.0F, 3.0F, 6.0F, 4.0F), PartPose.offsetAndRotation(0.0F, -23.0F, -4.0F, -0.0349F, 0.0F, 0.0F));
        tuft.addOrReplaceChild("plumeTip_r1", CubeListBuilder.create().texOffs(38, 233).addBox(-3.0F, -4.5F, -3.0F, 6.0F, 9.0F, 6.0F), PartPose.offsetAndRotation(0.0F, -19.0F, -3.0F, 0.6109F, 0.0F, 0.0F));
        tuft.addOrReplaceChild("plume_r1", CubeListBuilder.create().texOffs(188, 171).addBox(-4.5F, -6.5F, -4.5F, 9.0F, 13.0F, 9.0F), PartPose.offsetAndRotation(0.0F, -13.0F, 1.0F, 0.4363F, 0.0F, 0.0F));
        tuft.addOrReplaceChild("brush_r1", CubeListBuilder.create().texOffs(200, 143).addBox(-6.0F, -7.0F, -6.0F, 12.0F, 14.0F, 12.0F), PartPose.offsetAndRotation(0.0F, -7.0F, 2.0F, -0.2269F, 0.0F, 0.0F));
        PartDefinition foreR = beast.addOrReplaceChild("foreR", CubeListBuilder.create(), PartPose.offset(12.0F, -41.0F, -21.0F));
        foreR.addOrReplaceChild("kneePearlR_r1", CubeListBuilder.create().texOffs(421, 262).addBox(-1.0F, -2.0F, -2.0F, 2.0F, 4.0F, 4.0F)
                .texOffs(293, 233).addBox(-2.3F, -3.5F, -3.5F, 2.0F, 7.0F, 7.0F), PartPose.offsetAndRotation(6.6F, 15.0F, 3.0F, -0.7854F, 0.0F, 0.0F));
        foreR.addOrReplaceChild("kneeR_r1", CubeListBuilder.create().texOffs(346, 171).addBox(-5.0F, -5.5F, -5.0F, 10.0F, 11.0F, 10.0F), PartPose.offsetAndRotation(0.0F, 15.5F, 3.0F, -0.2094F, 0.0F, 0.0F));
        foreR.addOrReplaceChild("legFurTipR_r1", CubeListBuilder.create().texOffs(95, 249).addBox(-1.5F, -3.0F, -3.0F, 3.0F, 6.0F, 6.0F), PartPose.offsetAndRotation(5.5F, 12.8F, 9.0F, 0.7854F, 0.0F, -0.1571F));
        foreR.addOrReplaceChild("legFurR_r1", CubeListBuilder.create().texOffs(341, 195).addBox(-2.5F, -5.0F, -4.0F, 5.0F, 10.0F, 8.0F), PartPose.offsetAndRotation(5.4F, 9.0F, 6.0F, 0.7156F, 0.0F, -0.1745F));
        foreR.addOrReplaceChild("thighLockR_r1", CubeListBuilder.create().texOffs(374, 143).addBox(-3.0F, -7.0F, -5.0F, 6.0F, 14.0F, 10.0F), PartPose.offsetAndRotation(4.4F, 8.0F, 4.0F, 0.4189F, 0.0F, -0.1571F));
        foreR.addOrReplaceChild("thighPlateR_r1", CubeListBuilder.create().texOffs(249, 143).addBox(-3.0F, -7.0F, -5.5F, 6.0F, 14.0F, 11.0F), PartPose.offsetAndRotation(3.5F, 7.0F, 2.0F, 0.2094F, 0.0F, -0.1047F));
        foreR.addOrReplaceChild("thighR_r1", CubeListBuilder.create().texOffs(200, 106).addBox(-5.5F, -10.0F, -6.0F, 11.0F, 20.0F, 12.0F), PartPose.offsetAndRotation(0.0F, 8.0F, 1.0F, 0.2094F, 0.0F, 0.0F));
        PartDefinition foreRShin = foreR.addOrReplaceChild("foreRShin", CubeListBuilder.create(), PartPose.offset(0.0F, 16.0F, 3.0F));
        foreRShin.addOrReplaceChild("spurR_r1", CubeListBuilder.create().texOffs(114, 249).addBox(-2.5F, -4.0F, -2.0F, 5.0F, 8.0F, 4.0F), PartPose.offsetAndRotation(0.0F, 8.4F, -0.2F, -0.5934F, 0.0F, 0.0F));
        foreRShin.addOrReplaceChild("braceR_r1", CubeListBuilder.create().texOffs(86, 273).addBox(-2.5F, -2.5F, -1.0F, 5.0F, 5.0F, 2.0F), PartPose.offsetAndRotation(0.0F, 11.1F, -9.5F, -0.1571F, 0.0F, -0.7854F));
        foreRShin.addOrReplaceChild("bracerR_r1", CubeListBuilder.create().texOffs(368, 195).addBox(-5.0F, -4.0F, -5.0F, 10.0F, 8.0F, 10.0F), PartPose.offsetAndRotation(0.0F, 11.2F, -4.4F, -0.1571F, 0.0F, 0.0F));
        foreRShin.addOrReplaceChild("heelR_r1", CubeListBuilder.create().texOffs(454, 143).addBox(-3.5F, -7.5F, -4.0F, 7.0F, 15.0F, 8.0F), PartPose.offsetAndRotation(0.0F, 13.0F, -5.0F, -0.1047F, 0.0F, 0.0F));
        foreRShin.addOrReplaceChild("shankR_r1", CubeListBuilder.create().texOffs(298, 106).addBox(-4.0F, -10.5F, -4.5F, 8.0F, 21.0F, 9.0F), PartPose.offsetAndRotation(0.0F, 7.3F, -2.5F, -0.3142F, 0.0F, 0.0F));
        PartDefinition foreRPaw = foreRShin.addOrReplaceChild("foreRPaw", CubeListBuilder.create().texOffs(433, 216).addBox(-6.5F, 1.0F, -10.0F, 13.0F, 6.0F, 9.0F)
                .texOffs(25, 262).addBox(-5.0F, 4.6F, -3.1F, 10.0F, 2.0F, 8.0F), PartPose.offset(0.0F, 18.0F, -5.0F));
        foreRPaw.addOrReplaceChild("talon2R_r1", CubeListBuilder.create().texOffs(240, 262).addBox(-1.5F, -2.0F, -2.5F, 3.0F, 4.0F, 5.0F), PartPose.offsetAndRotation(4.1F, 4.5F, -11.0F, 0.1571F, -0.1222F, 0.0F));
        foreRPaw.addOrReplaceChild("toe2R_r1", CubeListBuilder.create().texOffs(62, 262).addBox(-2.0F, -2.5F, -2.5F, 4.0F, 5.0F, 5.0F), PartPose.offsetAndRotation(4.0F, 3.2F, -8.3F, -0.0175F, -0.0873F, 0.0F));
        foreRPaw.addOrReplaceChild("talon1R_r1", CubeListBuilder.create().texOffs(240, 262).addBox(-1.5F, -2.0F, -2.5F, 3.0F, 4.0F, 5.0F), PartPose.offsetAndRotation(0.0F, 4.5F, -12.0F, 0.1571F, 0.0F, 0.0F));
        foreRPaw.addOrReplaceChild("toe1R_r1", CubeListBuilder.create().texOffs(62, 262).addBox(-2.0F, -2.5F, -2.5F, 4.0F, 5.0F, 5.0F), PartPose.offsetAndRotation(0.0F, 3.2F, -8.8F, -0.0175F, 0.0F, 0.0F));
        foreRPaw.addOrReplaceChild("talon0R_r1", CubeListBuilder.create().texOffs(240, 262).addBox(-1.5F, -2.0F, -2.5F, 3.0F, 4.0F, 5.0F), PartPose.offsetAndRotation(-4.1F, 4.5F, -11.0F, 0.1571F, 0.1222F, 0.0F));
        foreRPaw.addOrReplaceChild("toe0R_r1", CubeListBuilder.create().texOffs(62, 262).addBox(-2.0F, -2.5F, -2.5F, 4.0F, 5.0F, 5.0F), PartPose.offsetAndRotation(-4.0F, 3.2F, -8.3F, -0.0175F, 0.0873F, 0.0F));
        foreRPaw.addOrReplaceChild("pawR_r1", CubeListBuilder.create().texOffs(387, 171).addBox(-6.0F, -3.5F, -7.0F, 12.0F, 7.0F, 14.0F), PartPose.offsetAndRotation(0.0F, 1.75F, -2.0F, -0.0873F, 0.0F, 0.0F));
        PartDefinition hindR = beast.addOrReplaceChild("hindR", CubeListBuilder.create(), PartPose.offset(11.0F, -39.0F, 24.0F));
        hindR.addOrReplaceChild("kneePearlR_r2", CubeListBuilder.create().texOffs(421, 262).addBox(-1.0F, -2.0F, -2.0F, 2.0F, 4.0F, 4.0F)
                .texOffs(293, 233).addBox(-2.3F, -3.5F, -3.5F, 2.0F, 7.0F, 7.0F), PartPose.offsetAndRotation(6.6F, 13.0F, -4.0F, -0.7854F, 0.0F, 0.0F));
        hindR.addOrReplaceChild("kneeR_r2", CubeListBuilder.create().texOffs(346, 171).addBox(-5.0F, -5.5F, -5.0F, 10.0F, 11.0F, 10.0F), PartPose.offsetAndRotation(0.0F, 13.5F, -4.0F, 0.2793F, 0.0F, 0.0F));
        hindR.addOrReplaceChild("legFurTipR_r2", CubeListBuilder.create().texOffs(95, 249).addBox(-1.5F, -3.0F, -3.0F, 3.0F, 6.0F, 6.0F), PartPose.offsetAndRotation(5.5F, 10.8F, 9.0F, 0.7854F, 0.0F, -0.1571F));
        hindR.addOrReplaceChild("legFurR_r2", CubeListBuilder.create().texOffs(341, 195).addBox(-2.5F, -5.0F, -4.0F, 5.0F, 10.0F, 8.0F), PartPose.offsetAndRotation(5.4F, 7.0F, 6.0F, 0.4363F, 0.0F, -0.1745F));
        hindR.addOrReplaceChild("thighLockR_r2", CubeListBuilder.create().texOffs(374, 143).addBox(-3.0F, -7.0F, -5.0F, 6.0F, 14.0F, 10.0F), PartPose.offsetAndRotation(4.4F, 6.0F, 4.0F, -0.2793F, 0.0F, -0.1571F));
        hindR.addOrReplaceChild("thighPlateR_r2", CubeListBuilder.create().texOffs(425, 106).addBox(-3.0F, -7.0F, -7.0F, 6.0F, 14.0F, 14.0F), PartPose.offsetAndRotation(3.5F, 5.0F, -2.0F, -0.3665F, 0.0F, -0.1047F));
        hindR.addOrReplaceChild("thighR_r2", CubeListBuilder.create().texOffs(143, 106).addBox(-6.5F, -10.0F, -7.5F, 13.0F, 20.0F, 15.0F), PartPose.offsetAndRotation(0.0F, 6.0F, -2.0F, -0.3665F, 0.0F, 0.0F));
        PartDefinition hindRShin = hindR.addOrReplaceChild("hindRShin", CubeListBuilder.create(), PartPose.offset(0.0F, 14.0F, -4.0F));
        hindRShin.addOrReplaceChild("spurR_r2", CubeListBuilder.create().texOffs(114, 249).addBox(-2.5F, -4.0F, -2.0F, 5.0F, 8.0F, 4.0F), PartPose.offsetAndRotation(0.0F, 8.4F, 12.8F, -0.5934F, 0.0F, 0.0F));
        hindRShin.addOrReplaceChild("braceR_r2", CubeListBuilder.create().texOffs(86, 273).addBox(-2.5F, -2.5F, -1.0F, 5.0F, 5.0F, 2.0F), PartPose.offsetAndRotation(0.0F, 11.1F, 2.5F, 0.2269F, 0.0F, -0.7854F));
        hindRShin.addOrReplaceChild("bracerR_r2", CubeListBuilder.create().texOffs(368, 195).addBox(-5.0F, -4.0F, -5.0F, 10.0F, 8.0F, 10.0F), PartPose.offsetAndRotation(0.0F, 11.2F, 7.5F, 0.2269F, 0.0F, 0.0F));
        hindRShin.addOrReplaceChild("heelR_r2", CubeListBuilder.create().texOffs(454, 143).addBox(-3.5F, -7.5F, -4.0F, 7.0F, 15.0F, 8.0F), PartPose.offsetAndRotation(0.0F, 13.0F, 8.0F, 0.1571F, 0.0F, 0.0F));
        hindRShin.addOrReplaceChild("shankR_r2", CubeListBuilder.create().texOffs(298, 106).addBox(-4.0F, -10.5F, -4.5F, 8.0F, 21.0F, 9.0F), PartPose.offsetAndRotation(0.0F, 7.3F, 4.0F, 0.576F, 0.0F, 0.0F));
        PartDefinition hindRPaw = hindRShin.addOrReplaceChild("hindRPaw", CubeListBuilder.create().texOffs(433, 216).addBox(-6.5F, 1.0F, -10.0F, 13.0F, 6.0F, 9.0F)
                .texOffs(25, 262).addBox(-5.0F, 4.6F, -3.1F, 10.0F, 2.0F, 8.0F), PartPose.offset(0.0F, 18.0F, 8.0F));
        hindRPaw.addOrReplaceChild("talon2R_r2", CubeListBuilder.create().texOffs(240, 262).addBox(-1.5F, -2.0F, -2.5F, 3.0F, 4.0F, 5.0F), PartPose.offsetAndRotation(4.1F, 4.5F, -11.0F, 0.1571F, -0.1222F, 0.0F));
        hindRPaw.addOrReplaceChild("toe2R_r2", CubeListBuilder.create().texOffs(62, 262).addBox(-2.0F, -2.5F, -2.5F, 4.0F, 5.0F, 5.0F), PartPose.offsetAndRotation(4.0F, 3.2F, -8.3F, -0.0175F, -0.0873F, 0.0F));
        hindRPaw.addOrReplaceChild("talon1R_r2", CubeListBuilder.create().texOffs(240, 262).addBox(-1.5F, -2.0F, -2.5F, 3.0F, 4.0F, 5.0F), PartPose.offsetAndRotation(0.0F, 4.5F, -12.0F, 0.1571F, 0.0F, 0.0F));
        hindRPaw.addOrReplaceChild("toe1R_r2", CubeListBuilder.create().texOffs(62, 262).addBox(-2.0F, -2.5F, -2.5F, 4.0F, 5.0F, 5.0F), PartPose.offsetAndRotation(0.0F, 3.2F, -8.8F, -0.0175F, 0.0F, 0.0F));
        hindRPaw.addOrReplaceChild("talon0R_r2", CubeListBuilder.create().texOffs(240, 262).addBox(-1.5F, -2.0F, -2.5F, 3.0F, 4.0F, 5.0F), PartPose.offsetAndRotation(-4.1F, 4.5F, -11.0F, 0.1571F, 0.1222F, 0.0F));
        hindRPaw.addOrReplaceChild("toe0R_r2", CubeListBuilder.create().texOffs(62, 262).addBox(-2.0F, -2.5F, -2.5F, 4.0F, 5.0F, 5.0F), PartPose.offsetAndRotation(-4.0F, 3.2F, -8.3F, -0.0175F, 0.0873F, 0.0F));
        hindRPaw.addOrReplaceChild("pawR_r2", CubeListBuilder.create().texOffs(387, 171).addBox(-6.0F, -3.5F, -7.0F, 12.0F, 7.0F, 14.0F), PartPose.offsetAndRotation(0.0F, 1.75F, -2.0F, -0.0873F, 0.0F, 0.0F));
        PartDefinition foreL = beast.addOrReplaceChild("foreL", CubeListBuilder.create(), PartPose.offset(-12.0F, -41.0F, -21.0F));
        foreL.addOrReplaceChild("kneePearlL_r1", CubeListBuilder.create().texOffs(421, 262).addBox(-1.0F, -2.0F, -2.0F, 2.0F, 4.0F, 4.0F)
                .texOffs(293, 233).addBox(0.3F, -3.5F, -3.5F, 2.0F, 7.0F, 7.0F), PartPose.offsetAndRotation(-6.6F, 15.0F, 3.0F, -0.7854F, 0.0F, 0.0F));
        foreL.addOrReplaceChild("kneeL_r1", CubeListBuilder.create().texOffs(346, 171).addBox(-5.0F, -5.5F, -5.0F, 10.0F, 11.0F, 10.0F), PartPose.offsetAndRotation(0.0F, 15.5F, 3.0F, -0.2094F, 0.0F, 0.0F));
        foreL.addOrReplaceChild("legFurTipL_r1", CubeListBuilder.create().texOffs(95, 249).addBox(-1.5F, -3.0F, -3.0F, 3.0F, 6.0F, 6.0F), PartPose.offsetAndRotation(-5.5F, 12.8F, 9.0F, 0.7854F, 0.0F, 0.1571F));
        foreL.addOrReplaceChild("legFurL_r1", CubeListBuilder.create().texOffs(341, 195).addBox(-2.5F, -5.0F, -4.0F, 5.0F, 10.0F, 8.0F), PartPose.offsetAndRotation(-5.4F, 9.0F, 6.0F, 0.7156F, 0.0F, 0.1745F));
        foreL.addOrReplaceChild("thighLockL_r1", CubeListBuilder.create().texOffs(374, 143).addBox(-3.0F, -7.0F, -5.0F, 6.0F, 14.0F, 10.0F), PartPose.offsetAndRotation(-4.4F, 8.0F, 4.0F, 0.4189F, 0.0F, 0.1571F));
        foreL.addOrReplaceChild("thighPlateL_r1", CubeListBuilder.create().texOffs(249, 143).addBox(-3.0F, -7.0F, -5.5F, 6.0F, 14.0F, 11.0F), PartPose.offsetAndRotation(-3.5F, 7.0F, 2.0F, 0.2094F, 0.0F, 0.1047F));
        foreL.addOrReplaceChild("thighL_r1", CubeListBuilder.create().texOffs(200, 106).addBox(-5.5F, -10.0F, -6.0F, 11.0F, 20.0F, 12.0F), PartPose.offsetAndRotation(0.0F, 8.0F, 1.0F, 0.2094F, 0.0F, 0.0F));
        PartDefinition foreLShin = foreL.addOrReplaceChild("foreLShin", CubeListBuilder.create(), PartPose.offset(0.0F, 16.0F, 3.0F));
        foreLShin.addOrReplaceChild("spurL_r1", CubeListBuilder.create().texOffs(114, 249).addBox(-2.5F, -4.0F, -2.0F, 5.0F, 8.0F, 4.0F), PartPose.offsetAndRotation(0.0F, 8.4F, -0.2F, -0.5934F, 0.0F, 0.0F));
        foreLShin.addOrReplaceChild("braceL_r1", CubeListBuilder.create().texOffs(86, 273).addBox(-2.5F, -2.5F, -1.0F, 5.0F, 5.0F, 2.0F), PartPose.offsetAndRotation(0.0F, 11.1F, -9.5F, -0.1571F, 0.0F, 0.7854F));
        foreLShin.addOrReplaceChild("bracerL_r1", CubeListBuilder.create().texOffs(368, 195).addBox(-5.0F, -4.0F, -5.0F, 10.0F, 8.0F, 10.0F), PartPose.offsetAndRotation(0.0F, 11.2F, -4.4F, -0.1571F, 0.0F, 0.0F));
        foreLShin.addOrReplaceChild("heelL_r1", CubeListBuilder.create().texOffs(454, 143).addBox(-3.5F, -7.5F, -4.0F, 7.0F, 15.0F, 8.0F), PartPose.offsetAndRotation(0.0F, 13.0F, -5.0F, -0.1047F, 0.0F, 0.0F));
        foreLShin.addOrReplaceChild("shankL_r1", CubeListBuilder.create().texOffs(298, 106).addBox(-4.0F, -10.5F, -4.5F, 8.0F, 21.0F, 9.0F), PartPose.offsetAndRotation(0.0F, 7.3F, -2.5F, -0.3142F, 0.0F, 0.0F));
        PartDefinition foreLPaw = foreLShin.addOrReplaceChild("foreLPaw", CubeListBuilder.create().texOffs(433, 216).addBox(-6.5F, 1.0F, -10.0F, 13.0F, 6.0F, 9.0F)
                .texOffs(25, 262).addBox(-5.0F, 4.6F, -3.1F, 10.0F, 2.0F, 8.0F), PartPose.offset(0.0F, 18.0F, -5.0F));
        foreLPaw.addOrReplaceChild("talon2L_r1", CubeListBuilder.create().texOffs(240, 262).addBox(-1.5F, -2.0F, -2.5F, 3.0F, 4.0F, 5.0F), PartPose.offsetAndRotation(-4.1F, 4.5F, -11.0F, 0.1571F, 0.1222F, 0.0F));
        foreLPaw.addOrReplaceChild("toe2L_r1", CubeListBuilder.create().texOffs(62, 262).addBox(-2.0F, -2.5F, -2.5F, 4.0F, 5.0F, 5.0F), PartPose.offsetAndRotation(-4.0F, 3.2F, -8.3F, -0.0175F, 0.0873F, 0.0F));
        foreLPaw.addOrReplaceChild("talon1L_r1", CubeListBuilder.create().texOffs(240, 262).addBox(-1.5F, -2.0F, -2.5F, 3.0F, 4.0F, 5.0F), PartPose.offsetAndRotation(0.0F, 4.5F, -12.0F, 0.1571F, 0.0F, 0.0F));
        foreLPaw.addOrReplaceChild("toe1L_r1", CubeListBuilder.create().texOffs(62, 262).addBox(-2.0F, -2.5F, -2.5F, 4.0F, 5.0F, 5.0F), PartPose.offsetAndRotation(0.0F, 3.2F, -8.8F, -0.0175F, 0.0F, 0.0F));
        foreLPaw.addOrReplaceChild("talon0L_r1", CubeListBuilder.create().texOffs(240, 262).addBox(-1.5F, -2.0F, -2.5F, 3.0F, 4.0F, 5.0F), PartPose.offsetAndRotation(4.1F, 4.5F, -11.0F, 0.1571F, -0.1222F, 0.0F));
        foreLPaw.addOrReplaceChild("toe0L_r1", CubeListBuilder.create().texOffs(62, 262).addBox(-2.0F, -2.5F, -2.5F, 4.0F, 5.0F, 5.0F), PartPose.offsetAndRotation(4.0F, 3.2F, -8.3F, -0.0175F, -0.0873F, 0.0F));
        foreLPaw.addOrReplaceChild("pawL_r1", CubeListBuilder.create().texOffs(387, 171).addBox(-6.0F, -3.5F, -7.0F, 12.0F, 7.0F, 14.0F), PartPose.offsetAndRotation(0.0F, 1.75F, -2.0F, -0.0873F, 0.0F, 0.0F));
        PartDefinition hindL = beast.addOrReplaceChild("hindL", CubeListBuilder.create(), PartPose.offset(-11.0F, -39.0F, 24.0F));
        hindL.addOrReplaceChild("kneePearlL_r2", CubeListBuilder.create().texOffs(421, 262).addBox(-1.0F, -2.0F, -2.0F, 2.0F, 4.0F, 4.0F)
                .texOffs(293, 233).addBox(0.3F, -3.5F, -3.5F, 2.0F, 7.0F, 7.0F), PartPose.offsetAndRotation(-6.6F, 13.0F, -4.0F, -0.7854F, 0.0F, 0.0F));
        hindL.addOrReplaceChild("kneeL_r2", CubeListBuilder.create().texOffs(346, 171).addBox(-5.0F, -5.5F, -5.0F, 10.0F, 11.0F, 10.0F), PartPose.offsetAndRotation(0.0F, 13.5F, -4.0F, 0.2793F, 0.0F, 0.0F));
        hindL.addOrReplaceChild("legFurTipL_r2", CubeListBuilder.create().texOffs(95, 249).addBox(-1.5F, -3.0F, -3.0F, 3.0F, 6.0F, 6.0F), PartPose.offsetAndRotation(-5.5F, 10.8F, 9.0F, 0.7854F, 0.0F, 0.1571F));
        hindL.addOrReplaceChild("legFurL_r2", CubeListBuilder.create().texOffs(341, 195).addBox(-2.5F, -5.0F, -4.0F, 5.0F, 10.0F, 8.0F), PartPose.offsetAndRotation(-5.4F, 7.0F, 6.0F, 0.4363F, 0.0F, 0.1745F));
        hindL.addOrReplaceChild("thighLockL_r2", CubeListBuilder.create().texOffs(374, 143).addBox(-3.0F, -7.0F, -5.0F, 6.0F, 14.0F, 10.0F), PartPose.offsetAndRotation(-4.4F, 6.0F, 4.0F, -0.2793F, 0.0F, 0.1571F));
        hindL.addOrReplaceChild("thighPlateL_r2", CubeListBuilder.create().texOffs(425, 106).addBox(-3.0F, -7.0F, -7.0F, 6.0F, 14.0F, 14.0F), PartPose.offsetAndRotation(-3.5F, 5.0F, -2.0F, -0.3665F, 0.0F, 0.1047F));
        hindL.addOrReplaceChild("thighL_r2", CubeListBuilder.create().texOffs(143, 106).addBox(-6.5F, -10.0F, -7.5F, 13.0F, 20.0F, 15.0F), PartPose.offsetAndRotation(0.0F, 6.0F, -2.0F, -0.3665F, 0.0F, 0.0F));
        PartDefinition hindLShin = hindL.addOrReplaceChild("hindLShin", CubeListBuilder.create(), PartPose.offset(0.0F, 14.0F, -4.0F));
        hindLShin.addOrReplaceChild("spurL_r2", CubeListBuilder.create().texOffs(114, 249).addBox(-2.5F, -4.0F, -2.0F, 5.0F, 8.0F, 4.0F), PartPose.offsetAndRotation(0.0F, 8.4F, 12.8F, -0.5934F, 0.0F, 0.0F));
        hindLShin.addOrReplaceChild("braceL_r2", CubeListBuilder.create().texOffs(86, 273).addBox(-2.5F, -2.5F, -1.0F, 5.0F, 5.0F, 2.0F), PartPose.offsetAndRotation(0.0F, 11.1F, 2.5F, 0.2269F, 0.0F, 0.7854F));
        hindLShin.addOrReplaceChild("bracerL_r2", CubeListBuilder.create().texOffs(368, 195).addBox(-5.0F, -4.0F, -5.0F, 10.0F, 8.0F, 10.0F), PartPose.offsetAndRotation(0.0F, 11.2F, 7.5F, 0.2269F, 0.0F, 0.0F));
        hindLShin.addOrReplaceChild("heelL_r2", CubeListBuilder.create().texOffs(454, 143).addBox(-3.5F, -7.5F, -4.0F, 7.0F, 15.0F, 8.0F), PartPose.offsetAndRotation(0.0F, 13.0F, 8.0F, 0.1571F, 0.0F, 0.0F));
        hindLShin.addOrReplaceChild("shankL_r2", CubeListBuilder.create().texOffs(298, 106).addBox(-4.0F, -10.5F, -4.5F, 8.0F, 21.0F, 9.0F), PartPose.offsetAndRotation(0.0F, 7.3F, 4.0F, 0.576F, 0.0F, 0.0F));
        PartDefinition hindLPaw = hindLShin.addOrReplaceChild("hindLPaw", CubeListBuilder.create().texOffs(433, 216).addBox(-6.5F, 1.0F, -10.0F, 13.0F, 6.0F, 9.0F)
                .texOffs(25, 262).addBox(-5.0F, 4.6F, -3.1F, 10.0F, 2.0F, 8.0F), PartPose.offset(0.0F, 18.0F, 8.0F));
        hindLPaw.addOrReplaceChild("talon2L_r2", CubeListBuilder.create().texOffs(240, 262).addBox(-1.5F, -2.0F, -2.5F, 3.0F, 4.0F, 5.0F), PartPose.offsetAndRotation(-4.1F, 4.5F, -11.0F, 0.1571F, 0.1222F, 0.0F));
        hindLPaw.addOrReplaceChild("toe2L_r2", CubeListBuilder.create().texOffs(62, 262).addBox(-2.0F, -2.5F, -2.5F, 4.0F, 5.0F, 5.0F), PartPose.offsetAndRotation(-4.0F, 3.2F, -8.3F, -0.0175F, 0.0873F, 0.0F));
        hindLPaw.addOrReplaceChild("talon1L_r2", CubeListBuilder.create().texOffs(240, 262).addBox(-1.5F, -2.0F, -2.5F, 3.0F, 4.0F, 5.0F), PartPose.offsetAndRotation(0.0F, 4.5F, -12.0F, 0.1571F, 0.0F, 0.0F));
        hindLPaw.addOrReplaceChild("toe1L_r2", CubeListBuilder.create().texOffs(62, 262).addBox(-2.0F, -2.5F, -2.5F, 4.0F, 5.0F, 5.0F), PartPose.offsetAndRotation(0.0F, 3.2F, -8.8F, -0.0175F, 0.0F, 0.0F));
        hindLPaw.addOrReplaceChild("talon0L_r2", CubeListBuilder.create().texOffs(240, 262).addBox(-1.5F, -2.0F, -2.5F, 3.0F, 4.0F, 5.0F), PartPose.offsetAndRotation(4.1F, 4.5F, -11.0F, 0.1571F, -0.1222F, 0.0F));
        hindLPaw.addOrReplaceChild("toe0L_r2", CubeListBuilder.create().texOffs(62, 262).addBox(-2.0F, -2.5F, -2.5F, 4.0F, 5.0F, 5.0F), PartPose.offsetAndRotation(4.0F, 3.2F, -8.3F, -0.0175F, -0.0873F, 0.0F));
        hindLPaw.addOrReplaceChild("pawL_r2", CubeListBuilder.create().texOffs(387, 171).addBox(-6.0F, -3.5F, -7.0F, 12.0F, 7.0F, 14.0F), PartPose.offsetAndRotation(0.0F, 1.75F, -2.0F, -0.0873F, 0.0F, 0.0F));
        BackvoiceDetails.attach(head, body, tuft);
        return LayerDefinition.create(meshdefinition, 512, 512);
    }
}
