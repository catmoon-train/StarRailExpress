package org.agmas.noellesroles.game.christmas.role;

import io.wifi.starrailexpress.api.CustomWinnerRole;
import io.wifi.starrailexpress.api.RoleTeam;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.util.ShopEntry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.game.christmas.ChristmasItems;

import java.util.List;

public final class SantaRole extends CustomWinnerRole {
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("noellesroles", "christmas_santa");
    public static SantaRole ROLE;

    private SantaRole() {
        super(ID, 0xD83939, RoleTeam.NEUTRAL_SPECIAL, MoodType.FAKE, Integer.MAX_VALUE, true);
        notCountedInOtherRoleVictory = true;
        setCanPickUpRevolver(false);
        setPassiveIncome(false);
        setRoleData(SantaData::new);
        setDefaultMax(1);
        setCanSetSpawnInfoInConfig(false);
        setCanBeRandomedByOtherRoles(false);
        setCanSpawnInMap((map, settings) -> org.agmas.noellesroles.game.christmas.ChristmasRuntime.isChristmasMap(map, settings));
        // 仅「圣诞地图」刷新：打开 christmasEventEnabled 的地图自带 CHRISTMAS 特性标签。
        setSpecialMapRole(io.wifi.starrailexpress.api.AreasSettingUtils.MapSpecialFeatures.CHRISTMAS);
    }

    public static SantaRole register() {
        if (ROLE == null) { ROLE = new SantaRole(); TMMRoles.registerRole(ROLE); }
        return ROLE;
    }

    @Override public boolean canBeRandomed() { return false; }

    @Override public List<ShopEntry> getShopEntries(net.minecraft.world.entity.player.Player player) {
        int price = player instanceof ServerPlayer p && org.agmas.noellesroles.game.christmas.ChristmasRuntime.session(p.serverLevel()) != null ? org.agmas.noellesroles.game.christmas.ChristmasRuntime.session(p.serverLevel()).tier.santaQuickPackCost : 30;
        return List.of(new ShopEntry(new ItemStack(ChristmasItems.WISH_GIFT_BOX), price, ShopEntry.Type.TOOL) {
            @Override public boolean onBuy(net.minecraft.world.entity.player.Player buyer) {
                return buyer instanceof ServerPlayer p && SantaHandler.pack(p, true);
            }
        });
    }

    @Override public GameUtils.WinStatus checkWin(ServerPlayer player, GameUtils.WinStatus original) {
        return GameUtils.WinStatus.NOT_MODIFY;
    }

    @Override public boolean didPlayerWin(ServerPlayer player, boolean original, GameUtils.WinStatus status) {
        return status == GameUtils.WinStatus.NONE || status == GameUtils.WinStatus.NOT_MODIFY ? original : SantaHandler.completed(player);
    }
}
