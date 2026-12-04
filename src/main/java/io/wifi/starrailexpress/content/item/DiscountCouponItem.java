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

package io.wifi.starrailexpress.content.item;

import io.wifi.starrailexpress.index.SREDataComponentTypes;
import io.wifi.starrailexpress.index.TMMItems;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.Predicate;

/**
 * 折扣券：在 {@code LimitedInventoryScreen} 的商店购买金币商品时自动消耗一张，
 * 按券面折扣降低本次购买需要支付的金币（结算见 {@code SREPlayerShopComponent#tryBuy}）。
 *
 * <p>折扣值存放在 {@link SREDataComponentTypes#DISCOUNT} 数据组件上，
 * 含义是「需要支付的价格百分比」：50 = 5 折、95 = 95 折、130 = 13 折（比原价更贵），
 * 默认 {@link #DEFAULT_DISCOUNT}（5 折）。不同折扣的券因为组件不同不会堆叠在一起。</p>
 *
 * <p>只有真正便宜的券（支付比例 {@code < 100}）会被商店自动使用；{@code >= 100} 的券
 * （「优惠大师」修饰符有概率发到）不会自动消耗，可以直接丢出去。</p>
 */
public class DiscountCouponItem extends Item {
    /** 默认折扣：支付 50%，即 5 折。 */
    public static final int DEFAULT_DISCOUNT = 50;
    /** 「优惠大师」随机券的最低支付比例（5 折）。 */
    public static final int MIN_RANDOM_DISCOUNT = 50;
    /** 「优惠大师」随机券的最高支付比例（15 折，比原价更贵）。 */
    public static final int MAX_RANDOM_DISCOUNT = 150;
    /** 「优惠大师」随机券的档位粒度（5% 一档，即 0.5 折）。 */
    public static final int RANDOM_DISCOUNT_STEP = 5;
    /** 返回 true 时该玩家完全不消耗折扣券；业务模块可按需注册职业规则。 */
    public static Predicate<Player> couponUseBlocked = player -> false;

    public DiscountCouponItem(Properties properties) {
        super(properties);
    }

    /** 创建一张指定折扣的折扣券（{@code discount} 为支付百分比，会被夹到 1~200）。 */
    public static ItemStack create(int discount) {
        ItemStack stack = new ItemStack(TMMItems.DISCOUNT_COUPON);
        stack.set(SREDataComponentTypes.DISCOUNT, clamp(discount));
        return stack;
    }

    /** 创建一张随机折扣券：支付比例在 {@link #MIN_RANDOM_DISCOUNT}~{@link #MAX_RANDOM_DISCOUNT} 之间按 5% 一档随机。 */
    public static ItemStack randomCoupon(net.minecraft.util.RandomSource random) {
        int steps = (MAX_RANDOM_DISCOUNT - MIN_RANDOM_DISCOUNT) / RANDOM_DISCOUNT_STEP + 1;
        return create(MIN_RANDOM_DISCOUNT + RANDOM_DISCOUNT_STEP * random.nextInt(steps));
    }

    public static int clamp(int discount) {
        return Math.max(1, Math.min(200, discount));
    }

    /** 读取券面折扣（支付百分比）；不是折扣券则返回 100（不打折）。 */
    public static int getDiscount(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !(stack.getItem() instanceof DiscountCouponItem)) {
            return 100;
        }
        Integer value = stack.get(SREDataComponentTypes.DISCOUNT);
        return value == null ? DEFAULT_DISCOUNT : clamp(value);
    }

    /** 这张券是不是真的能省钱（支付比例小于原价）。 */
    public static boolean isWorthUsing(int discount) {
        return clamp(discount) < 100;
    }

    /**
     * 把「支付百分比」换算成中文习惯的「折」数文字：50 → "5"，95 → "9.5"，100 → "10"，150 → "15"。
     * 整数折不带小数点，非整数折保留一位小数。
     */
    public static String formatZhe(int discount) {
        double zhe = clamp(discount) / 10.0;
        if (zhe == Math.rint(zhe)) {
            return Integer.toString((int) zhe);
        }
        return String.valueOf(Math.round(zhe * 10.0) / 10.0);
    }

    /** 按折扣计算折后价：向下取整（对玩家有利），最低为 0。 */
    public static int applyDiscount(int price, int discount) {
        if (price <= 0) {
            return 0;
        }
        return (int) ((long) price * clamp(discount) / 100L);
    }

    /**
     * 在玩家背包（主背包 + 副手等全部槽位）里找出真正能省钱的、折扣力度最大（支付比例最小）的一张折扣券。
     *
     * <p>刻意跳过 {@code >= 100} 的券（原价 / 溢价券）：这类券由「优惠大师」随机产出，
     * 自动消耗只会让玩家多花钱，留着或丢掉更合理。</p>
     *
     * @return 背包里那张券的<b>实时引用</b>（可直接 {@code shrink} 消耗），没有可用券则返回 {@code null}
     */
    @Nullable
    public static ItemStack findBestCoupon(Player player) {
        if (player == null || couponUseBlocked.test(player)) {
            return null;
        }
        ItemStack best = null;
        int bestRate = 100;
        var inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (stack.isEmpty() || !(stack.getItem() instanceof DiscountCouponItem)) {
                continue;
            }
            int rate = getDiscount(stack);
            if (rate < bestRate) {
                bestRate = rate;
                best = stack;
            }
        }
        return best;
    }

    @Override
    public boolean isFoil(@Nullable ItemStack stack) {
        return true;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        // 同时传入「折数」与「支付百分比」：中文用「X 折」，英文用「pay N%」，各语言文件按需取用
        int rate = getDiscount(stack);
        String zhe = formatZhe(rate);
        if (rate < 100) {
            tooltip.add(Component.translatable("tooltip.starrailexpress.discount_coupon.rate", zhe, rate)
                    .withStyle(ChatFormatting.GOLD));
        } else if (rate == 100) {
            tooltip.add(Component.translatable("tooltip.starrailexpress.discount_coupon.neutral", zhe, rate)
                    .withStyle(ChatFormatting.GRAY));
        } else {
            tooltip.add(Component.translatable("tooltip.starrailexpress.discount_coupon.surcharge", zhe, rate)
                    .withStyle(ChatFormatting.RED));
        }
        tooltip.add(Component.translatable("tooltip.starrailexpress.discount_coupon.desc")
                .withStyle(ChatFormatting.GRAY));
    }
}
