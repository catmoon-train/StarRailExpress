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

package io.wifi.starrailexpress.index;

import dev.doctor4t.ratatouille.util.registrar.ItemRegistrar;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.ChargeableItemRegistry;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.api.impl.GrenadeChargeableItem;
import io.wifi.starrailexpress.api.impl.KnifeChargeableItem;
import io.wifi.starrailexpress.content.item.*;
import io.wifi.starrailexpress.game.roles.SpecialGameModeRoles;
import io.wifi.starrailexpress.index.wathe_bridge.WatheBridgerItems;
import io.wifi.starrailexpress.util.ItemSkinManager;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.food.Foods;
import net.minecraft.world.item.*;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.content.item.LetterItem;
import org.agmas.noellesroles.game.modes.echo.content.EchoContent;
import org.agmas.noellesroles.game.modes.echo.content.EchoMachines;
import org.agmas.noellesroles.game.modes.echo.content.EchoTerrainBlocks;
import org.agmas.noellesroles.init.FunnyItems;
import org.agmas.noellesroles.init.ModItems;

import java.util.ArrayList;

@SuppressWarnings("unchecked")
public interface TMMItems {
    public static ItemRegistrar registrar = new ItemRegistrar(SRE.TMM_MOD_ID);
    public static ItemRegistrar sreRegistrar = new ItemRegistrar(SRE.MOD_ID);
    public static ArrayList<Item> INVISIBLE_ITEMS = new ArrayList<>();
    public ReplaceableItems INIT_ITEMS = new ReplaceableItems();

    /**
     * 可换皮肤的物品
     */
    public ArrayList<Item> SkinableItem = new ArrayList<>();

    ResourceKey<CreativeModeTab> BUILDING_GROUP = ResourceKey.create(Registries.CREATIVE_MODE_TAB,
            SRE.id("building"));
    ResourceKey<CreativeModeTab> DECORATION_GROUP = ResourceKey.create(Registries.CREATIVE_MODE_TAB,
            SRE.id("decoration"));
    ResourceKey<CreativeModeTab> EQUIPMENT_GROUP = ResourceKey.create(Registries.CREATIVE_MODE_TAB,
            SRE.id("equipment"));

    // === 新功能分类标签页 ===
    ResourceKey<CreativeModeTab> WEAPONS_GROUP = ResourceKey.create(Registries.CREATIVE_MODE_TAB,
            SRE.id("weapons"));
    ResourceKey<CreativeModeTab> TOOLS_GROUP = ResourceKey.create(Registries.CREATIVE_MODE_TAB,
            SRE.id("tools"));
    ResourceKey<CreativeModeTab> CONSUMABLES_GROUP = ResourceKey.create(Registries.CREATIVE_MODE_TAB,
            SRE.id("consumables"));
    ResourceKey<CreativeModeTab> SANITY_GROUP = ResourceKey.create(Registries.CREATIVE_MODE_TAB,
            SRE.id("sanity"));
    ResourceKey<CreativeModeTab> WHEELCHAIR_GROUP = ResourceKey.create(Registries.CREATIVE_MODE_TAB,
            SRE.id("wheelchair_workshop"));
    ResourceKey<CreativeModeTab> ROLE_ITEMS_GROUP = ResourceKey.create(Registries.CREATIVE_MODE_TAB,
            SRE.id("role_items"));

    ResourceKey<CreativeModeTab> FUNNY_ITEMS_GROUP = ResourceKey.create(Registries.CREATIVE_MODE_TAB,
            SRE.id("funny_item"));
    ResourceKey<CreativeModeTab> MISC_ITEMS_GROUP = ResourceKey.create(Registries.CREATIVE_MODE_TAB,
            SRE.id("misc_items"));

    /** 回声托运站模式专属物品（物品本体由 EchoContent 直接注册，未走 registrar）。 */
    ResourceKey<CreativeModeTab> ECHO_FREIGHT_GROUP = ResourceKey.create(Registries.CREATIVE_MODE_TAB,
            SRE.id("echo_freight"));

    // === 特殊分类/汇总标签页 ===
    ResourceKey<CreativeModeTab> SEALED_ARTIFACTS_GROUP = ResourceKey.create(Registries.CREATIVE_MODE_TAB,
            SRE.id("sealed_artifacts"));
    ResourceKey<CreativeModeTab> SRE_ALL_GROUP = ResourceKey.create(Registries.CREATIVE_MODE_TAB,
            SRE.id("all"));
    ResourceKey<CreativeModeTab> NOELLESROLES_ALL_GROUP = ResourceKey.create(Registries.CREATIVE_MODE_TAB,
            Noellesroles.id("all"));

