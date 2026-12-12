package io.wifi.starrailexpress.game.modes.funny.wheelchair_war;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import io.wifi.starrailexpress.index.TMMItems;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.ModDataComponentTypes;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.wheelchair.ChairCatalog;
import org.agmas.noellesroles.wheelchair.ModularChairItem;

/**
 * 物品配重查询与 ItemStack <-> JSON 编解码工具。
 */
public final class WheelchairWarItemWeights {
    private WheelchairWarItemWeights() {
    }

    public static int getWeight(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return 1;
        }
        var module = stack.get(ModDataComponentTypes.CHAIR_MODULE);
        if (module != null) {
            var def = ChairCatalog.INSTANCE.definitions.get(module.type());
            if (def != null) {
                return Math.max(1, def.weight());
            }
        }
        Item item = stack.getItem();
        if (item == ModItems.FOUR_WHEEL_CHASSIS) {
            return 6;
        }
        if (item instanceof ModularChairItem) {
            return 4;
        }
        if (item == TMMItems.GRENADE || item == TMMItems.STICKY_GRENADE) {
            return 2;
        }
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
        String path = id.getPath();
        return switch (path) {
            case "chair_track", "chair_4wd_track" -> 4;
            case "chair_cargo", "chair_4wd_cargo", "chair_cannon", "chair_grapple", "chair_shock_gun" -> 3;
            case "chair_battery", "chair_motor", "chair_dock", "chair_dock_extended", "chair_wheel",
                 "chair_budget_wheel", "chair_advanced_wheel", "chair_4wd_wheel" -> 2;
            case "chair_four_seat_body" -> 8;
            default -> 1;
        };
    }

    public static String serializeStack(ItemStack stack, HolderLookup.Provider registries) {
        if (stack == null || stack.isEmpty() || registries == null) {
            return "";
        }
        try {
            var ops = registries.createSerializationContext(JsonOps.INSTANCE);
            return ItemStack.CODEC.encodeStart(ops, stack)
                    .result()
                    .map(JsonElement::toString)
                    .orElse("");
        } catch (Exception ignored) {
            return "";
        }
    }

    public static ItemStack deserializeStack(StashGridItem entry, HolderLookup.Provider registries) {
        if (entry == null || entry.itemId().isEmpty()) {
            return ItemStack.EMPTY;
        }
        if (entry.stackJson() != null && !entry.stackJson().isEmpty() && registries != null) {
            try {
                JsonElement json = JsonParser.parseString(entry.stackJson());
                var ops = registries.createSerializationContext(JsonOps.INSTANCE);
                ItemStack decoded = ItemStack.CODEC.parse(ops, json).result().orElse(ItemStack.EMPTY);
                if (!decoded.isEmpty()) {
                    decoded.setCount(Math.max(1, entry.count()));
                    return decoded;
                }
            } catch (Exception ignored) {
            }
        }
        ResourceLocation id = ResourceLocation.tryParse(entry.itemId());
        if (id == null) {
            return ItemStack.EMPTY;
        }
        Item item = BuiltInRegistries.ITEM.get(id);
        if (item == net.minecraft.world.item.Items.AIR) {
            return ItemStack.EMPTY;
        }
        return new ItemStack(item, Math.max(1, entry.count()));
    }
}
