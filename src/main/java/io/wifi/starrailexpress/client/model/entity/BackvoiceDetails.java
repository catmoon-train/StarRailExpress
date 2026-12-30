package io.wifi.starrailexpress.client.model.entity;

import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.PartDefinition;

/** 仅 backvoice 使用的耳饰、领毛、尾鳍。基准姿态与动作由经典年兽驱动。 */
final class BackvoiceDetails {
    private BackvoiceDetails() {}

    static void attach(PartDefinition head, PartDefinition body, PartDefinition tuft) {
        var crown = head.addOrReplaceChild("backvoice_crown", CubeListBuilder.create(), PartPose.ZERO);
        crown.addOrReplaceChild("earPanelR", CubeListBuilder.create().texOffs(1, 314).addBox(-5F, -6F, -2F, 10F, 12F, 4F),
                PartPose.offsetAndRotation(19.1F, -13F, -3.3F, -0.2094F, 0.2443F, 0.3491F));
        crown.addOrReplaceChild("earRimR", CubeListBuilder.create().texOffs(30, 314).addBox(-3F, -4.5F, -1.5F, 6F, 9F, 3F),
                PartPose.offsetAndRotation(21.5F, -17.1F, -2.1F, -0.2793F, 0.2269F, 0.3142F));
        crown.addOrReplaceChild("earPointR", CubeListBuilder.create().texOffs(49, 314).addBox(-1.5F, -2.5F, -1.5F, 3F, 5F, 3F),
                PartPose.offsetAndRotation(22.6F, -21.5F, -0.9F, -0.3665F, 0.2094F, 0.1571F));
        crown.addOrReplaceChild("earSilkR", CubeListBuilder.create().texOffs(62, 314).addBox(-1F, -4.5F, -1F, 2F, 9F, 2F),
                PartPose.offsetAndRotation(23F, -16.8F, -3.3F, -0.2269F, 0.2967F, 0.2269F));
        crown.addOrReplaceChild("earPanelL", CubeListBuilder.create().texOffs(71, 314).addBox(-5F, -6F, -2F, 10F, 12F, 4F),
                PartPose.offsetAndRotation(-19.1F, -13F, -3.3F, -0.2094F, -0.2443F, -0.3491F));
        crown.addOrReplaceChild("earRimL", CubeListBuilder.create().texOffs(100, 314).addBox(-3F, -4.5F, -1.5F, 6F, 9F, 3F),
                PartPose.offsetAndRotation(-21.5F, -17.1F, -2.1F, -0.2793F, -0.2269F, -0.3142F));
        crown.addOrReplaceChild("earPointL", CubeListBuilder.create().texOffs(119, 314).addBox(-1.5F, -2.5F, -1.5F, 3F, 5F, 3F),
                PartPose.offsetAndRotation(-22.6F, -21.5F, -0.9F, -0.3665F, -0.2094F, -0.1571F));
        crown.addOrReplaceChild("earSilkL", CubeListBuilder.create().texOffs(132, 314).addBox(-1F, -4.5F, -1F, 2F, 9F, 2F),
                PartPose.offsetAndRotation(-23F, -16.8F, -3.3F, -0.2269F, -0.2967F, -0.2269F));
        crown.addOrReplaceChild("drop", CubeListBuilder.create().texOffs(141, 314).addBox(-2F, -2.5F, -1.5F, 4F, 5F, 3F),
                PartPose.offsetAndRotation(3.4F, -14.4F, -16.25F, -0.2094F, 0F, -0.2443F));
        crown.addOrReplaceChild("dropTip", CubeListBuilder.create().texOffs(156, 314).addBox(-1F, -2F, -1F, 2F, 4F, 2F),
                PartPose.offsetAndRotation(2.65F, -17.1F, -15.3F, -0.3491F, 0F, -0.4189F));
        var ruff = body.addOrReplaceChild("backvoice_ruff", CubeListBuilder.create(), PartPose.ZERO);
        ruff.addOrReplaceChild("collarR", CubeListBuilder.create().texOffs(165, 314).addBox(-3.5F, -5F, -3F, 7F, 10F, 6F),
                PartPose.offsetAndRotation(8.9F, 7.4F, -28F, 0.4538F, 0F, -0.4887F));
        ruff.addOrReplaceChild("collarTipR", CubeListBuilder.create().texOffs(192, 314).addBox(-2F, -3F, -2.5F, 4F, 6F, 5F),
                PartPose.offsetAndRotation(10.7F, 11.5F, -26.4F, 0.4363F, 0F, -0.3316F));
        ruff.addOrReplaceChild("chestR", CubeListBuilder.create().texOffs(211, 314).addBox(-2.5F, -3.5F, -1.5F, 5F, 7F, 3F),
                PartPose.offsetAndRotation(4.3F, 9.4F, -30.4F, -0.1396F, 0F, 0.4538F));
        ruff.addOrReplaceChild("collarL", CubeListBuilder.create().texOffs(228, 314).addBox(-3.5F, -5F, -3F, 7F, 10F, 6F),
                PartPose.offsetAndRotation(-8.9F, 7.4F, -28F, 0.4538F, 0F, 0.4887F));
        ruff.addOrReplaceChild("collarTipL", CubeListBuilder.create().texOffs(255, 314).addBox(-2F, -3F, -2.5F, 4F, 6F, 5F),
                PartPose.offsetAndRotation(-10.7F, 11.5F, -26.4F, 0.4363F, 0F, 0.3316F));
        ruff.addOrReplaceChild("chestL", CubeListBuilder.create().texOffs(274, 314).addBox(-2.5F, -3.5F, -1.5F, 5F, 7F, 3F),
                PartPose.offsetAndRotation(-4.3F, 9.4F, -30.4F, -0.1396F, 0F, -0.4538F));
        var aurora = tuft.addOrReplaceChild("backvoice_aurora", CubeListBuilder.create(), PartPose.ZERO);
        aurora.addOrReplaceChild("sideFinR", CubeListBuilder.create().texOffs(291, 314).addBox(-2.5F, -5F, -3.5F, 5F, 10F, 7F),
                PartPose.offsetAndRotation(6.6F, -16.5F, 1F, 0.2269F, 0F, 0.4538F));
        aurora.addOrReplaceChild("prongR", CubeListBuilder.create().texOffs(316, 314).addBox(-2F, -3.5F, -2.5F, 4F, 7F, 5F),
                PartPose.offsetAndRotation(8.75F, -21.1F, 0F, 0.192F, 0F, 0.2967F));
        aurora.addOrReplaceChild("finTipR", CubeListBuilder.create().texOffs(335, 314).addBox(-1F, -2F, -1.5F, 2F, 4F, 3F),
                PartPose.offsetAndRotation(9.65F, -24.9F, -0.65F, 0.1571F, 0F, 0.1571F));
        aurora.addOrReplaceChild("sideFinL", CubeListBuilder.create().texOffs(346, 314).addBox(-2.5F, -5F, -3.5F, 5F, 10F, 7F),
                PartPose.offsetAndRotation(-6.6F, -16.5F, 1F, 0.2269F, 0F, -0.4538F));
        aurora.addOrReplaceChild("prongL", CubeListBuilder.create().texOffs(371, 314).addBox(-2F, -3.5F, -2.5F, 4F, 7F, 5F),
                PartPose.offsetAndRotation(-8.75F, -21.1F, 0F, 0.192F, 0F, -0.2967F));
        aurora.addOrReplaceChild("finTipL", CubeListBuilder.create().texOffs(390, 314).addBox(-1F, -2F, -1.5F, 2F, 4F, 3F),
                PartPose.offsetAndRotation(-9.65F, -24.9F, -0.65F, 0.1571F, 0F, -0.1571F));
    }
}