    // === 武器 (WEAPONS) ===
    Item KNIFE = registrar.create("knife", new KnifeItem(new Item.Properties().stacksTo(1)), WEAPONS_GROUP,
            SRE_ALL_GROUP);
    Item BAT = registrar.create("bat",
            new BatItem(new Item.Properties().stacksTo(1)
                    .attributes(AxeItem.createAttributes(Tiers.WOOD, 0.0F, -3.0F))),
            WEAPONS_GROUP, SRE_ALL_GROUP);
    Item GRENADE = registrar.create("grenade", new GrenadeItem(new Item.Properties().stacksTo(1)), WEAPONS_GROUP,
            SRE_ALL_GROUP);
    Item STICKY_GRENADE = registrar.create("sticky_grenade",
            new StickyGrenadeItem(new Item.Properties().stacksTo(1)),
            WEAPONS_GROUP, SRE_ALL_GROUP);
    Item TIMED_GRENADE = registrar.create("timed_grenade", new TimedGrenadeItem(new Item.Properties().stacksTo(1)),
            WEAPONS_GROUP, SRE_ALL_GROUP);
    Item FIRECRACKER = registrar.create("firecracker", new FirecrackerItem(new Item.Properties().stacksTo(1)),
            WEAPONS_GROUP, SRE_ALL_GROUP);
    // 仅由围猎年兽发放；不是通用枪械，不注册普通射击、弹药或换肤行为。
    Item NIAN_FIREWORK_GUN = sreRegistrar.create("nian_firework_gun", new Item(new Item.Properties().stacksTo(1)));
    // 默认手枪
    Item REVOLVER = registrar.create("revolver", new RevolverItem(new Item.Properties().stacksTo(1)),
            WEAPONS_GROUP, SRE_ALL_GROUP);
    Item STANDARD_REVOLVER = registrar.create("standard_revolver",
            new StandardRevolverItem(new Item.Properties().stacksTo(1)),
            WEAPONS_GROUP, SRE_ALL_GROUP);
    Item DERRINGER = registrar.create("derringer", new DerringerItem(new Item.Properties().stacksTo(1)),
            WEAPONS_GROUP, SRE_ALL_GROUP);
    Item SNIPER_RIFLE = registrar.create("sniper_rifle", new SniperRifleItem(new Item.Properties().stacksTo(1)),
            WEAPONS_GROUP, SRE_ALL_GROUP);
    Item NUNCHUCK = registrar.create("nunchuck", new NunchuckItem(new Item.Properties().stacksTo(1)),
            WEAPONS_GROUP, SRE_ALL_GROUP);

