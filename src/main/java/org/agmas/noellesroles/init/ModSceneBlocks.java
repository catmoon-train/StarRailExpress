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

import dev.doctor4t.ratatouille.util.registrar.BlockEntityTypeRegistrar;
import dev.doctor4t.ratatouille.util.registrar.BlockRegistrar;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.material.MapColor;

import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.content.block.scene.*;
import org.agmas.noellesroles.content.block_entity.scene.*;

/**
 * 场景方块注册与" SRE 场景方块"创造标签栏。
 */
public interface ModSceneBlocks {

    ResourceKey<CreativeModeTab> SCENE_CREATIVE_GROUP = ResourceKey.create(
            Registries.CREATIVE_MODE_TAB, Noellesroles.id("scene"));

    /** SRE 任务点方块创造标签栏。 */
    ResourceKey<CreativeModeTab> QUEST_CREATIVE_GROUP = ResourceKey.create(
            Registries.CREATIVE_MODE_TAB, Noellesroles.id("quest"));

    BlockRegistrar blockRegistrar = new BlockRegistrar(Noellesroles.MOD_ID);
    BlockEntityTypeRegistrar blockEntityRegistrar = new BlockEntityTypeRegistrar(Noellesroles.MOD_ID);

    // ───────────────────────── 批次A：陷阱类 ─────────────────────────

    Block POISON_ZONE = registerBlock("poison_zone",
            new PoisonZoneBlock(Properties.ofFullCopy(Blocks.SLIME_BLOCK).noOcclusion().strength(-1.0F,
                    3600000.0F)));
    Block BREAKING_BRIDGE = registerBlock("breaking_bridge",
            new BreakingBridgeBlock(Properties.ofFullCopy(Blocks.OAK_PLANKS).noOcclusion()));
    Block FAKE_BLOCK = registerBlock("fake_block",
            new FakeRenderBlock(Properties.ofFullCopy(BREAKING_BRIDGE).noOcclusion()));
    Block SABOTAGE_BRIDGE = registerBlock("sabotage_bridge",
            new SabotageBridgeBlock(Properties.ofFullCopy(Blocks.OAK_PLANKS).noOcclusion()));
    Block DRIPPING_STALACTITE = registerBlock("dripping_stalactite",
            new DrippingStalactiteBlock(Properties.ofFullCopy(Blocks.DRIPSTONE_BLOCK).randomTicks()));

    BlockEntityType<PoisonZoneBlockEntity> POISON_ZONE_ENTITY = blockEntityRegistrar.create("poison_zone",
            BlockEntityType.Builder.of(PoisonZoneBlockEntity::new, POISON_ZONE));
    BlockEntityType<SabotageBridgeBlockEntity> SABOTAGE_BRIDGE_ENTITY = blockEntityRegistrar.create(
            "sabotage_bridge",
            BlockEntityType.Builder.of(SabotageBridgeBlockEntity::new, SABOTAGE_BRIDGE));

    // ───────────────────────── 批次B：区域/通道类 ─────────────────────────

    Block FOG_ZONE = registerBlock("fog_zone",
            new FogZoneBlock(
                    Properties.ofFullCopy(Blocks.WHITE_STAINED_GLASS).strength(-1.0F, 3600000.0F)));
    Block LOOPING_MIRROR = registerBlock("looping_mirror",
            new LoopingMirrorBlock(Properties.of().noOcclusion().noCollission()
                    .strength(-1.0F, 3600000.0F).noLootTable().isValidSpawn(Blocks::never)));
    Block MANHOLE = registerBlock("manhole",
            new ManholeBlock(Properties.ofFullCopy(Blocks.IRON_BLOCK).noOcclusion()));
    Block CELLAR = registerBlock("cellar",
            new CellarBlock(Properties.ofFullCopy(Blocks.SPRUCE_PLANKS)));
    BlockEntityType<BreakingBridgeBlockEntity> BREAKING_BRIDGE_ENTITY = blockEntityRegistrar.create(
            "breaking_bridge",
            BlockEntityType.Builder.of(BreakingBridgeBlockEntity::new, BREAKING_BRIDGE, FAKE_BLOCK));
    BlockEntityType<FogZoneBlockEntity> FOG_ZONE_ENTITY = blockEntityRegistrar.create("fog_zone",
            BlockEntityType.Builder.of(FogZoneBlockEntity::new, FOG_ZONE));
    BlockEntityType<LoopingMirrorBlockEntity> LOOPING_MIRROR_ENTITY = blockEntityRegistrar.create(
            "looping_mirror",
            BlockEntityType.Builder.of(LoopingMirrorBlockEntity::new, LOOPING_MIRROR));
    BlockEntityType<ManholeBlockEntity> MANHOLE_ENTITY = blockEntityRegistrar.create("manhole",
            BlockEntityType.Builder.of(ManholeBlockEntity::new, MANHOLE));

