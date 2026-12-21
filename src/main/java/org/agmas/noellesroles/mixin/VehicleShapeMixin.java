package org.agmas.noellesroles.mixin;

import com.google.common.collect.ImmutableList;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.EntityGetter;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.agmas.noellesroles.vehicle.VehicleCollision;
import org.agmas.noellesroles.vehicle.VehicleEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 原版 noCollision 只检查列表是否空，车身与查询框没有交集时不能向列表写入空形状。 */
@Mixin(EntityGetter.class)
public interface VehicleShapeMixin {
    @WrapOperation(method = "getEntityCollisions", at = @At(value = "INVOKE", remap = false,
            target = "Lcom/google/common/collect/ImmutableList$Builder;add(Ljava/lang/Object;)Lcom/google/common/collect/ImmutableList$Builder;"))
    private ImmutableList.Builder<VoxelShape> sre$vehicleShape(ImmutableList.Builder<VoxelShape> builder, Object shape,
            Operation<ImmutableList.Builder<VoxelShape>> original, @Local(ordinal = 1) Entity candidate,
            @Local(argsOnly = true) AABB query) {
        if (!(candidate instanceof VehicleEntity car)) return original.call(builder, shape);
        VehicleCollision.playerShape(car, query, builder::add);
        return builder;
    }
}