    // === 工具 (TOOLS) ===
    Item KEY = registrar.create("key", new KeyItem(new Item.Properties().stacksTo(1)), TOOLS_GROUP, SRE_ALL_GROUP);
    Item IRON_DOOR_KEY = registrar.create("iron_door_key",
            new IronDoorKeyItem(new Item.Properties().stacksTo(1).durability(3)), TOOLS_GROUP,
            SRE_ALL_GROUP);
    Item LOCKPICK = registrar.create("lockpick", new LockpickItem(new Item.Properties().stacksTo(1)),
            TOOLS_GROUP, SRE_ALL_GROUP);
    Item CROWBAR = registrar.create("crowbar", new CrowbarItem(new Item.Properties().stacksTo(1)), TOOLS_GROUP,
            SRE_ALL_GROUP);
    Item DEFENSE_VIAL = registrar.create("defense_vial",
            new DefenseItem(new Item.Properties().stacksTo(1)),
            TOOLS_GROUP, SRE_ALL_GROUP);
    Item WEAK_DEFENSE_VIAL = registrar.create("weak_defense_vial",
            new WeakDefenseItem(new Item.Properties().stacksTo(1)),
            TOOLS_GROUP, SRE_ALL_GROUP);
    /** 虚拟护盾试剂：给虚拟血量加一层「点数条」护盾（只挡虚拟血量伤害，挡不住正常死亡）。 */
    Item VIRTUAL_DEFENSE_VIAL = registrar.create("virtual_defense_vial",
            new VirtualDefenseItem(new Item.Properties().stacksTo(1)),
            TOOLS_GROUP, SRE_ALL_GROUP);
    Item DISGUISE_1 = registrar.create("disguise_1",
            new DisguiseItem(new Item.Properties().stacksTo(16), 0),
            TOOLS_GROUP, SRE_ALL_GROUP);
    Item DISGUISE_2 = registrar.create("disguise_2",
            new DisguiseItem(new Item.Properties().stacksTo(16), 1),
            TOOLS_GROUP, SRE_ALL_GROUP);
    Item DISGUISE_3 = registrar.create("disguise_3",
            new DisguiseItem(new Item.Properties().stacksTo(16), 2),
            TOOLS_GROUP, SRE_ALL_GROUP);
    Item MOB_PSYCHO_DISGUISE = sreRegistrar.create("mob_psycho_disguise",
            new MobPsychoDisguiseItem(new Item.Properties().stacksTo(1)),
            TOOLS_GROUP, SRE_ALL_GROUP);
    Item SCOPE = registrar.create("scope", new ScopeItem(new Item.Properties().stacksTo(1)),
            TOOLS_GROUP, SRE_ALL_GROUP);
    Item BODY_BAG = registrar.create("body_bag", new BodyBagItem(new Item.Properties().stacksTo(1)),
            TOOLS_GROUP, SRE_ALL_GROUP);
    Item LETTER = registrar.create("letter", new LetterItem(new Item.Properties().stacksTo(1)), TOOLS_GROUP,
            SRE_ALL_GROUP);
    Item NOTE = registrar.create("note", new NoteItem(new Item.Properties().stacksTo(4)), TOOLS_GROUP,
            SRE_ALL_GROUP);
    Item ADMISSION_TICKET = sreRegistrar.create("admission_ticket",
            new AdmissionTicketItem(new Item.Properties().stacksTo(16)), TOOLS_GROUP, SRE_ALL_GROUP);
    /** 睡袋：右键直接躺在地上睡觉，使用后冷却 30 秒，可重复使用。 */
    Item SLEEPING_BAG = sreRegistrar.create("sleeping_bag",
            new io.wifi.starrailexpress.content.item.SleepingBagItem(new Item.Properties().stacksTo(1)),
            TOOLS_GROUP, SRE_ALL_GROUP);
    /** 相位珍珠：功能同末影珍珠，带投掷轨迹与彩色拖尾，使用冷却 20 秒。 */
    Item PHASE_PEARL = sreRegistrar.create("phase_pearl",
            new io.wifi.starrailexpress.content.item.PhasePearlItem(new Item.Properties().stacksTo(16)),
            TOOLS_GROUP, SRE_ALL_GROUP);
    /**
     * 折扣券：默认 5 折，折扣值存在 {@link SREDataComponentTypes#DISCOUNT} 数据组件上
     * （物品默认实例自带该组件），购买商店的金币商品时自动消耗一张并按折扣扣金币。
     */
    Item DISCOUNT_COUPON = sreRegistrar.create("discount_coupon",
            new io.wifi.starrailexpress.content.item.DiscountCouponItem(new Item.Properties().stacksTo(16)
                    .component(SREDataComponentTypes.DISCOUNT,
                            io.wifi.starrailexpress.content.item.DiscountCouponItem.DEFAULT_DISCOUNT)),
            TOOLS_GROUP, SRE_ALL_GROUP);

