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

package org.agmas.noellesroles.role.vigilante;

import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.util.SREItemUtils;
import io.wifi.starrailexpress.util.ShopEntry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import org.agmas.noellesroles.game.modes.biohazard.combat.BiohazardGunSpec;
import org.agmas.noellesroles.game.modes.biohazard.content.BioGunItem;
import org.agmas.noellesroles.game.modes.biohazard.content.BiohazardItems;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.utils.TestRoleHelper;
import org.agmas.noellesroles.vehicle.VehicleModel;
import org.agmas.noellesroles.vehicle.VehicleSpec;
import org.agmas.noellesroles.vehicle.Vehicles;

import java.util.ArrayList;
import java.util.List;

/**
 * 空军（警长阵营·特殊警长）。
 *
 * <ul>
 * <li>开局自带一架直升机（现成救援直升机，血量下调为 {@link #HELICOPTER_HEALTH}）。</li>
 * <li>商店：战术冲锋枪 100、反器材重狙 350、直升机 275（三者背包内已有则不可再买）、油桶 125。</li>
 * <li>战术冲锋枪 / 反器材重狙就是 {@code BiohazardGunSpec.AIRFORCE_SMG} / {@code AIRFORCE_AMR}：
 * 开火模式、瞄准、换弹、音效、模型与生化模式的 MP-X / AMR-50 完全同款（左键开火、右键瞄准），
 * 只有弹匣、射速、换弹、伤害、贯穿按空军面板生效。</li>
 * <li>死亡时两把枪都会掉落为左轮手枪（见 {@code NRDeathEvents#dropRoleSpecificItems}）。</li>
 * </ul>
 */
public class AirForceRole extends NormalRole {

    /** 商店：战术冲锋枪价格。 */
    public static final int SMG_PRICE = 100;
    /** 商店：反器材重狙价格。 */
    public static final int AMR_PRICE = 350;
    /** 商店：直升机价格。 */
    public static final int HELICOPTER_PRICE = 275;
    /** 商店：油桶价格。 */
    public static final int FUEL_CAN_PRICE = 125;
    /** 空军直升机的血量（在现成救援直升机基础上做的平衡性下调）。 */
    public static final int HELICOPTER_HEALTH = 180;

    public AirForceRole(ResourceLocation identifier, int color, boolean isInnocent, boolean canUseKiller,
            SRERole.MoodType moodType, int maxSprintTime, boolean canSeeTime) {
        super(identifier, color, isInnocent, canUseKiller, moodType, maxSprintTime, canSeeTime);
        // 空军是新加入的职业，标记为测试中职业
        TestRoleHelper.markAsTestRole(this);
    }

    /** 空军的制式枪械道具：直接取现成的生化枪械物品，按空军面板装满弹匣。 */
    public static ItemStack gunStack(BiohazardGunSpec spec) {
        ItemStack stack = BiohazardItems.itemForGun(spec).getDefaultInstance();
        BioGunItem.initStack(stack, spec);
        return stack;
    }

    /** 空军的直升机道具：现成的救援直升机（HELICOPTER），血量下调为 {@link #HELICOPTER_HEALTH}。 */
    public static ItemStack helicopterStack() {
        VehicleSpec spec = new VehicleSpec(VehicleModel.HELICOPTER);
        spec.set(VehicleSpec.Setting.HEALTH, HELICOPTER_HEALTH);
        return Vehicles.card(spec);
    }

    /** 判断某个物品堆是不是直升机道具（车型为 HELICOPTER 的载具卡）。 */
    public static boolean isHelicopter(ItemStack stack) {
        if (!stack.is(Vehicles.CARD)) {
            return false;
        }
        VehicleSpec spec = VehicleSpec.read(
                stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag());
        return spec.model() == VehicleModel.HELICOPTER;
    }

    /** 背包里是否已经有直升机道具。 */
    public static boolean hasHelicopter(Player player) {
        return SREItemUtils.countItem(player, AirForceRole::isHelicopter) > 0;
    }

    @Override
    public List<ItemStack> getDefaultItems() {
        return List.of(helicopterStack());
    }

    @Override
    public List<ShopEntry> getShopEntries() {
        List<ShopEntry> shop = new ArrayList<>();
        shop.add(uniqueWeapon(BiohazardGunSpec.AIRFORCE_SMG, SMG_PRICE));
        shop.add(uniqueWeapon(BiohazardGunSpec.AIRFORCE_AMR, AMR_PRICE));
        shop.add(new ShopEntry(helicopterStack(), HELICOPTER_PRICE, ShopEntry.Type.TOOL) {
            @Override
            public boolean canBuy(Player player) {
                return super.canBuy(player) && !hasHelicopter(player);
            }

            @Override
            public boolean onBuy(Player player) {
                return SREItemUtils.insertOrDropItem(player, helicopterStack());
            }
        });
        shop.add(new ShopEntry(ModItems.FUEL_CAN.getDefaultInstance(), FUEL_CAN_PRICE, ShopEntry.Type.TOOL));
        return shop;
    }

    /** 只能持有一件的制式枪械条目：背包内已有同款就不再出售。 */
    private static ShopEntry uniqueWeapon(BiohazardGunSpec spec, int price) {
        Item item = BiohazardItems.itemForGun(spec);
        return new ShopEntry(gunStack(spec), price, ShopEntry.Type.WEAPON) {
            @Override
            public boolean canBuy(Player player) {
                return super.canBuy(player) && SREItemUtils.countItem(player, item) <= 0;
            }

            @Override
            public boolean onBuy(Player player) {
                return SREItemUtils.insertOrDropItem(player, gunStack(spec));
            }
        };
    }
}
