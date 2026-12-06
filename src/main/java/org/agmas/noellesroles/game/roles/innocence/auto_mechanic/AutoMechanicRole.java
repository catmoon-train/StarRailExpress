package org.agmas.noellesroles.game.roles.innocence.auto_mechanic;

import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.util.ShopEntry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import org.agmas.noellesroles.init.ModItems;

import java.util.List;

public final class AutoMechanicRole extends NormalRole {
    public AutoMechanicRole(ResourceLocation id) {
        super(id, 0x537F9B, true, false, MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false);
    }

    @Override
    public List<ShopEntry> getShopEntries() {
        return List.of(
                entry(ModItems.WARRANTY, 25),
                entry(ModItems.MODULAR_CHAIR, 150),
                entry(ModItems.CHAIR_BUDGET_WHEEL, 25),
                entry(ModItems.CHAIR_WHEEL, 50),
                entry(ModItems.CHAIR_ADVANCED_WHEEL, 75),
                entry(ModItems.CHAIR_TRACK, 75),
                entry(ModItems.CHAIR_BUDGET_SEAT, 25),
                entry(ModItems.CHAIR_SEAT, 75),
                entry(ModItems.CHAIR_LAMP, 50),
                entry(ModItems.CHAIR_BATTERY, 75),
                entry(ModItems.CHAIR_DOCK, 100),
                entry(ModItems.CHAIR_MOTOR, 125),
                entry(ModItems.CHAIR_CARGO, 150),
                entry(ModItems.CHAIR_CANNON, 200),
                entry(ModItems.CHAIR_CANNON_SHELL, 75));
    }

    private static ShopEntry entry(Item item, int price) {
        return new ShopEntry(item.getDefaultInstance(), price, ShopEntry.Type.TOOL);
    }
}
