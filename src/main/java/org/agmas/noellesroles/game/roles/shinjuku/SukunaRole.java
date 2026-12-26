package org.agmas.noellesroles.game.roles.shinjuku;

import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.api.RoleTeam;
import io.wifi.starrailexpress.game.ShopContent;
import io.wifi.starrailexpress.util.ShopEntry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.utils.TestRoleHelper;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** 宿傩：杀手位。列车上以「解」代刀，决战期间关闭阵营能力。 */
public final class SukunaRole extends NormalRole {
    public SukunaRole(ResourceLocation id) {
        super(id, 0xD52849, RoleTeam.KILLER, MoodType.FAKE, Integer.MAX_VALUE, true);
        setRoleData(ShinjukuData::new);
        setDefaultMax(1);
        setOccupiedRoleCount(1);
        setDefaultEnableNeededPlayerCount(18);
        setCanBeRandomedByOtherRoles(false);
        setCannotAppearInCommandBlockEvent(true);
        TestRoleHelper.markAsTestRole(this);
    }

    @Override
    public boolean canUseInstinct(Player player) {
        return !ShinjukuDuel.locked(player) && super.canUseInstinct(player);
    }

    @Override
    public boolean haveInstinctNightVision(Player player) {
        return !ShinjukuDuel.locked(player) && super.haveInstinctNightVision(player);
    }

    @Override
    public List<ShopEntry> getShopEntries(@Nullable Player player) {
        if (player != null && ShinjukuDuel.locked(player)) return List.of();
        var entries = ShopContent.getDefaultKnifeEntries();
        entries.removeIf(entry -> ShinjukuWeapons.isOrdinaryWeapon(entry.stack()));
        return entries;
    }

    @Override
    public InteractionResult onDropItem(Player player, ItemStack item) {
        return item.is(ModItems.SUKUNA_DISMANTLE) || ShinjukuDuel.locked(player)
                ? InteractionResult.FAIL : InteractionResult.PASS;
    }
}
