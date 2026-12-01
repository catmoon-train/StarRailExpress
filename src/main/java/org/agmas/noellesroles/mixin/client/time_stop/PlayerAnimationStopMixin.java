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

package org.agmas.noellesroles.mixin.client.time_stop;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import org.agmas.noellesroles.client.NoellesrolesClient;
import org.agmas.noellesroles.content.effects.TimeStopEffect;
import org.agmas.noellesroles.init.ModEffects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

;

@Mixin(PlayerRenderer.class)
public abstract class PlayerAnimationStopMixin
        extends LivingEntityRenderer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {

    public PlayerAnimationStopMixin(EntityRendererProvider.Context context,
            PlayerModel<AbstractClientPlayer> entityModel, float f) {
        super(context, entityModel, f);
    }

    @Shadow
    protected abstract void setModelProperties(AbstractClientPlayer abstractClientPlayer);

    @Unique
    private static boolean shouldFreezeRender(AbstractClientPlayer target) {
        if (org.agmas.noellesroles.client.RoadRollerClient.isPressing(target.getUUID())) {
            return false;
        }
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || !player.hasEffect(ModEffects.TIME_STOP)) {
            return false;
        }
        if (TimeStopEffect.clientCanMovePlayers.contains(target.getUUID())
                && TimeStopEffect.clientCanMovePlayers.contains(player.getUUID())) {
            return false;
        }
        return NoellesrolesClient.lastTimeStopRenderPlayer.get(target.getUUID()) != null;
    }

    @ModifyVariable(method = "render(Lnet/minecraft/client/player/AbstractClientPlayer;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V", at = @At("HEAD"),
            argsOnly = true)
    public AbstractClientPlayer modifyRenderedPlayer(AbstractClientPlayer abstractClientPlayer) {
        if (shouldFreezeRender(abstractClientPlayer)) {
            AbstractClientPlayer replacement = NoellesrolesClient.lastTimeStopRenderPlayer
                    .get(abstractClientPlayer.getUUID());
            if (replacement != null) {
                abstractClientPlayer.setPos(replacement.getX(), replacement.getY(), replacement.getZ());
                abstractClientPlayer.xo = replacement.getX();
                abstractClientPlayer.yo = replacement.getY();
                abstractClientPlayer.zo = replacement.getZ();
                abstractClientPlayer.xOld = replacement.getX();
                abstractClientPlayer.yOld = replacement.getY();
                abstractClientPlayer.zOld = replacement.getZ();
                abstractClientPlayer.setYHeadRot(replacement.getYHeadRot());
                abstractClientPlayer.yHeadRotO = replacement.getYHeadRot();
                abstractClientPlayer.setXRot(replacement.getXRot());
                abstractClientPlayer.xRotO = replacement.getXRot();
                abstractClientPlayer.setYBodyRot(replacement.yBodyRot);
                abstractClientPlayer.yBodyRotO = replacement.yBodyRot;
                abstractClientPlayer.setYRot(replacement.getYRot());
                abstractClientPlayer.yRotO = replacement.getYRot();
                abstractClientPlayer.setPose(replacement.getPose());
                abstractClientPlayer.setDeltaMovement(0, 0, 0);
                return replacement;
            }
        }
        return abstractClientPlayer;
    }

    @ModifyVariable(method = "render(Lnet/minecraft/client/player/AbstractClientPlayer;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V", at = @At("HEAD"),
            ordinal = 1, argsOnly = true)
    public float modifyPartialTicks(float partialTicks, AbstractClientPlayer abstractClientPlayer) {
        if (shouldFreezeRender(abstractClientPlayer)) {
            return 0.0F;
        }
        return partialTicks;
    }

}