    // ───────────────────────── 批次C：破坏任务联动 ─────────────────────────

    Block SCENE_GATE = registerBlock("scene_gate",
            new SceneGateBlock(Properties.ofFullCopy(Blocks.IRON_BLOCK).noOcclusion().strength(-1.0F,
                    3600000.0F)));
    Block FLAMETHROWER = registerBlock("flamethrower",
            new FlamethrowerBlock(Properties.ofFullCopy(Blocks.MAGMA_BLOCK).lightLevel(s -> 7)));

    BlockEntityType<SceneGateBlockEntity> SCENE_GATE_ENTITY = blockEntityRegistrar.create("scene_gate",
            BlockEntityType.Builder.of(SceneGateBlockEntity::new, SCENE_GATE));
    Block REACTOR = registerQuestBlock("reactor",
            new ReactorBlock(Properties.ofFullCopy(Blocks.NETHERITE_BLOCK)
                    .lightLevel(state -> state.getValue(ReactorBlock.ACTIVE) ? 12 : 0)));
    Block WATER_VALVE = registerQuestBlock("water_valve",
            new WaterValveBlock(Properties.ofFullCopy(Blocks.IRON_BLOCK)
                    .noOcclusion()
                    .lightLevel(state -> state.getValue(WaterValveBlock.ACTIVE) ? 8 : 0)));
    Block DEBRIS_PILE = registerQuestBlock("debris_pile",
            new DebrisPileBlock(Properties.ofFullCopy(Blocks.HAY_BLOCK)
                    .noOcclusion()
                    .lightLevel(state -> state.getValue(DebrisPileBlock.ACTIVE) ? 10 : 0)));

    BlockEntityType<FlamethrowerBlockEntity> FLAMETHROWER_ENTITY = blockEntityRegistrar.create("flamethrower",
            BlockEntityType.Builder.of(FlamethrowerBlockEntity::new, FLAMETHROWER));
    Block ROLLING_STONE_TRIGGER = registerBlock("rolling_stone_trigger",
            new RollingStoneTriggerPlate(Properties.ofFullCopy(Blocks.STONE).noOcclusion()));

    BlockEntityType<ReactorBlockEntity> REACTOR_ENTITY = blockEntityRegistrar.create("reactor",
            BlockEntityType.Builder.of(ReactorBlockEntity::new, REACTOR));
    BlockEntityType<WaterValveBlockEntity> WATER_VALVE_ENTITY = blockEntityRegistrar.create("water_valve",
            BlockEntityType.Builder.of(WaterValveBlockEntity::new, WATER_VALVE));
    BlockEntityType<DebrisPileBlockEntity> DEBRIS_PILE_ENTITY = blockEntityRegistrar.create("debris_pile",
            BlockEntityType.Builder.of(DebrisPileBlockEntity::new, DEBRIS_PILE));
    BlockEntityType<RollingStoneTriggerPlateEntity> ROLLING_STONE_TRIGGER_ENTITY = blockEntityRegistrar.create(
            "rolling_stone_trigger",
            BlockEntityType.Builder.of(RollingStoneTriggerPlateEntity::new, ROLLING_STONE_TRIGGER));
    Block ROLLING_LOG_TRIGGER = registerBlock("rolling_log_trigger",
            new RollingLogTriggerPlateBlock(
                    Properties.ofFullCopy(Blocks.OAK_LOG).noOcclusion().mapColor(MapColor.WOOD)));
    BlockEntityType<RollingLogTriggerPlateEntity> ROLLING_LOG_TRIGGER_ENTITY = blockEntityRegistrar.create(
            "rolling_log_trigger",
            BlockEntityType.Builder.of(RollingLogTriggerPlateEntity::new, ROLLING_LOG_TRIGGER));

