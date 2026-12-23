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

import dev.doctor4t.ratatouille.util.registrar.ItemRegistrar;
import io.wifi.starrailexpress.api.ChargeableItemRegistry;
import io.wifi.starrailexpress.api.impl.KnifeChargeableItem;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.index.DevItems;
import io.wifi.starrailexpress.index.TMMDescItems;
import io.wifi.starrailexpress.index.TMMItems;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.food.Foods;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.content.item.*;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.game.roles.killer.ma_chen_xu.GhostArt;
import org.agmas.noellesroles.game.roles.shinjuku.ShinjukuWeapons;
import org.agmas.noellesroles.role.touhou.roles.THKonpakuYoumuRole;
import org.agmas.noellesroles.content.item.charge_item.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static io.wifi.starrailexpress.game.GameConstants.getInTicks;
import static io.wifi.starrailexpress.index.TMMItems.*;

@SuppressWarnings("unchecked")

public class ModItems {
    private static final java.util.Set<Item> ROLE_ITEMS = new java.util.HashSet<>();
    public static final ItemRegistrar registrar = new ItemRegistrar(Noellesroles.MOD_ID);

    public static final Item SUKUNA_DISMANTLE = register(new ShinjukuWeapons.DismantleItem(),
            "sukuna_dismantle", ROLE_ITEMS_GROUP, WEAPONS_GROUP);
    public static final Item GOJO_RED = register(new ShinjukuWeapons.RedItem(),
            "gojo_red", ROLE_ITEMS_GROUP, WEAPONS_GROUP);

    public static final Item GHOST_ART_VEIL = register(new GhostArtItem(GhostArt.VEIL), "ghost_art_veil", TOOLS_GROUP);
    public static final Item GHOST_ART_PUSH = register(new GhostArtItem(GhostArt.PUSH), "ghost_art_push", TOOLS_GROUP);
    public static final Item GHOST_ART_SHROUD = register(new GhostArtItem(GhostArt.SHROUD), "ghost_art_shroud", TOOLS_GROUP);
    public static final Item GHOST_ART_EFFIGY = register(new GhostArtItem(GhostArt.EFFIGY), "ghost_art_effigy", TOOLS_GROUP);
    public static final Item GHOST_ART_ECHO = register(new GhostArtItem(GhostArt.ECHO), "ghost_art_echo", TOOLS_GROUP);
    public static final Item GHOST_ART_WAIL = register(new GhostArtItem(GhostArt.WAIL), "ghost_art_wail", TOOLS_GROUP);
    public static final Item GHOST_ART_PARASITE = register(new GhostArtItem(GhostArt.PARASITE), "ghost_art_parasite", TOOLS_GROUP);
    public static final Item GHOST_ART_SEIZE = register(new GhostArtItem(GhostArt.SEIZE), "ghost_art_seize", TOOLS_GROUP);
    public static final Item GHOST_WARD_RELIC = register(new GhostWardRelicItem(), "ghost_ward_relic", TOOLS_GROUP);

    /** 列车模型框选器：放进气场景方块分页，右键两点框选、蹲下右键保存 nbt。 */
    public static final Item TRAIN_MODEL_SELECTOR = register(
            new org.agmas.noellesroles.content.item.TrainModelSelectorItem(new Item.Properties().stacksTo(1)),
            "train_model_selector", org.agmas.noellesroles.init.ModSceneBlocks.SCENE_CREATIVE_GROUP);

    public static final Item COCKROACH_FIREWORK = register(
            new CockroachFireworkItem(new Item.Properties().stacksTo(16)),
            "cockroach_firework", TOOLS_GROUP);
    public static final Item ANTIDOTE = register(new AntidoteItem((new Item.Properties()).stacksTo(1)), "antidote",
            CONSUMABLES_GROUP);

    public static final Item PILL = register(
            new PillItem((new Item.Properties()).stacksTo(16)
                    .food((new FoodProperties.Builder()).nutrition(1).saturationModifier(0.1F)
                            .alwaysEdible().build())),
            "pill", CONSUMABLES_GROUP);
    public static final Item TOXIN = register(
            new ToxinItem((new Item.Properties()).durability(ToxinDurability.MAX_DURABILITY)), "toxin",
            CONSUMABLES_GROUP);
    public static final Item CATALYST = register(new CatalystItem((new Item.Properties()).stacksTo(1)), "catalyst",
            CONSUMABLES_GROUP);
    public static final Item BANDIT_REVOLVER = register(new BanditRevolverItem((new Item.Properties()).stacksTo(1)),
            "bandit_revolver", WEAPONS_GROUP);
    public static final String PILL_POISONOUS_KEY = "poisonous";

    public static final Item FLASHLIGHT = register(
            new FlashlightItem(new Item.Properties().stacksTo(1)),
            "flashlight", TOOLS_GROUP);
    public static final Item STOCK = register(
            new StockItem(new Item.Properties().stacksTo(16)),
            "stock", TOOLS_GROUP);
    public static final Item PORTABLE_IDENTITY_SCANNER = register(
            new PortableIdentityScannerItem(new Item.Properties().stacksTo(1)),
            "portable_identity_scanner", TOOLS_GROUP);
    public static final Item COOKED_FOOD = register(
            new ChefFoodItem(new Item.Properties().stacksTo(1)), "cooked_food",
            CONSUMABLES_GROUP);
    public static final Item A_BOTTLE_OF_WATER = register(
            new ChefWaterItem((new Item.Properties()).stacksTo(1).food(Foods.HONEY_BOTTLE)),
            "a_bottle_of_water", CONSUMABLES_GROUP);
    public static final Item LINGSHI = register(
            new ChefFoodItem((new Item.Properties()).stacksTo(1)), "lingshi",
            CONSUMABLES_GROUP);

    public static final Item FOOD_STUFF = register(
            new FoodStuffItem((new Item.Properties()).stacksTo(16)), "foodstuff",
            CONSUMABLES_GROUP);
    public static final Item CAKE_INGREDIENTS = register(
            new CakeIngredientsItem(new Item.Properties().stacksTo(16)),
            "cake_ingredients", CONSUMABLES_GROUP);
    public static final Item CAKE_EGG = register(new Item(new Item.Properties().stacksTo(16)), "cake_egg",
            CONSUMABLES_GROUP);
    public static final Item CAKE_MILK_BUCKET = register(new Item(new Item.Properties().stacksTo(16)),
            "cake_milk_bucket", CONSUMABLES_GROUP);
    public static final Item PAN = register(
            new PanItem((new Item.Properties()).stacksTo(1)), "pan",
            CONSUMABLES_GROUP);
    public static final Item BUCKET_OF_H2SO4 = register(
            new H2SO4AcidItem((new Item.Properties()).stacksTo(1)), "bucket_of_h2so4",
            CONSUMABLES_GROUP);
    public static final Item LETTER_ITEM = TMMItems.LETTER;
    public static final Item NINJA_KNIFE = register(
            new NinjaKnifeItem(new Item.Properties().stacksTo(1)),
            "ninja_knife", WEAPONS_GROUP);
    public static final Item NINJA_SHURIKEN = register(
            new NinjaShurikenItem(new Item.Properties().stacksTo(1)),
            "ninja_shuriken", WEAPONS_GROUP);

    /**
     * 仁之剑
     * - 左键玩家造成1点伤害并扣除受击玩家20%的san值
     * - 材质继承原版木棍
     */
    public static final Item BENEVOLENCE_SWORD = register(
            new BenevolenceSwordItem(new Item.Properties().stacksTo(1)),
            "benevolence_sword", WEAPONS_GROUP);
    public static final Item ONCE_REVOLVER = register(
            new OnceRevolverItem((new Item.Properties()).stacksTo(1).durability(1)), "once_revolver",
            WEAPONS_GROUP);
    public static final Item HANDCUFFS = register(
            new HandCuffsItem((new Item.Properties()).stacksTo(1)), "handcuffs",
            TOOLS_GROUP);
    public static final Item PATROLLER_REVOLVER = register(
            new PatrollerRevolverItem((new Item.Properties()).stacksTo(1)), "patroller_revolver",
            WEAPONS_GROUP);
    public static final Item SHERIFF_REVOLVER = register(
            new SheriffRevolverItem((new Item.Properties()).stacksTo(1)), "sheriff_revolver",
            WEAPONS_GROUP);
    public static final Item SILENCED_REVOLVER = register(
            new SilencedRevolverItem((new Item.Properties()).stacksTo(1)), "silenced_revolver",
            WEAPONS_GROUP);
    /** 油桶：右键载具加 50L 燃油（民警 / 空军商店道具）。 */
    public static final Item FUEL_CAN = register(
            new org.agmas.noellesroles.content.item.FuelCanItem((new Item.Properties()).stacksTo(1)),
            "fuel_can", TOOLS_GROUP);
    public static final Item INTEL = register(
            new IntelItem((new Item.Properties()).stacksTo(16)), "intel",
            TOOLS_GROUP);
    public static final Item SINGER_MUSIC_DISC = register(
            new Item(new Item.Properties().stacksTo(1).rarity(Rarity.RARE)),
            "singer_music_disc", MISC_ITEMS_GROUP);
    public static final Item NIGHT_VISION_GLASSES = register(
            new NightGlassesItem(ArmorMaterials.TURTLE, net.minecraft.world.item.ArmorItem.Type.HELMET,
                    (new Item.Properties()).durability(60)),
            "night_vision_glasses", EQUIPMENT_GROUP);

    public static final Item DIVING_HELMET = register(
            new DivingHelmetItem(ArmorMaterials.DIAMOND, net.minecraft.world.item.ArmorItem.Type.HELMET,
                    (new Item.Properties()).stacksTo(1)),
            "diving_helmet", EQUIPMENT_GROUP);

    /**
     * 摄像头盔
     * - 防护/外观沿用原版下界合金头盔
     * - 戴在头上后可被「记者终端」观察
     * - 按 Q 可以丢出
     */
    public static final Item CAMERA_HELMET = register(
            new org.agmas.noellesroles.content.item.CameraHelmetItem(ArmorMaterials.NETHERITE,
                    net.minecraft.world.item.ArmorItem.Type.HELMET,
                    (new Item.Properties()).stacksTo(1)),
            "camera_helmet", EQUIPMENT_GROUP);

    public static final Item DIVING_BOOTS = register(
            new DivingBootsItem(ArmorMaterials.GOLD, net.minecraft.world.item.ArmorItem.Type.BOOTS,
                    (new Item.Properties()).stacksTo(1)),
            "diving_boots", EQUIPMENT_GROUP);

    /**
     * 喷气背包
     * - 穿在身上（渲染为铁胸甲）
     * - 蹲下时给予漂浮1效果（飞行员给予漂浮2）
     * - 每秒消耗1点耐久
     * - 60点耐久
     * - 可丢弃
     */
    public static final Item JETPACK = register(
            new JetpackItem(ArmorMaterials.IRON, net.minecraft.world.item.ArmorItem.Type.CHESTPLATE,
                    (new Item.Properties()).stacksTo(1).durability(60)),
            "jetpack", EQUIPMENT_GROUP);

    public static final Item FAKE_KNIFE = register(
            new FakeKnifeItem(new Item.Properties().stacksTo(1)),
            "fake_knife", WEAPONS_GROUP);
    public static final Item SP_KNIFE = register(
            new SPKnifeItem(new Item.Properties().stacksTo(1)),
            "sp_knife", WEAPONS_GROUP);
    public static final Item BARBARIAN_KNIFE = register(
            new BarbarianKnifeItem(new Item.Properties().stacksTo(1)),
            "barbarian_knife", WEAPONS_GROUP);
    public static final Item DESPERADO_KNIFE = register(
            new DesperadoKnifeItem(new Item.Properties().stacksTo(1)),
            "desperado_knife", WEAPONS_GROUP);
    public static final Item DESPERADO_GUN = register(
            new DesperadoGunItem(new Item.Properties().stacksTo(1)),
            "desperado_gun", WEAPONS_GROUP);
    public static final Item NIAOSHOU_SHOU_KNIFE = register(
            new NiaoshoushouKnifeItem(new Item.Properties().stacksTo(1).durability(4)),
            "niaoshoushou_knife", WEAPONS_GROUP);
    public static final Item NIAOSHOU_SHOU_FAMILY_PHOTO = register(
            new NiaoshoushouFamilyPhotoItem(new Item.Properties().stacksTo(1)),
            "niaoshoushou_family_photo", ROLE_ITEMS_GROUP);
    public static final Item NIAOSHOU_SHOU_MISSILE = register(
            new NiaoshoushouMissileItem(new Item.Properties().stacksTo(1)),
            "niaoshoushou_missile", WEAPONS_GROUP);
    public static final Item RPG = register(new RpgItem(new Item.Properties().stacksTo(1)), "rpg", WEAPONS_GROUP);
    public static final Item STALKER_KNIFE = register(
            new StalkerKnifeItem(new Item.Properties().stacksTo(1)),
            "stalker_knife", WEAPONS_GROUP);
    public static final Item STALKER_KNIFE_OFFHAND = register(
            new StalkerKnifeItem(new Item.Properties().stacksTo(1)),
            "stalker_knife_offhand", WEAPONS_GROUP);
    public static final Item FAKE_REVOLVER = register(
            new FakeRevolverItem(new Item.Properties().stacksTo(1).durability(4)),
            "fake_revolver", WEAPONS_GROUP);

    public static final Item FAKE_BAT = register(
            new FakeBatItem(new Item.Properties().stacksTo(1)),
            "fake_bat", WEAPONS_GROUP);

    /**
     * 阴阳剑 - 黑白狂暴前奏武器
     * - 左键：黑白粒子突进
     * - 右键：前摇1秒范围伤害
     */
    public static final Item YINYANG_SWORD = register(
            new org.agmas.noellesroles.game.roles.neutral.monokuma.YinYangSwordItem(
                    new Item.Properties().stacksTo(1)),
            "yinyang_sword", WEAPONS_GROUP);

    public static final Item FAKE_PSYCHO_MODE = register(
            new Item(new Item.Properties().stacksTo(1)),
            "fake_psycho_mode", WEAPONS_GROUP);

    public static final Item FAKE_GRENADE = register(
            new FakeGrenadeItem(new Item.Properties().stacksTo(1)),
            "fake_grenade", WEAPONS_GROUP);
    public static final Item SCATTER_DECOY = register(
            new ScattererItem(new Item.Properties().stacksTo(1), ScattererItem.Kind.DECOY),
            "scatter_decoy", ROLE_ITEMS_GROUP, WEAPONS_GROUP);
    public static final Item SCATTER_BURST = register(
            new ScattererItem(new Item.Properties().stacksTo(1), ScattererItem.Kind.BURST),
            "scatter_burst", ROLE_ITEMS_GROUP, WEAPONS_GROUP);
    public static final Item SCATTER_CORE = register(
            new ScattererItem(new Item.Properties().stacksTo(1), ScattererItem.Kind.CORE),
            "scatter_core", ROLE_ITEMS_GROUP, TOOLS_GROUP);

