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
 * 未来科幻空间站柔和护眼材质色板（60-30-10 明度秩序：温润哑光白、深空钛板岩、香槟暗金与分区主题色）。
 */
public final class StationPalette {

    private StationPalette() {
    }

    public static final BlockState AIR = Blocks.AIR.defaultBlockState();
    public static final BlockState LIGHT_15 = Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, 15);

    // ── 主体哑光航空壳体与深空钛板岩结构 ──
    public static final BlockState HULL_WHITE = TMMBlocks.WHITE_HULL.defaultBlockState();
    public static final BlockState PURE_WHITE = Blocks.SMOOTH_QUARTZ.defaultBlockState();
    public static final BlockState QUARTZ_PILLAR = Blocks.QUARTZ_PILLAR.defaultBlockState();
    public static final BlockState TECH_PANEL = StationBlocks.TECH_PANEL.defaultBlockState();
    public static final BlockState TECH_TRIM = StationBlocks.TECH_TRIM.defaultBlockState();
    public static final BlockState LIGHT_GRAY = TMMBlocks.STAINLESS_STEEL.defaultBlockState();
    public static final BlockState DIORITE = Blocks.POLISHED_TUFF.defaultBlockState();
    public static final BlockState SMOOTH_STONE = Blocks.SMOOTH_STONE.defaultBlockState();
    public static final BlockState ANDESITE = Blocks.POLISHED_ANDESITE.defaultBlockState();
    public static final BlockState DARK_GRAY = TMMBlocks.DARK_STEEL.defaultBlockState();
    public static final BlockState BLACK_MATTE = TMMBlocks.BLACK_HULL.defaultBlockState();
    public static final BlockState IRON = Blocks.IRON_BLOCK.defaultBlockState();
    public static final BlockState DEEPSLATE = Blocks.POLISHED_DEEPSLATE.defaultBlockState();
    public static final BlockState CALCITE = Blocks.CALCITE.defaultBlockState();

    // ── 高级稳重压边与分区主题色（60-30-10 中性色与微暖强调） ──
    public static final BlockState SLATE_BLUE = Blocks.CYAN_TERRACOTTA.defaultBlockState();
    public static final BlockState ANTHRACITE = TMMBlocks.SMOOTH_ANTHRACITE_STEEL.defaultBlockState();
    public static final BlockState ANTHRACITE_TILES = TMMBlocks.ANTHRACITE_STEEL_TILES.defaultBlockState();
    public static final BlockState DARK_PILLAR = TMMBlocks.DARK_STEEL_PILLAR.defaultBlockState();
    public static final BlockState WARM_KHAKI = TMMBlocks.SMOOTH_KHAKI_STEEL.defaultBlockState();
    public static final BlockState MAROON_STEEL = TMMBlocks.SMOOTH_MAROON_STEEL.defaultBlockState();
    public static final BlockState EBONY_PLANKS = TMMBlocks.EBONY_PLANKS.defaultBlockState();
    public static final BlockState EBONY_HERRINGBONE = TMMBlocks.EBONY_HERRINGBONE.defaultBlockState();
    public static final BlockState EBONY_BOOKSHELF = TMMBlocks.EBONY_BOOKSHELF.defaultBlockState();
    public static final BlockState WARM_BRASS = TMMBlocks.TARNISHED_GOLD.defaultBlockState();
    public static final BlockState GOLD_PILLAR = TMMBlocks.PRISTINE_GOLD_PILLAR.defaultBlockState();

    // ── 高科技柔光与加压玻璃 ──
    public static final BlockState LIGHT_STRIP = StationBlocks.TECH_LIGHT_STRIP.defaultBlockState();
    public static final BlockState DOME_GLASS = StationBlocks.STAR_DOME_GLASS.defaultBlockState();
    public static final BlockState SEA_LANTERN = Blocks.SEA_LANTERN.defaultBlockState();
    public static final BlockState PEARLESCENT = Blocks.PEARLESCENT_FROGLIGHT.defaultBlockState();
    public static final BlockState OCHRE_LIGHT = Blocks.OCHRE_FROGLIGHT.defaultBlockState();
    public static final BlockState VERDANT_LIGHT = Blocks.VERDANT_FROGLIGHT.defaultBlockState();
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
    public static final BlockState GRAY_CARPET = Blocks.GRAY_CARPET.defaultBlockState();
    public static final BlockState CYAN_CARPET = Blocks.CYAN_CARPET.defaultBlockState();
    public static final BlockState BLUE_CARPET = Blocks.BLUE_CARPET.defaultBlockState();
    public static final BlockState RED_CARPET = Blocks.RED_CARPET.defaultBlockState();
    public static final BlockState BROWN_CARPET = Blocks.BROWN_CARPET.defaultBlockState();
    public static final BlockState GOLD_TRIM = TMMBlocks.PRISTINE_GOLD.defaultBlockState();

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
    public static final BlockState WHITE_HULL_SLAB_BOTTOM = TMMBlocks.WHITE_HULL_SLAB.defaultBlockState()
            .setValue(SlabBlock.TYPE, SlabType.BOTTOM);
    public static final BlockState ANTHRACITE_SLAB_BOTTOM = TMMBlocks.SMOOTH_ANTHRACITE_STEEL_SLAB.defaultBlockState()
            .setValue(SlabBlock.TYPE, SlabType.BOTTOM);
    public static final BlockState GOLD_SLAB_BOTTOM = TMMBlocks.PRISTINE_GOLD_SLAB.defaultBlockState()
            .setValue(SlabBlock.TYPE, SlabType.BOTTOM);

    public static BlockState quartzStairs(Direction facing) {
        return Blocks.SMOOTH_QUARTZ_STAIRS.defaultBlockState().setValue(StairBlock.FACING, facing);
    }

    public static BlockState andesiteStairs(Direction facing) {
        return Blocks.POLISHED_ANDESITE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, facing);
    }

    public static BlockState whiteHullStairs(Direction facing) {
        return TMMBlocks.WHITE_HULL_STAIRS.defaultBlockState().setValue(StairBlock.FACING, facing);
    }

    public static BlockState anthraciteStairs(Direction facing) {
        return TMMBlocks.SMOOTH_ANTHRACITE_STEEL_STAIRS.defaultBlockState().setValue(StairBlock.FACING, facing);
    }

    public static BlockState ebonyStairs(Direction facing) {
        return TMMBlocks.SMOOTH_EBONY_STAIRS.defaultBlockState().setValue(StairBlock.FACING, facing);
    }

    public static BlockState goldStairs(Direction facing) {
        return TMMBlocks.PRISTINE_GOLD_STAIRS.defaultBlockState().setValue(StairBlock.FACING, facing);
    }

    public static BlockState whiteCouch(Direction facing) {
        return TMMBlocks.WHITE_LOUNGE_COUCH.defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, facing);
    }

    public static BlockState blueCouch(Direction facing) {
        return TMMBlocks.BLUE_LOUNGE_COUCH.defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, facing);
    }

    public static BlockState greenCouch(Direction facing) {
        return TMMBlocks.GREEN_LOUNGE_COUCH.defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, facing);
    }

    public static BlockState redLeatherCouch(Direction facing) {
        return TMMBlocks.RED_LEATHER_COUCH.defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, facing);
    }

    public static BlockState brownLeatherCouch(Direction facing) {
        return TMMBlocks.BROWN_LEATHER_COUCH.defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, facing);
    }

    public static BlockState beigeLeatherCouch(Direction facing) {
        return TMMBlocks.BEIGE_LEATHER_COUCH.defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, facing);
    }
}