    // === 消耗品 (CONSUMABLES) ===
    Item MAGNUM_BULLET = registrar.create("magnum_bullet", new MagnumBulletItem(new Item.Properties().stacksTo(64)),
            CONSUMABLES_GROUP, SRE_ALL_GROUP);
    Item POISON_VIAL = registrar.create("poison_vial", new Item(new Item.Properties().stacksTo(1)),
            CONSUMABLES_GROUP, SRE_ALL_GROUP);
    Item SCORPION = registrar.create("scorpion", new Item(new Item.Properties().stacksTo(1)), CONSUMABLES_GROUP,
            SRE_ALL_GROUP);
    Item OLD_FASHIONED = registrar.create("old_fashioned",
            new CocktailItem(new Item.Properties().stacksTo(1).food(Foods.HONEY_BOTTLE)), CONSUMABLES_GROUP,
            SRE_ALL_GROUP);
    Item MOJITO = registrar.create("mojito",
            new CocktailItem(new Item.Properties().stacksTo(1).food(Foods.HONEY_BOTTLE)), CONSUMABLES_GROUP,
            SRE_ALL_GROUP);
    Item MARTINI = registrar.create("martini",
            new CocktailItem(new Item.Properties().stacksTo(1).food(Foods.HONEY_BOTTLE)), CONSUMABLES_GROUP,
            SRE_ALL_GROUP);
    Item COSMOPOLITAN = registrar.create("cosmopolitan",
            new CocktailItem(new Item.Properties().stacksTo(1).food(Foods.HONEY_BOTTLE)), CONSUMABLES_GROUP,
            SRE_ALL_GROUP);
    Item CHAMPAGNE = registrar.create("champagne",
            new CocktailItem(new Item.Properties().stacksTo(1).food(Foods.HONEY_BOTTLE)), CONSUMABLES_GROUP,
            SRE_ALL_GROUP);

    // === 装备 (EQUIPMENT) ===
    Item EMOJI_HELMET = registrar.create("emoji_helmet", new EmojiHelmetItem(new Item.Properties().stacksTo(1)),
            EQUIPMENT_GROUP, SRE_ALL_GROUP);
    Item DRAWING_BOARD = sreRegistrar.create("drawing_board",
            new io.wifi.starrailexpress.content.item.DrawingBoardItem(), EQUIPMENT_GROUP, SRE_ALL_GROUP);
    Item ADMIN_DRAWING_BOARD = sreRegistrar.create("admin_drawing_board",
            new io.wifi.starrailexpress.content.item.AdminDrawingBoardItem(),
            new net.minecraft.resources.ResourceKey[] {
                    net.minecraft.world.item.CreativeModeTabs.OP_BLOCKS });
    /** 列车指令手册：面向游戏内用户的指令速查，置于原版「操作员物品」标签页。 */
    Item TRAIN_COMMAND_MANUAL = sreRegistrar.create("train_command_manual",
            new io.wifi.starrailexpress.content.item.TrainCommandManualItem(
                    new Item.Properties().stacksTo(1)),
            new net.minecraft.resources.ResourceKey[] {
                    net.minecraft.world.item.CreativeModeTabs.OP_BLOCKS });
    /** 3D 地图编辑杖：用于投放地图、切换编辑工具、拾取 3D 点位与打开地图编辑工作台。 */
    Item MAP_EDITOR_WAND = sreRegistrar.create("map_editor_wand",
            new io.wifi.starrailexpress.mapsystem.item.MapEditorWandItem(
                    new Item.Properties().stacksTo(1)),
            new net.minecraft.resources.ResourceKey[] {
                    TOOLS_GROUP, SRE_ALL_GROUP, net.minecraft.world.item.CreativeModeTabs.OP_BLOCKS });

    // === 杂项 (MISC) ===
    Item BLACKOUT = registrar.create("blackout", new BlackoutItem(new Item.Properties().stacksTo(1)),
            SRE_ALL_GROUP);
    Item MONITOR_BROKEN = registrar.create("monitor_broken",
            new MonitorBrokenItem(new Item.Properties().stacksTo(1)),
            SRE_ALL_GROUP);
    Item PSYCHO_MODE = registrar.create("psycho_mode", new Item(new Item.Properties().stacksTo(1)), SRE_ALL_GROUP);

