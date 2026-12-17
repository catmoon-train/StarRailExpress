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

package org.agmas.noellesroles.content.item;

import io.wifi.starrailexpress.cca.DynamicShopComponent;
import io.wifi.starrailexpress.util.ShopEntry;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.init.ModItems;
import org.jetbrains.annotations.NotNull;

/**
 * 阴谋书页的动态商店条目（阴谋家专属）：每次购买后降价，达到最低价后维持不变。
 *
 * <ul>
 * <li>基础价 {@link #BASE_PRICE}（100 金币）；</li>
 * <li>每次购买后降价 {@link #PRICE_STEP}（10 金币），因此依次为 100 → 90 → 80；</li>
 * <li>降价 {@link #MAX_PRICE_CHANGES} 次后冻结在最低价 {@link #MIN_PRICE}（80 金币）。</li>
 * </ul>
 *
 * <p>
 * 已购买次数写入玩家的 {@link DynamicShopComponent}，下一次的实际扣费价由
 * {@code DynamicShopComponent#effectivePrice} 结算，商店 UI 也会显示同样的价格。
 * 写法对齐 {@link SteppedPriceShopEntry}（更夫的锣 / 梆、裁缝的毛线球）与
 * {@link io.wifi.starrailexpress.game.KillerKnifeShopEntry}（杀手刀的二次购买折扣），
 * 只是方向为降价并带最低价上限。
 */
public class ConspiracyPageShopEntry extends ShopEntry {

    /** 基础价格（金币）。 */
    public static final int BASE_PRICE = 100;
    /** 每次购买后降低的价格（金币）。 */
    public static final int PRICE_STEP = 10;
    /** 最低价格（金币）。 */
    public static final int MIN_PRICE = 80;
    /** 最多降价次数：达到后价格冻结在最低价（100 → 90 → 80）。 */
    private static final int MAX_PRICE_CHANGES = (BASE_PRICE - MIN_PRICE) / PRICE_STEP;

    public ConspiracyPageShopEntry() {
        super(ModItems.CONSPIRACY_PAGE.getDefaultInstance(), BASE_PRICE, Type.TOOL);
    }

    @Override
    public boolean onBuy(@NotNull Player player) {
        boolean success = super.onBuy(player);
        if (!success) {
            return false;
        }
        DynamicShopComponent dynamicShop = DynamicShopComponent.KEY.get(player);
        // 价格键按物品栈区分（自定义列车物品用其自定义 id），降价只影响这一件商品
        String pageKey = DynamicShopComponent.keyOf(this.stack());
        // 已购买次数（含本次）
        int purchases = dynamicShop.recordPurchase(pageKey);
        // 下一次购买的价格：basePrice - PRICE_STEP × 已购买次数，且最多只降 MAX_PRICE_CHANGES 次
        dynamicShop.setSteppedPrice(pageKey, BASE_PRICE, PRICE_STEP, false, purchases, MAX_PRICE_CHANGES);
        return true;
    }
}
