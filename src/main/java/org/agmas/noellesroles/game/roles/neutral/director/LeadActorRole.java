package org.agmas.noellesroles.game.roles.neutral.director;

import io.wifi.starrailexpress.api.CustomWinnerRole;
import io.wifi.starrailexpress.api.RoleSkill.RoleSkillContext;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.cca.SREGameRoundEndComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.GameUtils.WinStatus;
import io.wifi.starrailexpress.util.ShopEntry;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role_data.neutral.LeadActorRoleData;
import org.agmas.noellesroles.utils.TestRoleHelper;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

/**
 * 主演（Lead Actor）：仅由导演开幕指定而来，与导演共享独立胜利。
 */
public class LeadActorRole extends CustomWinnerRole {

    public static final int WEAPON_SHOP_PRICE = 100;
    public static final int MEET_COOLDOWN_SECONDS = 30;

    public LeadActorRole(ResourceLocation identifier, int color, boolean isInnocent, boolean canUseKiller,
            MoodType moodType, int maxSprintTime, boolean canSeeTime) {
        super(identifier, color, isInnocent, canUseKiller, moodType, maxSprintTime, canSeeTime);
        // 主演是新加入的职业，标记为测试中职业
        TestRoleHelper.markAsTestRole(this);
    }

    @Override
    public List<ShopEntry> getShopEntries() {
        List<ShopEntry> shop = new ArrayList<>();
        for (DirectorWeaponType type : DirectorWeaponType.values()) {
            shop.add(createDynamicWeaponEntry(type));
        }
        return shop;
    }

    private static ShopEntry createDynamicWeaponEntry(DirectorWeaponType type) {
        return new ShopEntry(type.createWeaponStack(), WEAPON_SHOP_PRICE, ShopEntry.Type.WEAPON) {
            @Override
            public boolean canDisplay(@NotNull Player player) {
                LeadActorRoleData data = RoleData.getNullable(LeadActorRoleData.class, player);
                return data != null
                        && data.intervalTicks <= 0
                        && !data.pausedForDesperado
                        && data.getCurrentWeapon() == type;
            }

            @Override
            public boolean canBuy(@NotNull Player player) {
                return super.canBuy(player) && canDisplay(player) && !hasWeaponInHotbar(player, type);
            }
        };
    }

    private static boolean hasWeaponInHotbar(Player player, DirectorWeaponType type) {
        for (int i = 0; i < 9 && i < player.getInventory().items.size(); i++) {
            ItemStack stack = player.getInventory().items.get(i);
            if (type.matchesItem(stack)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean didPlayerWin(ServerPlayer player, boolean original, WinStatus winStatus) {
        SREGameRoundEndComponent roundEnd = SREGameRoundEndComponent.KEY.get(player.level());
        if ((winStatus == WinStatus.CUSTOM || winStatus == WinStatus.CUSTOM_COMPONENT)
                && roundEnd != null && "director".equals(roundEnd.CustomWinnerID)) {
            return true;
        }
        return false;
    }

    /** 主演技能「相遇」：传送到关联导演身边（冷却 30 秒）。 */
    public static boolean useMeetDirector(RoleSkillContext context) {
        ServerPlayer actor = context.player();
        if (actor == null || !GameUtils.isPlayerAliveAndSurvival(actor)) {
            return false;
        }
        if (!SREGameWorldComponent.KEY.get(actor.level()).isRole(actor, ModRoles.LEAD_ACTOR)) {
            return false;
        }
        ServerPlayer director = DirectorOpeningManager.getDirectorForActor(actor);
        if (director == null || !GameUtils.isPlayerAliveAndSurvival(director)
                || director.level() != actor.level()) {
            actor.displayClientMessage(
                    Component.translatable("message.noellesroles.lead_actor.no_director")
                            .withStyle(ChatFormatting.RED),
                    true);
            return false;
        }

        actor.teleportTo(director.serverLevel(), director.getX(), director.getY(), director.getZ(),
                actor.getYRot(), actor.getXRot());
        director.serverLevel().playSound(null, director.getX(), director.getY(), director.getZ(),
                SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.8F, 1.1F);
        actor.displayClientMessage(
                Component.translatable("message.noellesroles.lead_actor.teleported_to_director")
                        .withStyle(ChatFormatting.AQUA),
                true);
        return true;
    }
}
