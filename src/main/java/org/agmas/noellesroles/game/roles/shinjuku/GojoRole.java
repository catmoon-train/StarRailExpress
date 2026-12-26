package org.agmas.noellesroles.game.roles.shinjuku;

import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.api.RoleTeam;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.index.tag.TMMItemTags;
import io.wifi.starrailexpress.util.SREItemUtils;
import io.wifi.starrailexpress.util.TrueFalseResult;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.utils.TestRoleHelper;

/** 五条悟：警长位。持有「赫」时已占用枪位，误杀掉枪后才可按原规则拾枪。 */
public final class GojoRole extends NormalRole {
    public GojoRole(ResourceLocation id) {
        this(id, TMMRoles.CIVILIAN_MAX_SPRINT_TICKS);
    }

    public GojoRole(ResourceLocation id, int maxSprintTime) {
        super(id, 0x63D6FF, RoleTeam.SHERIFF, MoodType.REAL, maxSprintTime, false);
        setRoleData(ShinjukuData::new);
        setDefaultMax(1);
        setOccupiedRoleCount(1);
        setDefaultEnableNeededPlayerCount(16);
        setCanBeRandomedByOtherRoles(false);
        setCannotAppearInCommandBlockEvent(true);
        TestRoleHelper.markAsTestRole(this);
    }

    @Override
    public TrueFalseResult onPickUpItem(Player player, ItemStack item) {
        if (ShinjukuDuel.locked(player) || (item.is(TMMItemTags.GUNS) && SREItemUtils.hasItem(player, ModItems.GOJO_RED))) {
            return TrueFalseResult.FALSE;
        }
        return TrueFalseResult.PASS;
    }

    @Override
    public InteractionResult onDropItem(Player player, ItemStack item) {
        return item.is(ModItems.GOJO_RED) || ShinjukuDuel.locked(player)
                ? InteractionResult.FAIL : InteractionResult.PASS;
    }
}
