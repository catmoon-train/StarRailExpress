package org.agmas.noellesroles.game.roles.neutral.investor;

import io.wifi.starrailexpress.api.CustomWinnerRoleInterface;
import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.api.RoleTeam;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.cca.SRERoleWorldComponent;
import io.wifi.starrailexpress.content.item.DiscountCouponItem;
import io.wifi.starrailexpress.event.ItemGameplayEvents;
import io.wifi.starrailexpress.event.ShopEvents;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.rules.DropRules;
import io.wifi.starrailexpress.util.ShopEntry;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.game.economy.MoneyFlow;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role_data.neutral.InvestorRoleData;
import org.agmas.noellesroles.role_data.neutral.LeaderRoleData;
import org.agmas.noellesroles.utils.MoneyUtils;
import org.agmas.noellesroles.utils.RoleUtils;

import java.util.ArrayList;
import java.util.List;

/** 投资人：靠双市场股票获利的特殊中立，存活到结算时依附胜者。 */
public class InvestorRole extends NormalRole implements CustomWinnerRoleInterface {
    private static boolean registered;

    public InvestorRole(ResourceLocation identifier, int color, RoleTeam team,
            SRERole.MoodType moodType, int maxSprintTime, boolean canSeeTime) {
        super(identifier, color, team, moodType, maxSprintTime, canSeeTime);
    }

    public static InvestorRoleData data(Player player) {
        return InvestorRoleData.get(player);
    }

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;

        // 所有玩家都能在商店买到股票；投资人（含被招募投资人的领袖）额外获得折扣券。
        ShopEvents.MODIFY_ENTRIES.register((role, player, entries) -> {
            if (player == null) {
                return entries;
            }
            if (isInvestorShopHolder(player)) {
                return shopEntries(player);
            }
            if (entries.stream().anyMatch(entry -> entry.stack().is(ModItems.STOCK))) {
                return entries;
            }
            List<ShopEntry> result = new ArrayList<>(entries);
            result.add(new ShopEntry(ModItems.STOCK.getDefaultInstance(), 100, ShopEntry.Type.TOOL));
            return result;
        });
        // 股票不限制职业；折扣券按券面区分：省钱券仍只有投资人/被招募投资人的领袖能丢，
        // 优惠大师随机发出的溢价券不会被商店消耗，必须让任何职业都能丢掉。
        ItemGameplayEvents.BEFORE_ROLE_DROP.register((player, stack) -> {
            if (stack == null || !isStockOrCoupon(stack) || stack.is(ModItems.STOCK)) {
                return InteractionResult.PASS;
            }
            if (isLossCoupon(stack)) {
                return InteractionResult.SUCCESS;
            }
            return isInvestorShopHolder(player) ? InteractionResult.PASS : InteractionResult.FAIL;
        });
        DropRules.canDrop.add(player -> {
            ItemStack held = player.getMainHandItem();
            return held.is(ModItems.STOCK) || isLossCoupon(held)
                    || (isStockOrCoupon(held) && isInvestorShopHolder(player));
        });
        DiscountCouponItem.couponUseBlocked = InvestorRole::isInvestorShopHolder;
    }

    private static boolean isStockOrCoupon(ItemStack stack) {
        return stack.is(ModItems.STOCK) || stack.is(TMMItems.DISCOUNT_COUPON);
    }

    /** 支付比例不低于原价的折扣券不会被商店自动消耗，属于留着只会占背包的负收益券。 */
    private static boolean isLossCoupon(ItemStack stack) {
        return stack.is(TMMItems.DISCOUNT_COUPON)
                && !DiscountCouponItem.isWorthUsing(DiscountCouponItem.getDiscount(stack));
    }

    /** 投资人本人，或已招募投资人的领袖，都享有投资人商店与投掷权限。 */
    public static boolean isInvestorShopHolder(Player player) {
        if (player == null || player.level() == null) {
            return false;
        }
        SRERole role = SRERoleWorldComponent.KEY.get(player.level()).getRole(player);
        if (role == null) {
            return false;
        }
        if (role.identifier().getPath().equals("investor")) {
            return true;
        }
        if (!role.identifier().getPath().equals("leader")) {
            return false;
        }
        LeaderRoleData leaderData = RoleData.getNullable(LeaderRoleData.class, player);
        return leaderData != null && leaderData.followerRoleIds.contains("investor");
    }

    /** 折扣在 5 折~9.5 折之间按玩家固定，避免客户端预览与服务端发券不一致。 */
    public static List<ShopEntry> shopEntries(Player player) {
        long seed = player == null ? 0L : player.getUUID().getLeastSignificantBits();
        int discount = 50 + 5 * RandomSource.create(seed).nextInt(10);
        List<ShopEntry> entries = new ArrayList<>();
        entries.add(new ShopEntry(ModItems.STOCK.getDefaultInstance(), 100, ShopEntry.Type.TOOL));
        entries.add(new ShopEntry(DiscountCouponItem.create(discount), 150, ShopEntry.Type.TOOL));
        return entries;
    }

    @Override
    public List<ShopEntry> getShopEntries() {
        return shopEntries(null);
    }

    @Override
    public void onFinishQuest(Player player, String quest) {
        super.onFinishQuest(player, quest);
        if (player instanceof ServerPlayer serverPlayer) {
            // 通用任务奖励已发 50，这里只补 25，使投资人每次完成任务总计 75。
            MoneyFlow.recordIncome(serverPlayer, MoneyFlow.IncomeType.TASK, 25);
            MoneyUtils.addToBalance(serverPlayer, 25);
        }
    }

    @Override
    public boolean didPlayerWin(ServerPlayer player, boolean original, GameUtils.WinStatus winStatus) {
        if (winStatus == GameUtils.WinStatus.NONE || winStatus == GameUtils.WinStatus.NOT_MODIFY) {
            return original;
        }
        return GameUtils.isPlayerAliveAndSurvival(player) || original;
    }

    /** 股票页只做三类动作：请求快照、买入、卖出；价格与余额全部由服务端判定。 */
    public static void handleStockAction(ServerPlayer player, int action, int market) {
        InvestorRoleData data = data(player);
        if (data == null || !GameUtils.isGameStarted || !GameUtils.isPlayerAliveAndSurvival(player)) {
            return;
        }
        if (action == 0) {
            data.syncTo(player);
            return;
        }
        boolean ok = action == 1 ? data.buy(player, market) : action == 2 && data.sell(player, market);
        if (!ok) {
            player.displayClientMessage(Component.translatable(action == 1
                    ? "message.noellesroles.investor.buy_failed" : "message.noellesroles.investor.sell_failed")
                    .withStyle(ChatFormatting.RED), true);
            return;
        }
        // 与完成小游戏任务点任务时一致的成功音效
        RoleUtils.playSound(player, SoundEvents.PLAYER_LEVELUP, SoundSource.BLOCKS, 0.8F, 1.2F);
    }
}
