package org.agmas.noellesroles.wheelchair;

import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

import java.util.UUID;

public final class CannonPotatoEntity extends ThrowableItemProjectile {
    private UUID launchChair;
    /** 土豆炮弹的力量 */
    public double strong = 8;

    public CannonPotatoEntity(EntityType<? extends CannonPotatoEntity> type, Level level) {
        super(type, level);
    }

    void setLaunchChair(ModularWheelchairEntity chair) {
        launchChair = chair.getUUID();
    }

    @Override protected Item getDefaultItem() { return Items.POTATO; }

    @Override protected boolean canHitEntity(Entity target) {
        var chassis = target instanceof WheelchairModuleEntity part ? part.chair() : target;
        if (chassis != null && chassis.getUUID().equals(launchChair)) return false;
        return target != getOwner() && super.canHitEntity(target);
    }

    @Override protected void onHit(HitResult hit) {
        super.onHit(hit);
        if (level().isClientSide) return;
        if (hit instanceof EntityHitResult entityHit && entityHit.getEntity() instanceof LivingEntity target) {
            var velocity = getDeltaMovement();
            target.knockback(strong, -velocity.x, -velocity.z);
            target.hurtMarked = true;
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 1), getOwner());
            target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 40, 0), getOwner());
            target.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 100, 0), getOwner());
        }
        discard();
    }
}
