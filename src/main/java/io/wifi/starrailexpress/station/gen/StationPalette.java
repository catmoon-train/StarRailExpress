package io.wifi.starrailexpress.station.gen;

import io.wifi.starrailexpress.index.TMMBlocks;
import io.wifi.starrailexpress.station.StationBlocks;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * 主灰白色未来科幻空间站统一材质色板（含瓷白装甲、钛钢梁框、加压穹顶玻璃、影院黑幕与无影灯源）。
 */
public final class StationPalette {

    private StationPalette() {
    }

    public static final BlockState AIR = Blocks.AIR.defaultBlockState();
    public static final BlockState LIGHT_15 = Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, 15);

    // ── 主灰白色航空壳体与钛钢结构 ──
    public static final BlockState HULL_WHITE = Blocks.SMOOTH_QUARTZ.defaultBlockState();
    public static final BlockState PURE_WHITE = Blocks.WHITE_CONCRETE.defaultBlockState();
    public static final BlockState QUARTZ_PILLAR = Blocks.QUARTZ_PILLAR.defaultBlockState();
    public static final BlockState TECH_PANEL = StationBlocks.TECH_PANEL.defaultBlockState();
    public static final BlockState TECH_TRIM = StationBlocks.TECH_TRIM.defaultBlockState();
    public static final BlockState LIGHT_GRAY = Blocks.LIGHT_GRAY_CONCRETE.defaultBlockState();
    public static final BlockState DIORITE = Blocks.POLISHED_DIORITE.defaultBlockState();
    public static final BlockState SMOOTH_STONE = Blocks.SMOOTH_STONE.defaultBlockState();
    public static final BlockState ANDESITE = Blocks.POLISHED_ANDESITE.defaultBlockState();
    public static final BlockState DARK_GRAY = Blocks.GRAY_CONCRETE.defaultBlockState();
    public static final BlockState BLACK_MATTE = Blocks.BLACK_CONCRETE.defaultBlockState();
    public static final BlockState IRON = Blocks.IRON_BLOCK.defaultBlockState();
    public static final BlockState DEEPSLATE = Blocks.POLISHED_DEEPSLATE.defaultBlockState();
    public static final BlockState CALCITE = Blocks.CALCITE.defaultBlockState();

    // ── 高科技发光与加压玻璃 ──
    public static final BlockState LIGHT_STRIP = StationBlocks.TECH_LIGHT_STRIP.defaultBlockState();
    public static final BlockState DOME_GLASS = StationBlocks.STAR_DOME_GLASS.defaultBlockState();
    public static final BlockState SEA_LANTERN = Blocks.SEA_LANTERN.defaultBlockState();
    public static final BlockState PEARLESCENT = Blocks.PEARLESCENT_FROGLIGHT.defaultBlockState();
    public static final BlockState OCHRE_LIGHT = Blocks.OCHRE_FROGLIGHT.defaultBlockState();
    public static final BlockState END_ROD = Blocks.END_ROD.defaultBlockState();
    public static final BlockState CYAN_GLASS = Blocks.LIGHT_BLUE_STAINED_GLASS.defaultBlockState();
    public static final BlockState CYAN_PANE = Blocks.LIGHT_BLUE_STAINED_GLASS_PANE.defaultBlockState();
    public static final BlockState WHITE_PANE = Blocks.WHITE_STAINED_GLASS_PANE.defaultBlockState();
    public static final BlockState VIOLET_GLASS = Blocks.PURPLE_STAINED_GLASS.defaultBlockState();
    public static final BlockState TINTED_GLASS = Blocks.TINTED_GLASS.defaultBlockState();
    public static final BlockState AMETHYST = Blocks.AMETHYST_BLOCK.defaultBlockState();

    // ── 现代空间站生态植物与功能室内细节 ──
    public static final BlockState CHISELED_BOOKSHELF = Blocks.CHISELED_BOOKSHELF.defaultBlockState();
    public static final BlockState MOSS = Blocks.MOSS_BLOCK.defaultBlockState();
    public static final BlockState AZALEA = Blocks.AZALEA.defaultBlockState();
    public static final BlockState FLOWERING_AZALEA = Blocks.FLOWERING_AZALEA.defaultBlockState();
    public static final BlockState WHITE_CARPET = Blocks.WHITE_CARPET.defaultBlockState();
    public static final BlockState LIGHT_GRAY_CARPET = Blocks.LIGHT_GRAY_CARPET.defaultBlockState();
    public static final BlockState GOLD_TRIM = Blocks.GOLD_BLOCK.defaultBlockState();

    // ── SRE 原有休闲家具方块 ──
    public static final BlockState COFFEE_TABLE = TMMBlocks.COFFEE_TABLE.defaultBlockState();
    public static final BlockState BAR_TABLE = TMMBlocks.BAR_TABLE.defaultBlockState();
    public static final BlockState BAR_STOOL = TMMBlocks.BAR_STOOL.defaultBlockState();
    public static final BlockState RAIL = Blocks.RAIL.defaultBlockState();

    // ── 阶梯与半砖辅助 ──
    public static final BlockState QUARTZ_SLAB_TOP = Blocks.SMOOTH_QUARTZ_SLAB.defaultBlockState()
            .setValue(SlabBlock.TYPE, SlabType.TOP);
    public static final BlockState QUARTZ_SLAB_BOTTOM = Blocks.SMOOTH_QUARTZ_SLAB.defaultBlockState()
            .setValue(SlabBlock.TYPE, SlabType.BOTTOM);
    public static final BlockState ANDESITE_SLAB_BOTTOM = Blocks.POLISHED_ANDESITE_SLAB.defaultBlockState()
            .setValue(SlabBlock.TYPE, SlabType.BOTTOM);

    public static BlockState quartzStairs(Direction facing) {
        return Blocks.SMOOTH_QUARTZ_STAIRS.defaultBlockState().setValue(StairBlock.FACING, facing);
    }

    public static BlockState andesiteStairs(Direction facing) {
        return Blocks.POLISHED_ANDESITE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, facing);
    }

    public static BlockState whiteCouch(Direction facing) {
        return TMMBlocks.WHITE_LOUNGE_COUCH.defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, facing);
    }
}