    public static void initialize() {
        INVISIBLE_ITEMS.add(TMMItems.NOTE);
        INVISIBLE_ITEMS.add(TMMItems.LETTER);
        INVISIBLE_ITEMS.add(TMMItems.DEFENSE_VIAL);
        INVISIBLE_ITEMS.add(TMMItems.WEAK_DEFENSE_VIAL);
        INVISIBLE_ITEMS.add(TMMItems.VIRTUAL_DEFENSE_VIAL);

        // 亡命徒，超级亡命徒，土块 可以直接使用防御药剂
        DefenseItem.canUseByRightClickRolePaths.add(TMMRoles.LOOSE_END.identifier().getPath());
        DefenseItem.canUseByRightClickRolePaths.add(SpecialGameModeRoles.DIRT.identifier().getPath());

        // 亡命徒，超级亡命徒，土块 也可以直接使用弱效护盾试剂
        WeakDefenseItem.canUseByRightClickRolePaths.add(TMMRoles.LOOSE_END.identifier().getPath());
        WeakDefenseItem.canUseByRightClickRolePaths.add(SpecialGameModeRoles.DIRT.identifier().getPath());

        // 亡命徒，超级亡命徒，土块 也可以直接使用虚拟护盾试剂
        VirtualDefenseItem.canUseByRightClickRolePaths.add(TMMRoles.LOOSE_END.identifier().getPath());
        VirtualDefenseItem.canUseByRightClickRolePaths.add(SpecialGameModeRoles.DIRT.identifier().getPath());

        registrar.registerEntries();

        // 注册方块类标签页（保持不变）
        Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, BUILDING_GROUP, FabricItemGroup.builder()
                .title(Component.translatable("itemGroup.starrailexpress.building"))
                .icon(() -> new ItemStack(TMMBlocks.TARNISHED_GOLD_PILLAR))
                .build());
        Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, DECORATION_GROUP, FabricItemGroup.builder()
                .title(Component.translatable("itemGroup.starrailexpress.decoration"))
                .icon(() -> new ItemStack(TMMBlocks.TARNISHED_GOLD_VENT_SHAFT))
                .build());

        // 注册功能分类标签页
        Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, WEAPONS_GROUP, FabricItemGroup.builder()
                .title(Component.translatable("itemGroup.starrailexpress.weapons"))
                .icon(() -> new ItemStack(REVOLVER))
                .build());
        Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, TOOLS_GROUP, FabricItemGroup.builder()
                .title(Component.translatable("itemGroup.starrailexpress.tools"))
                .icon(() -> new ItemStack(LOCKPICK))
                .build());
        Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, EQUIPMENT_GROUP, FabricItemGroup.builder()
                .title(Component.translatable("itemGroup.starrailexpress.equipment"))
                .icon(() -> new ItemStack(EMOJI_HELMET))
                .build());
        Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, CONSUMABLES_GROUP, FabricItemGroup.builder()
                .title(Component.translatable("itemGroup.starrailexpress.consumables"))
                .icon(() -> new ItemStack(OLD_FASHIONED))
                .build());
        Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, SANITY_GROUP, FabricItemGroup.builder()
                .title(Component.translatable("itemGroup.starrailexpress.sanity"))
                .icon(() -> new ItemStack(PSYCHO_MODE))
                .build());
        Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, WHEELCHAIR_GROUP, FabricItemGroup.builder()
                .title(Component.translatable("chair.tab"))
                .icon(() -> new ItemStack(ModItems.MODULAR_CHAIR))
                .build());
        Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, ROLE_ITEMS_GROUP, FabricItemGroup.builder()
                .title(Component.translatable("itemGroup.starrailexpress.role_items"))
                .icon(() -> new ItemStack(ModItems.BUCKET_OF_H2SO4))
                .build());
        Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, MISC_ITEMS_GROUP, FabricItemGroup.builder()
                .title(Component.translatable("itemGroup.starrailexpress.misc_items"))
                .icon(() -> new ItemStack(BLACKOUT))
                .build());

        // 回声托运站模式：物品未走 registrar，手动注册标签页并收录全部模式物品
        Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, ECHO_FREIGHT_GROUP, FabricItemGroup.builder()
                .title(Component.translatable("itemGroup.starrailexpress.echo_freight"))
                .icon(() -> new ItemStack(EchoContent.CARD_PROXY))
                .build());
        ItemGroupEvents.modifyEntriesEvent(ECHO_FREIGHT_GROUP).register(entries -> {
            entries.accept(EchoContent.CUTTER);
            entries.accept(EchoContent.CARD_PROXY);
            entries.accept(EchoContent.SKILL_TOKEN);
            entries.accept(EchoContent.EDITOR);
            EchoMachines.all().forEach(block -> entries.accept(block.asItem()));
            EchoTerrainBlocks.all().forEach(block -> entries.accept(block.asItem()));
        });
        // 局内道具同步收录进 NoellesRoles 汇总标签页（与 ModItems 的约定一致）
        ItemGroupEvents.modifyEntriesEvent(NOELLESROLES_ALL_GROUP).register(entries -> {
            entries.accept(EchoContent.CUTTER);
            entries.accept(EchoContent.CARD_PROXY);
            entries.accept(EchoContent.SKILL_TOKEN);
        });

        Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, FUNNY_ITEMS_GROUP, FabricItemGroup.builder()
                .title(Component.translatable("itemGroup.starrailexpress.funny_items"))
                .icon(() -> new ItemStack(FunnyItems.PROBLEM_SET))
                .build());
        // 注册特殊分类/汇总标签页
        Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, SEALED_ARTIFACTS_GROUP, FabricItemGroup.builder()
                .title(Component.translatable("itemGroup.starrailexpress.sealed_artifacts"))
                .icon(() -> new ItemStack(ModItems.SEALED_BLIND_LANTERN))
                .build());
        Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, SRE_ALL_GROUP, FabricItemGroup.builder()
                .title(Component.translatable("itemGroup.starrailexpress.all"))
                .icon(() -> new ItemStack(KEY))
                .build());
        Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, NOELLESROLES_ALL_GROUP, FabricItemGroup.builder()
                .title(Component.translatable("itemGroup.noellesroles.all"))
                .icon(() -> new ItemStack(ModItems.BLANK_CARTRIDGE))
                .build());

        SkinableItem.add(TMMItems.KNIFE);
        SkinableItem.add(TMMItems.REVOLVER);
        // SkinnableItem.add(TMMItems.LOCKPICK);
        SkinableItem.add(TMMItems.GRENADE);

        SkinableItem.add(TMMItems.BAT);

        // 以下为扩展的可换肤物品。注意：共用一个皮肤类型的物品只登记一次（皮肤按类型存储），
        // 例如 noellesroles:desperado_gun 与 derringer 共用 derringer 皮肤、
        // noellesroles:inferior_lockpick 与 lockpick 共用 lockpick 皮肤。
        SkinableItem.add(ModItems.SHORT_SHOTGUN);
        SkinableItem.add(TMMItems.DERRINGER);
        SkinableItem.add(TMMItems.LOCKPICK);
        SkinableItem.add(TMMItems.CROWBAR);
        SkinableItem.add(TMMItems.BODY_BAG);
        SkinableItem.add(TMMItems.NOTE);
        SkinableItem.add(TMMItems.FIRECRACKER);
        SkinableItem.add(TMMItems.LETTER);
        SkinableItem.add(ModItems.HANDCUFFS);
        SkinableItem.add(ModItems.LOCK_ITEM);
        // 钥匙：列车钥匙（TMMItems.KEY）与乘务员钥匙（noellesroles:master_key_p）共用 key 皮肤，
        // 这里只登记列车钥匙一个页签；万能钥匙（noellesroles:master_key）不参与皮肤系统。
        SkinableItem.add(TMMItems.KEY);

        // 原版物品（无法继承 SkinableItem）：登记后由 GeneralModel 统一接管换肤，
        // 弓/弩的分阶段模型（_pulling_0~2、_arrow、_firework）由 GeneralModelLoadingPlugin 自动识别。
        ItemSkinManager.registerVanillaSkinItem(net.minecraft.world.item.Items.BOW,
                ItemSkinManager.SkinTypes.BOW);
        ItemSkinManager.registerVanillaSkinItem(net.minecraft.world.item.Items.CROSSBOW,
                ItemSkinManager.SkinTypes.CROSSBOW);
        SkinableItem.add(net.minecraft.world.item.Items.BOW);
        SkinableItem.add(net.minecraft.world.item.Items.CROSSBOW);

        // 注册蓄力物品
        ChargeableItemRegistry.register(TMMItems.KNIFE, new KnifeChargeableItem());
        ChargeableItemRegistry.register(TMMItems.GRENADE, new GrenadeChargeableItem());
        ChargeableItemRegistry.register(ModItems.WALL_BREAK_GRENADE, new GrenadeChargeableItem());
        ChargeableItemRegistry.register(ModItems.SLIME_GRENADE, new GrenadeChargeableItem());
        ChargeableItemRegistry.register(ModItems.INCENDIARY_GRENADE, new GrenadeChargeableItem());
        ChargeableItemRegistry.register(TMMItems.GRENADE, new GrenadeChargeableItem());
        ChargeableItemRegistry.register(TMMItems.GRENADE, new GrenadeChargeableItem());
        ChargeableItemRegistry.register(TMMItems.STICKY_GRENADE, new GrenadeChargeableItem());
        WatheBridgerItems.initialize();
        io.wifi.starrailexpress.game.modes.doors.item.DoorItems.init();
        sreRegistrar.registerEntries();
        SREItems.init();
    }
}