    public static final Item FAKE_LOCKPICK = register(
            new FakeLockpickItem(new Item.Properties().stacksTo(1)),
            "fake_lockpick", TOOLS_GROUP);

    /** 规划大师专属「任务单」：右键刷新目标 / 自己的任务，手持时不可见。 */
    public static final Item TASK_SHEET = register(
            new TaskSheetItem(new Item.Properties().stacksTo(16)),
            "task_sheet", ROLE_ITEMS_GROUP, TOOLS_GROUP);

    public static final Item SRE_MINECART = register(
            new SREMinecartItem(AbstractMinecart.Type.RIDEABLE,
                    new Item.Properties().stacksTo(1).durability(3)),
            "sre_minecart", TOOLS_GROUP);
    public static final Item INFERIOR_LOCKPICK = register(
            new InferiorLockpickItem(new Item.Properties().stacksTo(1).durability(3)),
            "inferior_lockpick", TOOLS_GROUP);

    public static final Item FAKE_CROWBAR = register(
            new FakeCrowbarItem(new Item.Properties().stacksTo(1)),
            "fake_crowbar", TOOLS_GROUP);

    public static final Item FAKE_BODY_BAG = register(
            new FakeBodyBagItem(new Item.Properties().stacksTo(1)),
            "fake_body_bag", TOOLS_GROUP);

    public static final Item MASTER_KEY = register(
            new Item(new Item.Properties().stacksTo(1)),
            "master_key", TOOLS_GROUP);
    public static final Item MASTER_KEY_P = register(
            new MasterKeyItem(new Item.Properties().stacksTo(1).durability(5)),
            "master_key_p", TOOLS_GROUP);
    public static final Item NOELL_ARTISAN_KEY = register(
            new ArtisanKeyItem(new Item.Properties().stacksTo(1)),
            "noell_artisan_key", TOOLS_GROUP);
    public static final Item NOELL_KEY_BLANK = register(
            new KeyBlankItem(new Item.Properties().stacksTo(16)),
            "noell_key_blank", TOOLS_GROUP);
    public static final Item NOELL_PAPERCLIP = register(
            new PaperclipItem(new Item.Properties().stacksTo(16)),
            "noell_paperclip", TOOLS_GROUP);
    public static final Item DELUSION_VIAL = register(
            new Item(new Item.Properties().stacksTo(1)),
            "delusion_vial", ROLE_ITEMS_GROUP);

    /**
     * 马桶毒药
     * - 毒师专属物品
     * - 右键涂在马桶上，使下一个使用马桶的玩家中毒
     * - 中毒时间：40-70秒
     */
    public static final Item TOILET_POISON = register(
            new io.wifi.starrailexpress.content.item.ToiletPoisonItem(new Item.Properties().stacksTo(1)),
            "toilet_poison", ROLE_ITEMS_GROUP);

    /**
     * 角色地雷
     */
    public static final Item ROLE_MINE = register(
            new Item(new Item.Properties().stacksTo(1)),
            "role_mine", ROLE_ITEMS_GROUP);

    public static final Item DEFIBRILLATOR = register(
            new DefibrillatorItem(new Item.Properties().stacksTo(1)),
            "defibrillator", ROLE_ITEMS_GROUP);
    public static final Item DEDUCTION_BOOK = register(
            new DeductionBookItem(new Item.Properties().stacksTo(1)),
            "deduction_book", ROLE_ITEMS_GROUP);
    public static final Item BONE_BOOK = register(
            new BoneBookItem(new Item.Properties().stacksTo(1)),
            "bone_book", ROLE_ITEMS_GROUP);
    public static final Item JUDGMENT_SWORD = register(
            new JudgmentSwordItem(new Item.Properties().stacksTo(1)),
            "judgment_sword", ROLE_ITEMS_GROUP);
    public static final Item DICTATOR_BOOK = register(
            new DictatorBookItem(new Item.Properties().stacksTo(1)),
            "dictator_book", ROLE_ITEMS_GROUP);
    public static final Item REASONER_COMPASS = register(
            new ReasonerCompassItem(new Item.Properties().stacksTo(1)),
            "reasoner_compass", ROLE_ITEMS_GROUP);
    public static final Item AREA_MAP = register(
            new AreaMapItem(new Item.Properties().stacksTo(1)),
            "area_map", TOOLS_GROUP);
    public static final Item FLARE = register(
            new FlareItem(new Item.Properties().stacksTo(8)),
            "flare", ROLE_ITEMS_GROUP);


    public static final Item BOXING_GLOVE = register(
            new BoxingGloveItem(new Item.Properties().stacksTo(1)),
            "boxing_glove", WEAPONS_GROUP);

    public static final Item ANTIDOTE_REAGENT = register(
            new AntidoteReagentItem(new Item.Properties().stacksTo(16).durability(5)),
            "antidote_reagent", CONSUMABLES_GROUP);
    public static final Item TRAY_PURIFYING_REAGENT = register(
            new Item(new Item.Properties().stacksTo(16)),
            "tray_purifying_reagent", CONSUMABLES_GROUP);

    /**
     * 阴谋之书页
     * - 阴谋家专属物品
     * - 在商店以250金币购买
     * - 右键使用打开玩家/角色选择GUI
     */
    public static final Item CONSPIRACY_PAGE = register(
            new ConspiracyPageItem(new Item.Properties().stacksTo(1)),
            "conspiracy_page", ROLE_ITEMS_GROUP);

    /**
     * 空包弹
     * - 捣蛋鬼专属物品
     * - 在商店以100金币购买
     * - 右键对目标玩家使用，使其手中枪械进入30秒冷却
     */
    public static final Item BLANK_CARTRIDGE = register(
            new BlankCartridgeItem(new Item.Properties().stacksTo(16)),
            "blank_cartridge", ROLE_ITEMS_GROUP);

    /**
     * 烟雾弹
     * - 捣蛋鬼专属物品
     * - 在商店以300金币购买
     * - 右键投掷，形成烟雾区域
     * - 进入烟雾的玩家获得失明效果
     * - 直接命中玩家时清空目标san值
     */
    public static final Item SMOKE_GRENADE = register(
            new SmokeGrenadeItem(new Item.Properties().stacksTo(8)),
            "smoke_grenade", WEAPONS_GROUP);

    /** 燃烧弹：右键投掷，落点形成半径4燃烧区域，持续站立2秒即死亡 */
    public static final Item INCENDIARY_GRENADE = register(
            new org.agmas.noellesroles.content.item.IncendiaryGrenadeItem(
                    new Item.Properties().stacksTo(8)),
            "incendiary_grenade", WEAPONS_GROUP);
    public static final Item NIAOSHOU_SHOU_INCENDIARY_GRENADE = register(
            new NiaoshoushouIncendiaryGrenadeItem(new Item.Properties().stacksTo(8)),
            "niaoshoushou_incendiary_grenade", WEAPONS_GROUP);

    /** 粘液弹：右键投掷，落点形成半径4粘液区域，范围内无法跳跃+缓慢III */
    public static final Item SLIME_GRENADE = register(
            new org.agmas.noellesroles.content.item.SlimeGrenadeItem(new Item.Properties().stacksTo(8)),
            "slime_grenade", WEAPONS_GROUP);

    /** 破墙弹：右键投掷，命中墙壁拆除半径2方块，5秒后持久化恢复（带NBT方块不拆） */
    public static final Item WALL_BREAK_GRENADE = register(
            new org.agmas.noellesroles.content.item.WallBreakGrenadeItem(new Item.Properties().stacksTo(8)),
            "wall_break_grenade", WEAPONS_GROUP);

    /**
     * 氯气弹
     * - 可投掷物品
     * - 右键投掷，落地时使半径3格内玩家中毒
     * - 落地时播放火熄灭声
     */
    public static final Item CHLORINE_BOMB = register(
            new ChlorineBombItem(new Item.Properties().stacksTo(8)),
            "chlorine_bomb", WEAPONS_GROUP);

    /**
     * 毒气瓶
     * - 可投掷物品
     * - 右键投掷，落地后释放持续扩散的毒气云
     * - 毒气60秒后消散，在毒气中停留8秒将中毒
     * - 最大扩散半径20格，毒师免疫
     */
    public static final Item POISON_GAS_TANK = register(
            new PoisonGasTankItem(new Item.Properties().stacksTo(16)),
            "poison_gas_tank", WEAPONS_GROUP);

    /**
     * 净化弹
     * - 可投掷物品
     * - 右键投掷，落地时取消半径3格内玩家的中毒状态
     * - 落地时播放守卫者激光射击声
     * - 粒子效果为气泡
     */
    public static final Item PURIFY_BOMB = register(
            new PurifyBombItem(new Item.Properties().stacksTo(8)),
            "purify_bomb", WEAPONS_GROUP);

    /**
     * 血瓶
     * - 右键使用后在附近洒落血液
     * - 使用后消失
     */
    public static final Item BLOOD_BOTTLE = register(
            new BloodBottleItem(new Item.Properties().stacksTo(16)),
            "blood_bottle", ROLE_ITEMS_GROUP);

    /**
     * 闪光弹
     * - 可投掷物品
     * - 右键投掷，落地时使半径6格内有闪光弹的玩家获得试炼之兆效果（WEAVING）3秒
     * - 落地时播放火熄灭声
     */
    public static final Item FLASH_GRENADE = register(
            new FlashGrenadeItem(new Item.Properties().stacksTo(8)),
            "flash_grenade", WEAPONS_GROUP);

    public static final Item MUSHROOM_SAMPLE = register(
            new Item(new Item.Properties().stacksTo(16)), "mushroom_sample", ROLE_ITEMS_GROUP);
    public static final Item SAFE_MUSHROOM = register(
            new MushroomFoodItem(new Item.Properties().stacksTo(16).food(Foods.APPLE), false),
            "safe_mushroom", CONSUMABLES_GROUP);
    public static final Item POISONOUS_MUSHROOM = register(
            new MushroomFoodItem(new Item.Properties().stacksTo(16).food(Foods.APPLE), true),
            "poisonous_mushroom", CONSUMABLES_GROUP);
    public static final Item MUSHROOM_ESSENCE = register(
            new MushroomEssenceItem(new Item.Properties().stacksTo(16), false),
            "mushroom_essence", ROLE_ITEMS_GROUP);
    public static final Item POISONOUS_MUSHROOM_ESSENCE = register(
            new MushroomEssenceItem(new Item.Properties().stacksTo(16), true),
            "poisonous_mushroom_essence", ROLE_ITEMS_GROUP);

    /**
     * 康复药丸（护士体系）
     * - 食用后将自己的虚拟血量条补满
     */
    public static final Item RECOVERY_PILL = register(
            new RecoveryPillItem((new Item.Properties()).stacksTo(16)
                    .food((new FoodProperties.Builder()).nutrition(1).saturationModifier(0.1F)
                            .alwaysEdible().build())),
            "recovery_pill", ROLE_ITEMS_GROUP);

    /**
     * 康复试剂（护士体系）
     * - 可投掷物品
     * - 丢出后落地使半径4格内的玩家获得虚拟血量恢复效果30秒
     */
    public static final Item RECOVERY_REAGENT = register(
            new RecoveryReagentItem(new Item.Properties().stacksTo(16)),
            "recovery_reagent", ROLE_ITEMS_GROUP);

    /** 特码头死后掉落的西红柿：Q 键可丢得很远，砸中玩家会糊满番茄酱 */
    public static final Item TOMATO = register(
            new TomatoItem(new Item.Properties().stacksTo(1)),
            "tomato", ROLE_ITEMS_GROUP);

    public static final Item EMP_BOMB = register(
            new EmpBombItem(new Item.Properties().stacksTo(1)),
            "emp_bomb", ROLE_ITEMS_GROUP);

    public static final Item MATCH_BALL = register(
            new MatchBallItem(new Item.Properties().stacksTo(2)),
            "match_ball", ROLE_ITEMS_GROUP);

    public static final Item MECHANICAL_BIRD = register(
            new MechanicalBirdItem(new Item.Properties().stacksTo(8)),
            "mechanical_bird", ROLE_ITEMS_GROUP);

    /**
     * 诱饵弹
     * - 可投掷物品
     * - 右键投掷，落地时不会产生粒子效果
     * - 在落地处发生5声左轮手枪射击的声音（时间间隔不一）
     */
    public static final Item DECOY_GRENADE = register(
            new DecoyGrenadeItem(new Item.Properties().stacksTo(8)),
            "decoy_grenade", WEAPONS_GROUP);

    public static final Item SPELLBREAKER_POTION = register(
            new SpellbreakerPotionItem(new Item.Properties().stacksTo(1)),
            "spellbreaker_potion", ROLE_ITEMS_GROUP);

    public static final Item SILENCE_TOTEM = register(
            new SilenceTotemItem(new Item.Properties().stacksTo(8)),
            "silence_totem", ROLE_ITEMS_GROUP);

    /**
     * 锣（更夫专属，一次性道具）
     * - 使用后使周围「非平民 / 非警长」阵营玩家 10 秒内无法使用技能与背包
     */
    public static final Item GONG = register(
            new GongItem(new Item.Properties().stacksTo(1)),
            "gong", ROLE_ITEMS_GROUP);

    /**
     * 梆（更夫专属，一次性道具）
     * - 持续 10 秒，每 2 秒按周围玩家人数扣减游戏时间，并使周围玩家获得 1 分钟入梦
     */
    public static final Item BANG = register(
            new BangItem(new Item.Properties().stacksTo(1)),
            "bang", ROLE_ITEMS_GROUP);

    /**
     * 缝纫针（裁缝专属）
     * - 长按右键一名玩家 5 秒，消耗一个毛线球为其编织一件「裁缝的衣服」
     */
    public static final Item SEWING_NEEDLE = register(
            new SewingNeedleItem(new Item.Properties().stacksTo(1)),
            "sewing_needle", ROLE_ITEMS_GROUP);

    /**
     * 毛线球（裁缝专属消耗品）
     * - 右键投掷，命中玩家使其获得 8 秒「腿瘸」
     */
    public static final Item YARN_BALL = register(
            new YarnBallItem(new Item.Properties().stacksTo(16)),
            "yarn_ball", ROLE_ITEMS_GROUP);

