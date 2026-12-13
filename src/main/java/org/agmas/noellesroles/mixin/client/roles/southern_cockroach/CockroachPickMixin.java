package org.agmas.noellesroles.mixin.client.roles.southern_cockroach;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.client.SouthernCockroachRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(GameRenderer.class)
public abstract class CockroachPickMixin {
    @ModifyExpressionValue(method = "pick(Lnet/minecraft/world/entity/Entity;DDF)Lnet/minecraft/world/phys/HitResult;",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getEyePosition(F)Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 cockroach$pickOrigin(Vec3 eye, Entity entity, double blockRange, double entityRange, float partialTick) {
        return SouthernCockroachRenderer.firstPersonEye(entity, eye);
    }

    @WrapOperation(method = "pick(Lnet/minecraft/world/entity/Entity;DDF)Lnet/minecraft/world/phys/HitResult;",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;pick(DFZ)Lnet/minecraft/world/phys/HitResult;"))
    private HitResult cockroach$pickBlock(Entity entity, double range, float partialTick, boolean fluids,
                                          Operation<HitResult> original) {
        Vec3 eye = entity.getEyePosition(partialTick);
        Vec3 start = SouthernCockroachRenderer.firstPersonEye(entity, eye);
        if (start == eye) return original.call(entity, range, partialTick, fluids);
        Vec3 end = start.add(entity.getViewVector(partialTick).scale(range));
        return entity.level().clip(new ClipContext(start, end, ClipContext.Block.OUTLINE,
                fluids ? ClipContext.Fluid.ANY : ClipContext.Fluid.NONE, entity));
    }
}
