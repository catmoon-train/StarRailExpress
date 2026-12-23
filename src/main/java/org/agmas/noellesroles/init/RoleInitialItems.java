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

package org.agmas.noellesroles.init;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.index.TMMItems;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.Unbreakable;

import org.agmas.noellesroles.game.roles.shinjuku.ShinjukuWeapons;
import org.agmas.noellesroles.role.ModMeetingRoles;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role.TraitorAndModifiers;
import org.agmas.noellesroles.role.bouns.BounsRoles;
import org.agmas.noellesroles.role.touhou.THRedHouseRoles;
import org.agmas.noellesroles.utils.MCItemsUtils;
import pro.fazeclan.river.stupid_express.constants.SEItems;
import pro.fazeclan.river.stupid_express.constants.SERoles;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

public class RoleInitialItems {
    public static final Map<SRERole, List<Supplier<ItemStack>>> INITIAL_ITEMS_MAP = new HashMap<>();

    /**
     * 获取指定角色的初始物品列表
     * 
     * @param role 角色
     * @return 初始物品列表
     */
    public static List<ItemStack> getInitialItemsForRole(SRERole role, Player player) {
        List<ItemStack> result = new ArrayList<>();
        List<Supplier<ItemStack>> itemSuppliers = RoleInitialItems.INITIAL_ITEMS_MAP.get(role);
        if (itemSuppliers != null) {
            for (Supplier<ItemStack> itemSupplier : itemSuppliers) {
                ItemStack itemStack = itemSupplier.get();
                if (itemStack != null && !itemStack.isEmpty()) {
                    result.add(normalizeInitialItemForRole(role, itemStack));
                }
            }
        }
        return result;
    }

    /**
     * 为玩家添加指定角色的初始物品
     * 优先从 INITIAL_ITEMS_MAP 获取，若没有则回退到 role.getDefaultItems()
     * （自定义职业的初始物品通过 getDefaultItems() 返回）
     * 
     * @param player 玩家
     * @param role   角色
     */
    public static void addInitialItemsForRole(Player player, SRERole role) {
        if (role == null) {
            return;
        }
        if (role == ModRoles.SUKUNA || role == ModRoles.GOJO) {
            // 返车也走同一发放入口，不重复给武器，不覆盖已有冷却或误杀处置。
            if (player instanceof ServerPlayer serverPlayer) ShinjukuWeapons.equip(serverPlayer);
            return;
        }
        List<Supplier<ItemStack>> itemSuppliers = RoleInitialItems.INITIAL_ITEMS_MAP.get(role);
        if (itemSuppliers != null) {
            for (Supplier<ItemStack> itemSupplier : itemSuppliers) {
                ItemStack itemStack = itemSupplier.get();
                if (itemStack != null && !itemStack.isEmpty()) {
                    MCItemsUtils.insertStackInFreeSlot(player, normalizeInitialItemForRole(role, itemStack));
                }
            }
        } else {
            // 静态 Map 中没有此角色 → 回退到 getDefaultItems()（自定义职业走这条路）
            List<ItemStack> defaultItems = role.getDefaultItems();
            if (defaultItems != null) {
                for (ItemStack stack : defaultItems) {
                    if (stack != null && !stack.isEmpty()) {
                        MCItemsUtils.insertStackInFreeSlot(player, normalizeInitialItemForRole(role, stack));
                    }
                }
            }
        }
    }

    public static ArrayList<ItemStack> getInitialItemsForRole(SRERole role) {
        ArrayList<ItemStack> result = new ArrayList<>();
        List<Supplier<ItemStack>> itemSuppliers = RoleInitialItems.INITIAL_ITEMS_MAP.get(role);
        if (itemSuppliers != null) {
            for (Supplier<ItemStack> itemSupplier : itemSuppliers) {
                ItemStack itemStack = itemSupplier.get();
                if (itemStack != null && !itemStack.isEmpty()) {
                    result.add(itemStack.copy());
                }
            }
        } else {
            // 静态 Map 中没有此角色 → 回退到 getDefaultItems()（自定义职业走这条路）
            List<ItemStack> defaultItems = role.getDefaultItems();
            if (defaultItems != null) {
                for (var i : defaultItems) {
                    if (i != null && !i.isEmpty()) {
                        result.add(i.copy());
                    }
                }
            }
        }
        return result;
    }