    /**
     * 波纹之力（承太郎商店，50 金币）
     * - 背包已有时不可再买，购买冷却 90 秒
     * - 右键：半径 5 格拉向自己，缓慢 I 5 秒，周围玩家理智 +30%，使用冷却 60 秒
     */
    public static final Item HAMOON = register(
            new HamoonItem(new Item.Properties().stacksTo(1)),
            "hamoon", ROLE_ITEMS_GROUP);

    /** 压路机（DIO 商店消耗品，200 金币）。 */
    public static final Item ROAD_ROLLER = register(
            new RoadRollerItem(new Item.Properties().stacksTo(1)), "road_roller", ROLE_ITEMS_GROUP);

    /**
     * 加固门道具
     * - 工程师专属物品
     * - 在商店以75金币购买
     * - 右键门：使门能够防御一次撬棍攻击
     * - 蹲下右键被卡住的门：解除卡住状态
     */
    public static final Item REINFORCEMENT = register(
            new ReinforcementItem(new Item.Properties().stacksTo(16)),
            "reinforcement", ROLE_ITEMS_GROUP);

    public static final Item SCREWDRIVER = register(
            new ScrewdriverItem(new Item.Properties().stacksTo(16)),
            "screwdriver", ROLE_ITEMS_GROUP);

    /**
     * 警报陷阱
     * - 工程师专属物品
     * - 在商店以120金币购买
     * - 右键门：在门上放置警报陷阱
     * - 当撬棍使用时触发，发出响亮的警报声
     */
    public static final Item ALARM_TRAP = register(
            new AlarmTrapItem(new Item.Properties().stacksTo(16)),
            "alarm_trap", ROLE_ITEMS_GROUP);

    /**
     * 快递包裹盒子
     * - 射命丸文专属物品
     * - 在商店以150金币购买
     * - 指针对准玩家并右键使用，打开传递界面
     * - 双方可以放入一样物品并交换
     */
    public static final Item DELIVERY_BOX = register(
            new DeliveryBoxItem(new Item.Properties().stacksTo(8)),
            "delivery_box", ROLE_ITEMS_GROUP);
    /**
     * 快递包裹盒子
     * - 射命丸文专属物品
     * - 在商店以150金币购买
     * - 指针对准玩家并右键使用，打开传递界面
     * - 双方可以放入一样物品并交换
     */
    public static final Item NEWSPAPER = register(
            new NewspaperItem(new Item.Properties().stacksTo(8)),
            "newspaper", ROLE_ITEMS_GROUP);

    /**
     * 迷幻瓶
     * - 迷幻师专属物品
     * - 在商店购买
     * - 右键使用，制造大量烟雾
     * - 20格范围内玩家视野会随机偏离视角
     * - 迷雾范围：20格
     * - 持续时间：3秒
     * - 触发间隔：1秒
     * - 耐久：2点
     */
    public static final Item HALLUCINATION_BOTTLE = register(
            new HallucinationBottleItem(new Item.Properties().stacksTo(1).durability(2)),
            "hallucination_bottle", ROLE_ITEMS_GROUP);

    /**
     * 薄荷糖
     * - 心理学家专属物品
     * - 游戏开始时给予一个
     * - 在商店可以花费100金币购买
     * - 吃掉时恢复0.35的san值（35%）
     */
    public static final Item MINT_CANDIES = register(
            new MintCandiesItem(new Item.Properties().stacksTo(16)),
            "mint_candies", SANITY_GROUP);
    /**
     * 石粒架
     * - 食物，食用后恢复基于体力上限 50% 的体力
     */
    public static final Item SHILIJIA = register(
            new ShilijiaItem(new Item.Properties().stacksTo(16)),
            "shilijia", CONSUMABLES_GROUP);
    /**
     * 小鱼干
     * - 大肥鱼专属商店的小零食，吃下恢复 {@code SmallDriedFishItem.STAMINA_RESTORE} 点体力
     * - 也是可以拿去投喂大肥鱼的食物（大肥鱼只认带 FOOD 组件的东西）
     */
    public static final Item SMALL_DRIED_FISH = register(
            new org.agmas.noellesroles.content.item.SmallDriedFishItem(new Item.Properties().stacksTo(16)),
            "small_dried_fish", CONSUMABLES_GROUP);
    /**
     * 前人留下的马铠 - 装备到残月萨马/彩虹马时提升移动速度与生命上限
     */
    public static final Item PREDECESSOR_HORSE_ARMOR = register(
            new PredecessorHorseArmorItem(new Item.Properties().stacksTo(1)),
            "predecessor_horse_armor", FUNNY_ITEMS_GROUP);
    /**
     * 花圈
     * - 穿戴在头部时持续恢复san值
     * - 提供 MOOD_REGENERATION 效果
     */
    public static final Item WREATH = register(
            new WreathItem(ArmorMaterials.CHAIN, ArmorItem.Type.HELMET,
                    (new Item.Properties()).durability(60)),
            "wreath", EQUIPMENT_GROUP, SANITY_GROUP);
    /**
     * 巧克力
     * - 食用后15秒内san值不会下降
     * - 提供 MOOD_DRAIN_IMMUNITY 效果
     */
    public static final Item CHOCOLATE = register(
            new ChocolateItem(new Item.Properties().stacksTo(64)),
            "chocolate", SANITY_GROUP);
    /**
     * 安神茶
     * - 饮用后60秒内san值消耗减缓
     * - 提供 MOOD_DRAIN_REDUCTION 效果
     */
    public static final Item CALMING_TEA = register(
            new CalmingTeaItem(new Item.Properties().stacksTo(64)),
            "calming_tea", SANITY_GROUP);
    /**
     * 护身符
     * - 携带在物品栏中即可降低低san视觉干扰并缓慢恢复san值
     * - 提供 LOW_SAN_SHADER_RESISTANCE + MOOD_REGENERATION 效果
     */
    public static final Item TALISMAN = register(
            new TalismanItem(new Item.Properties().stacksTo(1)),
            "talisman", SANITY_GROUP);
    /**
     * 提神咖啡
     * - 饮用后30秒内大幅恢复san值并获得速度提升
     * - 提供 MOOD_REGENERATION Lv.2 + MOVEMENT_SPEED 效果
     */
    public static final Item ENERGIZING_COFFEE = register(
            new EnergizingCoffeeItem(new Item.Properties().stacksTo(64)),
            "energizing_coffee", SANITY_GROUP);
    /**
     * 记录笔记
     * - 记录员专属物品
     * - 开局给予
     * - 右键使用打开记录界面
     */
    public static final Item WRITTEN_NOTE = register(
            new WrittenNoteItem(new Item.Properties().stacksTo(1)),
            "written_note", ROLE_ITEMS_GROUP);
    /**
     * 巨大便签
     * - 记者专属可购买道具
     * - 生成一个10倍大小的便签实体，可贴在人身上
     */
    public static final Item GIANT_NOTE = register(
            new GiantNoteItem(new Item.Properties().stacksTo(1)),
            "giant_note", ROLE_ITEMS_GROUP);
    /**
     * 炸弹
     * - 炸弹客专属物品
     * - 倒计时10秒，前5秒隐形
     * - 右键传递
     */
    public static final Item BOMB = register(
            new BombItem(new Item.Properties().stacksTo(1)),
            "bomb", ROLE_ITEMS_GROUP);
    /**
     * 轮椅
     */
    public static final Item MODULAR_CHAIR = register(new org.agmas.noellesroles.wheelchair.ModularChairItem(), "modular_wheelchair", io.wifi.starrailexpress.index.TMMItems.WHEELCHAIR_GROUP);
    public static final Item BICYCLE_FRAME = register(new org.agmas.noellesroles.wheelchair.ModularChairItem(
            org.agmas.noellesroles.wheelchair.ChairFrame.BICYCLE), "bicycle_frame", TMMItems.WHEELCHAIR_GROUP);
    public static final Item CHAIR_BICYCLE_HUB = register(new org.agmas.noellesroles.wheelchair.ChairModuleItem(
            "bicycle_hub", 0), "chair_bicycle_hub", TMMItems.WHEELCHAIR_GROUP);
    public static final Item CHAIR_BICYCLE_SEAT = register(new org.agmas.noellesroles.wheelchair.ChairModuleItem(
            "bicycle_seat", 0), "chair_bicycle_seat", TMMItems.WHEELCHAIR_GROUP);
    public static final Item FOUR_WHEEL_CHASSIS = register(new org.agmas.noellesroles.wheelchair.ModularChairItem(true), "four_wheel_chassis", io.wifi.starrailexpress.index.TMMItems.WHEELCHAIR_GROUP);
    public static final Item CHAIR_MODULE_ITEM = register(new org.agmas.noellesroles.wheelchair.ChairModuleItem(), "chair_module", io.wifi.starrailexpress.index.TMMItems.WHEELCHAIR_GROUP);
    public static final Item CHAIR_LAMP = register(new org.agmas.noellesroles.wheelchair.ChairModuleItem("lamp", 0), "chair_lamp", io.wifi.starrailexpress.index.TMMItems.WHEELCHAIR_GROUP);
    public static final Item CHAIR_BATTERY = register(new org.agmas.noellesroles.wheelchair.ChairModuleItem("battery", 900), "chair_battery", io.wifi.starrailexpress.index.TMMItems.WHEELCHAIR_GROUP);
    public static final Item CHAIR_CREATIVE_BATTERY = register(new org.agmas.noellesroles.wheelchair.ChairModuleItem("creative_battery", 65535), "chair_creative_battery", io.wifi.starrailexpress.index.TMMItems.WHEELCHAIR_GROUP);
    public static final Item CHAIR_CARGO = register(new org.agmas.noellesroles.wheelchair.ChairModuleItem("cargo", 0), "chair_cargo", io.wifi.starrailexpress.index.TMMItems.WHEELCHAIR_GROUP);
    public static final Item CHAIR_TRACK = register(new org.agmas.noellesroles.wheelchair.ChairModuleItem("track", 0), "chair_track", io.wifi.starrailexpress.index.TMMItems.WHEELCHAIR_GROUP);
    public static final Item CHAIR_SEAT = register(new org.agmas.noellesroles.wheelchair.ChairModuleItem("seat", 0), "chair_seat", io.wifi.starrailexpress.index.TMMItems.WHEELCHAIR_GROUP);
    public static final Item CHAIR_BUDGET_SEAT = register(new org.agmas.noellesroles.wheelchair.ChairModuleItem("budget_seat", 0), "chair_budget_seat", io.wifi.starrailexpress.index.TMMItems.WHEELCHAIR_GROUP);
    public static final Item CHAIR_DOCK = register(new org.agmas.noellesroles.wheelchair.ChairModuleItem("dock", 0), "chair_dock", io.wifi.starrailexpress.index.TMMItems.WHEELCHAIR_GROUP);
    public static final Item CHAIR_DOCK_EXTENDED = register(new org.agmas.noellesroles.wheelchair.ChairModuleItem("dock_extended", 0), "chair_dock_extended", io.wifi.starrailexpress.index.TMMItems.WHEELCHAIR_GROUP);
    public static final Item CHAIR_HUB_BEARING = register(new org.agmas.noellesroles.wheelchair.ChairModuleItem("hub_bearing", 0), "chair_hub_bearing", io.wifi.starrailexpress.index.TMMItems.WHEELCHAIR_GROUP);
    public static final Item CHAIR_SINGLE_HUB_BEARING = register(new org.agmas.noellesroles.wheelchair.ChairModuleItem("single_hub_bearing", 0), "chair_single_hub_bearing", io.wifi.starrailexpress.index.TMMItems.WHEELCHAIR_GROUP);
    public static final Item CHAIR_SLEW_BEARING = register(new org.agmas.noellesroles.wheelchair.ChairModuleItem("slew_bearing", 0), "chair_slew_bearing", io.wifi.starrailexpress.index.TMMItems.WHEELCHAIR_GROUP);
    public static final Item CHAIR_RIGID_BEARING = register(new org.agmas.noellesroles.wheelchair.ChairModuleItem("rigid_bearing", 0), "chair_rigid_bearing", io.wifi.starrailexpress.index.TMMItems.WHEELCHAIR_GROUP);
    public static final Item CHAIR_4WD_CARGO = register(new org.agmas.noellesroles.wheelchair.ChairModuleItem("4wd_cargo", 0), "chair_4wd_cargo", io.wifi.starrailexpress.index.TMMItems.WHEELCHAIR_GROUP);
    public static final Item CHAIR_4WD_SEAT = register(new org.agmas.noellesroles.wheelchair.ChairModuleItem("4wd_seat", 0), "chair_4wd_seat", io.wifi.starrailexpress.index.TMMItems.WHEELCHAIR_GROUP);
    public static final Item CHAIR_4WD_TRACK = register(new org.agmas.noellesroles.wheelchair.ChairModuleItem("4wd_track", 0), "chair_4wd_track", io.wifi.starrailexpress.index.TMMItems.WHEELCHAIR_GROUP);
    public static final Item CHAIR_4WD_WHEEL = register(new org.agmas.noellesroles.wheelchair.ChairModuleItem("4wd_wheel", 0), "chair_4wd_wheel", io.wifi.starrailexpress.index.TMMItems.WHEELCHAIR_GROUP);
    public static final Item CHAIR_4WD_HUB_BEARING = register(new org.agmas.noellesroles.wheelchair.ChairModuleItem("4wd_hub_bearing", 0), "chair_4wd_hub_bearing", io.wifi.starrailexpress.index.TMMItems.WHEELCHAIR_GROUP);
    public static final Item CHAIR_4WD_SINGLE_HUB_BEARING = register(new org.agmas.noellesroles.wheelchair.ChairModuleItem("4wd_single_hub_bearing", 0), "chair_4wd_single_hub_bearing", io.wifi.starrailexpress.index.TMMItems.WHEELCHAIR_GROUP);
    public static final Item CHAIR_4WD_DIFFERENTIAL_BEARING = register(new org.agmas.noellesroles.wheelchair.ChairModuleItem("4wd_differential_bearing", 0), "chair_4wd_differential_bearing", io.wifi.starrailexpress.index.TMMItems.WHEELCHAIR_GROUP);
    public static final Item CHAIR_4WD_RIGID_BEARING = register(new org.agmas.noellesroles.wheelchair.ChairModuleItem("4wd_rigid_bearing", 0), "chair_4wd_rigid_bearing", io.wifi.starrailexpress.index.TMMItems.WHEELCHAIR_GROUP);
    public static final Item CHAIR_FOUR_SEAT_BODY = register(new org.agmas.noellesroles.wheelchair.ChairModuleItem("four_seat_body", 0), "chair_four_seat_body", io.wifi.starrailexpress.index.TMMItems.WHEELCHAIR_GROUP);
    public static final Item CHAIR_BODY_FRAME = register(new org.agmas.noellesroles.wheelchair.ChairModuleItem("body_frame", 0), "chair_body_frame", io.wifi.starrailexpress.index.TMMItems.WHEELCHAIR_GROUP);
    public static final Item CHAIR_MINI_HELICOPTER = register(new org.agmas.noellesroles.wheelchair.ChairModuleItem("mini_helicopter", 0), "chair_mini_helicopter", io.wifi.starrailexpress.index.TMMItems.WHEELCHAIR_GROUP);
    public static final Item CHAIR_PROPELLER = register(new org.agmas.noellesroles.wheelchair.ChairModuleItem("propeller", 0), "chair_propeller", io.wifi.starrailexpress.index.TMMItems.WHEELCHAIR_GROUP);
    public static final Item CHAIR_VEHICLE_DOOR = register(new org.agmas.noellesroles.wheelchair.ChairModuleItem("vehicle_door", 0), "chair_vehicle_door", io.wifi.starrailexpress.index.TMMItems.WHEELCHAIR_GROUP);
    public static final Item CHAIR_ENGINE_BAY = register(new org.agmas.noellesroles.wheelchair.ChairModuleItem("engine_bay", 0), "chair_engine_bay", io.wifi.starrailexpress.index.TMMItems.WHEELCHAIR_GROUP);
    public static final Item CHAIR_BUMPER = register(new org.agmas.noellesroles.wheelchair.ChairModuleItem("bumper", 0), "chair_bumper", io.wifi.starrailexpress.index.TMMItems.WHEELCHAIR_GROUP);
    public static final Item CHAIR_DIFFERENTIAL_BEARING = register(new org.agmas.noellesroles.wheelchair.ChairModuleItem("differential_bearing", 0), "chair_differential_bearing", io.wifi.starrailexpress.index.TMMItems.WHEELCHAIR_GROUP);
    public static final Item CHAIR_MOTOR = register(new org.agmas.noellesroles.wheelchair.ChairModuleItem("motor", 0), "chair_motor", io.wifi.starrailexpress.index.TMMItems.WHEELCHAIR_GROUP);
    public static final Item CHAIR_CANNON_SHELL = register(new Item(new Item.Properties()), "chair_cannon_shell", io.wifi.starrailexpress.index.TMMItems.WHEELCHAIR_GROUP);
    public static final Item CHAIR_LEAD_SHOT = register(new Item(new Item.Properties()), "chair_lead_shot", TMMItems.WHEELCHAIR_GROUP);
    public static final Item CHAIR_CANNON = register(new org.agmas.noellesroles.wheelchair.ChairModuleItem("cannon", 0), "chair_cannon", io.wifi.starrailexpress.index.TMMItems.WHEELCHAIR_GROUP);
    public static final Item CHAIR_GRAPPLE = register(new org.agmas.noellesroles.wheelchair.ChairModuleItem("grapple", 0), "chair_grapple", io.wifi.starrailexpress.index.TMMItems.WHEELCHAIR_GROUP);
    public static final Item CHAIR_SHOCK_GUN = register(new org.agmas.noellesroles.wheelchair.ChairModuleItem("shock_gun", 100), "chair_shock_gun", io.wifi.starrailexpress.index.TMMItems.WHEELCHAIR_GROUP);
    public static final Item CHAIR_TRANSMISSION = register(new Item(new Item.Properties()), "chair_transmission", TMMItems.WHEELCHAIR_GROUP);
    public static final Item CHAIR_WHEEL = register(new org.agmas.noellesroles.wheelchair.ChairModuleItem("wheel", 0), "chair_wheel", io.wifi.starrailexpress.index.TMMItems.WHEELCHAIR_GROUP);
    public static final Item CHAIR_BUDGET_WHEEL = register(new org.agmas.noellesroles.wheelchair.ChairModuleItem("budget_wheel", 0), "chair_budget_wheel", io.wifi.starrailexpress.index.TMMItems.WHEELCHAIR_GROUP);
    public static final Item CHAIR_ADVANCED_WHEEL = register(new org.agmas.noellesroles.wheelchair.ChairModuleItem("advanced_wheel", 0), "chair_advanced_wheel", io.wifi.starrailexpress.index.TMMItems.WHEELCHAIR_GROUP);
    public static final Item WHEELCHAIR_WARRANTY = register(
            new org.agmas.noellesroles.game.roles.innocence.auto_mechanic.WheelchairWarrantyItem(),
            "wheelchair_warranty", TMMItems.WHEELCHAIR_GROUP);
    public static final Item WHEELCHAIR_LOCK = register(
            new org.agmas.noellesroles.wheelchair.WheelchairLockItem(), "wheelchair_lock", TMMItems.WHEELCHAIR_GROUP);
    public static final Item WHEELCHAIR = register(
            new WheelchairItem(),
            "wheelchair", ROLE_ITEMS_GROUP);

