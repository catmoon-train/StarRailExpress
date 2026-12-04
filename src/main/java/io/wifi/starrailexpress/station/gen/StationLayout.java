package io.wifi.starrailexpress.station.gen;

import io.wifi.starrailexpress.station.StationBlocks;
import io.wifi.starrailexpress.station.block.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 「终末星空列车 / THE ENDLESS STAR TRAIN」灰白科幻空间站几何蓝图生成器。
 *
 * <p>坐标系以中心基准 {@code (0, 0, 0)} 对应世界 {@code origin}（甲板表面在 {@code ry = 0}，
 * 玩家站立于 {@code ry = 1}）：
 * <ul>
 *     <li>南端 {@code rz ∈ [52, 68]}：列车停靠站 + 92 格长双头流线型终末星空列车</li>
 *     <li>南中 {@code rz ∈ [26, 49]}：主入口双尖塔迎宾大道</li>
 *     <li>正中 {@code (0, -2)}：三层圆形中央大厅 + 巨型悬浮全息星象浑天仪</li>
 *     <li>北中 {@code (0, -50)}：观影厅（22 格巨幕星空投影 + 阶梯座椅）</li>
 *     <li>西/东 4 对镜像翼区：档案库 ↔ 棋牌室、教程区 ↔ 任务区、休息区 ↔ 星穹传送舱、兑换商店 ↔ 餐饮区</li>
 *     <li>外围：双层高架星轨、北侧巨型空间站外环、西侧纹理月球与星空微粒</li>
 * </ul>
 */
public final class StationLayout {

    public static final int MIN_X = -104;
    public static final int MAX_X = 104;
    public static final int MIN_Y = -6;
    public static final int MAX_Y = 40;
    public static final int MIN_Z = -80;
    public static final int MAX_Z = 74;

    public record BlockPlacement(int rx, int ry, int rz, BlockState state) {
    }

    @FunctionalInterface
    public interface EntityConfigurer {
        void configure(BlockPos origin, BlockPos worldPos, BlockEntity entity);
    }

    public record EntitySetup(int rx, int ry, int rz, EntityConfigurer configurer) {
    }

    public record Blueprint(List<BlockPlacement> blocks, List<EntitySetup> entities) {
    }

    private final Map<Long, BlockPlacement> blockMap = new LinkedHashMap<>(160000);
    private final List<EntitySetup> entitySetups = new ArrayList<>();

    private StationLayout() {
    }

    public static Blueprint build() {
        StationLayout layout = new StationLayout();
        layout.generateAll();
        return new Blueprint(new ArrayList<>(layout.blockMap.values()), layout.entitySetups);
    }

    private static long pack(int x, int y, int z) {
        return (((long) (x + 512)) & 0xFFFFFL)
                | ((((long) (y + 512)) & 0xFFFL) << 20)
                | ((((long) (z + 512)) & 0xFFFFFL) << 32);
    }

    private void set(int rx, int ry, int rz, BlockState state) {
        if (rx < MIN_X || rx > MAX_X || ry < MIN_Y || ry > MAX_Y || rz < MIN_Z || rz > MAX_Z) {
            return;
        }
        blockMap.put(pack(rx, ry, rz), new BlockPlacement(rx, ry, rz, state));
    }

