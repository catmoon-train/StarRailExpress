package org.agmas.noellesroles.game.modes.breach;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import org.agmas.noellesroles.Noellesroles;

public final class BreachItems {
    public static final Item BLADE = new Item(new Item.Properties().stacksTo(1));

    static void register() {
        Registry.register(BuiltInRegistries.ITEM, Noellesroles.id("breach_blade"), BLADE);
    }
}
