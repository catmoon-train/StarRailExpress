package org.agmas.noellesroles.wheelchair;

import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.training.TrainingRules;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import org.agmas.noellesroles.init.ModItems;

import java.util.UUID;

public final class CannonLeadShotEntity extends ThrowableItemProjectile {
    private static final double KNOCKBACK = 10;
    private static final float DAMAGE = 20;
    private UUID launchChair;

    public CannonLeadShotEntity(EntityType<? extends CannonLeadShotEntity> type, Level level) {
        super(type, level);
    }

    void setLaunchChair(ModularWheelchairEntity chair) {
        launchChair = chair.getUUID();
    }

    @Override
    protected Item getDefaultItem() {
        return ModItems.CHAIR_LEAD_SHOT;
    }

    @Override
    protected boolean canHitEntity(Entity target) {
        Entity chassis = target instanceof WheelchairModuleEntity part ? part.chair() : target.getRootVehicle();
        return target != getOwner() && (chassis == null || !chassis.getUUID().equals(launchChair))
                && super.canHitEntity(target);
    }

    @Override
    protected void onHit(HitResult hit) {
        super.onHit(hit);
        if (level().isClientSide || isRemoved()) return;
        discard();
        if (!(hit instanceof EntityHitResult result) || !(result.getEntity() instanceof LivingEntity target)) return;

        Entity owner = getOwner();
        ServerPlayer shooter = owner instanceof ServerPlayer player ? player : null;
        if (shooter != null && !TrainingRules.canInteract(shooter, target)) return;
        if (target instanceof ServerPlayer player && GameUtils.isGameRunning(level())) {
            if (!GameUtils.isPlayerAliveAndSurvival(player)) return;
            GameUtils.killPlayer(player, true, shooter, GameConstants.DeathReasons.GUN_SHOT);
        } else {
            target.hurt(damageSources().thrown(this, owner), DAMAGE);
        }
        var direction = getDeltaMovement();
        target.knockback(KNOCKBACK, -direction.x, -direction.z);
        target.hurtMarked = true;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (launchChair != null) tag.putUUID("LaunchChair", launchChair);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        launchChair = tag.hasUUID("LaunchChair") ? tag.getUUID("LaunchChair") : null;
    }
}
