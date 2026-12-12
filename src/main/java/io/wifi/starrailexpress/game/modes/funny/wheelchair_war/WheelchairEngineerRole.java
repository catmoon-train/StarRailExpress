package io.wifi.starrailexpress.game.modes.funny.wheelchair_war;

import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.util.ShopEntry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.init.ModItems;

import java.util.List;

/**
 * 轮椅大战模式专属娱乐职业：轮椅工程师。
 */
public final class WheelchairEngineerRole extends NormalRole {
    public WheelchairEngineerRole(ResourceLocation identifier) {
        super(identifier, 0x3B82F6, false, false, MoodType.NONE, TMMRoles.CIVILIAN.getMaxSprintTime(), true);
        setPassiveIncome(true);
    }

    @Override
    public List<ItemStack> getDefaultItems() {
        return List.of(ModItems.WHEELCHAIR_LOCK.getDefaultInstance());
    }

    @Override
    public List<ShopEntry> getShopEntries() {
        return List.of(
                entry(ModItems.MODULAR_CHAIR, 25),
                entry(ModItems.FOUR_WHEEL_CHASSIS, 80),
                entry(ModItems.CHAIR_BUDGET_WHEEL, 25),
                entry(ModItems.CHAIR_WHEEL, 50),
                entry(ModItems.CHAIR_ADVANCED_WHEEL, 75),
                entry(ModItems.CHAIR_TRACK, 75),
                entry(ModItems.CHAIR_HUB_BEARING, 50),
                entry(ModItems.CHAIR_RIGID_BEARING, 50),
                entry(ModItems.CHAIR_DIFFERENTIAL_BEARING, 75),
                entry(ModItems.CHAIR_SLEW_BEARING, 100),
                entry(ModItems.CHAIR_BUDGET_SEAT, 25),
                entry(ModItems.CHAIR_SEAT, 75),
                entry(ModItems.CHAIR_LAMP, 50),
                entry(ModItems.CHAIR_BATTERY, 75),
                entry(ModItems.CHAIR_DOCK, 100),
                entry(ModItems.CHAIR_DOCK_EXTENDED, 125),
                entry(ModItems.CHAIR_MOTOR, 125),
                entry(ModItems.CHAIR_CARGO, 150),
                entry(ModItems.CHAIR_CANNON, 200),
                entry(ModItems.CHAIR_GRAPPLE, 150),
                entry(ModItems.CHAIR_SHOCK_GUN, 175),
                entry(ModItems.CHAIR_LEAD_SHOT, 40),
                entry(ModItems.CHAIR_CANNON_SHELL, 60),
                new ShopEntry(TMMItems.GRENADE.getDefaultInstance(), 90, ShopEntry.Type.WEAPON),
                new ShopEntry(TMMItems.STICKY_GRENADE.getDefaultInstance(), 120, ShopEntry.Type.WEAPON),
                entry(ModItems.WHEELCHAIR_LOCK, 30)
        );
    }

    private static ShopEntry entry(Item item, int price) {
        return new ShopEntry(item.getDefaultInstance(), price, ShopEntry.Type.TOOL);
    }
}
