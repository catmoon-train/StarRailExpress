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

package io.wifi.starrailexpress.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import io.wifi.starrailexpress.api.RoleTeam;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.render.InvertedPlayerAnchor;
import io.wifi.starrailexpress.content.item.SleepingBagManager;
import net.exmo.sre.planecrash.client.PlaneCrashClientEffects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.OutlineBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;

import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.utils.RoleUtils;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin<T extends LivingEntity, M extends EntityModel<T>, X extends Entity>
        extends EntityRenderer<T> {
    protected LivingEntityRendererMixin(EntityRendererProvider.Context ctx) {
        super(ctx);
    }

    @WrapOperation(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/layers/RenderLayer;render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/Entity;FFFFFF)V"))
    private void tmm$renderFeatureLayer(RenderLayer<T, M> layer, PoseStack poses, MultiBufferSource buffers,
            int light, X renderedEntity, float limbAngle, float limbDistance, float tickDelta,
            float animationProgress, float headYaw, float headPitch, Operation<Void> original) {
        if (renderedEntity instanceof Player player) {
            // 隐身 HIM 连手持层也隐藏；必须先于手持层快速放行。
            if (player.isInvisible() && player.level() != null
                    && io.wifi.starrailexpress.cca.SREGameWorldComponent.KEY.get(player.level())
                            .isRole(player, org.agmas.noellesroles.role.ModRoles.HIM)) return;
            boolean hand = layer instanceof ItemInHandLayer<?, ?>;
            boolean cosmetics = "io.sre.skins.client.cosmetics.CosmeticLayer".equals(layer.getClass().getName());
            if (!hand && !cosmetics && !(layer instanceof io.wifi.starrailexpress.client.render.PsychoVisibleRenderLayer)
                    && SREClient.PLAYER_PSYCHO_CACHE.getOrDefault(player.getUUID(), false)) return;
            // 饰品、披风和装备仍正常绘制，但不写入描边。装扮层自行区分奶蛙本体和挂件。
            if (buffers instanceof OutlineBufferSource && !cosmetics && (!hand || (player != Minecraft.getInstance().player
                    && RoleTeam.NEUTRAL_INDEPENDENT_WIN.matches(SREClient.getCachedPlayerRole())))) {
                buffers = Minecraft.getInstance().renderBuffers().bufferSource();
            }
        }
        original.call(layer, poses, buffers, light, renderedEntity, limbAngle, limbDistance, tickDelta,
                animationProgress, headYaw, headPitch);
    }

    @Inject(method = "isEntityUpsideDown", at = @At("HEAD"), cancellable = true)
    private static void sre$isEntityUpsideDown(LivingEntity livingEntity, CallbackInfoReturnable<Boolean> cir) {
        if (livingEntity instanceof Player player && (org.agmas.noellesroles.content.effects.GravityFlipEffect.isFlipped(player)
                || sre$visualFlip(player))) cir.setReturnValue(true);
    }

    private static boolean sre$visualFlip(Player player) {
        return (SREClient.cached_player != null && SREClient.cached_player.hasEffect(ModEffects.UPSIDE_DOWN))
                || RoleUtils.isPlayerTheModifier(player, SEModifiers.DINNERBONE);
    }

    /** 纯视觉倒置才固定站立支点；反重力仍以碰撞箱顶部为锚。 */
    @WrapOperation(
            method = "setupRotations(Lnet/minecraft/world/entity/LivingEntity;Lcom/mojang/blaze3d/vertex/PoseStack;FFFF)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;getBbHeight()F"))
    private float sre$dinnerboneUpsideDownHeight(LivingEntity livingEntity, Operation<Float> original) {
        float currentHeight = original.call(livingEntity);
        if (!(livingEntity instanceof Player player) || player.getPose() == Pose.STANDING
                || org.agmas.noellesroles.content.effects.GravityFlipEffect.isFlipped(player) || !sre$visualFlip(player)) {
            return currentHeight;
        }
        return Math.max(currentHeight, livingEntity.getDimensions(Pose.STANDING).height());
    }

    @Shadow public abstract M getModel();

    @Inject(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/EntityModel;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V"))
    private void sre$anchorInvertedPlayer(LivingEntity entity, float yaw, float partialTick, PoseStack poses,
            MultiBufferSource buffers, int light, CallbackInfo ci) {
        if (!(entity instanceof Player player) || (player.getPose() != Pose.STANDING && player.getPose() != Pose.CROUCHING)
                || player.deathTime > 0 || player.isAutoSpinAttack() || !sre$visualFlip(player)
                || org.agmas.noellesroles.content.effects.GravityFlipEffect.isFlipped(player)
                || !(getModel() instanceof PlayerModel<?> model)) return;
        float lift = InvertedPlayerAnchor.lift(model.head, player.isCrouching(), player.getScale());
        if (lift > 0) poses.translate(0, lift, 0);
    }

    @Inject(method = "setupRotations(Lnet/minecraft/world/entity/LivingEntity;Lcom/mojang/blaze3d/vertex/PoseStack;FFFF)V",
            at = @At("TAIL"))
    private void sre$planeCrashLean(LivingEntity entity, PoseStack poseStack, float bob, float yBodyRot,
            float partialTick, float scale, CallbackInfo ci) {
        if (entity instanceof Player) {
            PlaneCrashClientEffects.applyPlayerLean(poseStack, entity, partialTick);
        }
    }

    /**
     * 睡袋躺卧期间，在真正取 yBodyRot / yHeadRot 渲染之前再锁一次朝向。
     *
     * <p>网络包（转头包、位置包）可能在两次 tick 之间改写这些字段，只在 updatePlayerPose 里锁
     * 仍然会看到身体跟着视角转；渲染前统一纠正，相机视角不受影响。</p>
     */
    @Inject(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("HEAD"))
    private void sre$lockSleepingBagYaw(LivingEntity livingEntity, float yaw, float partialTick, PoseStack poseStack,
            MultiBufferSource buffer, int packedLight, CallbackInfo ci) {
        if (livingEntity instanceof Player player && SleepingBagManager.isLying(player)) {
            Float lockedYaw = SleepingBagManager.getClientLyingYaw(player);
            if (lockedYaw != null) {
                player.setYBodyRot(lockedYaw);
                player.yBodyRotO = lockedYaw;
                player.setYHeadRot(lockedYaw);
                player.yHeadRotO = lockedYaw;
            }
        }
    }

}
