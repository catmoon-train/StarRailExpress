package io.wifi.starrailexpress.station;

import dev.doctor4t.ratatouille.util.registrar.BlockEntityTypeRegistrar;
import dev.doctor4t.ratatouille.util.registrar.BlockRegistrar;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.station.block.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import org.agmas.noellesroles.init.ModSceneBlocks;

/**
 * 终末星空列车空间站专用科幻功能方块与方块实体注册表。
 */
public interface StationBlocks {

    BlockRegistrar blockRegistrar = new BlockRegistrar(SRE.MOD_ID);
    BlockEntityTypeRegistrar blockEntityRegistrar = new BlockEntityTypeRegistrar(SRE.MOD_ID);

    /** 主灰白色拉丝金属装甲板（空间站标准结构块）。 */
    Block TECH_PANEL = blockRegistrar.createWithItem("tech_panel",
            new Block(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.QUARTZ)
                    .strength(2.0F, 6.0F)
                    .sound(SoundType.METAL)),
            ModSceneBlocks.SCENE_CREATIVE_GROUP);

    /** 灰白科技发光导流带（嵌入地面与墙体的冰蓝能量线）。 */
    Block TECH_LIGHT_STRIP = blockRegistrar.createWithItem("tech_light_strip",
            new Block(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.QUARTZ)
                    .strength(1.5F, 6.0F)
                    .sound(SoundType.GLASS)
                    .lightLevel(state -> 15)),
            ModSceneBlocks.SCENE_CREATIVE_GROUP);

    /** 悬浮全息电子屏底座：上方投射带自定义 Shader 的悬浮电子界面/星穹巨幕。 */
    Block HOLO_SCREEN = blockRegistrar.createWithItem("holo_screen",
            new HoloScreenBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.QUARTZ)
                    .strength(2.0F, 6.0F)
                    .sound(SoundType.METAL)
                    .noOcclusion()
                    .lightLevel(state -> 12)),
            ModSceneBlocks.SCENE_CREATIVE_GROUP);

    /** 全息星象浑天仪核心：投射多层倾斜旋转的星环与脉冲能量核心。 */
    Block HOLO_ARMILLARY = blockRegistrar.createWithItem("holo_armillary",
            new HoloArmillaryBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.QUARTZ)
                    .strength(2.5F, 6.0F)
                    .sound(SoundType.AMETHYST)
                    .noOcclusion()
                    .lightLevel(state -> 15)),
            ModSceneBlocks.SCENE_CREATIVE_GROUP);

    /** 星穹量子传送阵底座：渲染地面星阵法环、上升能量波与光柱，支持右键/潜行传送。 */
    Block WARP_PAD = blockRegistrar.createWithItem("warp_pad",
            new WarpPadBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.QUARTZ)
                    .strength(2.0F, 6.0F)
                    .sound(SoundType.AMETHYST)
                    .noOcclusion()
                    .lightLevel(state -> 12)),
            ModSceneBlocks.SCENE_CREATIVE_GROUP);

    /** 科幻交互控制台：上方悬浮全息棱晶标识与提示文本，右键触发大厅各项功能界面。 */
    Block TECH_TERMINAL = blockRegistrar.createWithItem("tech_terminal",
            new TechTerminalBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.QUARTZ)
                    .strength(2.0F, 6.0F)
                    .sound(SoundType.METAL)
                    .noOcclusion()
                    .lightLevel(state -> 10)),
            ModSceneBlocks.SCENE_CREATIVE_GROUP);

    BlockEntityType<HoloScreenBlockEntity> HOLO_SCREEN_ENTITY = blockEntityRegistrar.create("holo_screen",
            BlockEntityType.Builder.of(HoloScreenBlockEntity::new, HOLO_SCREEN));

    BlockEntityType<HoloArmillaryBlockEntity> HOLO_ARMILLARY_ENTITY = blockEntityRegistrar.create("holo_armillary",
            BlockEntityType.Builder.of(HoloArmillaryBlockEntity::new, HOLO_ARMILLARY));

    BlockEntityType<WarpPadBlockEntity> WARP_PAD_ENTITY = blockEntityRegistrar.create("warp_pad",
            BlockEntityType.Builder.of(WarpPadBlockEntity::new, WARP_PAD));

    BlockEntityType<TechTerminalBlockEntity> TECH_TERMINAL_ENTITY = blockEntityRegistrar.create("tech_terminal",
            BlockEntityType.Builder.of(TechTerminalBlockEntity::new, TECH_TERMINAL));

    static void initialize() {
        blockRegistrar.registerEntries();
        blockEntityRegistrar.registerEntries();
    }
}
