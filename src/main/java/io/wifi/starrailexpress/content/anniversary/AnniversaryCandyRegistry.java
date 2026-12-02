/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package io.wifi.starrailexpress.content.anniversary;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.index.TMMItems;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;

import java.util.EnumMap;
import java.util.Map;

/**
 * 注册 11 种周年庆糖果与周年庆糖果盆方块。
 */
public final class AnniversaryCandyRegistry {

    public static final Map<AnniversaryCandyType, Item> CANDIES = new EnumMap<>(AnniversaryCandyType.class);
    public static Block CANDY_BOWL;
    public static Item CANDY_BOWL_ITEM;

    private static boolean registered = false;

    private AnniversaryCandyRegistry() {
    }

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;

        for (AnniversaryCandyType type : AnniversaryCandyType.values()) {
            ResourceLocation id = SRE.id(type.itemId());
            Item item = Registry.register(BuiltInRegistries.ITEM, id, new AnniversaryCandyItem(type));
            CANDIES.put(type, item);
        }

        ResourceLocation bowlId = SRE.id("anniversary_candy_bowl");
        CANDY_BOWL = Registry.register(BuiltInRegistries.BLOCK, bowlId, new AnniversaryCandyBowlBlock());
        BlockItem bowlItem = new BlockItem(CANDY_BOWL, new Item.Properties());
        bowlItem.registerBlocks(Item.BY_BLOCK, bowlItem);
        CANDY_BOWL_ITEM = Registry.register(BuiltInRegistries.ITEM, bowlId, bowlItem);

        ItemGroupEvents.modifyEntriesEvent(TMMItems.CONSUMABLES_GROUP).register(entries -> {
            for (AnniversaryCandyType type : AnniversaryCandyType.values()) {
                entries.accept(CANDIES.get(type));
            }
        });
        ItemGroupEvents.modifyEntriesEvent(TMMItems.DECORATION_GROUP).register(entries -> entries.accept(CANDY_BOWL_ITEM));
        ItemGroupEvents.modifyEntriesEvent(TMMItems.FUNNY_ITEMS_GROUP).register(entries -> {
            entries.accept(CANDY_BOWL_ITEM);
            for (AnniversaryCandyType type : AnniversaryCandyType.values()) {
                entries.accept(CANDIES.get(type));
            }
        });
        ItemGroupEvents.modifyEntriesEvent(TMMItems.SRE_ALL_GROUP).register(entries -> {
            entries.accept(CANDY_BOWL_ITEM);
            for (AnniversaryCandyType type : AnniversaryCandyType.values()) {
                entries.accept(CANDIES.get(type));
            }
        });
    }

    public static Item getCandy(AnniversaryCandyType type) {
        return CANDIES.get(type);
    }
}