    private void fillBox(int x0, int y0, int z0, int x1, int y1, int z1, BlockState state) {
        int minX = Math.min(x0, x1), maxX = Math.max(x0, x1);
        int minY = Math.min(y0, y1), maxY = Math.max(y0, y1);
        int minZ = Math.min(z0, z1), maxZ = Math.max(z0, z1);
        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    set(x, y, z, state);
                }
            }
        }
    }

    private void fillDisc(int cx, int cy, int cz, int radius, BlockState state) {
        int r2 = radius * radius;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                if (dx * dx + dz * dz <= r2) {
                    set(cx + dx, cy, cz + dz, state);
                }
            }
        }
    }

    private void fillRing(int cx, int cy, int cz, int innerR, int outerR, BlockState state) {
        int in2 = innerR * innerR;
        int out2 = outerR * outerR;
        for (int dx = -outerR; dx <= outerR; dx++) {
            for (int dz = -outerR; dz <= outerR; dz++) {
                int d2 = dx * dx + dz * dz;
                if (d2 >= in2 && d2 <= out2) {
                    set(cx + dx, cy, cz + dz, state);
                }
            }
        }
    }

    private void fillOctagonDeck(int cx, int cz, int halfW, int halfD, int chamfer) {
        for (int dx = -halfW; dx <= halfW; dx++) {
            for (int dz = -halfD; dz <= halfD; dz++) {
                int ax = Math.abs(dx);
                int az = Math.abs(dz);
                if (ax + az > halfW + halfD - chamfer) {
                    continue;
                }
                boolean isOuterRim = (ax == halfW || az == halfD || ax + az == halfW + halfD - chamfer);
                boolean isLightLine = (ax == halfW - 2 || az == halfD - 2 || ax + az == halfW + halfD - chamfer - 3);

                // 下层灰白龙骨
                set(cx + dx, -3, cz + dz, StationPalette.DEEPSLATE);
                set(cx + dx, -2, cz + dz, StationPalette.ANDESITE);
                set(cx + dx, -1, cz + dz, StationPalette.LIGHT_GRAY);

                // 主甲板
                if (isOuterRim) {
                    set(cx + dx, 0, cz + dz, StationPalette.TECH_PANEL);
                } else if (isLightLine) {
                    set(cx + dx, 0, cz + dz, StationPalette.LIGHT_STRIP);
                } else if (((dx + dz) & 3) == 0) {
                    set(cx + dx, 0, cz + dz, StationPalette.DIORITE);
                } else {
                    set(cx + dx, 0, cz + dz, StationPalette.HULL_WHITE);
                }
            }
        }
    }

    /**
     * 建造切角八边形大厅外壳（灰白科技装甲壁 + 观景玻璃 + 天窗框架）。
     */
    private void buildOctagonHull(int cx, int cz, int halfW, int halfD, int chamfer, int wallH, boolean glassWindows) {
        fillOctagonDeck(cx, cz, halfW, halfD, chamfer);
        for (int dx = -halfW; dx <= halfW; dx++) {
            for (int dz = -halfD; dz <= halfD; dz++) {
                int ax = Math.abs(dx);
                int az = Math.abs(dz);
                if (ax + az > halfW + halfD - chamfer) {
                    continue;
                }
                boolean onWall = (ax == halfW || az == halfD || ax + az == halfW + halfD - chamfer);
                if (onWall) {
                    boolean isCornerPillar = (ax >= halfW - 1 && az >= halfD - chamfer)
                            || (az >= halfD - 1 && ax >= halfW - chamfer);
                    for (int y = 1; y <= wallH; y++) {
                        if (isCornerPillar) {
                            set(cx + dx, y, cz + dz, y == 4 ? StationPalette.LIGHT_STRIP : StationPalette.TECH_PANEL);
                        } else if (y == 1 || y == wallH) {
                            set(cx + dx, y, cz + dz, StationPalette.HULL_WHITE);
                        } else if (y == 2) {
                            set(cx + dx, y, cz + dz, StationPalette.ANDESITE);
                        } else if (glassWindows && y >= 3 && y <= wallH - 2 && (Math.abs(dx + dz) % 3 != 0)) {
                            set(cx + dx, y, cz + dz, StationPalette.CYAN_GLASS);
                        } else {
                            set(cx + dx, y, cz + dz, y == wallH - 1 ? StationPalette.LIGHT_STRIP : StationPalette.PURE_WHITE);
                        }
                    }
                    // 屋顶檐口台阶轮廓
                    set(cx + dx, wallH + 1, cz + dz, StationPalette.LIGHT_GRAY);
                } else {
                    // 清理内部空间并铺设外围灰白顶棚 + 中央玻璃天窗
                    for (int y = 1; y < wallH; y++) {
                        set(cx + dx, y, cz + dz, StationPalette.AIR);
                    }
                    boolean innerSkylight = (ax <= halfW - 5 && az <= halfD - 5 && ax + az <= halfW + halfD - chamfer - 6);
                    if (innerSkylight) {
                        boolean rib = (dx % 4 == 0) || (dz % 4 == 0);
                        set(cx + dx, wallH, cz + dz, rib ? StationPalette.TECH_PANEL : StationPalette.CYAN_GLASS);
                    } else {
                        boolean roofStrip = (ax == halfW - 3 || az == halfD - 3);
                        set(cx + dx, wallH, cz + dz, roofStrip ? StationPalette.LIGHT_STRIP : StationPalette.HULL_WHITE);
                    }
                }
            }
        }
    }

    private void carveDoorway(int cx, int cz, int halfSpan, boolean alongZ, int height) {
        for (int s = -halfSpan; s <= halfSpan; s++) {
            for (int t = -2; t <= 2; t++) {
                int x = alongZ ? cx + s : cx + t;
                int z = alongZ ? cz + t : cz + s;
                set(x, 0, z, Math.abs(s) == halfSpan ? StationPalette.LIGHT_STRIP : StationPalette.HULL_WHITE);
                for (int y = 1; y <= height; y++) {
                    if (Math.abs(s) == halfSpan && Math.abs(t) <= 1) {
                        set(x, y, z, y == height ? StationPalette.LIGHT_STRIP : StationPalette.TECH_PANEL);
                    } else if (y == height && Math.abs(t) <= 1) {
                        set(x, y, z, StationPalette.LIGHT_STRIP);
                    } else {
                        set(x, y, z, StationPalette.AIR);
                    }
                }
            }
        }
    }

    /**
     * 建造连贯的灰白科幻通道桥（主通道宽 9 格，次通道宽 5 格）。
     */
    private void buildBridge(int x0, int z0, int x1, int z1, int halfWidth, boolean mainCorridor) {
        int steps = Math.max(Math.abs(x1 - x0), Math.abs(z1 - z0));
        if (steps == 0) {
            return;
        }
        boolean mostlyZ = Math.abs(z1 - z0) >= Math.abs(x1 - x0);
        for (int i = 0; i <= steps; i++) {
            double t = (double) i / steps;
            int cx = (int) Math.round(x0 + (x1 - x0) * t);
            int cz = (int) Math.round(z0 + (z1 - z0) * t);

            for (int w = -halfWidth; w <= halfWidth; w++) {
                for (int w2 = -1; w2 <= 1; w2++) {
                    int x = mostlyZ ? cx + w : cx + w2;
                    int z = mostlyZ ? cz + w2 : cz + w;
                    int absW = Math.abs(w);

                    set(x, -2, z, StationPalette.DEEPSLATE);
                    set(x, -1, z, StationPalette.ANDESITE);

                    if (absW == halfWidth) {
                        set(x, 0, z, StationPalette.TECH_PANEL);
                        set(x, 1, z, mainCorridor ? StationPalette.CYAN_PANE : StationPalette.WHITE_PANE);
                        if (mainCorridor && i % 8 == 0 && w2 == 0) {
                            set(x, 1, z, StationPalette.TECH_PANEL);
                            set(x, 2, z, StationPalette.LIGHT_STRIP);
                            set(x, 3, z, StationPalette.END_ROD);
                        }
                    } else if (absW == halfWidth - 1) {
                        set(x, 0, z, mainCorridor ? StationPalette.LIGHT_STRIP : StationPalette.CYAN_GLASS);
                        set(x, 1, z, StationPalette.AIR);
                        set(x, 2, z, StationPalette.AIR);
                        set(x, 3, z, StationPalette.AIR);
                    } else {
                        set(x, 0, z, (absW == 0 && mainCorridor) ? StationPalette.DIORITE : StationPalette.HULL_WHITE);
                        set(x, 1, z, StationPalette.AIR);
                        set(x, 2, z, StationPalette.AIR);
                        set(x, 3, z, StationPalette.AIR);
                    }
                }
            }
        }
    }

    private void addHoloScreen(int rx, int ry, int rz, Direction facing,
                               String title, String subtitle, List<String> lines,
                               float width, float height, float offsetY,
                               int style, int channel, String action) {
        set(rx, ry, rz, StationBlocks.HOLO_SCREEN.defaultBlockState()
                .setValue(HoloScreenBlock.FACING, facing));
        entitySetups.add(new EntitySetup(rx, ry, rz, (origin, pos, entity) -> {
            if (entity instanceof HoloScreenBlockEntity be) {
                be.configure(title, subtitle, lines, width, height, offsetY, style, channel, action);
            }
        }));
    }

    private void addArmillary(int rx, int ry, int rz, float scale, float offsetY, int mode, String label) {
        set(rx, ry, rz, StationBlocks.HOLO_ARMILLARY.defaultBlockState());
        entitySetups.add(new EntitySetup(rx, ry, rz, (origin, pos, entity) -> {
            if (entity instanceof HoloArmillaryBlockEntity be) {
                be.configure(scale, offsetY, mode, label);
            }
        }));
    }

    private void addSingleWarpPad(int rx, int ry, int rz, StationZone destination, float radius, int colorMode) {
        set(rx, ry, rz, StationBlocks.WARP_PAD.defaultBlockState());
        entitySetups.add(new EntitySetup(rx, ry, rz, (origin, pos, entity) -> {
            if (entity instanceof WarpPadBlockEntity be) {
                be.configureSingle(destination.displayName, destination.resolveTarget(origin),
                        destination.yaw, radius, colorMode);
            }
        }));
    }

    private void addMultiWarpPad(int rx, int ry, int rz, int initialZoneIndex, float radius, int colorMode) {
        set(rx, ry, rz, StationBlocks.WARP_PAD.defaultBlockState());
        entitySetups.add(new EntitySetup(rx, ry, rz, (origin, pos, entity) -> {
            if (entity instanceof WarpPadBlockEntity be) {
                be.configureMultiZone(origin, initialZoneIndex, radius, colorMode);
            }
        }));
    }

    private void addTerminal(int rx, int ry, int rz, Direction facing,
                             String label, String sublabel, String action, int accentColor) {
        set(rx, ry, rz, StationBlocks.TECH_TERMINAL.defaultBlockState()
                .setValue(TechTerminalBlock.FACING, facing));
        entitySetups.add(new EntitySetup(rx, ry, rz, (origin, pos, entity) -> {
            if (entity instanceof TechTerminalBlockEntity be) {
                be.configure(label, sublabel, action, accentColor);
            }
        }));
    }

    private void placePlanter(int rx, int ry, int rz, boolean flowering) {
        set(rx, ry, rz, StationPalette.TECH_PANEL);
        set(rx, ry + 1, rz, StationPalette.MOSS);
        set(rx, ry + 2, rz, flowering ? StationPalette.FLOWERING_AZALEA : StationPalette.AZALEA);
    }

    // ==================== 主构建流程 ====================

    private void generateAll() {
        // 1. 先搭建通道骨架，确保被大厅覆盖处的接口自然衔接
        buildCorridorNetwork();

        // 2. 中轴 4 大核心区
        buildCentralHall();
        buildMainEntrance();
        buildTrainPlatformAndTrain();
        buildCinema();

        // 3. 左右 4 对外观镜像、内饰各异的功能翼区
        buildArchives();
        buildChessRoom();
        buildTutorialZone();
        buildQuestsZone();
        buildLounge();
        buildShop();
        buildDining();
        buildWarpPod();

        // 4. 外围太空高架环轨、北侧空间站外环与天体星空
        buildOrbitalViaductAndSpace();
    }

    private void buildCorridorNetwork() {
        // 4 条主通道：中央大厅连接观影厅、主入口、教程区、任务区
        buildBridge(0, -24, 0, -40, 4, true);
        buildBridge(0, 22, 0, 54, 4, true);
        buildBridge(-25, -2, -56, -2, 4, true);
        buildBridge(25, -2, 56, -2, 4, true);

        // 4 条斜向连廊：中央大厅斜连档案库/棋牌室/商店/餐饮区
        buildBridge(-18, -18, -38, -28, 3, false);
        buildBridge(18, -18, 38, -28, 3, false);
        buildBridge(-16, 16, -24, 24, 3, false);
        buildBridge(16, 16, 24, 24, 3, false);

        // 西翼外环次通道：档案库 <-> 教程区 <-> 休息区 <-> 兑换商店 <-> 主入口
        buildBridge(-56, -24, -68, -12, 2, false);
        buildBridge(-68, 8, -68, 22, 2, false);
        buildBridge(-54, 32, -40, 32, 2, false);
        buildBridge(-20, 34, -8, 38, 2, false);

        // 东翼外环次通道：棋牌室 <-> 任务区 <-> 星穹传送舱 <-> 餐饮区 <-> 主入口
        buildBridge(56, -24, 68, -12, 2, false);
        buildBridge(68, 8, 68, 22, 2, false);
        buildBridge(54, 32, 40, 32, 2, false);
        buildBridge(20, 34, 8, 38, 2, false);

        // 北侧外环走廊：档案库 <-> 观影厅 <-> 棋牌室
        buildBridge(-38, -42, -16, -48, 2, false);
        buildBridge(38, -42, 16, -48, 2, false);
    }

    private void buildCentralHall() {
        int cx = 0;
        int cz = -2;

        // 下层支撑龙骨与三层同心灰白平台
        for (int y = -3; y <= -1; y++) {
            fillDisc(cx, y, cz, 26, y == -3 ? StationPalette.DEEPSLATE : StationPalette.ANDESITE);
        }
        fillDisc(cx, 0, cz, 26, StationPalette.HULL_WHITE);
        fillRing(cx, 0, cz, 25, 26, StationPalette.TECH_PANEL);
        fillRing(cx, 0, cz, 23, 24, StationPalette.LIGHT_STRIP);
        fillRing(cx, 0, cz, 16, 17, StationPalette.LIGHT_GRAY);

        // 第 2 层广场抬升台 (R=15)
        fillDisc(cx, 1, cz, 15, StationPalette.PURE_WHITE);
        fillRing(cx, 1, cz, 14, 15, StationPalette.LIGHT_STRIP);
        fillRing(cx, 1, cz, 10, 12, StationPalette.DIORITE);

        // 放射状八向科技光带
        for (int r = 5; r <= 22; r++) {
            set(cx + r, r <= 14 ? 1 : 0, cz, StationPalette.LIGHT_STRIP);
            set(cx - r, r <= 14 ? 1 : 0, cz, StationPalette.LIGHT_STRIP);
            set(cx, r <= 14 ? 1 : 0, cz + r, StationPalette.LIGHT_STRIP);
            set(cx, r <= 14 ? 1 : 0, cz - r, StationPalette.LIGHT_STRIP);
            if (r <= 18) {
                int d = (int) Math.round(r * 0.707);
                set(cx + d, r <= 14 ? 1 : 0, cz + d, StationPalette.CYAN_GLASS);
                set(cx - d, r <= 14 ? 1 : 0, cz + d, StationPalette.CYAN_GLASS);
                set(cx + d, r <= 14 ? 1 : 0, cz - d, StationPalette.CYAN_GLASS);
                set(cx - d, r <= 14 ? 1 : 0, cz - d, StationPalette.CYAN_GLASS);
            }
        }

        // 第 3 层神圣核心台座 (R=7)
        fillDisc(cx, 2, cz, 7, StationPalette.TECH_PANEL);
        fillRing(cx, 2, cz, 6, 7, StationPalette.LIGHT_STRIP);
        fillDisc(cx, 3, cz, 3, StationPalette.HULL_WHITE);
        fillRing(cx, 3, cz, 2, 3, StationPalette.GOLD_TRIM);

        // 阶梯衔接，保证无需跳跃即可步行至中心台
        for (int a = 0; a < 360; a += 5) {
            double rad = Math.toRadians(a);
            int sx = cx + (int) Math.round(Math.cos(rad) * 16);
            int sz = cz + (int) Math.round(Math.sin(rad) * 16);
            if (Math.abs(sx - cx) <= 3 || Math.abs(sz - cz) <= 3) {
                set(sx, 1, sz, StationPalette.QUARTZ_SLAB_BOTTOM);
            }
            int ix = cx + (int) Math.round(Math.cos(rad) * 8);
            int iz = cz + (int) Math.round(Math.sin(rad) * 8);
            if (Math.abs(ix - cx) <= 2 || Math.abs(iz - cz) <= 2) {
                set(ix, 2, iz, StationPalette.QUARTZ_SLAB_BOTTOM);
            }
        }

        // 中心巨型悬浮「全息星象浑天仪」
        addArmillary(cx, 4, cz, 3.8f, 8.2f, HoloArmillaryBlockEntity.MODE_CENTRAL_ARMILLARY,
                "终末星象核心 · ASTRAL CORE");

        // 外环 4 段弧形装饰绿化花坛 + 发光路灯
        for (int deg = 22; deg <= 68; deg += 6) {
            double rad = Math.toRadians(deg);
            int ox = (int) Math.round(Math.cos(rad) * 21);
            int oz = (int) Math.round(Math.sin(rad) * 21);
            placePlanter(cx + ox, 0, cz + oz, deg % 12 == 0);
            placePlanter(cx - ox, 0, cz + oz, deg % 12 == 0);
            placePlanter(cx + ox, 0, cz - oz, deg % 12 == 0);
            placePlanter(cx - ox, 0, cz - oz, deg % 12 == 0);
        }

        // 4 个斜向量子传送阵（覆盖四大象限）
        addSingleWarpPad(cx - 10, 2, cz - 10, StationZone.ARCHIVES, 2.0f, WarpPadBlockEntity.COLOR_CYAN);
        addSingleWarpPad(cx + 10, 2, cz - 10, StationZone.CHESS_ROOM, 2.0f, WarpPadBlockEntity.COLOR_CYAN);
        addSingleWarpPad(cx - 10, 2, cz + 10, StationZone.SHOP, 2.0f, WarpPadBlockEntity.COLOR_SILVER);
        addSingleWarpPad(cx + 10, 2, cz + 10, StationZone.WARP_POD, 2.0f, WarpPadBlockEntity.COLOR_VIOLET);

        // 4 块面对主通道的悬浮电子引导屏
        addHoloScreen(cx, 2, cz + 12, Direction.SOUTH,
                "✦ 中央枢纽大厅 · CENTRAL HUB ✦",
                "THE ENDLESS STAR TRAIN",
                List.of("北: 观影厅  |  南: 主入口/列车站", "西: 教程/档案  |  东: 任务/传送舱", "右键开启空间站快捷导览"),
                4.8f, 2.6f, 2.4f, HoloScreenBlockEntity.STYLE_CYAN_HUD, 0, "directory");

        addHoloScreen(cx, 2, cz - 16, Direction.NORTH,
                "北向通道 · 星穹观影厅",
                "ASTRAL CINEMA & OBSERVATORY",
                List.of("沉浸式宇宙巨幕投影已就绪", "点击巨幕可切换 4 种星穹频道"),
                4.2f, 2.2f, 2.2f, HoloScreenBlockEntity.STYLE_SILVER_SIGN, 0, "directory");

        // 2 座大厅互动终端
        addTerminal(cx - 5, 2, cz + 5, Direction.SOUTH, "星穹导览台", "空间站分区快捷目录", "directory", 0x66E5FF);
        addTerminal(cx + 5, 2, cz + 5, Direction.SOUTH, "生涯战绩台", "查看个人档案与数据", "stats", 0x99F0FF);
    }

    private void buildMainEntrance() {
        int cz = 38;
        // 主入口宽广场底盘
        fillBox(-14, -3, 27, 14, -1, 49, StationPalette.ANDESITE);
        fillBox(-14, 0, 27, 14, 0, 49, StationPalette.HULL_WHITE);
        fillBox(-5, 0, 27, 5, 0, 49, StationPalette.PURE_WHITE);
        fillBox(-4, 0, 27, -4, 0, 49, StationPalette.LIGHT_STRIP);
        fillBox(4, 0, 27, 4, 0, 49, StationPalette.LIGHT_STRIP);

        // 东西双侧 Art Deco 灰白发光尖塔门楼
        for (int side : new int[]{-8, 8}) {
            fillBox(side - 2, 1, cz - 2, side + 2, 7, cz + 2, StationPalette.TECH_PANEL);
            fillBox(side - 1, 1, cz - 1, side + 1, 12, cz + 1, StationPalette.HULL_WHITE);
            fillBox(side, 2, cz, side, 16, cz, StationPalette.LIGHT_STRIP);
            set(side, 17, cz, StationPalette.GOLD_TRIM);
            set(side, 18, cz, StationPalette.END_ROD);
            set(side, 19, cz, StationPalette.SEA_LANTERN);
        }
        // 门楼横梁与上方主标题巨幅电子屏
        fillBox(-8, 8, cz - 1, 8, 9, cz + 1, StationPalette.HULL_WHITE);
        fillBox(-7, 7, cz, 7, 7, cz, StationPalette.LIGHT_STRIP);

        addHoloScreen(0, 10, cz, Direction.SOUTH,
                "终末星空列车 · THE ENDLESS STAR TRAIN",
                "— 与星同行，驶向终末的旅途 —",
                List.of("欢迎登临未来星穹空间站", "在这里，开启属于你的旅程"),
                8.8f, 3.2f, 2.2f, HoloScreenBlockEntity.STYLE_CYAN_HUD, 0, "directory");

        // 迎宾双终端 + 两侧小花坛
        addTerminal(-6, 1, cz + 4, Direction.SOUTH, "入站导览员", "点击查看全站 12 分区", "directory", 0x66E5FF);
        addTerminal(6, 1, cz + 4, Direction.SOUTH, "新手引导台", "空间站机制与功能介绍", "tutorial_info", 0xA3F4FF);
        placePlanter(-11, 0, cz + 6, true);
        placePlanter(11, 0, cz + 6, true);
        placePlanter(-11, 0, cz - 6, false);
        placePlanter(11, 0, cz - 6, false);
    }

    private void buildTrainPlatformAndTrain() {
        // 横向月台与高架轨道底盘 (Z = 52..68, X = -84..84)
        for (int x = -84; x <= 84; x++) {
            for (int z = 52; z <= 67; z++) {
                set(x, -3, z, StationPalette.DEEPSLATE);
                set(x, -2, z, StationPalette.ANDESITE);
                set(x, -1, z, StationPalette.LIGHT_GRAY);
                if (z >= 58) {
                    set(x, 0, z, z == 62 ? StationPalette.DEEPSLATE : StationPalette.ANDESITE);
                } else {
                    BlockState top = (z == 57) ? StationPalette.LIGHT_STRIP
                            : (z == 52 ? StationPalette.TECH_PANEL : StationPalette.HULL_WHITE);
                    set(x, 0, z, top);
                }
            }
            // 铁轨位于 Z = 62, Y = 1
            set(x, 1, 62, StationPalette.RAIL);
        }

        // 月台登车安全玻璃门与装饰花坛
        for (int x = -46; x <= 46; x++) {
            if (Math.abs(x) <= 5 || Math.abs(x) == 20 || Math.abs(x) == 36) {
                continue; // 登车闸口
            }
            set(x, 1, 58, StationPalette.CYAN_PANE);
            if (Math.abs(x) % 10 == 0) {
                set(x, 1, 58, StationPalette.TECH_PANEL);
                set(x, 2, 58, StationPalette.LIGHT_STRIP);
                set(x, 3, 58, StationPalette.END_ROD);
            }
        }
        for (int gx : new int[]{-58, -54, 54, 58}) {
            placePlanter(gx, 0, 54, true);
        }

        // ═══ 「终末星空列车」本体：总长 92 格 (-46..+46), Z = 60..64 ═══
        buildStarTrain(-46, 46, 62);

        // 月台悬浮电子时刻屏、列车长终端与登站传送阵
        addHoloScreen(0, 1, 55, Direction.NORTH,
                "终末星空列车 · 1号星轨月台",
                "THE ENDLESS STAR TRAIN — PLATFORM 01",
                List.of("当前停靠: 终末星穹特快 001 次", "右键屏幕查看列车跃迁状态"),
                5.2f, 2.5f, 2.3f, HoloScreenBlockEntity.STYLE_SILVER_SIGN, 0, "train_info");

        addTerminal(-8, 1, 55, Direction.SOUTH, "星轨调度终端", "查询列车运行与发车状态", "train_info", 0x66E5FF);
        addSingleWarpPad(8, 1, 55, StationZone.CENTRAL_HALL, 1.8f, WarpPadBlockEntity.COLOR_CYAN);
    }

    private void buildStarTrain(int startX, int endX, int centerZ) {
        for (int x = startX; x <= endX; x++) {
            int ax = Math.abs(x);
            boolean isNose = ax >= 36;
            boolean isCoupler = (ax == 15 || ax == 16 || ax == 35);

            // 车底转向架与底盘 (Y = 1)
            set(x, 1, centerZ, StationPalette.DEEPSLATE);
            set(x, 1, centerZ - 1, StationPalette.ANDESITE);
            set(x, 1, centerZ + 1, StationPalette.ANDESITE);
            if (ax % 6 == 0) {
                set(x, 1, centerZ - 2, StationPalette.DARK_GRAY);
                set(x, 1, centerZ + 2, StationPalette.DARK_GRAY);
            }

            if (isCoupler) {
                // 车厢连接风挡
                for (int y = 2; y <= 5; y++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        set(x, y, centerZ + dz, StationPalette.DARK_GRAY);
                    }
                }
                continue;
            }

            if (isNose) {
                // 流线型双端车头 (36..46)
                int dist = ax - 36; // 0..10
                int maxH = Math.max(2, 6 - dist / 2);
                int halfW = dist >= 8 ? 1 : 2;
                for (int dz = -halfW; dz <= halfW; dz++) {
                    for (int y = 2; y <= maxH; y++) {
                        boolean outer = (Math.abs(dz) == halfW || y == maxH);
                        if (dist >= 9 && y == 2 && dz == 0) {
                            set(x, y, centerZ + dz, StationPalette.SEA_LANTERN);
                        } else if (y == 3 && Math.abs(dz) == halfW && dist < 7) {
                            set(x, y, centerZ + dz, StationPalette.LIGHT_STRIP);
                        } else if (y == 4 && dist >= 4 && dist <= 7) {
                            set(x, y, centerZ + dz, StationPalette.CYAN_GLASS);
                        } else {
                            set(x, y, centerZ + dz, outer ? StationPalette.HULL_WHITE : StationPalette.TECH_PANEL);
                        }
                    }
                }
            } else {
                // 客运车厢 (灰白装甲外壳 + 发光能量条 + 透亮暖光车窗)
                for (int dz = -2; dz <= 2; dz++) {
                    boolean side = Math.abs(dz) == 2;
                    // 地板
                    set(x, 2, centerZ + dz, side ? StationPalette.TECH_PANEL : StationPalette.DIORITE);
                    if (side) {
                        boolean isWindow = (ax % 4 != 0);
                        set(x, 3, centerZ + dz, StationPalette.HULL_WHITE);
                        set(x, 4, centerZ + dz, isWindow ? StationPalette.CYAN_GLASS : StationPalette.LIGHT_STRIP);
                        set(x, 5, centerZ + dz, StationPalette.PURE_WHITE);
                        set(x, 6, centerZ + dz, StationPalette.QUARTZ_SLAB_BOTTOM);
                    } else {
                        // 车厢内部镂空 + 发光车顶
                        set(x, 3, centerZ + dz, (dz == 0) ? StationPalette.AIR
                                : (ax % 4 == 1 ? StationPalette.OCHRE_LIGHT : StationPalette.AIR));
                        set(x, 4, centerZ + dz, StationPalette.AIR);
                        set(x, 5, centerZ + dz, StationPalette.AIR);
                        set(x, 6, centerZ + dz, (dz == 0 && ax % 3 == 0) ? StationPalette.PEARLESCENT : StationPalette.HULL_WHITE);
                    }
                }
            }
        }
    }

    private void buildCinema() {
        int cx = 0;
        int cz = -52;
        buildOctagonHull(cx, cz, 20, 14, 7, 13, false);
        carveDoorway(cx, cz + 14, 4, true, 7);

        // 北墙外突出巨幕框与蓝白立柱
        fillBox(-14, 1, cz - 13, 14, 12, cz - 13, StationPalette.TECH_PANEL);
        for (int px : new int[]{-15, -10, 10, 15}) {
            fillBox(px, 1, cz - 12, px, 13, cz - 12, StationPalette.HULL_WHITE);
            fillBox(px, 2, cz - 11, px, 11, cz - 11, StationPalette.LIGHT_STRIP);
        }

        // 巨型星空全息投影大屏 (22 × 9 格，支持右键切换 4 个星穹 Shader 频道！)
        addHoloScreen(cx, 1, cz - 10, Direction.SOUTH,
                "星穹观影厅 · ASTRAL CINEMA",
                "频道 01 · 星穹奇点引力波",
                List.of(),
                22.0f, 9.2f, 5.8f, HoloScreenBlockEntity.STYLE_COSMIC_CINEMA, 0, "cinema_cycle");

        // 4 排阶梯式灰白影院座椅（中间留发光中央过道）
        for (int row = 0; row < 4; row++) {
            int rz = cz - 4 + row * 3;
            int ry = 1 + row;
            for (int x = -11; x <= 11; x++) {
                if (Math.abs(x) <= 1) {
                    set(x, ry - 1, rz, StationPalette.LIGHT_STRIP);
                    continue;
                }
                set(x, ry, rz, StationPalette.ANDESITE);
                set(x, ry + 1, rz, StationPalette.quartzStairs(Direction.NORTH));
            }
        }

        // 前厅传送阵与影院控制终端
        addSingleWarpPad(cx - 5, 1, cz + 10, StationZone.CENTRAL_HALL, 1.8f, WarpPadBlockEntity.COLOR_CYAN);
        addTerminal(cx + 5, 1, cz + 10, Direction.SOUTH, "巨幕频道控制台", "右键切换 4 种宇宙奇观", "cinema_cycle", 0x8C78FF);
    }

    private void buildArchives() {
        int cx = -52;
        int cz = -34;
        buildOctagonHull(cx, cz, 16, 13, 5, 10, true);
        carveDoorway(cx + 12, cz + 6, 2, false, 5);
        carveDoorway(cx - 5, cz + 13, 2, true, 5);
        carveDoorway(cx + 15, cz - 5, 2, false, 5);

        // 浅暖木质阅览地板内区
        fillBox(cx - 10, 0, cz - 8, cx + 10, 0, cz + 8, StationPalette.BIRCH_FLOOR);
        fillDisc(cx, 0, cz, 4, StationPalette.TECH_PANEL);
        fillRing(cx, 0, cz, 3, 4, StationPalette.LIGHT_STRIP);

        // 环绕双层书架墙
        for (int dx = -12; dx <= 12; dx++) {
            if (Math.abs(dx) > 3) {
                for (int y = 1; y <= 6; y++) {
                    set(cx + dx, y, cz - 11, (y == 4) ? StationPalette.OCHRE_LIGHT
                            : (dx % 2 == 0 ? StationPalette.BOOKSHELF : StationPalette.CHISELED_BOOKSHELF));
                }
            }
        }
        for (int dz = -8; dz <= 6; dz++) {
            if (Math.abs(dz) > 2) {
                for (int y = 1; y <= 5; y++) {
                    set(cx - 13, y, cz + dz, StationPalette.BOOKSHELF);
                }
            }
        }

        // 阅览桌椅
        for (int sx : new int[]{-8, 8}) {
            for (int sz : new int[]{-4, 4}) {
                set(cx + sx, 1, cz + sz, StationPalette.BAR_TABLE);
                set(cx + sx, 2, cz + sz, StationPalette.LANTERN);
                set(cx + sx - 1, 1, cz + sz, StationPalette.BAR_STOOL);
                set(cx + sx + 1, 1, cz + sz, StationPalette.BAR_STOOL);
            }
        }

        // 中央全息星象档案球 + 职业图鉴悬浮屏
        addArmillary(cx, 1, cz, 1.45f, 3.0f, HoloArmillaryBlockEntity.MODE_ARCHIVE_GLOBE, "星象档案球");
        addHoloScreen(cx, 1, cz - 8, Direction.SOUTH,
                "星穹档案库 · ARCHIVES",
                "职业图鉴与阵营资料库",
                List.of("右键屏幕查阅全服职业轮换池", "左侧终端可检索个人生涯统计"),
                5.0f, 2.5f, 2.2f, HoloScreenBlockEntity.STYLE_CYAN_HUD, 0, "roster");
        addTerminal(cx - 4, 1, cz - 7, Direction.SOUTH, "生涯档案终端", "查看玩家统计面板", "stats", 0x66E5FF);
        addSingleWarpPad(cx + 6, 1, cz + 7, StationZone.CENTRAL_HALL, 1.7f, WarpPadBlockEntity.COLOR_CYAN);
    }

    private void buildChessRoom() {
        int cx = 52;
        int cz = -34;
        // 与档案库外观严格对称
        buildOctagonHull(cx, cz, 16, 13, 5, 10, true);
        carveDoorway(cx - 12, cz + 6, 2, false, 5);
        carveDoorway(cx + 5, cz + 13, 2, true, 5);
        carveDoorway(cx - 15, cz - 5, 2, false, 5);

        fillBox(cx - 10, 0, cz - 8, cx + 10, 0, cz + 8, StationPalette.BIRCH_FLOOR);
        fillDisc(cx, 0, cz, 4, StationPalette.TECH_PANEL);
        fillRing(cx, 0, cz, 3, 4, StationPalette.GOLD_TRIM);

        // 6 组对称圆形对弈桌
        for (int sx : new int[]{-8, 8}) {
            for (int sz : new int[]{-5, 0, 5}) {
                set(cx + sx, 1, cz + sz, StationPalette.BAR_TABLE);
                set(cx + sx, 2, cz + sz, StationPalette.LANTERN);
                set(cx + sx - 1, 1, cz + sz, StationPalette.BAR_STOOL);
                set(cx + sx + 1, 1, cz + sz, StationPalette.BAR_STOOL);
                set(cx + sx, 1, cz + sz - 1, StationPalette.BAR_STOOL);
                set(cx + sx, 1, cz + sz + 1, StationPalette.BAR_STOOL);
            }
        }

        // 中央星芒光环灯饰 + 悬浮屏
        addArmillary(cx, 1, cz, 1.45f, 3.2f, HoloArmillaryBlockEntity.MODE_CHANDELIER_HALO, "星芒穹顶灯饰");
        addHoloScreen(cx, 1, cz - 8, Direction.SOUTH,
                "星穹棋牌室 · LOUNGE & CHESS",
                "高空星景对弈与战术休整区",
                List.of("6 组对弈圆桌全天开放", "右键确认当前娱乐室状态"),
                5.0f, 2.5f, 2.2f, HoloScreenBlockEntity.STYLE_SILVER_SIGN, 0, "chess_hint");
        addTerminal(cx + 4, 1, cz - 7, Direction.SOUTH, "棋牌引导终端", "对弈规则与状态提示", "chess_hint", 0xFFE38C);
        addSingleWarpPad(cx - 6, 1, cz + 7, StationZone.CENTRAL_HALL, 1.7f, WarpPadBlockEntity.COLOR_CYAN);
    }

    private void buildTutorialZone() {
        int cx = -70;
        int cz = -2;
        buildOctagonHull(cx, cz, 15, 13, 5, 10, true);
        carveDoorway(cx + 15, cz, 3, false, 6);
        carveDoorway(cx + 2, cz - 13, 2, true, 5);
        carveDoorway(cx + 2, cz + 13, 2, true, 5);

        fillDisc(cx, 0, cz, 6, StationPalette.DIORITE);
        fillRing(cx, 0, cz, 5, 6, StationPalette.LIGHT_STRIP);

        // 北墙巨型青蓝全息教学大屏
        addHoloScreen(cx, 1, cz - 9, Direction.SOUTH,
                "教程区 · TRAINING & GUIDE",
                "新手快速上手 & 全站空间导览",
                List.of("1. 右键任意终端呼出对应功能", "2. 站在量子法阵潜行即可跨区跃迁", "3. 右键本屏幕打印可点击快速传送目录"),
                9.2f, 4.4f, 3.3f, HoloScreenBlockEntity.STYLE_CYAN_HUD, 0, "tutorial_info");

        // 弧形科技控制台与绿化角
        for (int x = -5; x <= 5; x++) {
            set(cx + x, 1, cz - 5, Math.abs(x) % 2 == 0 ? StationPalette.TECH_PANEL : StationPalette.ANDESITE);
            if (Math.abs(x) <= 2) {
                set(cx + x, 2, cz - 5, StationPalette.CYAN_PANE);
            }
        }
        placePlanter(cx - 10, 0, cz - 6, true);
        placePlanter(cx - 10, 0, cz + 6, false);

        addTerminal(cx - 3, 1, cz + 2, Direction.EAST, "新手教学终端", "点击打开全站传送目录", "tutorial_info", 0x66E5FF);
        addTerminal(cx + 3, 1, cz + 2, Direction.WEST, "职业轮换表", "查看本服可用职业池", "roster", 0x9EEBFF);
        addSingleWarpPad(cx, 1, cz + 7, StationZone.CENTRAL_HALL, 1.7f, WarpPadBlockEntity.COLOR_CYAN);
    }

    private void buildQuestsZone() {
        int cx = 70;
        int cz = -2;
        // 与教程区严格对称
        buildOctagonHull(cx, cz, 15, 13, 5, 10, true);
        carveDoorway(cx - 15, cz, 3, false, 6);
        carveDoorway(cx - 2, cz - 13, 2, true, 5);
        carveDoorway(cx - 2, cz + 13, 2, true, 5);

        fillDisc(cx, 0, cz, 6, StationPalette.DIORITE);
        fillRing(cx, 0, cz, 5, 6, StationPalette.VIOLET_GLASS);

        // 北墙任务悬赏全息大屏
        addHoloScreen(cx, 1, cz - 9, Direction.SOUTH,
                "任务区 · MISSION CONTROL",
                "星穹通行证 · 每日委托与悬赏",
                List.of("右键屏幕开启通行证/阵营卡面板", "中央星图仪实时同步任务脉冲"),
                9.2f, 4.4f, 3.3f, HoloScreenBlockEntity.STYLE_VIOLET_WARP, 2, "progression");

        // 中央任务星图球 + 两侧任务终端
        addArmillary(cx, 1, cz, 1.3f, 2.8f, HoloArmillaryBlockEntity.MODE_MISSION_SPHERE, "任务星图核心");
        addTerminal(cx - 5, 1, cz + 3, Direction.EAST, "通行证与任务", "查看每日任务与阵营卡", "progression", 0x9B7BFF);
        addTerminal(cx + 5, 1, cz + 3, Direction.WEST, "生涯统计台", "查看战绩与积分", "stats", 0x66E5FF);
        placePlanter(cx + 10, 0, cz - 6, true);
        placePlanter(cx + 10, 0, cz + 6, false);
        addSingleWarpPad(cx, 1, cz + 7, StationZone.CENTRAL_HALL, 1.7f, WarpPadBlockEntity.COLOR_VIOLET);
    }

    private void buildLounge() {
        int cx = -68;
        int cz = 30;
        buildOctagonHull(cx, cz, 15, 11, 4, 9, true);
        carveDoorway(cx, cz - 11, 2, true, 5);
        carveDoorway(cx + 15, cz + 2, 2, false, 5);

        fillBox(cx - 10, 0, cz - 7, cx + 10, 0, cz + 7, StationPalette.BIRCH_FLOOR);
        fillBox(cx - 6, 1, cz - 4, cx + 6, 1, cz + 4, StationPalette.WHITE_CARPET);

        // 沙发围合休憩区 + 咖啡桌
        for (int sx : new int[]{-6, 6}) {
            set(cx + sx, 1, cz, StationPalette.COFFEE_TABLE);
            set(cx + sx, 2, cz, StationPalette.LANTERN);
            set(cx + sx, 1, cz - 2, StationPalette.whiteCouch(Direction.SOUTH));
            set(cx + sx, 1, cz + 2, StationPalette.whiteCouch(Direction.NORTH));
        }
        // 大量室内装饰绿化
        for (int gx : new int[]{-11, -9, 9, 11}) {
            placePlanter(cx + gx, 0, cz - 6, true);
            placePlanter(cx + gx, 0, cz + 6, gx > 0);
        }

        addHoloScreen(cx, 1, cz - 7, Direction.SOUTH,
                "星穹休息区 · ASTRAL LOUNGE",
                "全景太空观景与重力舒缓舱",
                List.of("右键屏幕开启重力舒缓恢复", "欢迎在此观赏外空星海与月球"),
                5.2f, 2.5f, 2.2f, HoloScreenBlockEntity.STYLE_SILVER_SIGN, 0, "lounge_relax");
        addTerminal(cx, 1, cz + 5, Direction.NORTH, "舒缓场控制台", "开启恢复与缓降氛围场", "lounge_relax", 0xB8F5FF);
        addSingleWarpPad(cx - 9, 1, cz, StationZone.CENTRAL_HALL, 1.6f, WarpPadBlockEntity.COLOR_SILVER);
    }

    private void buildShop() {
        int cx = -30;
        int cz = 30;
        buildOctagonHull(cx, cz, 13, 11, 4, 9, true);
        carveDoorway(cx - 13, cz + 2, 2, false, 5);
        carveDoorway(cx + 10, cz + 8, 2, false, 5);
        carveDoorway(cx + 6, cz - 11, 2, true, 5);

        fillBox(cx - 8, 0, cz - 6, cx + 8, 0, cz + 6, StationPalette.BIRCH_FLOOR);
        fillBox(cx - 3, 0, cz - 3, cx + 3, 0, cz + 3, StationPalette.HULL_WHITE);

        // U 字形发光商品陈列墙与柜台
        for (int x = -8; x <= 8; x++) {
            set(cx + x, 1, cz - 7, StationPalette.TECH_PANEL);
            set(cx + x, 2, cz - 7, StationPalette.CYAN_GLASS);
            set(cx + x, 3, cz - 7, x % 2 == 0 ? StationPalette.OCHRE_LIGHT : StationPalette.PEARLESCENT);
            if (Math.abs(x) <= 6) {
                set(cx + x, 1, cz - 4, StationPalette.DIORITE);
            }
        }

        addHoloScreen(cx, 1, cz - 6, Direction.SOUTH,
                "兑换商店 · STAR EXCHANGE",
                "外观皮肤 · 场外行囊 · 道具兑换",
                List.of("右键屏幕打开皮肤管理界面", "下方 3 台终端分别对应不同服务"),
                5.4f, 2.5f, 3.2f, HoloScreenBlockEntity.STYLE_CYAN_HUD, 0, "skins");

        addTerminal(cx - 4, 1, cz - 3, Direction.SOUTH, "皮肤兑换台", "打开列车外观管理", "skins", 0x66E5FF);
        addTerminal(cx, 1, cz - 3, Direction.SOUTH, "星穹行囊台", "打开场外背包与阵营卡", "backpack", 0xFFE38C);
        addTerminal(cx + 4, 1, cz - 3, Direction.SOUTH, "战绩兑换台", "查看个人统计数据", "stats", 0x99F0FF);
    }

    private void buildDining() {
        int cx = 30;
        int cz = 30;
        // 与兑换商店外观严格对称
        buildOctagonHull(cx, cz, 13, 11, 4, 9, true);
        carveDoorway(cx + 13, cz + 2, 2, false, 5);
        carveDoorway(cx - 10, cz + 8, 2, false, 5);
        carveDoorway(cx - 6, cz - 11, 2, true, 5);

        fillBox(cx - 8, 0, cz - 6, cx + 8, 0, cz + 6, StationPalette.BIRCH_FLOOR);

        // 北侧发光星际吧台与高脚凳
        for (int x = -7; x <= 7; x++) {
            set(cx + x, 1, cz - 6, StationPalette.TECH_PANEL);
            set(cx + x, 2, cz - 6, StationPalette.QUARTZ_SLAB_BOTTOM);
            set(cx + x, 3, cz - 8, x % 3 == 0 ? StationPalette.OCHRE_LIGHT : StationPalette.PEARLESCENT);
            if (Math.abs(x) % 2 == 0 && Math.abs(x) <= 6) {
                set(cx + x, 1, cz - 4, StationPalette.BAR_STOOL);
            }
        }
        // 4 组餐桌椅
        for (int tx : new int[]{-5, 5}) {
            for (int tz : new int[]{1, 5}) {
                set(cx + tx, 1, cz + tz, StationPalette.BAR_TABLE);
                set(cx + tx, 2, cz + tz, StationPalette.LANTERN);
                set(cx + tx - 1, 1, cz + tz, StationPalette.BAR_STOOL);
                set(cx + tx + 1, 1, cz + tz, StationPalette.BAR_STOOL);
            }
        }

        addHoloScreen(cx, 1, cz - 8, Direction.SOUTH,
                "星穹餐饮区 · GALAXY BISTRO",
                "能量特调饮品 & 航行补给站",
                List.of("右键屏幕获取「液态星云拿铁」", "回复饱食度并获得短时移速加成"),
                5.4f, 2.5f, 3.4f, HoloScreenBlockEntity.STYLE_SILVER_SIGN, 0, "dining_serve");
        addTerminal(cx - 2, 1, cz - 5, Direction.SOUTH, "自动调饮机", "点击领取星穹能量特调", "dining_serve", 0xFFE38C);
        addTerminal(cx + 2, 1, cz - 5, Direction.SOUTH, "星际菜单终端", "查看全站服务分布", "directory", 0x66E5FF);
    }

    private void buildWarpPod() {
        int cx = 68;
        int cz = 30;
        // 与休息区外壳完全对称，但内部全面采用纯白灰 + 紫蓝星穹科幻风
        buildOctagonHull(cx, cz, 15, 11, 4, 10, true);
        carveDoorway(cx, cz - 11, 2, true, 5);
        carveDoorway(cx - 15, cz + 2, 2, false, 5);

        fillDisc(cx, 0, cz, 9, StationPalette.ANDESITE);
        fillRing(cx, 0, cz, 7, 9, StationPalette.VIOLET_GLASS);
        fillDisc(cx, 1, cz, 5, StationPalette.TECH_PANEL);
        fillRing(cx, 1, cz, 4, 5, StationPalette.LIGHT_STRIP);

        // 中心大型 12 区多目标「星穹量子传送舱」主法阵！
        addMultiWarpPad(cx, 2, cz, StationZone.CENTRAL_HALL.ordinal(), 4.6f, WarpPadBlockEntity.COLOR_VIOLET);

        // 双侧对称悬浮遥测屏
        addHoloScreen(cx - 8, 1, cz - 5, Direction.EAST,
                "跃迁坐标终端 · WARP SYNC",
                "支持全部 12 分区一键选址",
                List.of("右键中心法阵切换目标区", "潜行站立或潜行右键立即跃迁"),
                4.4f, 2.3f, 2.2f, HoloScreenBlockEntity.STYLE_VIOLET_WARP, 2, "directory");
        addHoloScreen(cx + 8, 1, cz - 5, Direction.WEST,
                "星穹航线图 · STAR CHART",
                "THE ENDLESS STAR TRAIN",
                List.of("当前坐标锚点稳定", "量子通道损耗 < 0.01%"),
                4.4f, 2.3f, 2.2f, HoloScreenBlockEntity.STYLE_CYAN_HUD, 0, "progression");

        addTerminal(cx, 1, cz + 7, Direction.NORTH, "跃迁导航员", "呼出全站快速传送目录", "directory", 0x8F75FF);
    }

    private void buildOrbitalViaductAndSpace() {
        // 1. 外围弧形高架星轨（连接列车站东西两端并环抱东西外侧）
        for (int deg = -10; deg <= 190; deg++) {
            double rad = Math.toRadians(deg);
            int rx = (int) Math.round(Math.cos(rad) * 95);
            int rz = 62 - (int) Math.round(Math.sin(rad) * 124);
            if (rz > 62) {
                continue;
            }
            for (int dx = -1; dx <= 1; dx++) {
                set(rx + dx, -1, rz, StationPalette.DEEPSLATE);
                set(rx + dx, 0, rz, dx == 0 ? StationPalette.LIGHT_STRIP : StationPalette.TECH_PANEL);
            }
            set(rx, 1, rz, StationPalette.RAIL);
            if (deg % 15 == 0) {
                set(rx, 2, rz, StationPalette.END_ROD);
            }
        }

        // 2. 北侧背景巨型倾斜空间站外环结构 (Z = -70..-76, Y = 4..34)
        for (int deg = 15; deg <= 165; deg++) {
            double rad = Math.toRadians(deg);
            int rx = (int) Math.round(Math.cos(rad) * 44);
            int ry = 6 + (int) Math.round(Math.sin(rad) * 28);
            int rz = -72;
            fillBox(rx - 1, ry - 1, rz - 1, rx + 1, ry + 1, rz + 1,
                    deg % 10 == 0 ? StationPalette.LIGHT_STRIP : StationPalette.HULL_WHITE);
        }

        // 3. 西侧纹理灰白月球（center (-86, 20, -64), radius = 10）
        int mx = -86, my = 20, mz = -64, mr = 10;
        for (int dx = -mr; dx <= mr; dx++) {
            for (int dy = -mr; dy <= mr; dy++) {
                for (int dz = -mr; dz <= mr; dz++) {
                    int d2 = dx * dx + dy * dy + dz * dz;
                    if (d2 <= mr * mr && d2 >= (mr - 2) * (mr - 2)) {
                        int hash = Math.abs(dx * 73856093 ^ dy * 19349663 ^ dz * 83492791) % 10;
                        BlockState st = switch (hash) {
                            case 0, 1 -> StationPalette.LIGHT_GRAY;
                            case 2, 3 -> StationPalette.DIORITE;
                            case 4 -> StationPalette.ANDESITE;
                            case 5 -> StationPalette.CALCITE;
                            default -> StationPalette.SMOOTH_STONE;
                        };
                        set(mx + dx, my + dy, mz + dz, st);
                    }
                }
            }
        }

        // 4. 东侧远景小型带星环天体 (center (+88, 22, -62), radius = 5)
        int sx = 88, sy = 22, sz = -62, sr = 5;
        for (int dx = -sr; dx <= sr; dx++) {
            for (int dy = -sr; dy <= sr; dy++) {
                for (int dz = -sr; dz <= sr; dz++) {
                    if (dx * dx + dy * dy + dz * dz <= sr * sr) {
                        set(sx + dx, sy + dy, sz + dz, (dy == 0) ? StationPalette.CYAN_GLASS : StationPalette.DIORITE);
                    }
                }
            }
        }
        for (int a = 0; a < 360; a += 10) {
            double rad = Math.toRadians(a);
            int rx = sx + (int) Math.round(Math.cos(rad) * 9);
            int rz = sz + (int) Math.round(Math.sin(rad) * 9);
            int ry = sy + (int) Math.round(Math.cos(rad) * 2);
            set(rx, ry, rz, a % 30 == 0 ? StationPalette.SEA_LANTERN : StationPalette.WHITE_PANE);
        }

        // 5. 四周点缀星空光粒
        for (int i = 0; i < 42; i++) {
            double ang = i * 2.39996;
            int dist = 76 + (i % 5) * 6;
            int px = (int) Math.round(Math.cos(ang) * dist);
            int pz = -4 + (int) Math.round(Math.sin(ang) * (dist * 0.72));
            int py = 8 + (i % 6) * 4;
            if (Math.abs(px) <= MAX_X && pz >= MIN_Z && pz <= MAX_Z) {
                set(px, py, pz, (i % 3 == 0) ? StationPalette.SEA_LANTERN : StationPalette.END_ROD);
            }
        }
    }
}
