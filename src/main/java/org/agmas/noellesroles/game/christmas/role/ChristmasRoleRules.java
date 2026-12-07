package org.agmas.noellesroles.game.christmas.role;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.util.ShopEntry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import org.agmas.noellesroles.game.christmas.ChristmasRuntime;

final class ChristmasRoleRules {
    private ChristmasRoleRules() {}

    static boolean isRole(Player player, ResourceLocation id) {
        var role = SREGameWorldComponent.KEY.get(player.level()).getRole(player);
        return role != null && id.equals(role.identifier());
    }

    static boolean allowed(ServerPlayer player, ResourceLocation id) {
        return player.isAlive() && !player.isSpectator() && ChristmasRuntime.eligible(player) && isRole(player, id);
    }

    static boolean reachable(ServerPlayer player, ServerPlayer target) {
        return player != target && player.level() == target.level() && target.isAlive()
                && ChristmasRuntime.eligible(target) && player.canInteractWithEntity(target, 0)
                && player.hasLineOfSight(target);
    }

    static ShopEntry shop(ResourceLocation role, Item item, int price) {
        return new ShopEntry(item.getDefaultInstance(), price, ShopEntry.Type.TOOL) {
            @Override public boolean canBuy(Player player) {
                return super.canBuy(player) && (player instanceof ServerPlayer sp ? allowed(sp, role)
                        : ChristmasRuntime.isEnabled(player.level()) && isRole(player, role));
            }
            @Override public boolean onBuy(Player player) {
                return player instanceof ServerPlayer sp && allowed(sp, role) && super.onBuy(player);
            }
        };
    }
}
