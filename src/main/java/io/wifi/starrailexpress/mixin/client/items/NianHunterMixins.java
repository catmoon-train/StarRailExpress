package io.wifi.starrailexpress.mixin.client.items;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.client.model.entity.NianHunterPose;
import io.wifi.starrailexpress.client.particle.NianCombatFxClient;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.modes.funny.nianshou.SRENianShouGameMode;
import io.wifi.starrailexpress.game.roles.SpecialGameModeRoles;
import io.wifi.starrailexpress.index.TMMItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

public final class NianHunterMixins {
    private NianHunterMixins() {}

    @Mixin(PlayerModel.class)
    public abstract static class Body {
        @WrapMethod(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V")
        private void sre$hunterPose(LivingEntity entity, float walk, float stride, float age, float yaw, float pitch,
                                    Operation<Void> original) {
            // 原版单独画第一人称裸手时也会用这个模型，但传入的年龄恒为零。
            float partial = age - entity.tickCount;
            float bash = entity instanceof AbstractClientPlayer actor ? NianCombatFxClient.bashAge(actor, partial) : -1;
            if (bash >= 0 && !entity.getMainHandItem().is(TMMItems.NIAN_FIREWORK_GUN)) bash = -1;
            if (!(entity instanceof AbstractClientPlayer player) || age == 0 || partial < 0 || partial > 1
                    || (player.hurtTime <= 0 && bash < 0) || player.level() != Minecraft.getInstance().level
                    || player.level().getEntity(player.getId()) != player) {
                original.call(entity, walk, stride, age, yaw, pitch);
                return;
            }
            var game = SREGameWorldComponent.KEY.get(player.level());
            if (!(game.getGameMode() instanceof SRENianShouGameMode)
                    || game.getGameStatus() != SREGameWorldComponent.GameStatus.ACTIVE
                    || game.getRole(player) != SpecialGameModeRoles.NIAN_HUNTER || !player.isAlive() || player.isSpectator()
                    || player.isCreative() || !GameUtils.isPlayerAliveAndSurvival(player)) {
                original.call(entity, walk, stride, age, yaw, pitch);
                return;
            }
            float hurt = player.hurtTime > 0 ? 10 - player.hurtTime + partial : -1;
            var model = (PlayerModel<?>) (Object) this;
            float swing = model.attackTime;
            boolean replace = bash >= 0 && player.swingingArm == InteractionHand.MAIN_HAND;
            if (replace) model.attackTime = 0;
            try {
                original.call(entity, walk, stride, age, yaw, pitch);
            } finally {
                if (replace) model.attackTime = swing;
            }
            NianHunterPose.apply(model, hurt, bash, player.getMainArm() == HumanoidArm.LEFT);
        }
    }

    @Mixin(ItemInHandRenderer.class)
    public abstract static class Hand {
        // 第三个浮点参数是挥拳进度。在原版压入当前手的矩阵后替换，副手不继承位姿。
        @ModifyVariable(method = "renderArmWithItem", argsOnly = true, ordinal = 2,
                at = @At(value = "INVOKE", ordinal = 0, shift = At.Shift.AFTER,
                        target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V"))
        private float sre$hunterBash(float swing, AbstractClientPlayer player, float partial, float pitch,
                                     InteractionHand hand, float originalSwing, ItemStack item, float equip,
                                     PoseStack stack, MultiBufferSource buffer, int light) {
            if (hand != InteractionHand.MAIN_HAND || player != Minecraft.getInstance().player) return swing;
            float bash = NianCombatFxClient.bashAge(player, partial);
            int shot = NianCombatFxClient.recoilAge(player);
            if ((bash < 0 && shot < 0) || !item.is(TMMItems.NIAN_FIREWORK_GUN)
                    || !player.getMainHandItem().is(TMMItems.NIAN_FIREWORK_GUN)) return swing;
            var game = SREGameWorldComponent.KEY.get(player.level());
            if (!(game.getGameMode() instanceof SRENianShouGameMode)
                    || game.getGameStatus() != SREGameWorldComponent.GameStatus.ACTIVE
                    || game.getRole(player) != SpecialGameModeRoles.NIAN_HUNTER || !player.isAlive() || player.isSpectator()
                    || player.isCreative() || !GameUtils.isPlayerAliveAndSurvival(player)) return swing;
            boolean left = player.getMainArm() == HumanoidArm.LEFT;
            if (shot >= 0) NianHunterPose.recoil(stack, left, shot);
            else NianHunterPose.firstPerson(stack, left, bash);
            return 0;
        }
    }
}
