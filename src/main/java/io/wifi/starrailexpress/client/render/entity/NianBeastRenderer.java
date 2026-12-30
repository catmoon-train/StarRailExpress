package io.wifi.starrailexpress.client.render.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.disguise.ClientEntityDisguiseCache;
import io.wifi.starrailexpress.client.model.entity.NianBeastModel;
import io.wifi.starrailexpress.content.entity.NianBeastEntity;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.modes.funny.nianshou.SRENianShouGameMode;
import io.wifi.starrailexpress.game.roles.SpecialGameModeRoles;
import io.wifi.starrailexpress.index.TMMEntities;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

public final class NianBeastRenderer extends MobRenderer<NianBeastEntity, NianBeastModel> {
    private static final ResourceLocation CLASSIC = texture("nian_beast");
    private static final ResourceLocation BACKVOICE = texture("backvoice");
    private static final RenderType CLASSIC_EYES = RenderType.eyes(texture("nian_beast_eyes"));
    private static final RenderType BACKVOICE_EYES = RenderType.eyes(texture("backvoice_eyes"));

    private static ResourceLocation texture(String name) {
        return ResourceLocation.fromNamespaceAndPath("starrailexpress", "textures/entity/" + name + ".png");
    }

    public NianBeastRenderer(EntityRendererProvider.Context context) {
        super(context, new NianBeastModel(context.bakeLayer(NianBeastModel.LAYER_LOCATION)), 0.65f);
        // 两套外观共用年兽骨架和动作；发光层与主贴图均按本帧的实体选择。
        addLayer(new RenderLayer<>(this) {
            @Override
            public void render(PoseStack stack, MultiBufferSource buffers, int light, NianBeastEntity entity,
                               float swing, float amount, float partial, float age, float yaw, float pitch) {
                var eyes = entity.isBackvoice() ? BACKVOICE_EYES : CLASSIC_EYES;
                getParentModel().renderToBuffer(stack, buffers.getBuffer(eyes), LightTexture.FULL_BRIGHT,
                        OverlayTexture.NO_OVERLAY);
            }
        });
    }

    /** 是否接管本帧的双手。身份先于外观同步时也保持空视野，不让技能道具闪出来。 */
    public static boolean renderFirstPerson(LocalPlayer player, float partial, PoseStack stack,
                                            MultiBufferSource buffers, int light) {
        var game = SREClient.gameComponent;
        if (game == null || !(game.getGameMode() instanceof SRENianShouGameMode)
                || game.getGameStatus() != SREGameWorldComponent.GameStatus.ACTIVE
                || game.getRole(player) != SpecialGameModeRoles.NIAN_BEAST) return false;
        var client = Minecraft.getInstance();
        if (player != client.player || client.getCameraEntity() != player || !client.options.getCameraType().isFirstPerson()
                || !player.isAlive() || player.isSpectator() || player.isCreative()
                || !GameUtils.isPlayerAliveAndSurvival(player)) return false;

        var disguise = ClientEntityDisguiseCache.get(player.getUUID());
        var clock = SREClient.timeComponent;
        if (disguise.type() == TMMEntities.NIAN_BEAST && clock != null) {
            renderClaw(disguise.nbt(), clock.getTicksFromGameStart(), clock.isTimeFrozen() ? 0 : partial,
                    stack, buffers, light);
        }
        return true;
    }

    // 独立烘焙一次，只保留两只前爪和护腕，不改第三人称共用的关节姿势。
    private static final class Claws {
        static final ModelPart RIGHT, LEFT;

        static {
            var beast = Minecraft.getInstance().getEntityModels().bakeLayer(NianBeastModel.LAYER_LOCATION).getChild("beast");
            // 模型导出时 X 轴翻转，claw 的主挥骨骼为 foreL。
            RIGHT = wrist(beast, "foreL");
            LEFT = wrist(beast, "foreR");
        }

        private static ModelPart wrist(ModelPart beast, String name) {
            var shin = beast.getChild(name).getChild(name + "Shin");
            var paw = shin.getChild(name + "Paw");
            shin.setPos(-paw.x, -paw.y, -paw.z);
            paw.xRot = Mth.HALF_PI;
            return shin;
        }
    }

    private static void renderClaw(CompoundTag tag, long now, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        if (tag == null || !tag.contains("NianStart")) return;
        String action = tag.getString("NianAction");
        boolean right = "claw".equals(action);
        if (!right && !"claw_left".equals(action)) return;
        float age = now - tag.getLong("NianStart") + partial;
        if (age <= 0 || age >= 10) return;

        // 第 5 刻随爪痕向内下切，随后从画面底部收回。不跟随玩家惯用手或原版挥拳进度。
        float lift = ease(age / 3);
        float cut = ease((age - 3.75f) / 2.5f);
        float drop = ease((age - 5.6f) / 3.4f);
        int side = right ? 1 : -1;
        var window = Minecraft.getInstance().getWindow();
        float aspect = Mth.clamp((float) window.getWidth() / window.getHeight(), 1.25f, 2.4f);
        // 矮窗口的技能签靠近画面中线，让出爪高点也随之上移。
        float peak = -.065f + Mth.clamp((340 - window.getGuiScaledHeight()) * .002f, 0, .20f);
        float height = Mth.lerp(lift, -1, peak) - .13f * cut;
        var texture = NianBeastEntity.Skin.read(tag) == NianBeastEntity.Skin.BACKVOICE ? BACKVOICE : CLASSIC;
        stack.pushPose();
        try {
            stack.translate(side * aspect * (.36f - .08f * cut + .08f * drop),
                    Mth.lerp(drop, height, -1), -.65f - .10f * cut + .12f * drop);
            stack.mulPose(Axis.YP.rotationDegrees(side * (40 + 20 * cut)));
            stack.mulPose(Axis.XP.rotationDegrees(38 - 34 * cut));
            stack.mulPose(Axis.ZP.rotationDegrees(side * (57 - 14 * cut)));
            stack.mulPose(Axis.XP.rotation(Mth.HALF_PI));
            stack.scale(-.27f, -.27f, .27f);
            var arm = right ? Claws.RIGHT : Claws.LEFT;
            arm.render(stack, buffers.getBuffer(RenderType.entityCutoutNoCull(texture)), light, OverlayTexture.NO_OVERLAY);
        } finally {
            stack.popPose();
        }
    }

    private static float ease(float t) {
        t = Mth.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    @Override
    protected void renderNameTag(NianBeastEntity entity, Component name, PoseStack stack,
            MultiBufferSource buffers, int light, float partialTick) {
        // 变身不显示临时实体的名称。
    }

    @Override
    public ResourceLocation getTextureLocation(NianBeastEntity entity) {
        return entity.isBackvoice() ? BACKVOICE : CLASSIC;
    }
}