    // ───────────────────────── 批次C-2：安全滚石/滚木触发板 ─────────────────────────

    Block SAFE_ROLLING_STONE_TRIGGER = registerBlock("safe_rolling_stone_trigger",
            new SafeRollingStoneTriggerPlate(Properties.ofFullCopy(Blocks.STONE).noOcclusion()));
    BlockEntityType<SafeRollingStoneTriggerPlateEntity> SAFE_ROLLING_STONE_TRIGGER_ENTITY = blockEntityRegistrar.create(
            "safe_rolling_stone_trigger",
            BlockEntityType.Builder.of(SafeRollingStoneTriggerPlateEntity::new, SAFE_ROLLING_STONE_TRIGGER));
    Block SAFE_ROLLING_LOG_TRIGGER = registerBlock("safe_rolling_log_trigger",
            new SafeRollingLogTriggerPlateBlock(
                    Properties.ofFullCopy(Blocks.OAK_LOG).noOcclusion().mapColor(MapColor.WOOD)));
    BlockEntityType<SafeRollingLogTriggerPlateEntity> SAFE_ROLLING_LOG_TRIGGER_ENTITY = blockEntityRegistrar.create(
            "safe_rolling_log_trigger",
            BlockEntityType.Builder.of(SafeRollingLogTriggerPlateEntity::new, SAFE_ROLLING_LOG_TRIGGER));

    // ───────────────────────── 批次D：特殊机关 ─────────────────────────

    Block TRAIN_TARGET = registerBlock("train_target",
            new TrainTargetBlock(Properties.ofFullCopy(Blocks.TARGET)));
    Block INCINERATOR = registerBlock("incinerator",
            new IncineratorBlock(Properties.ofFullCopy(Blocks.FURNACE).lightLevel(s -> 13)));
    Block MOVING_PLATFORM = registerBlock("moving_platform",
            new MovingPlatformBlock(Properties.ofFullCopy(Blocks.SMOOTH_STONE)));
    // 弹跳菇：落在上面会被弹回接近原高度（同粘液块），但走在上面不减速
    Block BOUNCE_MUSHROOM = registerBlock("bounce_mushroom",
            new BounceMushroomBlock(Properties.ofFullCopy(Blocks.RED_MUSHROOM_BLOCK)));
    Block HURRICANE_DEVICE = registerBlock("hurricane_device",
            new HurricaneDeviceBlock(Properties.ofFullCopy(Blocks.COPPER_BLOCK).noOcclusion()));
    Block COFFIN = registerBlock("coffin",
            new CoffinBlock(Properties.ofFullCopy(Blocks.DARK_OAK_PLANKS).noOcclusion()));
    Block WATER_PUMP = registerBlock("water_pump",
            new WaterPumpBlock(Properties.ofFullCopy(Blocks.IRON_BLOCK).noOcclusion()));
    Block TRASH_CAN = registerBlock("trash_can",
            new TrashCanBlock(Properties.ofFullCopy(Blocks.CAULDRON).noOcclusion()));

    // ───────────────────────── 批次E：反重力 ─────────────────────────

    // 反重力方块：透明、无碰撞的能量场。穿过即翻转重力方向（同一玩家 5 秒冷却，
    // 因反重力向天上坠落超过 30 格自动解除），具体逻辑见 GravityFlipManager。
    Block ANTI_GRAVITY_BLOCK = registerBlock("anti_gravity_block",
            new AntiGravityBlock(Properties.ofFullCopy(Blocks.WHITE_STAINED_GLASS)
                    .noOcclusion()
                    .noCollission()
                    .strength(-1.0F, 3600000.0F)
                    .noLootTable()
                    .isValidSpawn(Blocks::never)));

