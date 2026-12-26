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

package io.wifi.starrailexpress.client.util;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.customitem.CustomItemLoader;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.game.ShopContent;
import io.wifi.starrailexpress.util.ShopEntry;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.agmas.noellesroles.init.RoleInitialItems;
import org.agmas.noellesroles.init.RoleShopHandler;
import org.agmas.noellesroles.utils.RoleUtils;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 物品 → 商店职业 / 开局发放职业。随 {@link RoleShopHandler#shopRegister()} 版本号重建。
 *
 * <p>所有自定义列车物品共用同一个注册物品，只有配置里的 id 不同，所以索引键是
 * 「物品 + 自定义列车物品 id」（见 {@link Key}）：不同 id 的商店 / 初始物品来源互不混淆，
 * 不会把一堆自定义物品的来源全堆到同一个 {@code custom_item} 物品下。
 */
public final class ShopItemTooltipIndex {
    /** 物品索引键：物品本体 + 自定义列车物品 id（非自定义列车物品的空串）。 */
    private record Key(Item item, String customId) {
    }

    private static long builtVersion = -1;
    private static Map<Key, List<SRERole>> shopRolesByItem = Map.of();
    private static Map<Key, List<SRERole>> startRolesByItem = Map.of();

    private ShopItemTooltipIndex() {
    }

    /** 按物品本体查询；自定义列车物品必须用 {@link #rolesFor(ItemStack)}（要带上 id）。 */
    public static List<SRERole> rolesFor(Item item) {
        return lookupAfterBuild(item, "", true);
    }

    public static List<SRERole> startingRolesFor(Item item) {
        return lookupAfterBuild(item, "", false);
    }

    /** 按物品栈查询（自定义列车物品按栈上的 id 区分）。 */
    public static List<SRERole> rolesFor(ItemStack stack) {
        return lookupAfterBuild(stack, true);
    }

    public static List<SRERole> startingRolesFor(ItemStack stack) {
        return lookupAfterBuild(stack, false);
    }

    private static List<SRERole> lookupAfterBuild(ItemStack stack, boolean shop) {
        if (stack == null || stack.isEmpty()) {
            return List.of();
        }
        return lookupAfterBuild(stack.getItem(), CustomItemLoader.getCustomItemId(stack), shop);
    }

    private static List<SRERole> lookupAfterBuild(Item item, String customId, boolean shop) {
        if (item == null || item == Items.AIR) {
            return List.of();
        }
        ensureBuilt();
        List<SRERole> roles = (shop ? shopRolesByItem : startRolesByItem)
                .get(new Key(item, customId == null ? "" : customId));
        return roles == null ? List.of() : roles;
    }

    private static void ensureBuilt() {
        long version = RoleShopHandler.shopVersion;
        if (builtVersion == version && (!shopRolesByItem.isEmpty() || !startRolesByItem.isEmpty())) {
            return;
        }
        builtVersion = version;
        Map<Key, List<SRERole>> shop = new HashMap<>();
        Map<Key, List<SRERole>> start = new HashMap<>();
        for (SRERole role : TMMRoles.ROLES.values()) {
            if (role == null) {
                continue;
            }
            indexShop(role, shop);
            indexStarting(role, start);
        }
        sortRoles(shop);
        sortRoles(start);
        shopRolesByItem = shop;
        startRolesByItem = start;
    }

    private static void indexShop(SRERole role, Map<Key, List<SRERole>> target) {
        List<ShopEntry> entries;
        try {
            entries = ShopContent.getShopEntries(role, null);
        } catch (Exception ignored) {
            return;
        }
        if (entries == null || entries.isEmpty()) {
            return;
        }
        for (ShopEntry entry : entries) {
            if (entry == null) {
                continue;
            }
            ItemStack stack;
            try {
                stack = entry.stack();
            } catch (Exception ignored) {
                continue;
            }
            addRole(target, stack, role);
        }
    }

    private static void indexStarting(SRERole role, Map<Key, List<SRERole>> target) {
        List<ItemStack> items;
        try {
            items = RoleInitialItems.getInitialItemsForRole(role);
        } catch (Exception ignored) {
            return;
        }
        if (items == null || items.isEmpty()) {
            return;
        }
        for (ItemStack stack : items) {
            addRole(target, stack, role);
        }
    }

    private static void addRole(Map<Key, List<SRERole>> target, ItemStack stack, SRERole role) {
        if (stack == null || stack.isEmpty()) {
            return;
        }
        Item item = stack.getItem();
        if (item == Items.AIR || item == Items.BARRIER) {
            return;
        }
        // 自定义列车物品按栈上的 id 区分（非自定义列车物品的 id 为空串）
        Key key = new Key(item, CustomItemLoader.getCustomItemId(stack));
        List<SRERole> list = target.computeIfAbsent(key, unused -> new ArrayList<>());
        if (!list.contains(role)) {
            list.add(role);
        }
    }

    private static void sortRoles(Map<Key, List<SRERole>> map) {
        Comparator<SRERole> byName = Comparator.comparing(
                role -> RoleUtils.getRoleName(role).getString(), String.CASE_INSENSITIVE_ORDER);
        for (List<SRERole> list : map.values()) {
            list.sort(byName);
        }
    }
}