    private static ItemStack normalizeInitialItemForRole(SRERole role, ItemStack stack) {
        return stack.copy();
    }

    /**
     * 初始化初始物品映射，职业的初始物品加在这里。
     */
    public static void initializeInitialItems() {
        INITIAL_ITEMS_MAP.clear();
        INITIAL_ITEMS_MAP.put(ModRoles.SUKUNA, List.of(ModItems.SUKUNA_DISMANTLE::getDefaultInstance));
        INITIAL_ITEMS_MAP.put(ModRoles.GOJO, List.of(ModItems.GOJO_RED::getDefaultInstance));

        {
            // baseball
            List<Supplier<ItemStack>> items = new ArrayList<>();
            items.add(() -> TMMItems.BAT.getDefaultInstance());
            INITIAL_ITEMS_MAP.put(BounsRoles.BASEBALL_PLAYER, items);
        }
        {
            // 最好的小脑
            List<Supplier<ItemStack>> items = new ArrayList<>();
            items.add(() -> TMMItems.GRENADE.getDefaultInstance());
            INITIAL_ITEMS_MAP.put(BounsRoles.BEST_VIGILANTE, items);
        }
        {
            // FURANDORU
            List<Supplier<ItemStack>> items = new ArrayList<>();
            items.add(() -> TMMItems.CROWBAR.getDefaultInstance());
            INITIAL_ITEMS_MAP.put(THRedHouseRoles.FURANDORU, items);
        }

        {
            // JOJO
            List<Supplier<ItemStack>> items = new ArrayList<>();
            items.add(() -> FunnyItems.BOWEN_BADGE.getDefaultInstance());
            INITIAL_ITEMS_MAP.put(ModRoles.JOJO, items);
        }

        {
            // 里昂 - 左轮手枪（死亡时掉落；草药为自定义物品，不随手枪一起掉落）
            List<Supplier<ItemStack>> items = new ArrayList<>();
            items.add(() -> TMMItems.REVOLVER.getDefaultInstance());
            INITIAL_ITEMS_MAP.put(ModRoles.LEON, items);
        }
        // 故障机器人初始物品（无开局物品）
        INITIAL_ITEMS_MAP.put(ModRoles.GLITCH_ROBOT, new ArrayList<>());

        // 医生初始物品（不再有针管和解药）
        List<Supplier<ItemStack>> doctorItems = new ArrayList<>();
        doctorItems.add(() -> ModItems.DEFIBRILLATOR.getDefaultInstance());
        INITIAL_ITEMS_MAP.put(ModRoles.DOCTOR, doctorItems);

        // 游侠初始物品
        List<Supplier<ItemStack>> elfItems = new ArrayList<>();
        elfItems.add(() -> {
            var item = Items.BOW.getDefaultInstance();
            item.set(DataComponents.UNBREAKABLE, new Unbreakable(true));
            return item;
        });
        INITIAL_ITEMS_MAP.put(ModRoles.ELF, elfItems);

        List<Supplier<ItemStack>> cupidItems = new ArrayList<>();
        cupidItems.add(() -> {
            var item = Items.BOW.getDefaultInstance();
            item.set(DataComponents.UNBREAKABLE, new Unbreakable(true));
            return item;
        });
        INITIAL_ITEMS_MAP.put(ModRoles.CUPID, cupidItems);

        List<Supplier<ItemStack>> cakeMakerItems = new ArrayList<>();
        cakeMakerItems.add(ModItems.CAKE_INGREDIENTS::getDefaultInstance);
        cakeMakerItems.add(Items.BUNDLE::getDefaultInstance);
        INITIAL_ITEMS_MAP.put(ModRoles.CAKE_MAKER, cakeMakerItems);

        List<Supplier<ItemStack>> doomedSinnerItems = new ArrayList<>();
        doomedSinnerItems.add(Items.BUNDLE::getDefaultInstance);
        INITIAL_ITEMS_MAP.put(ModRoles.DOOMED_SINNER, doomedSinnerItems);

        List<Supplier<ItemStack>> amonItems = new ArrayList<>();
        amonItems.add(Items.BUNDLE::getDefaultInstance);
        amonItems.add(Items.BUNDLE::getDefaultInstance);
        INITIAL_ITEMS_MAP.put(ModRoles.AMON, amonItems);

        // 冒险家初始物品 — 格罗赛尔游记
        {
            List<Supplier<ItemStack>> adventurerItems = new ArrayList<>();
            adventurerItems.add(ModItems.GROSELL_TRAVELOG::getDefaultInstance);
            INITIAL_ITEMS_MAP.put(ModRoles.ADVENTURER, adventurerItems);
        }

        // //黑白
        // List<Supplier<ItemStack>> monokuma_items = new ArrayList<>();
        // elfItems.add(TMMItems.REVOLVER::getDefaultInstance);
        // INITIAL_ITEMS_MAP.put(ModRoles.MONOKUMA, monokuma_items);

        List<Supplier<ItemStack>> ninjaItems = new ArrayList<>();
        ninjaItems.add(() -> {
            ItemStack lockpick = TMMItems.LOCKPICK.getDefaultInstance();
            return lockpick;
        });
        INITIAL_ITEMS_MAP.put(ModRoles.NINJA, ninjaItems);

        // 亡命徒初始物品
        List<Supplier<ItemStack>> looseItems = new ArrayList<>();
        looseItems.add(TMMItems.CROWBAR::getDefaultInstance);
        looseItems.add(TMMItems.DERRINGER::getDefaultInstance);
        looseItems.add(TMMItems.KNIFE::getDefaultInstance);
        INITIAL_ITEMS_MAP.put(TMMRoles.LOOSE_END, looseItems);

        // 红尘客
        List<Supplier<ItemStack>> wayfarerItems = new ArrayList<>();
        wayfarerItems.add(() -> ModItems.FAKE_KNIFE.getDefaultInstance());
        wayfarerItems.add(() -> ModItems.FAKE_REVOLVER.getDefaultInstance());
        INITIAL_ITEMS_MAP.put(ModRoles.WAYFARER, wayfarerItems);

        // 乘务员初始物品
        List<Supplier<ItemStack>> attendantItems = new ArrayList<>();
        // 乘务员钥匙
        attendantItems.add(() -> ModItems.MASTER_KEY_P.getDefaultInstance());
        INITIAL_ITEMS_MAP.put(ModRoles.ATTENDANT, attendantItems);

        {
            // sakuya初始物品
            List<Supplier<ItemStack>> item = new ArrayList<>();
            item.add(() -> TMMItems.REVOLVER.getDefaultInstance());
            INITIAL_ITEMS_MAP.put(THRedHouseRoles.MAID_SAKUYA, item);
        }

        // 清道夫初始物品
        List<Supplier<ItemStack>> cleanerItems = new ArrayList<>();
        cleanerItems.add(() -> ModItems.BUCKET_OF_H2SO4.getDefaultInstance());
        INITIAL_ITEMS_MAP.put(ModRoles.CLEANER, cleanerItems);

        // 心理学家初始物品（不再有薄荷糖）
        List<Supplier<ItemStack>> psychologistItems = new ArrayList<>();
        INITIAL_ITEMS_MAP.put(ModRoles.PSYCHOLOGIST, psychologistItems);

        // 记录员初始物品
        List<Supplier<ItemStack>> recorderItems = new ArrayList<>();
        recorderItems.add(() -> ModItems.WRITTEN_NOTE.getDefaultInstance());
        INITIAL_ITEMS_MAP.put(ModRoles.RECORDER, recorderItems);

        // 小丑 & 指挥官初始物品
        List<Supplier<ItemStack>> jesterItems = new ArrayList<>();
        jesterItems.add(() -> ModItems.FAKE_KNIFE.getDefaultInstance());
        jesterItems.add(() -> ModItems.FAKE_REVOLVER.getDefaultInstance());
        INITIAL_ITEMS_MAP.put(ModRoles.COMMANDER, jesterItems);
        INITIAL_ITEMS_MAP.put(ModRoles.JESTER, jesterItems);

        // 列车长初始物品
        List<Supplier<ItemStack>> conductorItems = new ArrayList<>();
        conductorItems.add(() -> ModItems.MASTER_KEY.getDefaultInstance());
        conductorItems.add(() -> Items.SPYGLASS.getDefaultInstance());
        INITIAL_ITEMS_MAP.put(ModRoles.CONDUCTOR, conductorItems);

        // Awesome Binglus 初始物品
        List<Supplier<ItemStack>> awesomeBinglusItems = new ArrayList<>();
        // 添加4个便签
        {
            var t = TMMItems.NOTE.getDefaultInstance();
            t.setCount(4);
            awesomeBinglusItems.add(() -> t);
        }
        // 记者终端：查看戴摄像头盔玩家的视角
        awesomeBinglusItems.add(() -> ModItems.REPORTER_TERMINAL.getDefaultInstance());
        INITIAL_ITEMS_MAP.put(ModRoles.AWESOME_BINGLUS, awesomeBinglusItems);

        // 强盗初始物品
        List<Supplier<ItemStack>> banditItems = new ArrayList<>();
        banditItems.add(() -> ModItems.THROWING_AXE.getDefaultInstance());
        banditItems.add(() -> TMMItems.CROWBAR.getDefaultInstance());
        INITIAL_ITEMS_MAP.put(ModRoles.BANDIT, banditItems);

        // 雇佣兵初始物品
        List<Supplier<ItemStack>> mercenaryItems = new ArrayList<>();
        mercenaryItems.add(() -> TMMItems.REVOLVER.getDefaultInstance());
        INITIAL_ITEMS_MAP.put(ModRoles.MERCENARY, mercenaryItems);

        // 迷失杀手初始物品 - 左轮手枪
        List<Supplier<ItemStack>> lostKillerItems = new ArrayList<>();
        lostKillerItems.add(() -> TMMItems.REVOLVER.getDefaultInstance());
        INITIAL_ITEMS_MAP.put(ModRoles.LOST_KILLER, lostKillerItems);

        // 特警初始物品
        List<Supplier<ItemStack>> swastItems = new ArrayList<>();
        swastItems.add(() -> TMMItems.SNIPER_RIFLE.getDefaultInstance());
        swastItems.add(() -> TMMItems.MAGNUM_BULLET.getDefaultInstance());
        INITIAL_ITEMS_MAP.put(ModRoles.SWAST, swastItems);

        {
            // 诡异客人
            List<Supplier<ItemStack>> items = new ArrayList<>();
            items.add(() -> TMMItems.REVOLVER.getDefaultInstance());
            INITIAL_ITEMS_MAP.put(ModRoles.GUEST_GHOST, items);
        }

        // 武术教官初始物品
        List<Supplier<ItemStack>> martialArtsInstructorItems = new ArrayList<>();
        martialArtsInstructorItems.add(() -> TMMItems.NUNCHUCK.getDefaultInstance());
        INITIAL_ITEMS_MAP.put(ModRoles.MARTIAL_ARTS_INSTRUCTOR, martialArtsInstructorItems);

        // 海王初始物品 - 三叉戟
        // 附魔在在三叉戟mixin 因为需要level
        List<Supplier<ItemStack>> seaKingItems = new ArrayList<>();
        Supplier<ItemStack> getDefaultInstance = Items.TRIDENT::getDefaultInstance;
        // getDefaultInstance.get().enchant(BuiltInRegistries.Enchant, 3);
        seaKingItems.add(getDefaultInstance);
        INITIAL_ITEMS_MAP.put(ModRoles.SEA_KING, seaKingItems);

        // 水鬼初始物品 - 三叉戟
        // 激流附魔在RiptideTridentMixin中动态添加
        List<Supplier<ItemStack>> waterGhostItems = new ArrayList<>();
        waterGhostItems.add(() -> {
            ItemStack trident = Items.TRIDENT.getDefaultInstance();
            trident.set(DataComponents.UNBREAKABLE, new Unbreakable(true));
            return trident;
        });
        INITIAL_ITEMS_MAP.put(ModRoles.WATER_GHOST, waterGhostItems);

        // 保安初始物品 - 防暴盾 与 警棍
        List<Supplier<ItemStack>> guardItems = new ArrayList<>();
        guardItems.add(() -> ModItems.RIOT_SHIELD.getDefaultInstance());
        guardItems.add(() -> ModItems.BATON.getDefaultInstance());
        INITIAL_ITEMS_MAP.put(ModRoles.GUARD, guardItems);

        // 警卫初始物品（无开局物品）
        INITIAL_ITEMS_MAP.put(ModRoles.SHERIFF, new ArrayList<>());

        // 鬼眼·杨间 初始物品（无开局物品；由任务武器派发获得左轮手枪）
        INITIAL_ITEMS_MAP.put(ModRoles.GHOST_EYE, new ArrayList<>());

        // 广播员初始物品 - 对讲机
        List<Supplier<ItemStack>> broadcasterItems = new ArrayList<>();
        broadcasterItems.add(() -> ModItems.RADIO.getDefaultInstance());
        INITIAL_ITEMS_MAP.put(ModRoles.BROADCASTER, broadcasterItems);

        // 影隼初始物品 - 喷气背包
        List<Supplier<ItemStack>> shadowFalconItems = new ArrayList<>();
        shadowFalconItems.add(() -> ModItems.JETPACK.getDefaultInstance());
        INITIAL_ITEMS_MAP.put(ModRoles.SHADOW_FALCON, shadowFalconItems);

        // 猎人初始物品 - 弓（不可破坏，附魔在HunterBowMixin中动态添加）
        List<Supplier<ItemStack>> hunterItems = new ArrayList<>();
        hunterItems.add(() -> {
            ItemStack bow = Items.BOW.getDefaultInstance();
            bow.set(DataComponents.UNBREAKABLE, new Unbreakable(true));
            return bow;
        });
        INITIAL_ITEMS_MAP.put(ModRoles.HUNTER, hunterItems);

        // 大嗓门初始物品 - 对讲机
        List<Supplier<ItemStack>> noiseMakerItems = new ArrayList<>();
        noiseMakerItems.add(() -> ModItems.RADIO.getDefaultInstance());
        INITIAL_ITEMS_MAP.put(ModRoles.NOISEMAKER, noiseMakerItems);

        // 骑兵初始物品 - 超级猪马蹄铁
        List<Supplier<ItemStack>> cavalryItems = new ArrayList<>();
        cavalryItems.add(() -> FunnyItems.SUPER_PIG_HORSESHOE.getDefaultInstance());
        INITIAL_ITEMS_MAP.put(ModRoles.CAVALRY, cavalryItems);

        // 画家初始物品 - 画板
        List<Supplier<ItemStack>> painterItems = new ArrayList<>();
        painterItems.add(() -> TMMItems.DRAWING_BOARD.getDefaultInstance());
        INITIAL_ITEMS_MAP.put(ModRoles.PAINTER, painterItems);

        // 叛徒初始物品 - 短霰弹枪和手雷
        List<Supplier<ItemStack>> traitorItems = new ArrayList<>();
        traitorItems.add(() -> ModItems.SHORT_SHOTGUN.getDefaultInstance());
        traitorItems.add(() -> TMMItems.GRENADE.getDefaultInstance());
        INITIAL_ITEMS_MAP.put(TraitorAndModifiers.TRAITOR, traitorItems);

        // 悍匪初始物品 - C4炸药 + C4引爆器
        List<Supplier<ItemStack>> gangstersItems = new ArrayList<>();
        gangstersItems.add(() -> ModItems.C4.getDefaultInstance());
        gangstersItems.add(() -> ModItems.C4_DETONATOR.getDefaultInstance());
        INITIAL_ITEMS_MAP.put(ModRoles.GANGSTERS, gangstersItems);

        // 教父初始物品 - 德林加手枪(初始无子弹)
        List<Supplier<ItemStack>> godfatherItems = new ArrayList<>();
        godfatherItems.add(() -> {
            ItemStack derringer = TMMItems.DERRINGER.getDefaultInstance();
            derringer.set(io.wifi.starrailexpress.index.SREDataComponentTypes.USED, true);
            return derringer;
        });
        INITIAL_ITEMS_MAP.put(ModRoles.GODFATHER, godfatherItems);

        // 钳工初始物品 - 拆弹钳（无限次使用，不会损坏）
        List<Supplier<ItemStack>> fitterItems = new ArrayList<>();
        fitterItems.add(() -> {
            ItemStack pliers = ModItems.PLIERS.getDefaultInstance();
            pliers.set(DataComponents.UNBREAKABLE, new Unbreakable(true));
            return pliers;
        });
        INITIAL_ITEMS_MAP.put(ModRoles.FITTER, fitterItems);

        // 信使初始物品 - 信封
        List<Supplier<ItemStack>> courierItems = new ArrayList<>();
        courierItems.add(() -> ModItems.COURIER_MAIL.getDefaultInstance());
        INITIAL_ITEMS_MAP.put(ModRoles.COURIER, courierItems);

        // 呆呆鸟初始物品 - 假刀 + 假左轮
        List<Supplier<ItemStack>> dummyBirdItems = new ArrayList<>();
        dummyBirdItems.add(() -> ModItems.FAKE_KNIFE.getDefaultInstance());
        dummyBirdItems.add(() -> ModItems.FAKE_REVOLVER.getDefaultInstance());
        INITIAL_ITEMS_MAP.put(ModMeetingRoles.DUMMY_BIRD, dummyBirdItems);

        // 大侦探初始物品 - 推理之书
        // 必须登记在这里（统一的初始物品路线），否则 U 键职业介绍页读不到开局物品；
        // 大侦探职业数据里的补发逻辑 ensureBook 是幂等的，不会重复给。
        List<Supplier<ItemStack>> greatDetectiveItems = new ArrayList<>();
        greatDetectiveItems.add(() -> ModItems.DEDUCTION_BOOK.getDefaultInstance());
        INITIAL_ITEMS_MAP.put(ModRoles.GREAT_DETECTIVE, greatDetectiveItems);

        // 滞时鬼初始物品 - 钳子（无耐久、可无限次破坏摄像头，每次成功后 30 秒原版物品冷却）
        List<Supplier<ItemStack>> delayerItems = new ArrayList<>();
        delayerItems.add(() -> ModItems.CAMERA_SHEARS.getDefaultInstance());
        INITIAL_ITEMS_MAP.put(ModRoles.DELAYER, delayerItems);

        // 祈月者初始物品 - 忠诚 III 三叉戟 + 月之祝福
        // （附魔需要访问注册表，因此按物品给出的等级在 RoleInitialItems 里用服务器注册表补）
        List<Supplier<ItemStack>> poolerItems = new ArrayList<>();
        poolerItems.add(() -> {
            ItemStack trident = Items.TRIDENT.getDefaultInstance();
            trident.set(DataComponents.UNBREAKABLE, new Unbreakable(true));
            return trident;
        });
        poolerItems.add(() -> ModItems.MOON_BLESSING.getDefaultInstance());
        INITIAL_ITEMS_MAP.put(ModRoles.POOLER, poolerItems);

        // 摘星者初始物品 - 星之权杖
        List<Supplier<ItemStack>> starGathererItems = new ArrayList<>();
        starGathererItems.add(() -> ModItems.STAR_SCEPTER.getDefaultInstance());
        INITIAL_ITEMS_MAP.put(ModRoles.STAR_GATHERER, starGathererItems);

        // 巫师初始物品 - 法杖与魔药
        // 必须登记在统一初始物品路线，职业介绍页与初始物品展示才能读到。
        List<Supplier<ItemStack>> wizardItems = new ArrayList<>();
        wizardItems.add(ModItems.WIZARD_STAFF::getDefaultInstance);
        wizardItems.add(ModItems.WIZARD_POTION::getDefaultInstance);
        INITIAL_ITEMS_MAP.put(ModRoles.WIZARD, wizardItems);

        // 占卜家初始物品 - 晶球
        List<Supplier<ItemStack>> divinerItems = new ArrayList<>();
        divinerItems.add(() -> ModItems.CRYSTAL_BALL.getDefaultInstance());
        INITIAL_ITEMS_MAP.put(ModRoles.DIVINER, divinerItems);

        // 蕾米莉亚的仆从初始物品 - 刀
        List<Supplier<ItemStack>> remiliaServantItems = new ArrayList<>();
        remiliaServantItems.add(() -> TMMItems.KNIFE.getDefaultInstance());
        INITIAL_ITEMS_MAP.put(THRedHouseRoles.REMILIA_BLOOD_SERVANT, remiliaServantItems);

        // 纵火犯初始物品 - 油罐与打火机
        List<Supplier<ItemStack>> arsonistItems = new ArrayList<>();
        arsonistItems.add(() -> SEItems.JERRY_CAN.getDefaultInstance());
        arsonistItems.add(() -> SEItems.LIGHTER.getDefaultInstance());
        INITIAL_ITEMS_MAP.put(SERoles.ARSONIST, arsonistItems);

        // 对立双刃初始物品 - 觉醒长刀。
        // 只有击败宿敌之后才会换成白板长刀（见 RivalBladesRole#onRivalDefeated），
        // 因此这里必须发默认形态，否则开局、换职业、补配拿到的都是白板刀。
        List<Supplier<ItemStack>> rivalBladesItems = new ArrayList<>();
        rivalBladesItems.add(() -> ModItems.RIVAL_LONGBLADE.getDefaultInstance());
        INITIAL_ITEMS_MAP.put(ModRoles.RIVAL_BLADES, rivalBladesItems);

        // 把整套初始武器（包括配套弹药）改由任务发放，不改商店与近战装备。
        for (SRERole role : List.of(ModRoles.LEON, ModRoles.SEA_KING, ModRoles.MAGIC_APPRENTICE,
                THRedHouseRoles.MAID_SAKUYA)) {
            TaskWeaponRewards.deferInitialKit(role);
        }
        TaskWeaponRewards.register(ModRoles.SHERIFF, TMMItems.REVOLVER);
        TaskWeaponRewards.register(ModRoles.GHOST_EYE, TMMItems.REVOLVER);
        TaskWeaponRewards.register(BounsRoles.SCOUT_CAPTAIN, TMMItems.REVOLVER);
        TaskWeaponRewards.register(ModRoles.CIVIL_POLICE, ModItems.SILENCED_REVOLVER);
    }

}
