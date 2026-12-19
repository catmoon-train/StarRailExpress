package net.exmo.sre.npc.client;
import io.wifi.utils.SreI18n;

import com.mojang.blaze3d.vertex.PoseStack;
import io.wifi.starrailexpress.SRE;
import net.exmo.sre.npc.entity.SreNpcEntity;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 统一 {@link SreNpcEntity} 渲染器：支持宽/细臂玩家模型、任意生物/实体模型、穿戴装备以及名称/副标题/气泡/目击感叹号渲染。
 */
@Environment(EnvType.CLIENT)
public class SreNpcRenderer extends EntityRenderer<SreNpcEntity> {

    private final PlayerSubRenderer wideRenderer;
    private final PlayerSubRenderer slimRenderer;
    private final Map<String, Entity> dummyModelCache = new HashMap<>();
    private @Nullable Level lastDummyLevel;

    public SreNpcRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.shadowRadius = 0.5F;
        this.wideRenderer = new PlayerSubRenderer(ctx, false);
        this.slimRenderer = new PlayerSubRenderer(ctx, true);
    }

    @Override
    public ResourceLocation getTextureLocation(SreNpcEntity entity) {
        return NpcClientSkinResolver.resolve(entity).texture();
    }

    @Override
    public void render(SreNpcEntity entity, float yaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        if (entity.isHiddenByRespawn() || entity.isInvisible()) {
            return;
        }

        boolean renderedCustomMob = false;
        String modelType = entity.getModelType();
        if (modelType != null && !modelType.isEmpty()
                && !"minecraft:player".equalsIgnoreCase(modelType)
                && !"player".equalsIgnoreCase(modelType)) {
            renderedCustomMob = renderMobModel(entity, modelType, yaw, partialTick, poseStack, buffer, packedLight);
        }

        if (!renderedCustomMob) {
            NpcClientSkinResolver.SkinResult skin = NpcClientSkinResolver.resolve(entity);
            PlayerSubRenderer delegate = skin.slim() ? slimRenderer : wideRenderer;
            delegate.render(entity, yaw, partialTick, poseStack, buffer, packedLight);
        }

        renderFloatingLabels(entity, poseStack, buffer, packedLight);
    }

    private boolean renderMobModel(SreNpcEntity entity, String modelType, float yaw, float partialTick,
                                   PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        Level level = entity.level();
        if (lastDummyLevel != level) {
            dummyModelCache.clear();
            lastDummyLevel = level;
        }

        Entity dummy = dummyModelCache.get(modelType);
        if (dummy == null) {
            ResourceLocation rl = ResourceLocation.tryParse(modelType);
            if (rl == null || !BuiltInRegistries.ENTITY_TYPE.containsKey(rl)) {
                return false;
            }
            EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.get(rl);
            try {
                dummy = type.create(level);
            } catch (Throwable t) {
                SRE.LOGGER.debug("[SRE-NPC] Failed to build model dummy '{}': {}", modelType, t.getMessage());
                return false;
            }
            if (dummy == null || dummy instanceof SreNpcEntity) {
                return false;
            }
            dummy.setCustomNameVisible(false);
            dummyModelCache.put(modelType, dummy);
        }

        syncDummyState(entity, dummy);
        EntityRenderer<? super Entity> renderer = this.entityRenderDispatcher.getRenderer(dummy);
        if (renderer == null) {
            return false;
        }

        float scale = entity.getNpcScale();
        poseStack.pushPose();
        if (Math.abs(scale - 1.0F) > 0.001F) {
            poseStack.scale(scale, scale, scale);
        }
        try {
            renderer.render(dummy, yaw, partialTick, poseStack, buffer, packedLight);
        } finally {
            poseStack.popPose();
        }
        return true;
    }

    private static void syncDummyState(SreNpcEntity src, Entity dst) {
        dst.setPos(src.getX(), src.getY(), src.getZ());
        dst.xo = src.xo;
        dst.yo = src.yo;
        dst.zo = src.zo;
        dst.setYRot(src.getYRot());
        dst.yRotO = src.yRotO;
        dst.setXRot(src.getXRot());
        dst.xRotO = src.xRotO;
        dst.setPose(src.getPose());
        dst.setShiftKeyDown(src.isCrouching());
        if (dst instanceof LivingEntity living) {
            living.hurtTime = src.hurtTime;
            living.yBodyRot = src.yBodyRot;
            living.yBodyRotO = src.yBodyRotO;
            living.yHeadRot = src.yHeadRot;
            living.yHeadRotO = src.yHeadRotO;
            if (living.tickCount != src.tickCount) {
                living.walkAnimation.update(src.walkAnimation.speed(), 1.0F);
                living.tickCount = src.tickCount;
            }
            for (EquipmentSlot slot : EquipmentSlot.values()) {
                living.setItemSlot(slot, src.getItemBySlot(slot));
            }
        } else {
            dst.tickCount = src.tickCount;
        }
    }

    private void renderFloatingLabels(SreNpcEntity entity, PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        if (this.entityRenderDispatcher.distanceToSqr(entity) > 64.0 * 64.0) {
            return;
        }

        record LabelLine(Component text, int color) {
        }
        List<LabelLine> lines = new ArrayList<>();

        if (entity.hasWitnessAlert()) {
            lines.add(new LabelLine(Component.literal(SreI18n.tr("sre.auto.04efbc1de291")), 0xFFFF5555));
        }
        Component bubble = entity.getChatterBubble();
        if (bubble != null && !bubble.getString().isBlank()) {
            lines.add(new LabelLine(Component.literal("「").append(bubble).append("」"), 0xFFF4E6C1));
        }
        if (entity.shouldShowNpcName()) {
            String name = entity.getNpcName();
            if (name != null && !name.isBlank()) {
                lines.add(new LabelLine(Component.literal(name), 0xFF000000 | entity.getNameColorRgb()));
            }
            String sub = entity.getSubtitle();
            if (sub != null && !sub.isBlank()) {
                lines.add(new LabelLine(Component.literal(sub), 0xFFB0B0B0));
            }
        }

        if (lines.isEmpty()) return;

        float scale = entity.getNpcScale();
        poseStack.pushPose();
        poseStack.translate(0.0D, entity.getBbHeight() * scale + 0.45D, 0.0D);
        poseStack.mulPose(this.entityRenderDispatcher.cameraOrientation());
        poseStack.scale(-0.025F, -0.025F, 0.025F);

        Font font = this.getFont();
        int y = -lines.size() * 11;
        for (LabelLine line : lines) {
            float x = -font.width(line.text()) / 2.0F;
            font.drawInBatch(line.text(), x, y, line.color(), false,
                    poseStack.last().pose(), buffer, Font.DisplayMode.NORMAL, 0x55000000, packedLight);
            y += 11;
        }
        poseStack.popPose();
    }

    private static final class PlayerSubRenderer extends LivingEntityRenderer<SreNpcEntity, PlayerModel<SreNpcEntity>> {

        PlayerSubRenderer(EntityRendererProvider.Context ctx, boolean slim) {
            super(ctx, new PlayerModel<>(ctx.bakeLayer(slim ? ModelLayers.PLAYER_SLIM : ModelLayers.PLAYER), slim), 0.5F);
            this.addLayer(new HumanoidArmorLayer<>(
                    this,
                    new HumanoidModel<>(ctx.bakeLayer(slim ? ModelLayers.PLAYER_SLIM_INNER_ARMOR : ModelLayers.PLAYER_INNER_ARMOR)),
                    new HumanoidModel<>(ctx.bakeLayer(slim ? ModelLayers.PLAYER_SLIM_OUTER_ARMOR : ModelLayers.PLAYER_OUTER_ARMOR)),
                    ctx.getModelManager()));
            this.addLayer(new ItemInHandLayer<>(this, ctx.getItemInHandRenderer()));
        }

        @Override
        public void render(SreNpcEntity entity, float yaw, float partialTick, PoseStack poseStack,
                           MultiBufferSource buffer, int packedLight) {
            this.model.crouching = "CROUCHING".equals(entity.getNpcPoseString()) || entity.isCrouching();
            this.model.riding = "SITTING".equals(entity.getNpcPoseString());
            super.render(entity, yaw, partialTick, poseStack, buffer, packedLight);
        }

        @Override
        public ResourceLocation getTextureLocation(SreNpcEntity entity) {
            return NpcClientSkinResolver.resolve(entity).texture();
        }

        @Override
        protected boolean shouldShowName(SreNpcEntity entity) {
            return false;
        }

        @Override
        protected void scale(SreNpcEntity entity, PoseStack poseStack, float partialTick) {
            float s = entity.getNpcScale();
            poseStack.scale(s, s, s);
        }
    }
}
