package org.agmas.noellesroles.game.christmas.role;

import io.wifi.starrailexpress.api.CustomWinnerRole;
import io.wifi.starrailexpress.api.RoleTeam;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.util.ShopEntry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.game.christmas.ChristmasItems;
import org.agmas.noellesroles.game.christmas.ChristmasRuntime;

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
        setCanSpawnInMap((map, settings) -> ChristmasRuntime.isChristmasMap(map, settings));
        setSpecialMapRole(io.wifi.starrailexpress.api.AreasSettingUtils.MapSpecialFeatures.CHRISTMAS);
        setAddedVersion("4.5"); // versiontag 4.5
    }

    public static SantaRole register() {
        if (ROLE == null) { ROLE = new SantaRole(); TMMRoles.registerRole(ROLE); }
        return ROLE;
    }

    @Override public boolean canBeRandomed() { return false; }

    @Override
    public List<ShopEntry> getShopEntries(Player player) {
        int quickCost = player instanceof ServerPlayer p && ChristmasRuntime.session(p.serverLevel()) != null
                ? ChristmasRuntime.session(p.serverLevel()).tier.santaQuickPackCost : 30;
        int surpriseCost = Math.max(15, quickCost - 10);
        return List.of(
                new ShopEntry(new ItemStack(ChristmasItems.WISH_GIFT_BOX), quickCost, ShopEntry.Type.TOOL) {
                    @Override public boolean onBuy(Player buyer) {
                        return buyer instanceof ServerPlayer p && SantaHandler.pack(p, true);
                    }
                },
                new ShopEntry(new ItemStack(ChristmasItems.SURPRISE_GIFT_BOX), surpriseCost, ShopEntry.Type.TOOL) {
                    @Override public boolean onBuy(Player buyer) {
                        return buyer instanceof ServerPlayer p && SantaHandler.packSurprise(p);
                    }
                },
                ChristmasRoleRules.shop(ID, ChristmasItems.PARTY_BELL, 25)
        );
    }

    @Override public GameUtils.WinStatus checkWin(ServerPlayer player, GameUtils.WinStatus original) {
        return GameUtils.WinStatus.NOT_MODIFY;
    }

    @Override public boolean didPlayerWin(ServerPlayer player, boolean original, GameUtils.WinStatus status) {
        return status == GameUtils.WinStatus.NONE || status == GameUtils.WinStatus.NOT_MODIFY ? original : SantaHandler.completed(player);
    }
}
