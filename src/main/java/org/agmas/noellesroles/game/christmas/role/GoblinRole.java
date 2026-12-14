package org.agmas.noellesroles.game.christmas.role;

import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.api.RoleTeam;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.game.ShopContent;
import io.wifi.starrailexpress.util.ShopEntry;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.game.christmas.ChristmasItems;
import java.util.ArrayList;
import java.util.List;

public final class GoblinRole extends NormalRole {
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("noellesroles", "christmas_goblin");
    public static GoblinRole ROLE;
    private GoblinRole() {
        super(ID, 0x547C35, RoleTeam.NEUTRAL_KILLER, MoodType.FAKE, Integer.MAX_VALUE, true);
        setRoleData(GoblinData::new);
        setDefaultMax(1);
        setCanSetSpawnInfoInConfig(false);
        setCanBeRandomedByOtherRoles(false);
        setCanSpawnInMap((map, settings) -> org.agmas.noellesroles.game.christmas.ChristmasRuntime.isChristmasMap(map, settings));
        // 仅「圣诞地图」刷新：打开 christmasEventEnabled 的地图自带 CHRISTMAS 特性标签。
        setSpecialMapRole(io.wifi.starrailexpress.api.AreasSettingUtils.MapSpecialFeatures.CHRISTMAS);
        setAddedVersion("4.5"); // versiontag 4.5
    }
    public static GoblinRole register() {
        if (ROLE == null) { ROLE = new GoblinRole(); TMMRoles.registerRole(ROLE); }
        return ROLE;
    }

    @Override public boolean canBeRandomed() { return false; }
    @Override public List<ShopEntry> getShopEntries(net.minecraft.world.entity.player.Player player) {
        var session = player instanceof net.minecraft.server.level.ServerPlayer p ? org.agmas.noellesroles.game.christmas.ChristmasRuntime.session(p.serverLevel()) : null;
        var tier = session == null ? new org.agmas.noellesroles.game.christmas.ChristmasConfig.TierConfig() : session.tier;
        List<ShopEntry> entries = new ArrayList<>(ShopContent.getDefaultKnifeEntries());
        entries.add(ChristmasRoleRules.shop(ID, ChristmasItems.PRANK_GIFT_BOX, tier.goblinPrankPrice));
        entries.add(new ShopEntry(new net.minecraft.world.item.ItemStack(ChristmasItems.COAL_BOMB_GIFT_BOX), tier.goblinCoalBombPrice, ShopEntry.Type.TOOL) {
            @Override public boolean onBuy(net.minecraft.world.entity.player.Player buyer) { return buyer instanceof net.minecraft.server.level.ServerPlayer p && GoblinHandler.buyBomb(p); }
        });
        return entries;
    }
}
