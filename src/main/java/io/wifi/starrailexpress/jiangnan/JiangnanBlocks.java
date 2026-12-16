package io.wifi.starrailexpress.jiangnan;

import dev.doctor4t.ratatouille.util.registrar.BlockEntityTypeRegistrar;
import dev.doctor4t.ratatouille.util.registrar.BlockRegistrar;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.content.block.SimpleTrainLightBlock;
import io.wifi.starrailexpress.jiangnan.block.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.level.material.PushReaction;
import org.agmas.noellesroles.init.ModSceneBlocks;

public interface JiangnanBlocks {

    BlockRegistrar BLOCKS = new BlockRegistrar(SRE.MOD_ID);
    BlockEntityTypeRegistrar BLOCK_ENTITIES = new BlockEntityTypeRegistrar(SRE.MOD_ID);

    Block CURVED_EAVE = BLOCKS.createWithItem("jiangnan_curved_eave",
            new JiangnanCurvedEaveBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.DEEPSLATE)
                    .strength(-1.0f, 3600000.0f)
                    .sound(SoundType.DEEPSLATE_TILES)
                    .noOcclusion()),
            ModSceneBlocks.SCENE_CREATIVE_GROUP);

    Block PAVILION_ROOF = BLOCKS.createWithItem("jiangnan_pavilion_roof",
            new JiangnanPavilionRoofBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.DEEPSLATE)
                    .strength(-1.0f, 3600000.0f)
                    .sound(SoundType.DEEPSLATE_TILES)
                    .noOcclusion()),
            ModSceneBlocks.SCENE_CREATIVE_GROUP);

    Block ARCH_BRIDGE_TRIM = BLOCKS.createWithItem("jiangnan_arch_bridge_trim",
            new JiangnanArchBridgeTrimBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.STONE)
                    .strength(-1.0f, 3600000.0f)
                    .sound(SoundType.STONE)
                    .noOcclusion()),
            ModSceneBlocks.SCENE_CREATIVE_GROUP);

    Block MOON_BRIDGE = BLOCKS.createWithItem("jiangnan_moon_bridge",
            new JiangnanMoonBridgeBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.NONE).sound(SoundType.STONE)
                    .strength(-1.0f, 3600000.0f).noCollission().noOcclusion().noLootTable()
                    .pushReaction(PushReaction.BLOCK)),
            ModSceneBlocks.SCENE_CREATIVE_GROUP);

    Block LATTICE_PANEL = BLOCKS.createWithItem("jiangnan_lattice_panel",
            new JiangnanLatticePanelBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD)
                    .strength(-1.0f, 3600000.0f)
                    .sound(SoundType.WOOD)
                    .noOcclusion()),
            ModSceneBlocks.SCENE_CREATIVE_GROUP);

    Block WILLOW_CANOPY = BLOCKS.createWithItem("jiangnan_willow_canopy",
            new JiangnanNatureBlock(JiangnanNatureBlock.Kind.WILLOW_CANOPY, BlockBehaviour.Properties.of()
                    .mapColor(MapColor.PLANT)
                    .strength(-1.0f, 3600000.0f)
                    .sound(SoundType.AZALEA_LEAVES)
                    .noOcclusion()
                    .isValidSpawn(Blocks::never)),
            ModSceneBlocks.SCENE_CREATIVE_GROUP);

    Block BAMBOO_CLUSTER = BLOCKS.createWithItem("jiangnan_bamboo_cluster",
            new JiangnanNatureBlock(JiangnanNatureBlock.Kind.BAMBOO_CLUSTER, BlockBehaviour.Properties.of()
                    .mapColor(MapColor.PLANT)
                    .strength(-1.0f, 3600000.0f)
                    .sound(SoundType.BAMBOO)
                    .noOcclusion()
                    .isValidSpawn(Blocks::never)),
            ModSceneBlocks.SCENE_CREATIVE_GROUP);

    Block TAIHU_ROCK = BLOCKS.createWithItem("jiangnan_taihu_rock",
            new JiangnanTaihuRockBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.STONE)
                    .strength(-1.0f, 3600000.0f)
                    .sound(SoundType.TUFF)
                    .noOcclusion()),
            ModSceneBlocks.SCENE_CREATIVE_GROUP);

    Block LOTUS_POND = BLOCKS.createWithItem("jiangnan_lotus_pond",
            new JiangnanNatureBlock(JiangnanNatureBlock.Kind.LOTUS_POND, BlockBehaviour.Properties.of()
                    .mapColor(MapColor.PLANT)
                    .strength(-1.0f, 3600000.0f)
                    .sound(SoundType.LILY_PAD)
                    .noOcclusion()
                    .noCollission()
                    .isValidSpawn(Blocks::never)),
            ModSceneBlocks.SCENE_CREATIVE_GROUP);

    Block BRONZE_BELL = BLOCKS.createWithItem("jiangnan_bronze_bell",
            new JiangnanBronzeBellBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.GOLD)
                    .strength(-1.0f, 3600000.0f)
                    .sound(SoundType.ANVIL)
                    .noOcclusion()
                    .lightLevel(state -> SimpleTrainLightBlock.lightBlockSupplier(6, state))),
            ModSceneBlocks.SCENE_CREATIVE_GROUP);

    Block TAISHI_CHAIR = BLOCKS.createWithItem("jiangnan_taishi_chair",
            new JiangnanSeatBlock(JiangnanSeatBlock.SeatStyle.TAISHI_CHAIR, BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD)
                    .strength(-1.0f, 3600000.0f)
                    .sound(SoundType.WOOD)
                    .noOcclusion()),
            ModSceneBlocks.SCENE_CREATIVE_GROUP);

    Block DRUM_STOOL = BLOCKS.createWithItem("jiangnan_drum_stool",
            new JiangnanSeatBlock(JiangnanSeatBlock.SeatStyle.DRUM_STOOL, BlockBehaviour.Properties.of()
                    .mapColor(MapColor.QUARTZ)
                    .strength(-1.0f, 3600000.0f)
                    .sound(SoundType.STONE)
                    .noOcclusion()),
            ModSceneBlocks.SCENE_CREATIVE_GROUP);

    Block CULVERT_HATCH = BLOCKS.createWithItem("jiangnan_culvert_hatch",
            new JiangnanCulvertHatchBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.STONE)
                    .strength(-1.0f, 3600000.0f)
                    .sound(SoundType.STONE)
                    .noOcclusion()
                    .pushReaction(PushReaction.BLOCK)),
            ModSceneBlocks.SCENE_CREATIVE_GROUP);

    Block PALACE_LANTERN = BLOCKS.createWithItem("jiangnan_palace_lantern",
            new JiangnanLanternBlock(JiangnanLanternBlock.LanternKind.PALACE, BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_RED)
                    .strength(-1.0f, 3600000.0f)
                    .sound(SoundType.WOOD)
                    .noOcclusion()
                    .lightLevel(state -> SimpleTrainLightBlock.lightBlockSupplier(15, state))),
            ModSceneBlocks.SCENE_CREATIVE_GROUP);

    Block STONE_LANTERN = BLOCKS.createWithItem("jiangnan_stone_lantern",
            new JiangnanLanternBlock(JiangnanLanternBlock.LanternKind.STONE, BlockBehaviour.Properties.of()
                    .mapColor(MapColor.STONE)
                    .strength(-1.0f, 3600000.0f)
                    .sound(SoundType.STONE)
                    .noOcclusion()
                    .lightLevel(state -> SimpleTrainLightBlock.lightBlockSupplier(14, state))),
            ModSceneBlocks.SCENE_CREATIVE_GROUP);

    Block TEA_STOVE = BLOCKS.createWithItem("jiangnan_tea_stove",
            new JiangnanFolkTaskBlock(JiangnanFolkTaskBlock.TaskKind.TEA_STOVE, BlockBehaviour.Properties.of()
                    .mapColor(MapColor.TERRACOTTA_BROWN)
                    .strength(-1.0f, 3600000.0f)
                    .sound(SoundType.STONE)
                    .noOcclusion()
                    .lightLevel(state -> SimpleTrainLightBlock.lightBlockSupplier(7, state))),
            ModSceneBlocks.SCENE_CREATIVE_GROUP);

    Block DYE_RACK = BLOCKS.createWithItem("jiangnan_dye_rack",
            new JiangnanFolkTaskBlock(JiangnanFolkTaskBlock.TaskKind.DYE_RACK, BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_BLUE)
                    .strength(-1.0f, 3600000.0f)
                    .sound(SoundType.WOOD)
                    .noOcclusion()),
            ModSceneBlocks.SCENE_CREATIVE_GROUP);

    Block CALLIGRAPHY_DESK = BLOCKS.createWithItem("jiangnan_calligraphy_desk",
            new JiangnanFolkTaskBlock(JiangnanFolkTaskBlock.TaskKind.CALLIGRAPHY_DESK, BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD)
                    .strength(-1.0f, 3600000.0f)
                    .sound(SoundType.WOOD)
                    .noOcclusion()),
            ModSceneBlocks.SCENE_CREATIVE_GROUP);

    Block WELL_WINCH = BLOCKS.createWithItem("jiangnan_well_winch",
            new JiangnanFolkTaskBlock(JiangnanFolkTaskBlock.TaskKind.WELL_WINCH, BlockBehaviour.Properties.of()
                    .mapColor(MapColor.STONE)
                    .strength(-1.0f, 3600000.0f)
                    .sound(SoundType.STONE)
                    .noOcclusion()),
            ModSceneBlocks.SCENE_CREATIVE_GROUP);

    Block OPERA_GONG = BLOCKS.createWithItem("jiangnan_opera_gong",
            new JiangnanFolkTaskBlock(JiangnanFolkTaskBlock.TaskKind.OPERA_GONG, BlockBehaviour.Properties.of()
                    .mapColor(MapColor.GOLD)
                    .strength(-1.0f, 3600000.0f)
                    .sound(SoundType.ANVIL)
                    .noOcclusion()),
            ModSceneBlocks.SCENE_CREATIVE_GROUP);

    // 大面积重复铺设的装饰统一使用静态模型，不加入下方的方块实体注册表。

    /**
     * 航线方块：乌篷船的航线标记点。
     * 透明、无碰撞、可含水（丢进水里就是 waterlogged），只在手持物品时显示屏障粒子。
     * 同时放进「SRE场景方块」与「管理员」两类创造标签页，与屏障/小游戏任务点方块一致。
     */
    Block BOAT_ROUTE = BLOCKS.createWithItem("boat_route",
            new BoatRouteBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.NONE)
                    .strength(-1.0f, 3600000.0f)
                    .sound(SoundType.STONE)
                    .noOcclusion()
                    .noCollission()
                    .noLootTable()
                    .isValidSpawn(Blocks::never)
                    .pushReaction(PushReaction.BLOCK)),
            CreativeModeTabs.OP_BLOCKS, ModSceneBlocks.SCENE_CREATIVE_GROUP);
    Block MOON_WINDOW = joinery("jiangnan_moon_window", JiangnanJoineryBlock.Profile.WINDOW, Blocks.DARK_OAK_PLANKS);
    Block DIAMOND_WINDOW = joinery("jiangnan_diamond_window", JiangnanJoineryBlock.Profile.WINDOW, Blocks.DARK_OAK_PLANKS);
    Block TRANSOM = joinery("jiangnan_transom", JiangnanJoineryBlock.Profile.WINDOW, Blocks.SPRUCE_PLANKS);
    Block CARVED_APRON = joinery("jiangnan_carved_apron", JiangnanJoineryBlock.Profile.PANEL, Blocks.MANGROVE_PLANKS);
    Block GILT_PLAQUE = joinery("jiangnan_gilt_plaque", JiangnanJoineryBlock.Profile.PANEL, Blocks.DARK_OAK_PLANKS);
    Block TIMBER_BRACKET = joinery("jiangnan_timber_bracket", JiangnanJoineryBlock.Profile.BRACKET, Blocks.DARK_OAK_PLANKS);
    Block DRIP_EAVE = joinery("jiangnan_drip_eave", JiangnanJoineryBlock.Profile.EAVE, Blocks.DEEPSLATE_TILES);
    Block ROOF_RIDGE = joinery("jiangnan_roof_ridge", JiangnanJoineryBlock.Profile.RIDGE, Blocks.DEEPSLATE_TILES);
    Block STONE_BALUSTRADE = joinery("jiangnan_stone_balustrade", JiangnanJoineryBlock.Profile.RAILING, Blocks.STONE_BRICKS);
    Block SILK_LANTERN = BLOCKS.createWithItem("jiangnan_silk_lantern",
            new JiangnanSilkLanternBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.LANTERN)
                    .mapColor(MapColor.COLOR_RED).strength(-1.0f, 3600000.0f).noLootTable()
                    .lightLevel(state -> SimpleTrainLightBlock.lightBlockSupplier(15, state))),
            ModSceneBlocks.SCENE_CREATIVE_GROUP);

    private static Block joinery(String id, JiangnanJoineryBlock.Profile profile, Block material) {
        return BLOCKS.createWithItem(id, new JiangnanJoineryBlock(profile, BlockBehaviour.Properties.ofFullCopy(material)
                .strength(-1.0f, 3600000.0f).noOcclusion().noLootTable()), ModSceneBlocks.SCENE_CREATIVE_GROUP);
    }

    BlockEntityType<JiangnanArchBlockEntity> ARCH_BE = BLOCK_ENTITIES.create("jiangnan_arch",
            BlockEntityType.Builder.of(JiangnanArchBlockEntity::new,
                    CURVED_EAVE, PAVILION_ROOF, ARCH_BRIDGE_TRIM, LATTICE_PANEL, MOON_BRIDGE));

    BlockEntityType<JiangnanNatureBlockEntity> NATURE_BE = BLOCK_ENTITIES.create("jiangnan_nature",
            BlockEntityType.Builder.of(JiangnanNatureBlockEntity::new,
                    WILLOW_CANOPY, BAMBOO_CLUSTER, TAIHU_ROCK, LOTUS_POND));

    BlockEntityType<JiangnanPropBlockEntity> PROP_BE = BLOCK_ENTITIES.create("jiangnan_prop",
            BlockEntityType.Builder.of(JiangnanPropBlockEntity::new,
                    TAISHI_CHAIR, DRUM_STOOL, PALACE_LANTERN, STONE_LANTERN));

    BlockEntityType<JiangnanBronzeBellBlockEntity> BRONZE_BELL_BE = BLOCK_ENTITIES.create("jiangnan_bronze_bell",
            BlockEntityType.Builder.of(JiangnanBronzeBellBlockEntity::new, BRONZE_BELL));

    BlockEntityType<JiangnanCulvertBlockEntity> CULVERT_BE = BLOCK_ENTITIES.create("jiangnan_culvert",
            BlockEntityType.Builder.of(JiangnanCulvertBlockEntity::new, CULVERT_HATCH));

    BlockEntityType<JiangnanFolkTaskBlockEntity> FOLK_TASK_BE = BLOCK_ENTITIES.create("jiangnan_folk_task",
            BlockEntityType.Builder.of(JiangnanFolkTaskBlockEntity::new,
                    TEA_STOVE, DYE_RACK, CALLIGRAPHY_DESK, WELL_WINCH, OPERA_GONG));


    BlockEntityType<BoatRouteBlockEntity> BOAT_ROUTE_BE = BLOCK_ENTITIES.create("boat_route",
            BlockEntityType.Builder.of(BoatRouteBlockEntity::new, BOAT_ROUTE));
    static void initialize() {
        BLOCKS.registerEntries();
        BLOCK_ENTITIES.registerEntries();
    }
}