    /**
     * 巫师法杖 / 魔药
     */
    public static final Item WIZARD_STAFF = register(
            new org.agmas.noellesroles.content.item.WizardStaffItem(new Item.Properties().stacksTo(1)),
            "wizard_staff", ROLE_ITEMS_GROUP);
    public static final Item APPRENTICE_WAND = register(
            new org.agmas.noellesroles.content.item.ApprenticeWandItem(new Item.Properties().stacksTo(1)),
            "apprentice_wand", ROLE_ITEMS_GROUP);
    public static final Item WIZARD_POTION = register(
            new org.agmas.noellesroles.content.item.WizardPotionItem(new Item.Properties().stacksTo(16)),
            "wizard_potion", ROLE_ITEMS_GROUP);

    /**
     * 占卜家晶球
     */
    public static final Item CRYSTAL_BALL = register(
            new org.agmas.noellesroles.content.item.CrystalBallItem(new Item.Properties().stacksTo(1)),
            "crystal_ball", ROLE_ITEMS_GROUP);
    // 新增物品：短管霰弹枪 / 防暴盾 / 警棍 / 对讲机
    public static final Item SHORT_SHOTGUN = register(
            new org.agmas.noellesroles.content.item.ShortShotgunItem(
                    new Item.Properties().stacksTo(1).durability(1)),
            "short_shotgun", WEAPONS_GROUP);
    public static final Item RIOT_SHIELD = register(
            new org.agmas.noellesroles.content.item.RiotShieldItem(
                    new Item.Properties().stacksTo(1).durability(1)),
            "riot_shield", WEAPONS_GROUP);
    public static final Item BATON = register(
            new org.agmas.noellesroles.content.item.BatonItem(
                    new Item.Properties().stacksTo(1).durability(4)),
            "baton", WEAPONS_GROUP);
    public static final Item BONE_STAFF = register(
            new org.agmas.noellesroles.content.item.BoneStaffItem(
                    new Item.Properties().stacksTo(1).durability(5)),
            "bone_staff", WEAPONS_GROUP);
    /**
     * 格罗赛尔游记
     * - 右键蓄力1秒将瞄准的目标玩家放逐进游记（配置坐标）
     * - 游记内无法攻击/受伤、无法使用技能/物品，死亡改判为持有者击杀
     * - 站上信标即可回归被放逐前的位置
     * - 使用后进入75秒冷却
     */
    public static final Item GROSELL_TRAVELOG = register(
            new org.agmas.noellesroles.content.item.GrosellTravelogItem(
                    new Item.Properties().stacksTo(1)),
            "grosell_travelog", ROLE_ITEMS_GROUP);
    public static final Item LEON_BLUE_HERB = register(
            new org.agmas.noellesroles.content.item.LeonBlueHerbItem(
                    new Item.Properties().stacksTo(1)),
            "leon_blue_herb", ROLE_ITEMS_GROUP);
    public static final Item LEON_RED_HERB = register(
            new org.agmas.noellesroles.content.item.LeonRedHerbItem(
                    new Item.Properties().stacksTo(1)),
            "leon_red_herb", ROLE_ITEMS_GROUP);
    public static final Item RADIO = register(
            new org.agmas.noellesroles.content.item.RadioItem(new Item.Properties().stacksTo(1)),
            "radio", TOOLS_GROUP);
    public static final Item SPEAKER = register(
            new org.agmas.noellesroles.content.item.SpeakerItem(new Item.Properties().stacksTo(1)),
            "speaker", TOOLS_GROUP);
    public static final Item MONITORING_TERMINAL = register(
            new org.agmas.noellesroles.content.item.MonitoringTerminalItem(
                    new Item.Properties().stacksTo(1)),
            "monitoring_terminal", TOOLS_GROUP);
    public static final Item PORTABLE_CAMERA = register(
            new org.agmas.noellesroles.content.item.PortableCameraItem(
                    new Item.Properties().stacksTo(1)),
            "portable_camera", TOOLS_GROUP);
    /**
     * 记者终端
     * - 图标沿用远程监控终端的材质，手持时不渲染模型（INVISIBLE_ITEMS）
     * - 右键查看戴摄像头盔玩家的视角
     */
    public static final Item REPORTER_TERMINAL = register(
            new org.agmas.noellesroles.content.item.ReporterTerminalItem(
                    new Item.Properties().stacksTo(1)),
            "reporter_terminal", TOOLS_GROUP);
    public static final Item DEALER_PACKAGE = register(
            new DealerPackageItem(new Item.Properties().stacksTo(1)),
            "dealer_package", ROLE_ITEMS_GROUP);
    public static final Item LOAN_CONTRACT = register(
            new LoanContractItem(new Item.Properties().stacksTo(1)),
            "loan_contract", ROLE_ITEMS_GROUP);
    public static final Item INSURANCE = register(
            new InsuranceItem(new Item.Properties().stacksTo(1)),
            "insurance", ROLE_ITEMS_GROUP);
    /**
     * 锁
     * - 工程师专属物品
     * - 工程师商店购买
     * - 右键门：将门锁上，使用撬锁器时需要解锁，失败后损坏撬锁器
     * - 默认长度为6，如有需要以后可以利用json进行配置
     */
    public static final Item LOCK_ITEM = register(
            new LockItem(6, 0.1f, new Item.Properties().stacksTo(1)),
            "lock", ROLE_ITEMS_GROUP);

    /**
     * 怀表
     * - 右键使用查看当前局内游戏时间
     * - 使用后进入60秒冷却
     * - 钟表匠商店可用100金币购买
     */
    public static final Item POCKET_WATCH = register(
            new PocketWatchItem(new Item.Properties().stacksTo(1)),
            "pocket_watch", TOOLS_GROUP);

    /**
     * 肾上腺素
     * - 一次性道具
     * - 对目标使用后增加体力上限
     */
    public static final Item ADRENALINE = register(
            new AdrenalineItem(new Item.Properties().stacksTo(1)),
            "adrenaline", CONSUMABLES_GROUP);

    /**
     * 抗生素
     * - 一次性道具
     * - 对目标使用后使目标解除中毒
     */
    public static final Item ANTIBIOTIC = register(
            new AntibioticItem(new Item.Properties().stacksTo(1)),
            "antibiotic", CONSUMABLES_GROUP);

    /**
     * 鹤顶红
     * - 一次性道具
     * - 对目标使用后使目标中毒
     */
    public static final Item HEDINGHONG = register(
            new HedinghongItem(new Item.Properties().stacksTo(1)),
            "hedinghong", CONSUMABLES_GROUP);

    /**
     * 狗皮膏药
     * - 一次性道具
     * - 对目标使用后使目标30秒内san值不会下降
     */
    public static final Item DOGSKIN_PLASTER = register(
            new DogskinPlasterItem(new Item.Properties().stacksTo(1)),
            "dogskin_plaster", SANITY_GROUP);

    /**
     * 维生素
     * - 一次性道具
     * - 对目标使用后使其获得san值恢复
     */
    public static final Item ALCHEMIST_BUFF_POTION = register(
            new AlchemistBuffPotionItem(new Item.Properties().stacksTo(1)),
            "alchemist_buff_potion", CONSUMABLES_GROUP);

    /**
     * 消防斧
     * - 5点耐久
     * - Shift+右键：直接撬开门，消耗1点耐久，30秒冷却
     * - 直接右键：像刀一样举起，蓄力2秒，可击杀一名玩家，消耗3点耐久（需剩余耐久>=3）
     * - 击杀玩家会触发误杀惩罚
     */
    public static final Item FIRE_AXE = register(
            new FireAxeItem(new Item.Properties().stacksTo(1).durability(FireAxeItem.MAX_DURABILITY)),
            "fire_axe", WEAPONS_GROUP);
    public static final Item THROWING_KNIFE = register(
            new ThrowingKnife((new Item.Properties()).stacksTo(1)), "throwing_knife",
            WEAPONS_GROUP);
    // 飞斧 - 强盗的可投掷武器：直线飞行、穿透击杀 2 名玩家、撞墙钉住 5 秒后消失
    public static final Item THROWING_AXE = register(
            new ThrowingAxeItem((new Item.Properties()).stacksTo(1)), "throwing_axe",
            WEAPONS_GROUP);
    /**
     * 飞斧唯一的死亡原因（与飞斧物品注册 id 一致）。
     *
     * <p>飞斧实体命中时优先用自身物品栈的注册 id 作为死因，物品栈为空时回退到这里；
     * 两者同为 {@code noellesroles:throwing_axe}，不再存在 {@code throwing_axe_hit}。
     */
    public static final ResourceLocation THROWING_AXE_DEATH_REASON = Noellesroles.id("throwing_axe");

    // 竹子 - 蓄力投掷，途中最多挂上 2 名玩家，从发射起 10 秒后消失
    public static final Item BAMBOO = register(
            new ThrownBambooItem((new Item.Properties()).stacksTo(8)), "bamboo",
            WEAPONS_GROUP);
    public static final Item DRAGON_SPEAR = register(
            new org.agmas.noellesroles.game.dragon.weapon.DragonSpearItem(new Item.Properties().stacksTo(1)),
            "dragon_spear", WEAPONS_GROUP);

    // 竹枪 - 右键沿视线伸长最多 10 格 / 3 秒，命中玩家击杀后收回
    public static final Item BAMBOO_SPEAR = register(
            new BambooSpearItem((new Item.Properties()).stacksTo(1).durability(3)), "bamboo_spear",
            WEAPONS_GROUP);

