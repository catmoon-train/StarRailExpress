package org.agmas.noellesroles.game.dragon;

import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import io.wifi.starrailexpress.cca.SREWorldBlackoutComponent;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.ShopContent;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.util.ShopEntry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.utils.TestRoleHelper;

import java.util.List;

/** 两个独立职业，共用羁绊数据。少年持矛，恶龙负责飞行。 */
public final class DragonRole extends NormalRole {
    private final boolean boy;

    public DragonRole(ResourceLocation id, boolean boy) {
        super(id, boy ? 0xFFDF4534 : 0xFFA52D50, false, boy, MoodType.FAKE, Integer.MAX_VALUE, true);
        this.boy = boy;
        setRoleData(DragonData::new);
        setDefaultMax(1);
        // 仅在超过 18 人的对局中自然刷新（至少 19 人）。
        setDefaultEnableNeededPlayerCount(19);
        setSpecialMapRole(io.wifi.starrailexpress.api.AreasSettingUtils.MapSpecialFeatures.CAN_JUMP);
        setCanSpawnInMap((map, settings) -> settings != null && settings.canJump);
        setCanBeRandomedByOtherRoles(false);
        setCanSeeCoin(true);
        setCanPickUpRevolver(false);
        if (!boy) {
            setNeutralForKiller(true);
            setCanSeeTeammateKillerRole(false);
            setCanUseInstinctAndNightVision(true);
        }
        // 4.5 版本新增职业
        setAddedVersion("4.5"); // versiontag 4.5
        TestRoleHelper.markAsTestRole(this);
    }

    @Override public List<ShopEntry> getShopEntries() {
        if (!boy) return List.of();
        return List.of(new ShopEntry(ModItems.DRAGON_SPEAR.getDefaultInstance(), 60, ShopEntry.Type.WEAPON),
                new ShopEntry(ModItems.AREA_BLACKOUT.getDefaultInstance(), 200, ShopEntry.Type.TOOL) {
                    @Override public boolean onBuy(Player player) {
                        var blackout = SREWorldBlackoutComponent.KEY.get(player.level());
                        if (player.getCooldowns().isOnCooldown(ModItems.AREA_BLACKOUT) || blackout.isBlackoutActive()
                                || !blackout.triggerBlackout(player.blockPosition(), 30, true,
                                SREWorldBlackoutComponent.getMaxDuration(player.level()))) return false;
                        player.getCooldowns().addCooldown(ModItems.AREA_BLACKOUT,
                                Math.max(2400, GameConstants.getBlackoutCooldownGlobal()));
                        return true;
                    }
                }, new ShopEntry(TMMItems.LOCKPICK.getDefaultInstance(), 100, ShopEntry.Type.TOOL),
                ShopContent.getPsychoShopEntry());
    }

    @Override public Item getPsychoItem() {
        return boy ? ModItems.DRAGON_SPEAR : super.getPsychoItem();
    }

    @Override public void onPsychoStart(Player player, SREPlayerPsychoComponent psycho) {
        if (boy && player instanceof ServerPlayer sp) {
            sp.getCooldowns().removeCooldown(ModItems.DRAGON_SPEAR);
            DragonFlight.start(sp, psycho);
        }
    }

    @Override public void onPsychoOver(Player player, SREPlayerPsychoComponent psycho) {
        if (boy && player instanceof ServerPlayer sp) DragonFlight.end(sp);
    }

    @Override public void onDeath(Player victim, boolean spawnBody, Player killer, ResourceLocation reason, boolean forced) {
        super.onDeath(victim, spawnBody, killer, reason, forced);
        if (victim instanceof ServerPlayer sp) DragonData.died(sp);
    }
}