    BlockEntityType<IncineratorBlockEntity> INCINERATOR_ENTITY = blockEntityRegistrar.create("incinerator",
            BlockEntityType.Builder.of(IncineratorBlockEntity::new, INCINERATOR));
    BlockEntityType<MovingPlatformBlockEntity> MOVING_PLATFORM_ENTITY = blockEntityRegistrar.create(
            "moving_platform",
            BlockEntityType.Builder.of(MovingPlatformBlockEntity::new, MOVING_PLATFORM));
    BlockEntityType<HurricaneDeviceBlockEntity> HURRICANE_DEVICE_ENTITY = blockEntityRegistrar.create(
            "hurricane_device",
            BlockEntityType.Builder.of(HurricaneDeviceBlockEntity::new, HURRICANE_DEVICE));
    BlockEntityType<CoffinBlockEntity> COFFIN_ENTITY = blockEntityRegistrar.create("coffin",
            BlockEntityType.Builder.of(CoffinBlockEntity::new, COFFIN));
    BlockEntityType<WaterPumpBlockEntity> WATER_PUMP_ENTITY = blockEntityRegistrar.create("water_pump",
            BlockEntityType.Builder.of(WaterPumpBlockEntity::new, WATER_PUMP));
    BlockEntityType<TrashCanBlockEntity> TRASH_CAN_ENTITY = blockEntityRegistrar.create("trash_can",
            BlockEntityType.Builder.of(TrashCanBlockEntity::new, TRASH_CAN));

    // ───────────────────────── 场景任务点方块 → SRE 任务点方块 ─────────────────────────

    Block STOVE = registerQuestBlock("scene_stove",
            new StoveBlock(Properties.ofFullCopy(Blocks.FURNACE)
                    .lightLevel(state -> state.getValue(StoveBlock.LIT) ? 13 : 0)));
    Block DUST = registerQuestBlock("scene_dust",
            new DustBlock(Properties.ofFullCopy(Blocks.GRAVEL).noOcclusion()));
    Block TRANSPORT_POINT = registerQuestBlock("transport_point",
            new TransportPointBlock(Properties.ofFullCopy(Blocks.BARREL)));
    Block STATUE = registerQuestBlock("scene_statue",
            new StatueBlock(Properties.ofFullCopy(Blocks.CHISELED_QUARTZ_BLOCK)));
    Block BUSH = registerQuestBlock("scene_bush",
            new BushBlock(Properties.ofFullCopy(Blocks.OAK_LEAVES).noOcclusion()));
    Block CROP = registerQuestBlock("scene_crop",
            new CropBlock(Properties.ofFullCopy(Blocks.HAY_BLOCK)));
    Block TREADMILL_BLOCK = registerQuestBlock("treadmill_block",
            new TreadmillBlock(Properties.ofFullCopy(Blocks.BLACK_CONCRETE)));
    Block TREADMILL = registerQuestBlock("treadmill",
            new TreadmillMachineBlock(Properties.ofFullCopy(Blocks.IRON_BLOCK).noOcclusion()));
    Block WEIGHTLIFTING_BENCH = registerQuestBlock("weightlifting_bench",
            new WeightliftingBenchBlock(Properties.ofFullCopy(Blocks.IRON_BLOCK).noOcclusion()));

    // ───────────────────────── 批次F：激光轰击中心（任务点方块） ─────────────────────────

    // 定时从天而降一道激光柱：命中范围内的玩家因「激光穿透」死亡，可选破坏周边墙面。
    // 配置由创造模式右键界面写入方块实体；开局后由 LaserStrikeDirector 按序列调度。
    Block LASER_STRIKE_CENTER = registerQuestBlock("laser_strike_center",
            new LaserStrikeCenterBlock(Properties.ofFullCopy(Blocks.IRON_BLOCK)
                    .noOcclusion()
                    .lightLevel(state -> 7)));
    BlockEntityType<LaserStrikeCenterBlockEntity> LASER_STRIKE_CENTER_ENTITY = blockEntityRegistrar.create(
            "laser_strike_center",
            BlockEntityType.Builder.of(LaserStrikeCenterBlockEntity::new, LASER_STRIKE_CENTER));

