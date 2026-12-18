package org.agmas.noellesroles.mixin.client.dragon;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.agmas.noellesroles.game.dragon.DragonFlight;
import org.agmas.noellesroles.init.ModItems;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 骑乘时右键优先投矛，不让近处的门、按钮或实体抢走点击；不修改全局瞄准结果。 */
@Mixin(Minecraft.class)
public abstract class DragonAimMixin {
    @ModifyExpressionValue(method = "startUseItem", at = @At(value = "FIELD",
            target = "Lnet/minecraft/client/Minecraft;hitResult:Lnet/minecraft/world/phys/HitResult;"))
    private HitResult dragon$throwFirst(HitResult hit) {
        var rider = ((Minecraft) (Object) this).player;
        if (hit == null || hit.getType() == HitResult.Type.MISS || !DragonFlight.riding(rider)
                || !rider.getMainHandItem().is(ModItems.DRAGON_SPEAR)) return hit;
        return BlockHitResult.miss(hit.getLocation(), Direction.UP, rider.blockPosition());
    }
}