    // 灵梦的御币
    public static final Item REIMU_GOHEI = register(
            new GoheiItem((new Item.Properties()).stacksTo(1)), "reimu_gohei",
            WEAPONS_GROUP);
    // 弹幕
    public static final Item DANMUKU = register(
            new DanmukuItem((new Item.Properties()).stacksTo(8)), "danmuku",
            WEAPONS_GROUP);
    // 迷你八卦炉
    public static final Item MINI_BAGUALU = register(
            new MinibagualuItem((new Item.Properties()).stacksTo(1).durability(1)), "mini_bagualu",
            WEAPONS_GROUP);
    // ==================== Dream（Dream）专属 ====================
    /**
     * Dream 的铁斧
     * - 12点耐久，命中消耗1点；商店第二次购买半价
     * - 左键：蓄力条满才能攻击，扣虚拟血量（平A 9 / 跳劈 12；狂暴 12 / 20），命中眩晕
     * - 右键：原地跳跃（0.2s冷却）
     */
    public static final Item DREAM_AXE = register(
            new org.agmas.noellesroles.content.item.DreamAxeItem(
                    new Item.Properties().stacksTo(1).durability(12)
                            // 斧头攻速：蓄力条 ~1.1 秒充满（伤害走虚拟血量，原版攻击力无效）
                            .attributes(AxeItem.createAttributes(Tiers.IRON, 0.0F, -3.1F))),
            "dream_axe", ROLE_ITEMS_GROUP, WEAPONS_GROUP);
    /**
     * Dream 的钻石剑
     * - 继承原版钻石剑（属性/材质/耐久与原版一致），攻击逻辑复刻原版（蓄力/暴击/横扫）
     * - 伤害扣除的是虚拟血量；持有者职业需开启 canUseSpVanillaWeapon
     */
    public static final Item DREAM_DIAMOND_SWORD = register(
            new org.agmas.noellesroles.content.item.DreamDiamondSwordItem(
                    new Item.Properties().stacksTo(1).durability(12)
                            // 与原版钻石剑完全一致：攻击力 3+4=7、攻速 -2.4
                            .attributes(SwordItem.createAttributes(Tiers.DIAMOND, 3,
                                    -2.4F))),
            "dream_diamond_sword", ROLE_ITEMS_GROUP, WEAPONS_GROUP);
    /**
     * Dream 的重锤
     * - 继承原版重锤（属性/材质/耐久与原版一致），攻击逻辑复刻原版（下落高度加伤/坠击击退/免摔伤）
     * - 伤害扣除的是虚拟血量；持有者职业需开启 canUseSpVanillaWeapon
     */
    public static final Item DREAM_MACE = register(
            new org.agmas.noellesroles.content.item.DreamMaceItem(
                    new Item.Properties().stacksTo(1).durability(12)
                            .attributes(MaceItem.createAttributes())),
            "dream_mace", ROLE_ITEMS_GROUP, WEAPONS_GROUP);
    /**
     * 巨幕面具
     * - 右键：Dream 进入狂暴状态（120s冷却）；购买时附赠一层护盾
     */
    public static final Item DREAM_MASK = register(
            new org.agmas.noellesroles.content.item.DreamMaskItem(new Item.Properties().stacksTo(1)),
            "dream_mask", ROLE_ITEMS_GROUP);
    /**
     * Dream 的钻石镐
     * - 潜行+右键：撬开门（无法锁门），破坏动静很大（额外响亮破坏声）
     */
    public static final Item DREAM_PICKAXE = register(
            new org.agmas.noellesroles.content.item.DreamPickaxeItem(new Item.Properties().stacksTo(1)),
            "dream_pickaxe", ROLE_ITEMS_GROUP, TOOLS_GROUP);
    /**
     * Dream 的船
     * - 对地面使用：放置一条船，强制周围玩家乘坐，10s后消失；60s冷却
     */
    public static final Item DREAM_BOAT = register(
            new org.agmas.noellesroles.content.item.DreamBoatItem(new Item.Properties().stacksTo(1)),
            "dream_boat", ROLE_ITEMS_GROUP);
    /**
     * 范围关灯
     * - 右键：熄灭半径30格内的灯（一次性）
     */
    public static final Item AREA_BLACKOUT = register(
            new AreaBlackoutItem(new Item.Properties().stacksTo(1)),
            "area_blackout", ROLE_ITEMS_GROUP);

    /**
     * Dream 酿的酒
     * - 制酒技能产物；喝下隐身10s，期间无法攻击、无法受伤
     */
    public static final Item DREAM_WINE = register(
            new org.agmas.noellesroles.content.item.DreamWineItem(new Item.Properties().stacksTo(1)),
            "dream_wine", ROLE_ITEMS_GROUP, CONSUMABLES_GROUP);
    /**
     * 设陷者大招「捕网枪」
     * - G 键（选中捕网类型）花费200金币购得，到手即150s初始冷却
     * - 右键发射捕网：命中玩家或落地后禁锢半径5格内玩家8s；150s冷却
     */
    public static final Item TRAPPER_NET_GUN = register(
            new org.agmas.noellesroles.content.item.TrapperNetGunItem(new Item.Properties().stacksTo(1)),
            "trapper_net_gun", ROLE_ITEMS_GROUP);
    /**
     * 绳索
     * - 2点耐久
     * - 右键：将前方直线距离12格内你瞄准的玩家拉到自己身前
     * - 每次右键后进入3秒冷却，成功拉取且非创造模式时进入5秒冷却并消耗1点耐久
     */
    public static final Item ROPE = register(
            new RopeItem(new Item.Properties().stacksTo(1).durability(2)),
            "rope", TOOLS_GROUP);
    /**
     * 钳子（滞时鬼初始物品）
     * - 无耐久，可无限次使用
     * - 右键摄像头：使其失灵 90 秒
     * - 每成功破坏一个摄像头，进入 30 秒原版物品冷却
     */
    public static final Item CAMERA_SHEARS = register(
            new CameraShearsItem(new Item.Properties().stacksTo(1)),
            "camera_shears", TOOLS_GROUP);
    /**
     * 灭火器
     * - 5点耐久
     * - 右键对人喷射：每使用一次消耗1点耐久
     * 长按右键持续喷射：最多持续5秒，持续消耗耐久
     * - 对人喷射效果：缓慢 + 失明（持续1.5秒）
     * - 持续喷射同一人会刷新效果时间
     * - 如果被喷射的人被纵火犯浇湿，则清除浇湿状态
     */
    public static final Item EXTINGUISHER = register(
            new ExtinguisherItem(new Item.Properties().stacksTo(1).durability(60)),
            "extinguisher");

    /**
     * 存折
     * - 用于查看和记录金币数量
     * - 右键使用显示当前金币
     */
    public static final Item PASSBOOK = register(
            new PassbookItem(new Item.Properties().stacksTo(1)),
            "passbook", TOOLS_GROUP);

    /**
     * 药剂素材
     * - 用于药剂相关合成
     */
    public static final Item ALCHEMY_MATERIAL = register(
            new AlchemyMaterialItem(new Item.Properties().stacksTo(64)),
            "alchemy_material", ROLE_ITEMS_GROUP);

    /**
     * 签名纸
     */
    public static final Item SIGNATURE_PAPER = register(
            new SignaturePaperItem(new Item.Properties().stacksTo(1)),
            "signature_paper", ROLE_ITEMS_GROUP);

    /**
     * 生死状
     */
    public static final Item LIFE_AND_DEATH_SHAPE = register(
            new SignedPaperItem(new Item.Properties().stacksTo(1)),
            "life_and_death_shape", ROLE_ITEMS_GROUP);

    /**
     * 明星签名
     */
    public static final Item SIGNED_PAPER = register(
            new SignedPaperItem(new Item.Properties().stacksTo(1)),
            "signed_paper", ROLE_ITEMS_GROUP);

    /**
     * 雇佣契约（未签订/已签订共用物品）
     */
    public static final Item MERCENARY_CONTRACT = register(
            new MercenaryContractItem(new Item.Properties().stacksTo(1)),
            "mercenary_contract", ROLE_ITEMS_GROUP);

    /** 信使信封（发送用） */
    public static final Item COURIER_MAIL = register(
            new org.agmas.noellesroles.content.item.CourierMailItem(new Item.Properties().stacksTo(1)),
            "courier_mail", ROLE_ITEMS_GROUP);

    /** 信使信封（接收用） */
    public static final Item RECEIVED_MAIL = register(
            new org.agmas.noellesroles.content.item.CourierMailItem(new Item.Properties().stacksTo(1)),
            "received_mail", ROLE_ITEMS_GROUP);

    /**
     * 时停钟
     */
    public static final Item TIME_STOP_CLOCK = register(
            new TimeStopClock(new Item.Properties().stacksTo(1).durability(TimeStopClock.MAX_DURABILITY)
                    .component(DataComponents.CUSTOM_DATA, TimeStopClock.getDefaultCustomData())),
            "time_stop_clock", ROLE_ITEMS_GROUP);

    /**
     * 处刑者手枪
     * - 愚者专属武器
     * - 只能对"异端"效果的玩家造成伤害（一击必杀）
     * - 初始子弹数1，只能通过塔罗会补充
     */
    public static final Item EXECUTIONER_GUN = register(
            new org.agmas.noellesroles.game.roles.innocence.fool.ExecutionerGunItem(
                    new Item.Properties().stacksTo(1)),
            "executioner_gun", WEAPONS_GROUP);

    /**
     * 零一五 - 三发手枪
     * - 右键开枪，可连续开三枪（命中或落空都消耗一发）
     * - 一枪命中只会给3秒缓慢2
     * - 同一玩家被命中两次则造成击杀
     * - 打完三发后进入15秒冷却，射程30格
     * - 材质沿用一次性手枪
     * - 无限耐久
     */
    public static final Item ZERO_ONE_FIVE_GUN = register(
            new org.agmas.noellesroles.content.item.ZeroOneFiveGunItem(
                    new Item.Properties().stacksTo(1)),
            "zero_one_five_gun", WEAPONS_GROUP);

    /**
     * 幽露技能物品「不请自来」
     * - 幽露商店 80 金币购买一次，可反复使用
     * - 第一次使用放置沿地面向前滑行的球形锚点（仅本人可见）
     * - 第二次使用传送到锚点位置，随后进入 30s 冷却
     */
    public static final Item YOULU_ANCHOR = register(
            new org.agmas.noellesroles.content.item.YouluAnchorItem(
                    new Item.Properties().stacksTo(1)),
            "youlu_anchor", ROLE_ITEMS_GROUP);

    /**
     * 幽露技能物品「遮天闭目」
     * - 幽露商店 100 金币购买一次，可反复使用
     * - 向前释放穿墙烟雾，锥形范围内玩家 8s 失明+黑暗
     * - 60s 冷却
     */
    public static final Item YOULU_SMOKE = register(
            new org.agmas.noellesroles.content.item.YouluSmokeItem(
                    new Item.Properties().stacksTo(1)),
            "youlu_smoke", ROLE_ITEMS_GROUP);

    /**
     * 尊名纸条
     * - 愚者商店购买（50金币）
     * - 右键墙壁/地面贴附，生成不可破坏的文本实体
     * - 玩家对着纸条按V键祷告，获得"塔罗会成员"标签
     */
    public static final Item HONORED_NOTE = register(
            new org.agmas.noellesroles.game.roles.innocence.fool.HonoredNoteItem(
                    new Item.Properties().stacksTo(16)),
            "honored_note", ROLE_ITEMS_GROUP);

    /**
     * 灵性斗篷
     * - 愚者商店购买（200金币）
     * - 右键使用后获得5秒无敌、无法攻击、移动速度不变
     * - 冷却90秒
     */
    public static final Item SPIRIT_CLOAK = register(
            new org.agmas.noellesroles.game.roles.innocence.fool.SpiritCloakItem(
                    new Item.Properties().stacksTo(1)),
            "spirit_cloak", ROLE_ITEMS_GROUP);

