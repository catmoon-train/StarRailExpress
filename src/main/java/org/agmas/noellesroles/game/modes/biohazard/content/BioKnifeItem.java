package org.agmas.noellesroles.game.modes.biohazard.content;

import io.wifi.starrailexpress.content.item.KnifeItem;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public class BioKnifeItem extends KnifeItem {
    public BioKnifeItem(Properties settings) {
        super(settings);
    }

    @Override
    public boolean canStartKnifeCharge(Level world, Player user, InteractionHand hand, ItemStack stack) {
        return !user.getCooldowns().isOnCooldown(this);
    }

    @Override
    public int getMinKnifeChargeTicks(ItemStack stack, LivingEntity user) {
        // 生化快节奏战斗：0.2s 极速蓄力出刀
        return 4;
    }

    @Override
    public String getItemSkinType() {
        return "knife";
    }
}
