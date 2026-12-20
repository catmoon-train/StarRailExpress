package org.agmas.noellesroles.game.roles.innocence.auto_mechanic;

import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.DynamicShopComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.util.ShopEntry;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.agmas.harpymodloader.modifiers.SREModifier;
import org.agmas.noellesroles.content.entity.WheelchairEntity;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.utils.TestRoleHelper;
import org.agmas.noellesroles.wheelchair.ModularChairItem;
import org.agmas.noellesroles.wheelchair.ModularWheelchairEntity;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public final class AutoMechanicRole extends NormalRole {
    /** 「可改装轮椅」一局最多可购买的次数。 */
    public static final int MODULAR_CHAIR_PURCHASE_LIMIT = 3;
    /** 「两轮车架」一局最多可购买的次数。 */
    public static final int BICYCLE_FRAME_PURCHASE_LIMIT = 3;

    public AutoMechanicRole(ResourceLocation id) {
        super(id, 0x537F9B, true, false, MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false);
        setPassiveIncome(true);
        // 汽车修理工是新加入的职业，标记为测试中职业
        TestRoleHelper.markAsTestRole(this);
    }

    @Override
    public void onAssignedModifiers(ServerPlayer player, Set<SREModifier> modifiers) {
        modifiers.add(SEModifiers.MAGNATE);
        modifiers.add(SEModifiers.TASKMASTER);
    }

    @Override
    public List<ItemStack> getDefaultItems() {
        return List.of(ModItems.WHEELCHAIR_LOCK.getDefaultInstance(), ModItems.WHEELCHAIR.getDefaultInstance());
    }

    @Override
    public List<ShopEntry> getShopEntries() {
        var entries = new ArrayList<>(List.of(
                entry(ModItems.WHEELCHAIR_WARRANTY, 50),
                limitedEntry(ModItems.MODULAR_CHAIR, 25, MODULAR_CHAIR_PURCHASE_LIMIT,
                        "message.noellesroles.auto_mechanic.modular_chair_limit"),
                limitedEntry(ModItems.BICYCLE_FRAME, 25, BICYCLE_FRAME_PURCHASE_LIMIT,
                        "message.noellesroles.auto_mechanic.bicycle_frame_limit"),
                entry(ModItems.CHAIR_BUDGET_WHEEL, 25),
                entry(ModItems.CHAIR_WHEEL, 50),
                entry(ModItems.CHAIR_ADVANCED_WHEEL, 75),
                entry(ModItems.CHAIR_TRACK, 75),
                entry(ModItems.CHAIR_HUB_BEARING, 50),
                entry(ModItems.CHAIR_SINGLE_HUB_BEARING, 50),
                entry(ModItems.CHAIR_4WD_SINGLE_HUB_BEARING, 50),
                entry(ModItems.CHAIR_BICYCLE_HUB, 50),
                entry(ModItems.CHAIR_RIGID_BEARING, 50),
                entry(ModItems.CHAIR_DIFFERENTIAL_BEARING, 75),
                entry(ModItems.CHAIR_SLEW_BEARING, 100),
                entry(ModItems.CHAIR_BUDGET_SEAT, 25),
                entry(ModItems.CHAIR_BICYCLE_SEAT, 25),
                entry(ModItems.CHAIR_SEAT, 75)));
        entries.addAll(warrantyModuleEntries());
        entries.add(entry(ModItems.CHAIR_LEAD_SHOT, 50));
        entries.add(entry(ModItems.WHEELCHAIR_LOCK, 50));
        return List.copyOf(entries);
    }

    static List<ShopEntry> warrantyModuleEntries() {
        return List.of(
                entry(ModItems.CHAIR_LAMP, 50),
                entry(ModItems.CHAIR_BATTERY, 75),
                entry(ModItems.CHAIR_DOCK, 100),
                entry(ModItems.CHAIR_DOCK_EXTENDED, 125),
                entry(ModItems.CHAIR_MOTOR, 125),
                entry(ModItems.CHAIR_CARGO, 150),
                entry(ModItems.CHAIR_CANNON, 200),
                entry(ModItems.CHAIR_GRAPPLE, 150),
                entry(ModItems.CHAIR_SHOCK_GUN, 175));
    }

    @Override
    public InteractionResult rightClickEntity(Player player, Entity target) {
        if (!(target instanceof WheelchairEntity wheelchair) || target instanceof ModularWheelchairEntity
                || player.getMainHandItem().is(ModItems.WHEELCHAIR_LOCK)
                || !player.isAlive() || !GameUtils.isGameRunning(player) || !GameUtils.isPlayerAliveAndSurvival(player)
                || player.hasEffect(ModEffects.SKILL_BANED) || player.hasEffect(ModEffects.SKILL_FREEZED)) {
            return InteractionResult.PASS;
        }
        if (!player.level().isClientSide) {
            if (!wheelchair.requireLockAccess(player)) return InteractionResult.CONSUME;
            if (!wheelchair.getPassengers().isEmpty()) {
                player.displayClientMessage(Component.translatable("message.noellesroles.warranty.chair_occupied"), true);
            } else if (!ModularChairItem.convert(wheelchair)) {
                player.displayClientMessage(Component.translatable("message.noellesroles.warranty.conversion_failed"), true);
            }
        }
        return InteractionResult.sidedSuccess(player.level().isClientSide);
    }

    /**
     * 带「每局购买次数上限」的商品条目（可改装轮椅、两轮车架等）。
     *
     * <p>购买次数记在 {@link DynamicShopComponent} 的「每局商品购买次数」里（开局 / 局末统一清空，
     * 与其它商品的涨价 / 降价计数共用同一份数据，按商品价格键区分）；达到上限后购买直接失败并给出原因提示，
     * 不会扣款也不会消耗折扣券（扣款发生在 {@code onBuy} 成功之后）。</p>
     *
     * @param maxPurchases    一局最多可购买次数
     * @param limitMessageKey 达到上限时的失败原因翻译键，接受一个「每局上限次数」参数
     */
    private static ShopEntry limitedEntry(Item item, int price, int maxPurchases, String limitMessageKey) {
        return new ShopEntry(item.getDefaultInstance(), price, ShopEntry.Type.TOOL) {
            @Override
            public boolean canBuy(Player player) {
                if (purchasedCount(player) >= maxPurchases) {
                    setFailedMessage(Component.translatable(limitMessageKey, maxPurchases));
                    return false;
                }
                return super.canBuy(player);
            }

            @Override
            public boolean onBuy(Player player) {
                if (!super.onBuy(player)) {
                    return false;
                }
                // 只有真的放进背包才计入次数：背包已满导致购买失败时不算买过。
                if (!player.level().isClientSide()) {
                    DynamicShopComponent.KEY.get(player).recordPurchase(priceKey());
                }
                return true;
            }

            private String priceKey() {
                return DynamicShopComponent.keyOf(this.stack());
            }

            private int purchasedCount(Player player) {
                return DynamicShopComponent.KEY.get(player).getPurchaseCount(priceKey());
            }
        };
    }

    private static ShopEntry entry(Item item, int price) {
        return new ShopEntry(item.getDefaultInstance(), price, ShopEntry.Type.TOOL);
    }
}
