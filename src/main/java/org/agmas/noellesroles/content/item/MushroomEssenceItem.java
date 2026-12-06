package org.agmas.noellesroles.content.item;

import io.wifi.starrailexpress.content.item.ChargeableThrowableItem;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.content.entity.MushroomEssenceEntity;
import org.agmas.noellesroles.init.ModEntities;

/** 蘑菇精华：按住右键拉栓蓄力，松手投掷，蓄得越久扔得越远。 */
public class MushroomEssenceItem extends ChargeableThrowableItem {
    private final boolean poisonous;

    public MushroomEssenceItem(Properties properties, boolean poisonous) {
        super(properties);
        this.poisonous = poisonous;
    }

    public boolean isPoisonous() {
        return poisonous;
    }

    @Override
    protected float getFullChargeSpeed(ItemStack stack, LivingEntity user) {
        return 0.5F;
    }

    @Override
    protected void onThrow(Level level, LivingEntity user, ItemStack stack, float velocity) {
        MushroomEssenceEntity entity = new MushroomEssenceEntity(ModEntities.MUSHROOM_ESSENCE, level, poisonous);
        entity.setOwner(user);
        entity.setPosRaw(user.getX(), user.getEyeY() - 0.1, user.getZ());
        entity.shootFromRotation(user, user.getXRot(), user.getYRot(), 0.0F, velocity, 1.0F);
        level.addFreshEntity(entity);
    }
}
