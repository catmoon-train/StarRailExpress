package io.wifi.starrailexpress.ramfair;

import dev.doctor4t.ratatouille.util.registrar.BlockEntityTypeRegistrar;
import dev.doctor4t.ratatouille.util.registrar.BlockRegistrar;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.content.block.SimpleTrainLightBlock;
import io.wifi.starrailexpress.content.block_entity.BeveragePlateBlockEntity;
import io.wifi.starrailexpress.content.item.CocktailItem;
import io.wifi.starrailexpress.ramfair.RamFairStyle.Cell;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.food.Foods;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;
import org.agmas.noellesroles.init.ModSceneBlocks;

import java.util.EnumMap;
import java.util.List;

/** 云枕绵羊床由 TMMBlocks 与其他任务床一起注册。 */
public final class RamFairBlocks {
    private static final EnumMap<RamFairStyle, Block> FURNITURE = new EnumMap<>(RamFairStyle.class);
    private static final EnumMap<RamFairStyle, Block> PARTS = new EnumMap<>(RamFairStyle.class);
    static BlockEntityType<BeveragePlateBlockEntity> trayType;
    static Item custardBun;
    static Item plumTea;
    static Item fortuneCake;

    private RamFairBlocks() {
    }

    public static void initialize() {
        ResourceKey<CreativeModeTab> furnitureTab = ResourceKey.create(Registries.CREATIVE_MODE_TAB, SRE.id("ram_fair"));
        Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, furnitureTab, FabricItemGroup.builder()
                .title(Component.translatable("item_group.starrailexpress.ram_fair"))
                .icon(() -> new ItemStack(get(RamFairStyle.LAMB_FLOAT)))
                .build());
        BlockRegistrar registrar = new BlockRegistrar(SRE.MOD_ID);
        for (RamFairStyle style : RamFairStyle.values()) {
            Block block = createBlock(style);
            var tab = style.isTaskPoint() ? ModSceneBlocks.QUEST_CREATIVE_GROUP : furnitureTab;
            FURNITURE.put(style, registrar.createWithItem(style.id(), block, tab));
            if (style.kind != RamFairStyle.Kind.SEAT && style.cells().size() > 1) {
                PARTS.put(style, registrar.create(style.id() + "_part",
                        new RamFairBlock.Part(style, properties(style).noLootTable())));
            }
        }
        registrar.registerEntries();

        // 仅供餐盘取用，不额外占用家具或任务点分页。饮茶沿用列车饮品的实际饮用流程。
        custardBun = Registry.register(BuiltInRegistries.ITEM, SRE.id("ram_fair_custard_bun"),
                new Item(new Item.Properties().stacksTo(1).food(Foods.BREAD)));
        fortuneCake = Registry.register(BuiltInRegistries.ITEM, SRE.id("ram_fair_fortune_cake"),
                new Item(new Item.Properties().stacksTo(1).food(Foods.COOKIE)));
        plumTea = Registry.register(BuiltInRegistries.ITEM, SRE.id("ram_fair_plum_tea"),
                new CocktailItem(new Item.Properties().stacksTo(1).food(Foods.HONEY_BOTTLE)));

        // 点心和茶盏已在家具模型上，不重复渲染普通餐盘上的悬浮物品。
        var entities = new BlockEntityTypeRegistrar(SRE.MOD_ID);
        trayType = entities.create("ram_fair_tray", BlockEntityType.Builder.of(
                RamFairPlatterBlock::createTray, get(RamFairStyle.LAMB_BUNS), get(RamFairStyle.TEA), get(RamFairStyle.SNACK_CART)));
        entities.registerEntries();
    }

    static Block createBlock(RamFairStyle style) {
        BlockBehaviour.Properties properties = properties(style);
        if (style.hasTrainLight()) {
            properties.lightLevel(state -> SimpleTrainLightBlock.lightBlockSupplier(15, state));
        }
        return switch (style.kind) {
            case LIGHT -> new RamFairBlock.Lamp(style, properties);
            case STOVE -> new RamFairStoveBlock(properties);
            case PLATTER -> style == RamFairStyle.SNACK_CART ? new RamFairPlatterBlock.Cart(properties)
                    : new RamFairPlatterBlock(style, properties);
            case DRUM, PRAYER -> new RamFairActivityBlock(style, properties);
            case SEAT -> style == RamFairStyle.CLOUD_LOVESEAT
                    ? new RamFairSeatBlock.Loveseat(properties) : new RamFairSeatBlock(style, properties);
            case DECOR -> new RamFairBlock(style, properties);
        };
    }

    private static BlockBehaviour.Properties properties(RamFairStyle style) {
        SoundType sound = switch (style) {
            case BELL_RAM, WOOL_CHAIR, CLOUD_LOVESEAT, NAP_POUF, QUILT_TABLE -> SoundType.WOOL;
            case BEAM_LAMP, CLOUD_PENDANT, CROOK, WISH_TREE -> SoundType.LANTERN;
            case TEA -> SoundType.DECORATED_POT;
            default -> SoundType.WOOD;
        };
        BlockBehaviour.Properties properties = BlockBehaviour.Properties.of().strength(0.5f).noOcclusion()
                .sound(sound).pushReaction(PushReaction.BLOCK);
        if (style == RamFairStyle.CLOUD_PENDANT) properties.noCollission();
        return properties;
    }

    public static Block get(RamFairStyle style) {
        return FURNITURE.get(style);
    }

    /** 地图介绍和创造栏使用同一份任务点分类，只列出可放置的主方块。 */
    public static List<Block> taskBlocks() {
        return FURNITURE.keySet().stream().filter(RamFairStyle::isTaskPoint).map(FURNITURE::get).toList();
    }

    static BlockState partState(RamFairStyle style, Cell cell, Direction facing) {
        return PARTS.get(style).defaultBlockState().setValue(RamFairBlock.FACING, facing)
                .setValue(RamFairBlock.Part.PART, cell);
    }
}