    // 封印物：收益与代价并存的稀有神秘物品。
    public static final Item SEALED_COIN_OF_ECHOES = register(
            new SealedArtifactItem(new Item.Properties().stacksTo(1).rarity(Rarity.RARE),
                    SealedArtifactItem.Tier.FRAGMENT, "sealed_coin_of_echoes"),
            "sealed_coin_of_echoes", SEALED_ARTIFACTS_GROUP);
    public static final Item SEALED_BLIND_LANTERN = register(
            new SealedArtifactItem(new Item.Properties().stacksTo(1).rarity(Rarity.RARE),
                    SealedArtifactItem.Tier.FRAGMENT, "sealed_blind_lantern"),
            "sealed_blind_lantern", SEALED_ARTIFACTS_GROUP);
    public static final Item SEALED_RUSTED_ANKLET = register(
            new SealedArtifactItem(new Item.Properties().stacksTo(1).rarity(Rarity.RARE),
                    SealedArtifactItem.Tier.RELIC, "sealed_rusted_anklet"),
            "sealed_rusted_anklet", SEALED_ARTIFACTS_GROUP);
    public static final Item SEALED_MIRROR_SHARD = register(
            new SealedArtifactItem(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC),
                    SealedArtifactItem.Tier.RELIC, "sealed_mirror_shard"),
            "sealed_mirror_shard", SEALED_ARTIFACTS_GROUP);
    public static final Item SEALED_BREATHLESS_BREAD = register(
            new SealedArtifactItem(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC),
                    SealedArtifactItem.Tier.ANOMALY, "sealed_breathless_bread"),
            "sealed_breathless_bread", SEALED_ARTIFACTS_GROUP);
    public static final Item SEALED_THUNDERBOLT_NAIL = register(
            new SealedArtifactItem(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC),
                    SealedArtifactItem.Tier.ANOMALY, "sealed_thunderbolt_nail"),
            "sealed_thunderbolt_nail", SEALED_ARTIFACTS_GROUP);
    public static final Item SEALED_VANISHING_CLOAK = register(
            new SealedArtifactItem(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC),
                    SealedArtifactItem.Tier.CALAMITY, "sealed_vanishing_cloak"),
            "sealed_vanishing_cloak", SEALED_ARTIFACTS_GROUP);
    public static final Item SEALED_DOORLESS_KEY = register(
            new SealedArtifactItem(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC),
                    SealedArtifactItem.Tier.CALAMITY, "sealed_doorless_key"),
            "sealed_doorless_key", SEALED_ARTIFACTS_GROUP);
    public static final Item SEALED_HUNGRY_PURSE = register(
            new SealedArtifactItem(new Item.Properties().stacksTo(1).rarity(Rarity.RARE),
                    SealedArtifactItem.Tier.FRAGMENT, "sealed_hungry_purse"),
            "sealed_hungry_purse", SEALED_ARTIFACTS_GROUP);
    public static final Item SEALED_WHISPER_BELL = register(
            new SealedArtifactItem(new Item.Properties().stacksTo(1).rarity(Rarity.RARE),
                    SealedArtifactItem.Tier.RELIC, "sealed_whisper_bell"),
            "sealed_whisper_bell", SEALED_ARTIFACTS_GROUP);
    public static final Item SEALED_SPLINTERED_COMPASS = register(
            new SealedArtifactItem(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC),
                    SealedArtifactItem.Tier.ANOMALY, "sealed_splintered_compass"),
            "sealed_splintered_compass", SEALED_ARTIFACTS_GROUP);
    public static final Item SEALED_LAST_MATCH = register(
            new SealedArtifactItem(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC),
                    SealedArtifactItem.Tier.CALAMITY, "sealed_last_match"),
            "sealed_last_match", SEALED_ARTIFACTS_GROUP);

    public static final List<Item> SEALED_ARTIFACTS = List.of(
            SEALED_COIN_OF_ECHOES,
            SEALED_BLIND_LANTERN,
            SEALED_RUSTED_ANKLET,
            SEALED_MIRROR_SHARD,
            SEALED_BREATHLESS_BREAD,
            SEALED_THUNDERBOLT_NAIL,
            SEALED_VANISHING_CLOAK,
            SEALED_DOORLESS_KEY,
            SEALED_HUNGRY_PURSE,
            SEALED_WHISPER_BELL,
            SEALED_SPLINTERED_COMPASS,
            SEALED_LAST_MATCH);

    public static final Item ZHANWEIFU1 = registrar.create("zhanweifu1",
            new Item(new Item.Properties().stacksTo(64)));
    public static final Item ZHANWEIFU2 = registrar.create("zhanweifu2",
            new Item(new Item.Properties().stacksTo(64)));

    // 轮盘赌专用道具；普通手铐和药剂不复用桌内行为。
    public static final Map<org.agmas.noellesroles.game.minigame.roulette.RouletteItem, Item> ROULETTE_TOOLS = createRouletteTools();

    private static Map<org.agmas.noellesroles.game.minigame.roulette.RouletteItem, Item> createRouletteTools() {
        var result = new java.util.EnumMap<org.agmas.noellesroles.game.minigame.roulette.RouletteItem, Item>(
                org.agmas.noellesroles.game.minigame.roulette.RouletteItem.class);
        for (var kind : org.agmas.noellesroles.game.minigame.roulette.RouletteItem.values()) {
            result.put(kind, register(new org.agmas.noellesroles.game.minigame.roulette.RouletteToolItem(kind),
                    kind.itemId(), MISC_ITEMS_GROUP));
        }
        return java.util.Collections.unmodifiableMap(result);
    }

    // 旧六道具保留 ID，赌桌内映射为对应的新规则，不再随机发放。
    public static final Item MAGNIFYING_GLASS = register(new Item(new Item.Properties().stacksTo(64)) {
        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip,
                TooltipFlag flag) {
            tooltip.add(Component.translatable("noellesroles.game.devil_roulette.tooltip.magnifying_glass")
                    .withStyle(ChatFormatting.GRAY));
        }
    }, "magnifying_glass", MISC_ITEMS_GROUP);
    public static final Item CHEWING = register(new Item(new Item.Properties().stacksTo(64)) {
        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip,
                TooltipFlag flag) {
            tooltip.add(Component.translatable("noellesroles.game.devil_roulette.tooltip.chewing")
                    .withStyle(ChatFormatting.GRAY));
        }
    }, "chewing", MISC_ITEMS_GROUP);
    public static final Item CLIP = register(new Item(new Item.Properties().stacksTo(64)) {
        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip,
                TooltipFlag flag) {
            tooltip.add(Component.translatable("noellesroles.game.devil_roulette.tooltip.clip")
                    .withStyle(ChatFormatting.GRAY));
        }
    }, "clip", MISC_ITEMS_GROUP);
    public static final Item STEEL_BALL = register(new Item(new Item.Properties().stacksTo(64)) {
        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip,
                TooltipFlag flag) {
            tooltip.add(Component.translatable("noellesroles.game.devil_roulette.tooltip.steel_ball")
                    .withStyle(ChatFormatting.GRAY));
        }
    }, "steel_ball", MISC_ITEMS_GROUP);
    public static final Item REVERSING_CARD = register(new Item(new Item.Properties().stacksTo(64)) {
        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip,
                TooltipFlag flag) {
            tooltip.add(Component.translatable("noellesroles.game.devil_roulette.tooltip.reversing_card")
                    .withStyle(ChatFormatting.GRAY));
        }
    }, "reversing_card", MISC_ITEMS_GROUP);
    public static final Item TELEPHONE = register(new Item(new Item.Properties().stacksTo(64)) {
        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip,
                TooltipFlag flag) {
            tooltip.add(Component.translatable("noellesroles.game.devil_roulette.tooltip.telephone")
                    .withStyle(ChatFormatting.GRAY));
        }
    }, "telephone", MISC_ITEMS_GROUP);

    /**
     * C4炸药
     * - 右键玩家：在目标玩家身上放置C4
     * - 右键空气：投掷C4实体
     */
    public static final Item C4 = register(
            new org.agmas.noellesroles.content.item.C4Item(new Item.Properties().stacksTo(16)),
            "c4", ROLE_ITEMS_GROUP);

    /**
     * C4引爆器
     * - 右键使用：引爆所有已放置的C4
     */
    public static final Item C4_DETONATOR = register(
            new org.agmas.noellesroles.content.item.C4DetonatorItem(new Item.Properties().stacksTo(1)),
            "c4_detonator", ROLE_ITEMS_GROUP);

    /**
     * 钳子
     * - 右键玩家：拆除玩家身上的C4
     * - 右键空气：拆除地面的C4实体
     */
    public static final Item PLIERS = register(
            new org.agmas.noellesroles.content.item.PliersItem(
                    new Item.Properties().stacksTo(1).durability(3)),
            "pliers", TOOLS_GROUP);

    /**
     * 开灯
     * - 立即结束关灯时间并清除全场黑暗与失明药水效果
     * - 未处于关灯时间无法购买
     */
    public static final Item LIGHTUP = register(
            new Item(new Item.Properties().stacksTo(1)),
            "lightup", MISC_ITEMS_GROUP);

    /**
     * 监控恢复
     * - 立即结束监控失灵时间
     * - 未处于监控失灵期间无法购买
     */
    public static final Item MONITOR_RECOVERY = register(
            new Item(new Item.Properties().stacksTo(1)),
            "monitor_recovery", MISC_ITEMS_GROUP);

    /**
     * 子弹
     * - 右键使用：装填子弹
     */
    public static final Item BULLET = register(
            new org.agmas.noellesroles.content.item.BulletItem(new Item.Properties().stacksTo(64)),
            "bullet", CONSUMABLES_GROUP);

    /**
     * 磁铁
     * - 携带在物品栏中时持续吸取周围8格内的掉落物到自己身边
     */
    public static final Item MAGNET = register(
            new MagnetItem(new Item.Properties().stacksTo(1)),
            "magnet", TOOLS_GROUP);

    /**
     * 运输物品（场景任务「运输点任务」）
     * - 在运输点起点右键获得此物品
     * - 手持此物品右键运输点终点即可完成运输任务
     */
    public static final Item TRANSPORT_PACKAGE = register(
            new Item(new Item.Properties().stacksTo(1)),
            "transport_package", MISC_ITEMS_GROUP);

    public static final Item SCARLET_PERCEPTION_SWORD = register(
            new ScarletPerceptionSwordItem(
                    new Item.Properties().stacksTo(1)
                            .attributes(ScarletPerceptionSwordItem.createAttributes(Tiers.WOOD, 0.0F, -0.5F))),
            "scarlet_perception_sword", ROLE_ITEMS_GROUP, WEAPONS_GROUP);

    public static final Item YOUMU_SWORD = register(
            new ScarletPerceptionSwordItem(
                    new Item.Properties().stacksTo(1)
                            .attributes(THKonpakuYoumuRole.createYoumuSwordAttributes())),
            "youmu_sword", ROLE_ITEMS_GROUP, WEAPONS_GROUP);

    /** 突击兵的扑击手套：开局自带，任何人都能使用。 */
    public static final Item POUNCE_GLOVE = register(
            new org.agmas.noellesroles.content.item.PounceGloveItem(new Item.Properties().stacksTo(1)),
            "pounce_glove", ROLE_ITEMS_GROUP);

    /** 突击兵商店的一次性钩索：任何人都能使用。 */
    public static final Item GRAPPLE_HOOK = register(
            new org.agmas.noellesroles.content.item.GrappleHookItem(new Item.Properties().stacksTo(1)),
            "grapple_hook", ROLE_ITEMS_GROUP);

    public static final ItemStack ExamplerPsychoItemStack = TMMItems.PSYCHO_MODE.getDefaultInstance();
    public static Map<Item, Integer> ITEM_COOLDOWNS = new HashMap<>();

    /**
     * 计算解药（Antidote）的冷却时间：
     * - 医生职业：15秒
     * - 非医生职业：30秒
     * - 若场上存在疫使，冷却额外减少40%（无论是否医生）
     */
    public static int getAntidoteCooldown(ServerPlayer player) {
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.serverLevel());
        int cd = gameWorld.isRole(player, ModRoles.DOCTOR) ? getInTicks(0, 15) : getInTicks(0, 30);
        for (ServerPlayer sp : player.serverLevel().players()) {
            if (gameWorld.isRole(sp, ModRoles.INFECTED)) {
                cd = (int) (cd * 0.6);
                break;
            }
        }
        return cd;
    }

    static {
        // 不需要单独注册！！！！
        // 不需要单独注册！！！！
        // 直接在 Item类里面 implement即可！！！
        // 直接在 Item类里面 implement即可！！！
        var examplerPsychoLore = new ItemLore(
                List.of(Component.translatable("itemstack.exampler.psychoitem.item_lore.1"),
                        Component.translatable("itemstack.exampler.psychoitem.item_lore.2")));
        ExamplerPsychoItemStack.set(DataComponents.LORE, examplerPsychoLore);
        ExamplerPsychoItemStack.set(DataComponents.ITEM_NAME,
                Component.translatable("itemstack.exampler.psychoitem.item_name"));
        ChargeableItemRegistry.register(ANTIDOTE_REAGENT, new AntidoteReagentChargeItem());
        ChargeableItemRegistry.register(ModItems.STALKER_KNIFE, new StalkerKnifeChargeItem());
        ChargeableItemRegistry.register(ModItems.SILENCE_TOTEM, new SilenceTotemChargeItem());
        ChargeableItemRegistry.register(ModItems.STALKER_KNIFE_OFFHAND, new StalkerKnifeChargeItem());
        ChargeableItemRegistry.register(TOXIN, new ToxinChargeItem());
        ChargeableItemRegistry.register(ModItems.THROWING_KNIFE, new KnifeChargeableItem());
        ChargeableItemRegistry.register(SUKUNA_DISMANTLE, new KnifeChargeableItem());
        ChargeableItemRegistry.register(ANTIDOTE, new AntidoteChargeItem());
    }
    // public static final Item SHERIFF_GUN_MAINTENANCE = register(
    // new SheriffGunMaintenanceItem(new Item.Settings().maxCount(1)),
    // "sheriff_gun_maintenance"
    // );
    // public static final Item SHERIFF_GUN_MAINTENANCE = register(
    // new SheriffGunMaintenanceItem(new Item.Settings().maxCount(1)),
    // "sheriff_gun_maintenance"
    // );

    /**
     * 桃木钉
     * - 诡客商店专属（Guest Ghost）
     * - 对布袋鬼使用，使其鬼术进入冷却 + 移除护盾
     */
    public static final Item TAOMUDING = register(
            new Item(new Item.Properties().stacksTo(1)),
            "taomuding", ROLE_ITEMS_GROUP);

    public static final Item ANGLER_ROD = register(
            new org.agmas.noellesroles.content.item.angler.AnglerRodItem(
                    new Item.Properties().stacksTo(1).durability(64)),
            "angler_rod", ROLE_ITEMS_GROUP);
    public static final Item ERROR_ANGLER_ROD = register(
            new org.agmas.noellesroles.content.item.angler.ErrorAnglerRodItem(
                    new Item.Properties().stacksTo(1)),
            "error_angler_rod", ROLE_ITEMS_GROUP);
    public static final Item ANGLER_LIVING_CARP = register(
            new org.agmas.noellesroles.content.item.angler.LivingCarpItem(new Item.Properties().stacksTo(1)),
            "angler_living_carp", ROLE_ITEMS_GROUP);
    public static final Item ANGLER_DEAD_CARP = register(
            new Item(new Item.Properties().stacksTo(1)),
            "angler_dead_carp", ROLE_ITEMS_GROUP);
    public static final Item ANGLER_RAGGED_BOOTS = register(
            new org.agmas.noellesroles.content.item.angler.RaggedBootsItem(new Item.Properties().stacksTo(1)),
            "angler_ragged_boots", EQUIPMENT_GROUP);
    public static final Item ANGLER_VANILLA_MILK = register(
            new org.agmas.noellesroles.content.item.angler.VanillaCleanseMilkItem(new Item.Properties().stacksTo(1)),
            "angler_vanilla_milk", ROLE_ITEMS_GROUP);
    public static final Item ANGLER_FLOUNDER = register(
            new org.agmas.noellesroles.content.item.angler.AnglerFoodItem(new Item.Properties().stacksTo(1),
                    org.agmas.noellesroles.content.item.angler.AnglerFoodItem.Kind.FLOUNDER),
            "angler_flounder", ROLE_ITEMS_GROUP);
    public static final Item ANGLER_INVERTED_FISH = register(
            new org.agmas.noellesroles.content.item.angler.AnglerFoodItem(new Item.Properties().stacksTo(1),
                    org.agmas.noellesroles.content.item.angler.AnglerFoodItem.Kind.INVERTED_FISH),
            "angler_inverted_fish", ROLE_ITEMS_GROUP);
    public static final Item ANGLER_ABYSS_SHIELD = register(
            new org.agmas.noellesroles.content.item.angler.AbyssShieldVialItem(new Item.Properties().stacksTo(1)),
            "angler_abyss_shield", ROLE_ITEMS_GROUP);
    public static final Item ANGLER_SOMEONE_KEY = register(
            new PaperclipItem(new Item.Properties().stacksTo(1)),
            "angler_someone_key", ROLE_ITEMS_GROUP);
    public static final Item ANGLER_BLINKING_KELP = register(
            new org.agmas.noellesroles.content.item.angler.AnglerOddityItem(new Item.Properties().stacksTo(1),
                    org.agmas.noellesroles.content.item.angler.AnglerOddityItem.Kind.BLINKING_KELP),
            "angler_blinking_kelp", ROLE_ITEMS_GROUP);
    public static final Item ANGLER_WET_TICKET = register(
            new org.agmas.noellesroles.content.item.angler.AnglerOddityItem(new Item.Properties().stacksTo(1),
                    org.agmas.noellesroles.content.item.angler.AnglerOddityItem.Kind.WET_TICKET),
            "angler_wet_ticket", ROLE_ITEMS_GROUP);
    public static final Item ANGLER_EMPTY_WALLET = register(
            new org.agmas.noellesroles.content.item.angler.AnglerOddityItem(new Item.Properties().stacksTo(1),
                    org.agmas.noellesroles.content.item.angler.AnglerOddityItem.Kind.EMPTY_WALLET),
            "angler_empty_wallet", ROLE_ITEMS_GROUP);
    public static final Item ANGLER_EMPTY_COFFIN = register(
            new org.agmas.noellesroles.content.item.angler.AnglerOddityItem(new Item.Properties().stacksTo(1),
                    org.agmas.noellesroles.content.item.angler.AnglerOddityItem.Kind.EMPTY_COFFIN),
            "angler_empty_coffin", ROLE_ITEMS_GROUP);
    public static final Item ANGLER_EMPTY_HOLSTER = register(
            new org.agmas.noellesroles.content.item.angler.AnglerOddityItem(new Item.Properties().stacksTo(1),
                    org.agmas.noellesroles.content.item.angler.AnglerOddityItem.Kind.EMPTY_HOLSTER),
            "angler_empty_holster", ROLE_ITEMS_GROUP);
    public static final Item ANGLER_JUMPING_HEART = register(
            new org.agmas.noellesroles.content.item.angler.AnglerOddityItem(new Item.Properties().stacksTo(1),
                    org.agmas.noellesroles.content.item.angler.AnglerOddityItem.Kind.JUMPING_HEART),
            "angler_jumping_heart", ROLE_ITEMS_GROUP);
    public static final Item ANGLER_UNADDRESSED_LETTER = register(
            new org.agmas.noellesroles.content.item.angler.AnglerOddityItem(new Item.Properties().stacksTo(1),
                    org.agmas.noellesroles.content.item.angler.AnglerOddityItem.Kind.UNADDRESSED_LETTER),
            "angler_unaddressed_letter", ROLE_ITEMS_GROUP);
    public static final Item ANGLER_ABYSS_BAIT = register(
            new org.agmas.noellesroles.content.item.angler.AnglerOddityItem(new Item.Properties().stacksTo(1),
                    org.agmas.noellesroles.content.item.angler.AnglerOddityItem.Kind.ABYSS_BAIT),
            "angler_abyss_bait", ROLE_ITEMS_GROUP);
    public static final Item ANGLER_GLOVES = register(
            new org.agmas.noellesroles.content.item.angler.AnglerOddityItem(new Item.Properties().stacksTo(1),
                    org.agmas.noellesroles.content.item.angler.AnglerOddityItem.Kind.GLOVES),
            "angler_gloves", ROLE_ITEMS_GROUP);
    public static final Item ANGLER_HAIR_REEL = register(
            new org.agmas.noellesroles.content.item.angler.AnglerOddityItem(new Item.Properties().stacksTo(1),
                    org.agmas.noellesroles.content.item.angler.AnglerOddityItem.Kind.HAIR_REEL),
            "angler_hair_reel", ROLE_ITEMS_GROUP);
    public static final Item ANGLER_INK = register(
            new org.agmas.noellesroles.content.item.angler.AnglerOddityItem(new Item.Properties().stacksTo(1),
                    org.agmas.noellesroles.content.item.angler.AnglerOddityItem.Kind.INK),
            "angler_ink", ROLE_ITEMS_GROUP);
    public static final Item ANGLER_TASK_LIST = register(
            new org.agmas.noellesroles.content.item.angler.AnglerOddityItem(new Item.Properties().stacksTo(1),
                    org.agmas.noellesroles.content.item.angler.AnglerOddityItem.Kind.TASK_LIST),
            "angler_task_list", ROLE_ITEMS_GROUP);
    public static final Item ANGLER_DRIPPING_WATCH = register(
            new org.agmas.noellesroles.content.item.angler.AnglerOddityItem(new Item.Properties().stacksTo(1),
                    org.agmas.noellesroles.content.item.angler.AnglerOddityItem.Kind.DRIPPING_WATCH),
            "angler_dripping_watch", ROLE_ITEMS_GROUP);
    public static final Item ANGLER_FALSE_TOOTH = register(
            new org.agmas.noellesroles.content.item.angler.AnglerOddityItem(new Item.Properties().stacksTo(1),
                    org.agmas.noellesroles.content.item.angler.AnglerOddityItem.Kind.FALSE_TOOTH),
            "angler_false_tooth", ROLE_ITEMS_GROUP);
    public static final Item ANGLER_ERROR_AIR = register(
            new org.agmas.noellesroles.content.item.angler.AnglerOddityItem(new Item.Properties().stacksTo(1),
                    org.agmas.noellesroles.content.item.angler.AnglerOddityItem.Kind.ERROR_AIR),
            "angler_error_air", ROLE_ITEMS_GROUP);
    public static final Item ANGLER_EMPTY_HOOK = register(
            new org.agmas.noellesroles.content.item.angler.AnglerOddityItem(new Item.Properties().stacksTo(1),
                    org.agmas.noellesroles.content.item.angler.AnglerOddityItem.Kind.EMPTY_HOOK),
            "angler_empty_hook", ROLE_ITEMS_GROUP);

    /**
     * 下界合金矛（骑兵专属武器）
     * - 左键直刺：需要满蓄力；命中玩家时原版伤害 ×2 转为虚拟伤害，死因为 spear
     * - 右键举矛蓄力冲锋：速度越快伤害越高，并可击退 / 击落坐骑
     * - 可附魔「突进」：命中后沿视线向前冲刺
     */
    public static final Item NETHERITE_SPEAR = register(
            new NetheriteSpearItem(NetheriteSpearItem.createProperties()),
            "netherite_spear", ROLE_ITEMS_GROUP, WEAPONS_GROUP);

    /**
     * 武士刀（三连招近战武器）
     * - 左键三连招：横扫（6 虚拟伤害 + 0.5 格击退）→ 突刺（7 虚拟伤害 + 2 格突进位移）→ 劈砍（7 虚拟伤害 + 1.5 格击退），
     *   实际命中玩家后才推进招式；每招附带 1 点原版伤害作为击退载体
     * - 右键格挡：可格挡死亡原因同防暴盾牌，前摇 0.4s / 有效 1.2s，命中后衔接为 0 前摇；
     *   格挡成功 -1 耐久（不低于 1），耐久等于 1 时无法格挡
     * - 击杀玩家后进入 10 秒物品冷却；仅限 canUseSpVanillaWeapon 的职业使用
     */
    public static final Item KATANA = register(
            new org.agmas.noellesroles.content.item.KatanaItem(
                    org.agmas.noellesroles.content.item.KatanaItem.createProperties()),
            "katana", ROLE_ITEMS_GROUP, WEAPONS_GROUP);

    /** 对立双刀专属长刀（觉醒形态支持四段连招/格挡/AB拼刀，胜出后转化为白板长刀） */
    public static final Item RIVAL_LONGBLADE = register(
            new org.agmas.noellesroles.content.item.RivalLongbladeItem(
                    org.agmas.noellesroles.content.item.RivalLongbladeItem.createProperties()),
            "rival_longblade", ROLE_ITEMS_GROUP, WEAPONS_GROUP);
    /** 对立双刃备用武器：仅决斗阶段可使用。 */
    public static final Item RIVAL_SCYTHE = register(
            new org.agmas.noellesroles.content.item.RivalDuelWeaponItem(
                    org.agmas.noellesroles.content.item.RivalDuelWeaponItem.Kind.SCYTHE),
            "rival_scythe", ROLE_ITEMS_GROUP, WEAPONS_GROUP);
    public static final Item RIVAL_HAMMER = register(
            new org.agmas.noellesroles.content.item.RivalDuelWeaponItem(
                    org.agmas.noellesroles.content.item.RivalDuelWeaponItem.Kind.HAMMER),
            "rival_hammer", ROLE_ITEMS_GROUP, WEAPONS_GROUP);
    public static final Item RIVAL_DAGGER = register(
            new org.agmas.noellesroles.content.item.RivalDuelWeaponItem(
                    org.agmas.noellesroles.content.item.RivalDuelWeaponItem.Kind.DAGGER),
            "rival_dagger", ROLE_ITEMS_GROUP, WEAPONS_GROUP);
    public static final Item RIVAL_BLADES_VIEWER = register(
            new org.agmas.noellesroles.content.item.RivalBladesViewerItem(new Item.Properties().stacksTo(1)),
            "rival_blades_viewer", TOOLS_GROUP);

    public static final Item STONE_SPEAR = register(
            new org.agmas.noellesroles.game.command_block.item.StoneSpearItem(
                    org.agmas.noellesroles.game.command_block.item.StoneSpearItem.properties()),
            "stone_spear", ROLE_ITEMS_GROUP, WEAPONS_GROUP);
    public static final Item THROW_STONE = register(
            new org.agmas.noellesroles.game.command_block.item.ThrowStoneItem(new Item.Properties().stacksTo(16)),
            "throw_stone", ROLE_ITEMS_GROUP, WEAPONS_GROUP);
    public static final Item SUMMON_ROLLING_STONE = register(
            new org.agmas.noellesroles.game.command_block.item.SummonRollingStoneItem(new Item.Properties().stacksTo(16)),
            "summon_rolling_stone", ROLE_ITEMS_GROUP, WEAPONS_GROUP);
    public static final Item HIM_FIREBALL = register(
            new org.agmas.noellesroles.game.command_block.item.HimFireballItem(new Item.Properties().stacksTo(1)),
            "him_fireball", ROLE_ITEMS_GROUP, WEAPONS_GROUP);
    public static final Item HIM_SWORD = register(
            new org.agmas.noellesroles.game.command_block.item.HimSwordItem(
                    org.agmas.noellesroles.game.command_block.item.HimSwordItem.properties()),
            "him_sword", ROLE_ITEMS_GROUP, WEAPONS_GROUP);
    public static final Item HIM_DOMAIN = register(
            new org.agmas.noellesroles.game.command_block.item.HimDomainItem(new Item.Properties().stacksTo(1)),
            "him_domain", ROLE_ITEMS_GROUP, WEAPONS_GROUP);
    public static final Item ERROR_CORE = register(
            new org.agmas.noellesroles.game.command_block.item.ErrorCoreItem(new Item.Properties().stacksTo(1)),
            "error_core", ROLE_ITEMS_GROUP);
    public static final Item ERROR_TERMINAL = register(
            new org.agmas.noellesroles.game.command_block.item.Error404ToolItem(
                    new Item.Properties().stacksTo(1), org.agmas.noellesroles.game.command_block.item.Error404ToolItem.Tool.TERMINAL),
            "error_terminal", ROLE_ITEMS_GROUP);
    public static final Item ERROR_DETONATOR = register(
            new org.agmas.noellesroles.game.command_block.item.Error404ToolItem(
                    new Item.Properties().stacksTo(16), org.agmas.noellesroles.game.command_block.item.Error404ToolItem.Tool.DETONATOR),
            "error_detonator", ROLE_ITEMS_GROUP);
    public static final Item ERROR_ACCELERATOR = register(
            new org.agmas.noellesroles.game.command_block.item.Error404ToolItem(
                    new Item.Properties().stacksTo(16), org.agmas.noellesroles.game.command_block.item.Error404ToolItem.Tool.ACCELERATOR),
            "error_accelerator", ROLE_ITEMS_GROUP);
    public static final Item PEEL_BLADE = register(
            new org.agmas.noellesroles.game.command_block.item.PeelBladeItem(new Item.Properties().stacksTo(1)),
            "peel_blade", ROLE_ITEMS_GROUP, WEAPONS_GROUP);
    public static final Item VOID_STEP = register(
            new org.agmas.noellesroles.game.command_block.item.VoidStepItem(new Item.Properties().stacksTo(1)),
            "void_step", ROLE_ITEMS_GROUP, WEAPONS_GROUP);
    public static final Item NULL_ITEM_ERASER = register(
            new org.agmas.noellesroles.game.command_block.item.NullItemEraserItem(new Item.Properties().stacksTo(16)),
            "null_item_eraser", ROLE_ITEMS_GROUP);
    public static final Item FARLANDS_RIFT = register(
            new org.agmas.noellesroles.game.command_block.item.FarlandsRiftItem(new Item.Properties().stacksTo(1)),
            "farlands_rift", ROLE_ITEMS_GROUP, WEAPONS_GROUP);
    public static final Item EYE_NEEDLE = register(
            new org.agmas.noellesroles.game.command_block.item.EyeNeedleItem(new Item.Properties().stacksTo(1)),
            "eye_needle", ROLE_ITEMS_GROUP, WEAPONS_GROUP);
    public static final Item THREAD_BALL = register(
            new org.agmas.noellesroles.game.command_block.item.ThreadBallItem(new Item.Properties().stacksTo(16)),
            "thread_ball", ROLE_ITEMS_GROUP, WEAPONS_GROUP);
    public static final Item MINUTE_NEEDLE = register(
            new org.agmas.noellesroles.game.command_block.item.MinuteNeedleItem(new Item.Properties().stacksTo(16)),
            "minute_needle", ROLE_ITEMS_GROUP, WEAPONS_GROUP);
    public static final Item THREAD_SPOOL = register(
            new org.agmas.noellesroles.game.command_block.item.ThreadSpoolItem(new Item.Properties().stacksTo(1)),
            "thread_spool", ROLE_ITEMS_GROUP, WEAPONS_GROUP);
    public static final Item THREAD_BLADE = register(
            new org.agmas.noellesroles.game.command_block.item.ThreadBladeItem(new Item.Properties().stacksTo(1)),
            "thread_blade", ROLE_ITEMS_GROUP, WEAPONS_GROUP);
    public static final Item PAPER_CUT = register(
            new org.agmas.noellesroles.game.command_block.item.PaperCutItem(new Item.Properties().stacksTo(1)),
            "paper_cut", ROLE_ITEMS_GROUP, WEAPONS_GROUP);
    public static final Item FOG_BELL = register(
            new org.agmas.noellesroles.game.command_block.item.FogBellItem(new Item.Properties().stacksTo(1)),
            "fog_bell", ROLE_ITEMS_GROUP, WEAPONS_GROUP);
    public static final Item FOG_BLADE = register(
            new org.agmas.noellesroles.game.command_block.item.FogBladeItem(new Item.Properties().stacksTo(1)),
            "fog_blade", ROLE_ITEMS_GROUP, WEAPONS_GROUP);
    public static final Item PUPPET_CORE = register(new Item(new Item.Properties()),
            "puppet_core", ROLE_ITEMS_GROUP);
    public static final Item PUPPET_HAND = register(new Item(new Item.Properties().stacksTo(1)),
            "puppet_hand", ROLE_ITEMS_GROUP, WEAPONS_GROUP);
    public static final Item CLOCK_HAMMER = register(
            new org.agmas.noellesroles.game.command_block.item.ClockHammerItem(new Item.Properties().stacksTo(1)),
            "clock_hammer", ROLE_ITEMS_GROUP, WEAPONS_GROUP);
    public static final Item SECOND_NEEDLE = register(
            new org.agmas.noellesroles.game.command_block.item.SecondNeedleItem(new Item.Properties().stacksTo(1)),
            "second_needle", ROLE_ITEMS_GROUP, WEAPONS_GROUP);
    public static final Item LAMP_OIL = register(
            new org.agmas.noellesroles.game.command_block.item.LampOilItem(new Item.Properties().stacksTo(1)),
            "lamp_oil", ROLE_ITEMS_GROUP, WEAPONS_GROUP);
    public static final Item CANDLE_SNIP = register(
            new org.agmas.noellesroles.game.command_block.item.CandleSnipItem(new Item.Properties().stacksTo(1)),
            "candle_snip", ROLE_ITEMS_GROUP, WEAPONS_GROUP);
    public static final Item REAPER_SCYTHE = register(
            new org.agmas.noellesroles.game.command_block.item.ReaperScytheItem(new Item.Properties().stacksTo(1)),
            "reaper_scythe", ROLE_ITEMS_GROUP, WEAPONS_GROUP);
    public static final Item STEVE_PICKAXE = register(
            new org.agmas.noellesroles.game.command_block.item.StevePickaxeItem(
                    new Item.Properties().stacksTo(1).durability(org.agmas.noellesroles.game.command_block.SteveMiner.USES)),
            "steve_pickaxe", ROLE_ITEMS_GROUP, TOOLS_GROUP);
    public static final Item STEVE_DIAMOND_PICKAXE = register(
            new org.agmas.noellesroles.game.command_block.item.StevePickaxeItem(
                    new Item.Properties().durability(org.agmas.noellesroles.game.command_block.SteveMiner.DIAMOND_USES), 10),
            "steve_diamond_pickaxe", ROLE_ITEMS_GROUP, TOOLS_GROUP);
    public static final Item STEVE_BOAT = register(
            new org.agmas.noellesroles.game.command_block.item.SteveBoatItem(new Item.Properties().stacksTo(1)),
            "steve_boat", ROLE_ITEMS_GROUP, TOOLS_GROUP);
    public static final Item STEVE_MINECART = register(
            new org.agmas.noellesroles.game.command_block.item.SteveMinecartItem(new Item.Properties().stacksTo(1)),
            "steve_minecart", ROLE_ITEMS_GROUP, TOOLS_GROUP);
    public static final Item STEVE_GOLDEN_APPLE = register(
            new org.agmas.noellesroles.game.command_block.item.SteveGoldenAppleItem(
                    new Item.Properties().stacksTo(16).food(net.minecraft.world.food.Foods.GOLDEN_APPLE)),
            "steve_golden_apple", ROLE_ITEMS_GROUP, TOOLS_GROUP);
    public static final Item STEVE_PISTON = register(
            new org.agmas.noellesroles.game.command_block.item.StevePistonItem(new Item.Properties().stacksTo(16)),
            "steve_piston", ROLE_ITEMS_GROUP, TOOLS_GROUP);

    /**
     * 月之祝福 —— 祈月者（pooler）开局自带：海豚的恩惠 + 速度 II + 无碰撞 15 秒，冷却 40 秒。
     */
    public static final Item MOON_BLESSING = register(
            new MoonBlessingItem(new Item.Properties().stacksTo(1)),
            "moon_blessing", ROLE_ITEMS_GROUP, TOOLS_GROUP);

    /**
     * 星之权杖 —— 摘星者（star_gatherer）开局自带：锁定 35 格内目标，2 秒后星星砸下（死因「星星」）。
     */
    public static final Item STAR_SCEPTER = register(
            new StarScepterItem(new Item.Properties().stacksTo(1)),
            "star_scepter", ROLE_ITEMS_GROUP, WEAPONS_GROUP);

    public static final Item ODM_SWITCH = register(
            new OdmSwitchItem(new Item.Properties().stacksTo(1)),
            "odm_switch", ROLE_ITEMS_GROUP, TOOLS_GROUP);

    public static final Item ODM_GEAR = register(
            new OdmGearItem(new Item.Properties().stacksTo(1)),
            "odm_gear", ROLE_ITEMS_GROUP, TOOLS_GROUP);

    public static final Item ODM_BLADES = register(
            new OdmBladesItem(new Item.Properties().stacksTo(1)),
            "odm_blades", ROLE_ITEMS_GROUP, WEAPONS_GROUP);

    public static final Item NAVIGATOR_LANTERN = register(
            new NavigatorLanternItem(new Item.Properties().stacksTo(1)
                    .durability(NavigatorLanternItem.DURATION_SECONDS)),
            "navigator_lantern", ROLE_ITEMS_GROUP, TOOLS_GROUP);

    public static final Item SILVER_SCREEN = register(
            new SilverScreenItem(new Item.Properties().stacksTo(1)),
            "silver_screen", ROLE_ITEMS_GROUP, TOOLS_GROUP);

    public static final Item FILM = register(
            new FilmItem(new Item.Properties().stacksTo(1)),
            "film", ROLE_ITEMS_GROUP, TOOLS_GROUP);

    /**
     * 录像机：导演专属道具，右键开始 20 秒录制，记录前方锥形范围内的杀人现场并给出胶片。
     * 模型与材质继承前置模组 Exposure 的照相机物品。
     */
    public static final Item RECORDER = register(
            new RecorderItem(new Item.Properties().stacksTo(1)),
            "recorder", ROLE_ITEMS_GROUP, TOOLS_GROUP);

    public static final Item CHALK_NORMAL = register(
            new ChalkItem(org.agmas.noellesroles.game.roles.innocence.chalk_master.ChalkType.NORMAL,
                    new Item.Properties().durability(org.agmas.noellesroles.game.roles.innocence.chalk_master.ChalkType.NORMAL.maxDurability())),
            org.agmas.noellesroles.game.roles.innocence.chalk_master.ChalkType.NORMAL.itemId(), ROLE_ITEMS_GROUP, TOOLS_GROUP);

    public static final Item CHALK_FORBID = register(
            new ChalkItem(org.agmas.noellesroles.game.roles.innocence.chalk_master.ChalkType.FORBID,
                    new Item.Properties().durability(org.agmas.noellesroles.game.roles.innocence.chalk_master.ChalkType.FORBID.maxDurability())),
            org.agmas.noellesroles.game.roles.innocence.chalk_master.ChalkType.FORBID.itemId(), ROLE_ITEMS_GROUP, TOOLS_GROUP);

    public static final Item CHALK_SPEED = register(
            new ChalkItem(org.agmas.noellesroles.game.roles.innocence.chalk_master.ChalkType.SPEED,
                    new Item.Properties().durability(org.agmas.noellesroles.game.roles.innocence.chalk_master.ChalkType.SPEED.maxDurability())),
            org.agmas.noellesroles.game.roles.innocence.chalk_master.ChalkType.SPEED.itemId(), ROLE_ITEMS_GROUP, TOOLS_GROUP);

    public static final Item CHALK_DARKNESS = register(
            new ChalkItem(org.agmas.noellesroles.game.roles.innocence.chalk_master.ChalkType.DARKNESS,
                    new Item.Properties().durability(org.agmas.noellesroles.game.roles.innocence.chalk_master.ChalkType.DARKNESS.maxDurability())),
            org.agmas.noellesroles.game.roles.innocence.chalk_master.ChalkType.DARKNESS.itemId(), ROLE_ITEMS_GROUP, TOOLS_GROUP);

    public static final Item CHALK_NIGHT_VISION = register(
            new ChalkItem(org.agmas.noellesroles.game.roles.innocence.chalk_master.ChalkType.NIGHT_VISION,
                    new Item.Properties().durability(org.agmas.noellesroles.game.roles.innocence.chalk_master.ChalkType.NIGHT_VISION.maxDurability())),
            org.agmas.noellesroles.game.roles.innocence.chalk_master.ChalkType.NIGHT_VISION.itemId(), ROLE_ITEMS_GROUP, TOOLS_GROUP);

    public static final Item CHALK_DASH = register(
            new ChalkItem(org.agmas.noellesroles.game.roles.innocence.chalk_master.ChalkType.DASH,
                    new Item.Properties().durability(org.agmas.noellesroles.game.roles.innocence.chalk_master.ChalkType.DASH.maxDurability())),
            org.agmas.noellesroles.game.roles.innocence.chalk_master.ChalkType.DASH.itemId(), ROLE_ITEMS_GROUP, TOOLS_GROUP);

    public static Item register(Item item, String id, ResourceKey<CreativeModeTab>... extraGroups) {
        ResourceKey<CreativeModeTab>[] allGroups = java.util.Arrays.copyOf(extraGroups, extraGroups.length + 1);
        allGroups[extraGroups.length] = NOELLESROLES_ALL_GROUP;
        var registeredItem = registrar.create(id, item, allGroups);
        TMMDescItems.introItems.add(registeredItem);
        if (java.util.Arrays.asList(extraGroups).contains(ROLE_ITEMS_GROUP)) {
            ROLE_ITEMS.add(registeredItem);
        }

        return registeredItem;
    }

    public static boolean isRoleItem(net.minecraft.world.item.ItemStack stack) {
        if (stack.isEmpty()) return false;
        Item item = stack.getItem();
        return ROLE_ITEMS.contains(item) || item == SHERIFF_REVOLVER || item == PATROLLER_REVOLVER
                || item == INTEL
                || item == BANDIT_REVOLVER || item == EXECUTIONER_GUN || item == ZERO_ONE_FIVE_GUN
                || item == NINJA_KNIFE || item == BARBARIAN_KNIFE || item == DESPERADO_KNIFE
                || item == DESPERADO_GUN || item == STALKER_KNIFE || item == NIAOSHOU_SHOU_KNIFE;
    }

    public static void init() {
        registrar.registerEntries();
        // 不再注册旧的 MISC_CREATIVE_GROUP 和 SAN_CREATIVE_GROUP，所有物品已分配到新分类标签页
        TMMItems.INVISIBLE_ITEMS.add(ModItems.PAN);
        TMMItems.INVISIBLE_ITEMS.add(ModItems.GROSELL_TRAVELOG);
        TMMItems.INVISIBLE_ITEMS.add(ModItems.SMOKE_GRENADE);
        TMMItems.INVISIBLE_ITEMS.add(ModItems.BLANK_CARTRIDGE);
        TMMItems.INVISIBLE_ITEMS.add(ModItems.ALARM_TRAP);
        TMMItems.INVISIBLE_ITEMS.add(ModItems.HALLUCINATION_BOTTLE);
        TMMItems.INVISIBLE_ITEMS.add(ModItems.REINFORCEMENT);
        TMMItems.INVISIBLE_ITEMS.add(ModItems.SCREWDRIVER);
        TMMItems.INVISIBLE_ITEMS.add(ModItems.CONSPIRACY_PAGE);
        TMMItems.INVISIBLE_ITEMS.add(Items.BUNDLE);
        TMMItems.INVISIBLE_ITEMS.add(ModItems.DEDUCTION_BOOK);
        TMMItems.INVISIBLE_ITEMS.add(ModItems.REASONER_COMPASS);
        TMMItems.INVISIBLE_ITEMS.add(ModItems.CRYSTAL_BALL);
        TMMItems.INVISIBLE_ITEMS.add(ModItems.DEFIBRILLATOR);
        TMMItems.INVISIBLE_ITEMS.add(ModItems.BOMB);
        TMMItems.INVISIBLE_ITEMS.add(ModItems.COURIER_MAIL);
        TMMItems.INVISIBLE_ITEMS.add(ModItems.RECEIVED_MAIL);
        TMMItems.INVISIBLE_ITEMS.add(ModItems.WRITTEN_NOTE);
        TMMItems.INVISIBLE_ITEMS.add(ModItems.FLASH_GRENADE);
        TMMItems.INVISIBLE_ITEMS.add(ModItems.EMP_BOMB);
        TMMItems.INVISIBLE_ITEMS.add(ModItems.MECHANICAL_BIRD);
        TMMItems.INVISIBLE_ITEMS.add(ModItems.DECOY_GRENADE);
        TMMItems.INVISIBLE_ITEMS.add(ModItems.SILENCE_TOTEM);
        TMMItems.INVISIBLE_ITEMS.add(ModItems.PURIFY_BOMB);
        TMMItems.INVISIBLE_ITEMS.add(ModItems.DEALER_PACKAGE);
        TMMItems.INVISIBLE_ITEMS.add(ModItems.HONORED_NOTE);
        TMMItems.INVISIBLE_ITEMS.add(ModItems.SPIRIT_CLOAK);
        // 记者终端：手持时不渲染模型，只在物品栏里显示图标
        TMMItems.INVISIBLE_ITEMS.add(ModItems.REPORTER_TERMINAL);
        // 规划大师「任务单」：手持时不可见
        TMMItems.INVISIBLE_ITEMS.add(ModItems.TASK_SHEET);
        // TMMItems.INVISIBLE_ITEMS.add(TMMItems.KNIFE);

        // 为潜水靴添加深海探索者3附魔
        // 在商店或创造模式中生成时自带附魔，使用DataComponent设置

        TMMItems.INIT_ITEMS.LETTER = LETTER_ITEM;
        TMMItems.INIT_ITEMS.LETTER_UpdateItemFunc = (letter, serverPlayerEntity) -> {

        };
        ITEM_COOLDOWNS.put(ModItems.TOXIN, getInTicks(0, 10));
        ITEM_COOLDOWNS.put(ModItems.BANDIT_REVOLVER, getInTicks(0, 40));
        ITEM_COOLDOWNS.put(ModItems.SHORT_SHOTGUN, getInTicks(30, 0));
        ITEM_COOLDOWNS.put(TMMItems.SCORPION, getInTicks(0, 35));
        ITEM_COOLDOWNS.put(ModItems.CATALYST, getInTicks(0, 75));
        DevItems.init();
    }

    public static ItemStack createPillStack(boolean poisonous) {
        ItemStack stack = PILL.getDefaultInstance();
        CompoundTag tag = new CompoundTag();
        tag.putBoolean(PILL_POISONOUS_KEY, poisonous);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return stack;
    }
}
