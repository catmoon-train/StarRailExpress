package org.agmas.noellesroles.game.christmas.role;

import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.api.RoleTeam;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.util.ShopEntry;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.game.christmas.ChristmasItems;
import java.util.List;

public final class ReindeerRole extends NormalRole {
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("noellesroles", "christmas_reindeer");
    public static ReindeerRole ROLE;
    private ReindeerRole() {
        super(ID, 0xB88955, RoleTeam.CIVILIAN, MoodType.REAL, 160, true);
        setRoleData(ReindeerData::new);
        setDefaultMax(1);
        setCanSetSpawnInfoInConfig(false);
        setCanBeRandomedByOtherRoles(false);
        setCanSpawnInMap((map, settings) -> org.agmas.noellesroles.game.christmas.ChristmasRuntime.isChristmasMap(map, settings));
        // 仅「圣诞地图」刷新：打开 christmasEventEnabled 的地图自带 CHRISTMAS 特性标签。
        setSpecialMapRole(io.wifi.starrailexpress.api.AreasSettingUtils.MapSpecialFeatures.CHRISTMAS);
        setAddedVersion("4.5"); // versiontag 4.5
    }
    public static ReindeerRole register() {
        if (ROLE == null) { ROLE = new ReindeerRole(); TMMRoles.registerRole(ROLE); }
        return ROLE;
    }
    @Override public boolean canBeRandomed() { return false; }
    @Override public List<ShopEntry> getShopEntries() {
        return List.of(ChristmasRoleRules.shop(ID, ChristmasItems.HOT_COCOA, 30));
    }
}