    BlockEntityType<CropBlockEntity> CROP_ENTITY = blockEntityRegistrar.create("scene_crop",
            BlockEntityType.Builder.of(CropBlockEntity::new, CROP));

    // ───────────────────────── 批次G：列车场景 ─────────────────────────

    /** 列车出发点：右键配置模型与间隔，用绑定工具连到终点。 */
    Block TRAIN_DEPARTURE = registerBlock("train_departure",
            new TrainDepartureBlock(Properties.ofFullCopy(Blocks.IRON_BLOCK).noOcclusion()));
    /** 列车终点：列车沿直线行驶到这里后消失。 */
    Block TRAIN_DESTINATION = registerBlock("train_destination",
            new TrainDestinationBlock(Properties.ofFullCopy(Blocks.IRON_BLOCK).noOcclusion()));
    /** 列车时刻表：3 格长 × 2 格高的板状装饰方块。 */
    Block TRAIN_TIMETABLE = registerBlock("train_timetable",
            new TrainTimetableBlock(Properties.ofFullCopy(Blocks.IRON_BLOCK).noOcclusion()));
    /** 乌木风格列车时刻表：排版与功能同上，仅材质为乌木 + 黄铜。 */
    Block EBONY_TRAIN_TIMETABLE = registerBlock("ebony_train_timetable",
            new EbonyTrainTimetableBlock(Properties.ofFullCopy(Blocks.IRON_BLOCK).noOcclusion()));

    BlockEntityType<TrainDepartureBlockEntity> TRAIN_DEPARTURE_ENTITY = blockEntityRegistrar.create(
            "train_departure", BlockEntityType.Builder.of(TrainDepartureBlockEntity::new, TRAIN_DEPARTURE));
    BlockEntityType<TrainDestinationBlockEntity> TRAIN_DESTINATION_ENTITY = blockEntityRegistrar.create(
            "train_destination", BlockEntityType.Builder.of(TrainDestinationBlockEntity::new, TRAIN_DESTINATION));
    BlockEntityType<TrainTimetableBlockEntity> TRAIN_TIMETABLE_ENTITY = blockEntityRegistrar.create(
            "train_timetable", BlockEntityType.Builder.of(TrainTimetableBlockEntity::new,
                    TRAIN_TIMETABLE, EBONY_TRAIN_TIMETABLE));

    // ───────────────────────── 注册 ─────────────────────────

    @SuppressWarnings("unchecked")
    static <T extends Block> T registerBlock(String id, T block) {
        return blockRegistrar.createWithItem(id, block, SCENE_CREATIVE_GROUP);
    }

    @SuppressWarnings("unchecked")
    static <T extends Block> T registerBlock(String id, T block, Item.Properties settings) {
        return blockRegistrar.createWithItem(id, block, settings, SCENE_CREATIVE_GROUP);
    }

    @SuppressWarnings("unchecked")
    static <T extends Block> T registerQuestBlock(String id, T block) {
        return blockRegistrar.createWithItem(id, block, QUEST_CREATIVE_GROUP);
    }

    static void initialize() {
        Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, SCENE_CREATIVE_GROUP, FabricItemGroup.builder()
                .title(Component.translatable("item_group.noellesroles.scene"))
                .icon(() -> new ItemStack(DRIPPING_STALACTITE.asItem()))
                .build());
        Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, QUEST_CREATIVE_GROUP, FabricItemGroup.builder()
                .title(Component.translatable("item_group.noellesroles.quest"))
                .icon(() -> new ItemStack(REACTOR.asItem()))
                .build());

        // 将原版黑色混凝土加入 SRE 任务点方块分类
        ItemGroupEvents.modifyEntriesEvent(QUEST_CREATIVE_GROUP).register(entries -> {
            entries.accept(Items.BLACK_CONCRETE, CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS);
            entries.accept(Items.NOTE_BLOCK, CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS);
            entries.accept(Items.LECTERN, CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS);
        });

        blockRegistrar.registerEntries();
        blockEntityRegistrar.registerEntries();
    }
}
