package org.agmas.noellesroles.mixin.roles.odm_scout;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.role.vigilante.OdmScoutRole;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.function.Predicate;

/**
 * 微型调查兵受击判定放大：常规射线/近战拾取未命中时，对路径周围的微型调查兵应用大幅扩展的受击盒。
 */
@Mixin(ProjectileUtil.class)
public class OdmScoutHitboxMixin {

    @Inject(
            method = "getEntityHitResult(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;F)Lnet/minecraft/world/phys/EntityHitResult;",
            at = @At("RETURN"),
            cancellable = true
    )
    private static void odmScout$expandLevelHit(Level level, Entity shooter, Vec3 start, Vec3 end,
            AABB searchBox, Predicate<Entity> filter, float margin, CallbackInfoReturnable<EntityHitResult> cir) {
        if (cir.getReturnValue() != null) {
            return;
        }
        EntityHitResult hit = OdmScoutRole.findExpandedHit(
                level, shooter, start, end, searchBox, filter, Double.MAX_VALUE);
        if (hit != null) {
            cir.setReturnValue(hit);
        }
    }

    @Inject(
            method = "getEntityHitResult(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;D)Lnet/minecraft/world/phys/EntityHitResult;",
            at = @At("RETURN"),
            cancellable = true
    )
    private static void odmScout$expandEntityHit(Entity shooter, Vec3 start, Vec3 end,
            AABB searchBox, Predicate<Entity> filter, double maxDistSqr, CallbackInfoReturnable<EntityHitResult> cir) {
        if (cir.getReturnValue() != null || shooter == null) {
            return;
        }
        EntityHitResult hit = OdmScoutRole.findExpandedHit(
                shooter.level(), shooter, start, end, searchBox, filter, maxDistSqr);
        if (hit != null) {
            cir.setReturnValue(hit);
        }
    }
}
