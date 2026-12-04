package io.wifi.starrailexpress.station.gen;

import io.wifi.starrailexpress.station.StationBlocks;
import io.wifi.starrailexpress.station.block.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 「终末星空列车 / THE ENDLESS STAR TRAIN」精雕灰白科幻空间站蓝图生成器。
 *
 * <p>重点强化：
 * <ul>
 *     <li><b>中央大厅启程水晶 + 浑天仪双核心</b>：南侧阶梯祭坛放置巨型可自定义指令的「星穹启程水晶」，正中矗立全息星象浑天仪，上方覆盖 8 道 3 格宽雕花拱肋玻璃穹顶与天际线尖塔。</li>
 *     <li><b>真实游戏回放影厅</b>：北侧观影厅配备 21×9 IMAX 游戏回放巨幕（自动对接 SRE {@code ReplayBoardService}），4 排面向正北银幕的阶梯座椅 + 扶手 + 中央步梯。</li>
 *     <li><b>游戏管理室替换东南传送舱</b>：集中配置「地图投票」「职业轮换管理」「自动开局」「结束游戏」「局数重置」「参战切换」等 6 台高交互终端。</li>
 *     <li><b>全部传送阵严格接地</b>：统一采用 {@code placeGroundedWarpPad} 嵌地基座，杜绝任何悬空传送点。</li>
 *     <li><b>豪华 7 格宽流线型终末星空列车</b>：多段倾斜车头、转向架轮组、可步入内舱座椅与顶灯。</li>
 * </ul>
 */
public final class StationLayout {

    public static final int MIN_X = -104;
    public static final int MAX_X = 104;
    public static final int MIN_Y = -6;
    public static final int MAX_Y = 44;
    public static final int MIN_Z = -84;
    public static final int MAX_Z = 76;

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

    private final Map<Long, BlockPlacement> blockMap = new LinkedHashMap<>(260000);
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

    /**
     * 雕花 Art Deco 科幻尖塔（用于中央穹顶外圈扶壁、主入口与各功能舱外角天际线）。
     */
    private void buildSpire(int rx, int rz, int baseY, int topY) {
        for (int y = baseY; y <= topY; y++) {
            int progress = y - baseY;
            if (progress <= 3) {
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        boolean edge = (Math.abs(dx) == 1 && Math.abs(dz) == 1);
                        set(rx + dx, y, rz + dz, edge ? StationPalette.TECH_TRIM
                                : (progress == 2 ? StationPalette.LIGHT_STRIP : StationPalette.TECH_PANEL));
                    }
                }
            } else if (y < topY - 2) {
                set(rx, y, rz, StationPalette.TECH_PANEL);
                set(rx + 1, y, rz, StationPalette.TECH_TRIM);
                set(rx - 1, y, rz, StationPalette.TECH_TRIM);
                set(rx, y, rz + 1, StationPalette.LIGHT_STRIP);
                set(rx, y, rz - 1, StationPalette.LIGHT_STRIP);
            } else if (y < topY) {
                set(rx, y, rz, StationPalette.LIGHT_STRIP);
            } else {
                set(rx, y, rz, StationPalette.SEA_LANTERN);
                set(rx, y + 1, rz, StationPalette.END_ROD);
            }
        }
    }

    /**
     * 建造正交全封闭加压玻璃连廊（3 格底座龙骨 + 瓷白发光甲板 + 拱形玻璃顶 + 周期钛钢拱肋 + 隐形照明）。
     */
    private void buildPressurizedTube(int x0, int z0, int x1, int z1, int halfW, int roofH, boolean mainTube) {
        boolean alongZ = Math.abs(z1 - z0) >= Math.abs(x1 - x0);
        int start = alongZ ? Math.min(z0, z1) : Math.min(x0, x1);
        int end = alongZ ? Math.max(z0, z1) : Math.max(x0, x1);
        int fixed = alongZ ? x0 : z0;

        for (int p = start; p <= end; p++) {
            boolean isRib = (Math.abs(p) % 6 == 0);
            for (int w = -halfW; w <= halfW; w++) {
                int x = alongZ ? fixed + w : p;
                int z = alongZ ? p : fixed + w;
                int aw = Math.abs(w);

                set(x, -3, z, StationPalette.TECH_TRIM);
                set(x, -2, z, StationPalette.ANDESITE);
                set(x, -1, z, StationPalette.LIGHT_GRAY);

                if (aw == halfW) {
                    set(x, 0, z, StationPalette.TECH_TRIM);
                    set(x, 1, z, StationPalette.TECH_PANEL);
                    for (int y = 2; y <= roofH - 1; y++) {
                        if (isRib) {
                            set(x, y, z, (y == 3) ? StationPalette.LIGHT_STRIP : StationPalette.TECH_TRIM);
                        } else {
                            set(x, y, z, StationPalette.DOME_GLASS);
                        }
                    }
                    set(x, roofH, z, StationPalette.TECH_TRIM);
                } else {
                    BlockState floor;
                    if (aw == halfW - 1) {
                        floor = mainTube ? StationPalette.LIGHT_STRIP : StationPalette.TECH_PANEL;
                    } else if (aw == 0) {
                        floor = mainTube ? StationPalette.PURE_WHITE : StationPalette.DIORITE;
                    } else {
                        floor = (aw % 2 == 0) ? StationPalette.HULL_WHITE : StationPalette.LIGHT_GRAY;
                    }
                    set(x, 0, z, floor);

                    int localH = (aw == halfW - 1) ? roofH : roofH + 1;
                    for (int y = 1; y < localH; y++) {
                        set(x, y, z, (aw == 0 && y == localH - 1 && Math.abs(p) % 4 == 0)
                                ? StationPalette.LIGHT_15 : StationPalette.AIR);
                    }
                    if (isRib) {
                        set(x, localH, z, (aw <= 1) ? StationPalette.LIGHT_STRIP : StationPalette.TECH_TRIM);
                    } else {
                        set(x, localH, z, (aw == halfW - 1) ? StationPalette.TECH_PANEL : StationPalette.DOME_GLASS);
                    }
                }
            }
        }
    }

    /**
     * 建造双层叠级拱顶加压八边形功能舱室（带外角装饰尖塔与内部采光天窗）。
     */
    private void buildPressurizedModule(int cx, int cz, int halfW, int halfD, int chamfer, int wallH, boolean panoramicSide) {
        for (int dx = -halfW; dx <= halfW; dx++) {
            for (int dz = -halfD; dz <= halfD; dz++) {
                int ax = Math.abs(dx);
                int az = Math.abs(dz);
                if (ax + az > halfW + halfD - chamfer) {
                    continue;
                }
                boolean onWall = (ax == halfW || az == halfD || ax + az == halfW + halfD - chamfer);

                set(cx + dx, -3, cz + dz, StationPalette.TECH_TRIM);
                set(cx + dx, -2, cz + dz, StationPalette.ANDESITE);
                set(cx + dx, -1, cz + dz, StationPalette.LIGHT_GRAY);

                if (onWall) {
                    boolean cornerFrame = (ax >= halfW - 1 && az >= halfD - chamfer)
                            || (az >= halfD - 1 && ax >= halfW - chamfer);
                    set(cx + dx, 0, cz + dz, StationPalette.TECH_TRIM);
                    for (int y = 1; y <= wallH; y++) {
                        if (cornerFrame) {
                            set(cx + dx, y, cz + dz, (y == 4 || y == wallH - 1)
                                    ? StationPalette.LIGHT_STRIP : StationPalette.TECH_TRIM);
                        } else if (y == 1) {
                            set(cx + dx, y, cz + dz, StationPalette.TECH_PANEL);
                        } else if (y == wallH) {
                            set(cx + dx, y, cz + dz, StationPalette.TECH_TRIM);
                        } else if (panoramicSide && y >= 2 && y <= wallH - 2 && (Math.abs(dx + dz) % 4 != 0)) {
                            set(cx + dx, y, cz + dz, StationPalette.DOME_GLASS);
                        } else {
                            set(cx + dx, y, cz + dz, (y == wallH - 1) ? StationPalette.LIGHT_STRIP : StationPalette.HULL_WHITE);
                        }
                    }
                    set(cx + dx, wallH + 1, cz + dz, StationPalette.TECH_PANEL);
                } else {
                    boolean rimStrip = (ax == halfW - 2 || az == halfD - 2 || ax + az == halfW + halfD - chamfer - 3);
                    if (rimStrip) {
                        set(cx + dx, 0, cz + dz, StationPalette.LIGHT_STRIP);
                    } else if (((dx + dz) & 3) == 0) {
                        set(cx + dx, 0, cz + dz, StationPalette.DIORITE);
                    } else {
                        set(cx + dx, 0, cz + dz, StationPalette.HULL_WHITE);
                    }

                    boolean tier2 = (ax <= halfW - 3 && az <= halfD - 3 && ax + az <= halfW + halfD - chamfer - 5);
                    boolean innerSkylight = (ax <= halfW - 5 && az <= halfD - 5 && ax + az <= halfW + halfD - chamfer - 8);
                    int ceilingY = innerSkylight ? wallH + 3 : (tier2 ? wallH + 2 : wallH + 1);

                    for (int y = 1; y < ceilingY; y++) {
                        if (y == ceilingY - 1 && Math.abs(dx) % 4 == 0 && Math.abs(dz) % 4 == 0) {
                            set(cx + dx, y, cz + dz, StationPalette.LIGHT_15);
                        } else {
                            set(cx + dx, y, cz + dz, StationPalette.AIR);
                        }
                    }
                    if (innerSkylight) {
                        boolean rib = (dx % 4 == 0 || dz % 4 == 0);
                        set(cx + dx, ceilingY, cz + dz, rib ? StationPalette.TECH_TRIM : StationPalette.DOME_GLASS);
                    } else if (tier2) {
                        boolean cove = (ax == halfW - 4 || az == halfD - 4);
                        set(cx + dx, ceilingY, cz + dz, cove ? StationPalette.LIGHT_STRIP : StationPalette.TECH_PANEL);
                    } else {
                        set(cx + dx, ceilingY, cz + dz, StationPalette.TECH_TRIM);
                    }
                }
            }
        }
        // 4 个切角外缘天际线细塔尖
        buildSpire(cx - (halfW - 1), cz - (halfD - chamfer), 1, wallH + 4);
        buildSpire(cx + (halfW - 1), cz - (halfD - chamfer), 1, wallH + 4);
        buildSpire(cx - (halfW - 1), cz + (halfD - chamfer), 1, wallH + 4);
        buildSpire(cx + (halfW - 1), cz + (halfD - chamfer), 1, wallH + 4);
    }

    private void carveAirlockDoor(int cx, int cz, int halfSpan, boolean alongZ, int height) {
        for (int s = -halfSpan; s <= halfSpan; s++) {
            for (int t = -2; t <= 2; t++) {
                int x = alongZ ? cx + s : cx + t;
                int z = alongZ ? cz + t : cz + s;
                boolean edge = Math.abs(s) == halfSpan;
                set(x, 0, z, edge ? StationPalette.LIGHT_STRIP : StationPalette.HULL_WHITE);
                for (int y = 1; y <= height; y++) {
                    if (edge && Math.abs(t) <= 1) {
                        set(x, y, z, (y == 3 || y == height) ? StationPalette.LIGHT_STRIP : StationPalette.TECH_TRIM);
                    } else if (y == height && Math.abs(t) <= 1) {
                        set(x, y, z, StationPalette.LIGHT_STRIP);
                    } else {
                        set(x, y, z, StationPalette.AIR);
                    }
                }
            }
        }
    }

    private void buildBioPod(int rx, int ry, int rz, boolean flowering) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                boolean center = (dx == 0 && dz == 0);
                set(rx + dx, ry, rz + dz, center ? StationPalette.MOSS : StationPalette.TECH_TRIM);
                if (center) {
                    set(rx, ry + 1, rz, flowering ? StationPalette.FLOWERING_AZALEA : StationPalette.AZALEA);
                    set(rx, ry + 2, rz, StationPalette.AIR);
                    set(rx, ry + 3, rz, StationPalette.PEARLESCENT);
                } else {
                    set(rx + dx, ry + 1, rz + dz, StationPalette.DOME_GLASS);
                    set(rx + dx, ry + 2, rz + dz, StationPalette.DOME_GLASS);
                    set(rx + dx, ry + 3, rz + dz, StationPalette.TECH_PANEL);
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

    /**
     * 严密接地传送阵放置器：始终在 floorY 铺设 3×3 实体镶边基座，在 floorY+1 放传送阵并清理上方空间，杜绝任何悬空传送点。
     */
    private void placeGroundedWarpPad(int rx, int floorY, int rz, StationZone destination, float radius, int colorMode) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                boolean corner = Math.abs(dx) == 1 && Math.abs(dz) == 1;
                boolean center = (dx == 0 && dz == 0);
                set(rx + dx, floorY, rz + dz, center ? StationPalette.LIGHT_STRIP
                        : (corner ? StationPalette.TECH_TRIM : StationPalette.TECH_PANEL));
                set(rx + dx, floorY + 1, rz + dz, StationPalette.AIR);
                set(rx + dx, floorY + 2, rz + dz, StationPalette.AIR);
            }
        }
        set(rx, floorY + 1, rz, StationBlocks.WARP_PAD.defaultBlockState());
        entitySetups.add(new EntitySetup(rx, floorY + 1, rz, (origin, pos, entity) -> {
            if (entity instanceof WarpPadBlockEntity be) {
                be.configureSingle(destination.displayName, destination.resolveTarget(origin),
                        destination.yaw, radius, colorMode);
            }
        }));
    }

    private void addStartCrystal(int rx, int floorY, int rz, String command, String label, String sublabel) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                boolean corner = Math.abs(dx) == 1 && Math.abs(dz) == 1;
                boolean center = (dx == 0 && dz == 0);
                set(rx + dx, floorY, rz + dz, center ? StationPalette.GOLD_TRIM
                        : (corner ? StationPalette.TECH_TRIM : StationPalette.PURE_WHITE));
                set(rx + dx, floorY + 1, rz + dz, StationPalette.AIR);
                set(rx + dx, floorY + 2, rz + dz, StationPalette.AIR);
            }
        }
        set(rx, floorY + 1, rz, StationBlocks.START_CRYSTAL.defaultBlockState());
        entitySetups.add(new EntitySetup(rx, floorY + 1, rz, (origin, pos, entity) -> {
            if (entity instanceof StartCrystalBlockEntity be) {
                be.configure(command, label, sublabel, false, true, 1.95f);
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

    // ==================== 主构建流程 ====================

    private void generateAll() {
        // 1. 正交全封闭加压管廊网络
        buildOrthogonalTubeNetwork();

        // 2. 中轴 4 大核心区
        buildCentralDomeHall();
        buildMainEntranceAtrium();
        buildTrainHangarAndTrain();
        buildCinemaHall();

        // 3. 左右 4 对功能翼区（东南侧已替换为「游戏管理室」）
        buildArchives();
        buildChessRoom();
        buildTutorialZone();
        buildQuestsZone();
        buildLounge();
        buildShop();
        buildDining();
        buildGameManagementRoom();

        // 4. 开启全部气闸通道
        carveAllAirlocks();

        // 5. 外围高架星轨、北侧空间站巨环与天体背景
        buildOrbitalSpaceBackground();
    }

    private void buildOrthogonalTubeNetwork() {
        buildPressurizedTube(0, -24, 0, -40, 5, 7, true);
        buildPressurizedTube(0, 24, 0, 56, 5, 7, true);
        buildPressurizedTube(-24, 0, -52, 0, 5, 7, true);
        buildPressurizedTube(24, 0, 52, 0, 5, 7, true);

        buildPressurizedTube(-64, -28, -64, -10, 3, 6, false);
        buildPressurizedTube(-64, 10, -64, 28, 3, 6, false);

        buildPressurizedTube(64, -28, 64, -10, 3, 6, false);
        buildPressurizedTube(64, 10, 64, 28, 3, 6, false);

        buildPressurizedTube(-52, 38, -42, 38, 3, 6, false);
        buildPressurizedTube(-22, 38, -11, 38, 3, 6, false);
        buildPressurizedTube(11, 38, 22, 38, 3, 6, false);
        buildPressurizedTube(42, 38, 52, 38, 3, 6, false);

        buildPressurizedTube(-52, -44, -18, -44, 3, 6, false);
        buildPressurizedTube(18, -44, 52, -44, 3, 6, false);
    }

    private void carveAllAirlocks() {
        carveAirlockDoor(0, -39, 4, true, 6);
        carveAirlockDoor(-19, -44, 2, false, 5);
        carveAirlockDoor(19, -44, 2, false, 5);

        carveAirlockDoor(0, 29, 4, true, 6);
        carveAirlockDoor(0, 47, 4, true, 6);
        carveAirlockDoor(-13, 38, 2, false, 5);
        carveAirlockDoor(13, 38, 2, false, 5);

        carveAirlockDoor(0, 53, 5, true, 7);

        carveAirlockDoor(-64, -27, 2, true, 5);
        carveAirlockDoor(64, -27, 2, true, 5);
        carveAirlockDoor(-50, -44, 2, false, 5);
        carveAirlockDoor(50, -44, 2, false, 5);

        carveAirlockDoor(-50, 0, 4, false, 6);
        carveAirlockDoor(50, 0, 4, false, 6);
        carveAirlockDoor(-64, -11, 2, true, 5);
        carveAirlockDoor(-64, 11, 2, true, 5);
        carveAirlockDoor(64, -11, 2, true, 5);
        carveAirlockDoor(64, 11, 2, true, 5);

        carveAirlockDoor(-64, 27, 2, true, 5);
        carveAirlockDoor(64, 27, 2, true, 5);
        carveAirlockDoor(-50, 38, 2, false, 5);
        carveAirlockDoor(50, 38, 2, false, 5);

        carveAirlockDoor(-44, 38, 2, false, 5);
        carveAirlockDoor(-20, 38, 2, false, 5);
        carveAirlockDoor(44, 38, 2, false, 5);
        carveAirlockDoor(20, 38, 2, false, 5);
    }

    private void buildCentralDomeHall() {
        int cx = 0;
        int cz = 0;
        int R = 26;

        // 1. 承重龙骨与精美镶嵌纹样瓷白地坪 (消除单调平地)
        for (int y = -3; y <= -1; y++) {
            fillDisc(cx, y, cz, R, y == -3 ? StationPalette.TECH_TRIM : StationPalette.ANDESITE);
        }
        for (int dx = -R; dx <= R; dx++) {
            for (int dz = -R; dz <= R; dz++) {
                double d = Math.hypot(dx, dz);
                if (d > R) continue;
                int ad = (int) Math.round(d);
                boolean spoke = (Math.abs(dx) == 0 || Math.abs(dz) == 0 || Math.abs(Math.abs(dx) - Math.abs(dz)) <= 0);
                BlockState tile;
                if (ad >= 25) {
                    tile = StationPalette.TECH_TRIM;
                } else if (ad == 23 || ad == 17) {
                    tile = StationPalette.LIGHT_STRIP;
                } else if (ad == 20 || ad == 13) {
                    tile = StationPalette.TECH_TRIM;
                } else if (spoke && ad >= 8) {
                    tile = StationPalette.LIGHT_STRIP;
                } else if (((dx / 2 + dz / 2) & 1) == 0) {
                    tile = StationPalette.PURE_WHITE;
                } else {
                    tile = StationPalette.HULL_WHITE;
                }
                set(dx, 0, dz, tile);

                int domeTop = 9 + (int) Math.round(Math.sqrt(Math.max(0.0, R * R - d * d)) * 0.72);
                for (int y = 1; y < domeTop; y++) {
                    set(dx, y, dz, StationPalette.AIR);
                }
            }
        }

        // 2. 中央双阶梯神圣星象台座 (R = 8, ry = 1..3)
        fillDisc(cx, 1, cz, 8, StationPalette.PURE_WHITE);
        fillRing(cx, 1, cz, 7, 8, StationPalette.LIGHT_STRIP);
        fillRing(cx, 1, cz, 9, 9, StationPalette.QUARTZ_SLAB_BOTTOM);
        fillDisc(cx, 2, cz, 4, StationPalette.TECH_PANEL);
        fillRing(cx, 2, cz, 3, 4, StationPalette.GOLD_TRIM);
        fillDisc(cx, 3, cz, 2, StationPalette.TECH_TRIM);

        // 3. 环形外墙与 8 座外圈 Art Deco 扶壁尖塔
        for (int dx = -R; dx <= R; dx++) {
            for (int dz = -R; dz <= R; dz++) {
                double d = Math.hypot(dx, dz);
                if (d < R - 0.8 || d > R + 0.6) continue;
                boolean cardinalOpening = (Math.abs(dx) <= 4 && Math.abs(dz) > 20)
                        || (Math.abs(dz) <= 4 && Math.abs(dx) > 20);
                double angleDeg = (Math.toDegrees(Math.atan2(dz, dx)) + 360.0) % 360.0;
                boolean isPillar = ((int) Math.round(angleDeg)) % 22 < 3;
                for (int y = 1; y <= 9; y++) {
                    if (cardinalOpening && y <= 6) {
                        set(dx, y, dz, StationPalette.AIR);
                    } else if (y == 1 || y == 9) {
                        set(dx, y, dz, StationPalette.TECH_TRIM);
                    } else if (y == 8) {
                        set(dx, y, dz, StationPalette.LIGHT_STRIP);
                    } else if (isPillar) {
                        set(dx, y, dz, StationPalette.TECH_PANEL);
                    } else {
                        set(dx, y, dz, StationPalette.DOME_GLASS);
                    }
                }
            }
        }
        // 8 个 45° 方位外扶壁尖塔，增强空间站天际线立体感
        for (int i = 0; i < 8; i++) {
            double ang = Math.toRadians(22.5 + i * 45.0);
            int sx = (int) Math.round(Math.cos(ang) * (R + 1));
            int sz = (int) Math.round(Math.sin(ang) * (R + 1));
            buildSpire(sx, sz, 1, 16);
        }

        // 4. 宏伟测地线加压玻璃穹顶（加厚 3 格宽雕花经纬主拱肋 + 双环天窗）
        for (int dx = -R; dx <= R; dx++) {
            for (int dz = -R; dz <= R; dz++) {
                double d = Math.hypot(dx, dz);
                if (d > R + 0.4) continue;
                int domeY = 9 + (int) Math.round(Math.sqrt(Math.max(0.0, R * R - d * d)) * 0.72);
                double angleDeg = (Math.toDegrees(Math.atan2(dz, dx)) + 360.0) % 360.0;
                double mod45 = angleDeg % 45.0;
                double angDist = Math.min(mod45, 45.0 - mod45);
                boolean ribCore = angDist <= 1.8;
                boolean ribFlank = angDist <= 4.2;
                boolean ringBand = (Math.abs(d - 19.0) < 0.9) || (Math.abs(d - 12.0) < 0.9);
                boolean oculus = (d >= 6.2 && d <= 8.0);

                BlockState shell;
                if (oculus) {
                    shell = (d >= 6.8 && d <= 7.4) ? StationPalette.LIGHT_STRIP : StationPalette.TECH_TRIM;
                } else if (d < 6.2) {
                    shell = ribCore ? StationPalette.TECH_TRIM : StationPalette.DOME_GLASS;
                } else if (ribCore || ringBand) {
                    shell = (ribCore && d >= 10.0 && d <= 22.0) ? StationPalette.LIGHT_STRIP : StationPalette.TECH_TRIM;
                } else if (ribFlank) {
                    shell = StationPalette.TECH_PANEL;
                } else {
                    shell = StationPalette.DOME_GLASS;
                }
                set(dx, domeY, dz, shell);
                if (domeY > 11) {
                    set(dx, domeY - 1, dz, (Math.abs(dx) % 5 == 0 && Math.abs(dz) % 5 == 0)
                            ? StationPalette.LIGHT_15 : StationPalette.AIR);
                }
            }
        }
        // 低空均匀补光点
        for (int gx = -18; gx <= 18; gx += 6) {
            for (int gz = -18; gz <= 18; gz += 6) {
                if (gx * gx + gz * gz <= 21 * 21) {
                    set(gx, 6, gz, StationPalette.LIGHT_15);
                }
            }
        }

        // 5. 中心巨型星象浑天仪 + 南侧入口正前方「星穹启程水晶（开始游戏控制核心）」
        addArmillary(0, 4, 0, 3.8f, 9.2f, HoloArmillaryBlockEntity.MODE_CENTRAL_ARMILLARY,
                "终末星象核心 · ASTRAL CORE");

        addStartCrystal(0, 1, 12, "tmm:votemap",
                "✦ 星穹启程水晶 · 开始游戏 ✦",
                "右键水晶启动游戏投票 · /sre:station crystal 可改指令");

        // 6. 封闭式玻璃生态培养舱
        buildBioPod(-19, 1, -19, true);
        buildBioPod(19, 1, -19, false);
        buildBioPod(-19, 1, 19, false);
        buildBioPod(19, 1, 19, true);

        // 7. 4 个严密接地的斜向传送阵 (floorY = 0, pad 在 ry = 1，绝对不悬空！)
        placeGroundedWarpPad(-13, 0, -13, StationZone.ARCHIVES, 1.9f, WarpPadBlockEntity.COLOR_CYAN);
        placeGroundedWarpPad(13, 0, -13, StationZone.CHESS_ROOM, 1.9f, WarpPadBlockEntity.COLOR_CYAN);
        placeGroundedWarpPad(-13, 0, 13, StationZone.SHOP, 1.9f, WarpPadBlockEntity.COLOR_SILVER);
        placeGroundedWarpPad(13, 0, 13, StationZone.GAME_MANAGEMENT, 1.9f, WarpPadBlockEntity.COLOR_VIOLET);

        // 8. 大厅导览悬浮屏 & 控制台
        addHoloScreen(0, 1, -15, Direction.NORTH,
                "✦ 北向 · 游戏回放观影厅 ✦",
                "ASTRAL REPLAY CINEMA",
                List.of("前方直达巨幕游戏回放观影厅", "左右连廊通往档案库与棋牌室"),
                4.8f, 2.3f, 2.5f, HoloScreenBlockEntity.STYLE_SILVER_SIGN, 0, "directory");

        addTerminal(-5, 1, 14, Direction.SOUTH, "空间站导览台", "全站 12 分区快捷目录", "directory", 0x66E5FF);
        addTerminal(5, 1, 14, Direction.SOUTH, "参战状态切换", "一键加入或退出下局游戏", "gm_participate", 0x99F0FF);
    }

    private void buildMainEntranceAtrium() {
        int cz = 38;
        buildPressurizedModule(0, cz, 13, 9, 3, 10, true);

        fillBox(-4, 0, 30, 4, 0, 46, StationPalette.PURE_WHITE);
        fillBox(-5, 0, 30, -5, 0, 46, StationPalette.LIGHT_STRIP);
        fillBox(5, 0, 30, 5, 0, 46, StationPalette.LIGHT_STRIP);
        for (int side : new int[]{-7, 7}) {
            buildSpire(side, cz - 2, 1, 13);
        }

        addHoloScreen(0, 1, cz + 1, Direction.SOUTH,
                "终末星空列车 · THE ENDLESS STAR TRAIN",
                "— 与星同行，驶向终末的旅途 —",
                List.of("欢迎登临星穹空间站 · 前方直达启程水晶", "在这里，开启属于你的旅程"),
                8.4f, 3.0f, 5.2f, HoloScreenBlockEntity.STYLE_CYAN_HUD, 0, "directory");

        addTerminal(-6, 1, cz + 3, Direction.SOUTH, "入站导览员", "查看全站 12 分区快捷目录", "directory", 0x66E5FF);
        addTerminal(6, 1, cz + 3, Direction.SOUTH, "航行引导终端", "新手操作与机制说明", "tutorial_info", 0xA3F4FF);
    }

    private void buildTrainHangarAndTrain() {
        // 1. 停靠库底盘 (X ∈ [-58, +58], Z ∈ [53, 71]) + 延伸接驳外环轨道 (X ∈ [-94, +94])
        for (int x = -94; x <= 94; x++) {
            for (int z = 53; z <= 70; z++) {
                set(x, -3, z, StationPalette.TECH_TRIM);
                set(x, -2, z, StationPalette.ANDESITE);
                set(x, -1, z, StationPalette.LIGHT_GRAY);
                if (z >= 59) {
                    set(x, 0, z, (z == 64) ? StationPalette.DEEPSLATE : StationPalette.ANDESITE);
                } else {
                    BlockState top = (z == 58) ? StationPalette.LIGHT_STRIP
                            : (z == 53 ? StationPalette.TECH_TRIM : StationPalette.HULL_WHITE);
                    set(x, 0, z, top);
                }
            }
            set(x, 1, 64, StationPalette.RAIL);
        }

        // 2. 拱形玻璃太空停靠库屋顶 (X ∈ [-58, +58], Z ∈ [53, 70], 拱顶高达 ry = 13)
        for (int x = -58; x <= 58; x++) {
            boolean rib = (Math.abs(x) % 8 == 0);
            boolean endCap = (Math.abs(x) == 58);
            for (int z = 53; z <= 70; z++) {
                int dz = Math.abs(z - 61);
                int archH = 12 - (dz * dz) / 10;
                for (int y = 1; y < archH; y++) {
                    if (endCap && y >= 7) {
                        set(x, y, z, StationPalette.DOME_GLASS);
                    } else if ((z == 53 || z == 70) && y >= 1 && y <= 5) {
                        set(x, y, z, rib ? StationPalette.TECH_TRIM : StationPalette.DOME_GLASS);
                    } else if (y == archH - 1 && dz <= 5 && Math.abs(x) % 5 == 0) {
                        set(x, y, z, StationPalette.LIGHT_15);
                    } else {
                        set(x, y, z, StationPalette.AIR);
                    }
                }
                if (rib) {
                    set(x, archH, z, dz <= 1 ? StationPalette.LIGHT_STRIP : StationPalette.TECH_TRIM);
                } else {
                    set(x, archH, z, dz >= 7 ? StationPalette.TECH_PANEL : StationPalette.DOME_GLASS);
                }
            }
        }
        // 库门两侧标识尖塔
        buildSpire(-58, 53, 1, 14);
        buildSpire(58, 53, 1, 14);

        // 月台安全屏蔽门 (PSD) 与登车口
        for (int x = -48; x <= 48; x++) {
            if (Math.abs(x) <= 5 || (Math.abs(x) >= 21 && Math.abs(x) <= 23) || (Math.abs(x) >= 33 && Math.abs(x) <= 35)) {
                continue;
            }
            set(x, 1, 59, StationPalette.DOME_GLASS);
            set(x, 2, 59, StationPalette.DOME_GLASS);
            if (Math.abs(x) % 10 == 0) {
                set(x, 1, 59, StationPalette.TECH_TRIM);
                set(x, 2, 59, StationPalette.LIGHT_STRIP);
            }
        }
        buildBioPod(-50, 1, 56, true);
        buildBioPod(50, 1, 56, true);

        // 3. 豪华 7 格宽流线型「终末星空列车」 (X ∈ [-48, +48], Z = 61..67, 铁轨 Z = 64)
        buildLuxuryStarTrain(-48, 48, 64);

        addHoloScreen(0, 1, 56, Direction.NORTH,
                "终末星空列车 · 1号星轨停靠库",
                "THE ENDLESS STAR TRAIN — HANGAR 01",
                List.of("豪华双端流线型 001 次列阵待命", "右键屏幕查询列车跃迁与发车状态"),
                5.8f, 2.6f, 2.6f, HoloScreenBlockEntity.STYLE_SILVER_SIGN, 0, "train_info");

        addTerminal(-8, 1, 56, Direction.SOUTH, "星轨调度终端", "查询列车运行状态", "train_info", 0x66E5FF);
        placeGroundedWarpPad(8, 0, 56, StationZone.CENTRAL_HALL, 1.8f, WarpPadBlockEntity.COLOR_CYAN);
    }

    /**
     * 豪华 7 格宽流线型双头星穹列车：斜切阶梯鼻锥、深灰转向架轮组、可步入客舱座椅与灯带。
     */
    private void buildLuxuryStarTrain(int startX, int endX, int centerZ) {
        for (int x = startX; x <= endX; x++) {
            int ax = Math.abs(x);
            boolean isNose = ax >= 36;
            boolean isCoupler = (ax == 16 || ax == 17 || ax == 35);
            Direction outDir = x >= 0 ? Direction.EAST : Direction.WEST;
            Direction inDir = outDir.getOpposite();

            // 转向架轮组与底盘龙骨 (ry = 1..2)
            set(x, 1, centerZ, StationPalette.DEEPSLATE);
            set(x, 1, centerZ - 1, StationPalette.TECH_TRIM);
            set(x, 1, centerZ + 1, StationPalette.TECH_TRIM);
            if (!isNose && ax % 7 == 0) {
                set(x, 1, centerZ - 2, StationPalette.IRON);
                set(x, 1, centerZ + 2, StationPalette.IRON);
            }

            if (isCoupler) {
                for (int y = 2; y <= 6; y++) {
                    for (int dz = -2; dz <= 2; dz++) {
                        set(x, y, centerZ + dz, (Math.abs(dz) == 2 || y == 6) ? StationPalette.TECH_TRIM : StationPalette.AIR);
                    }
                }
                set(x, 2, centerZ, StationPalette.DIORITE);
                continue;
            }

            if (isNose) {
                // 36..48 (13 格流线型渐缩鼻锥，含前照灯、倾斜挡风玻璃与阶梯整流罩)
                int dist = ax - 36; // 0..12
                int halfW = dist >= 10 ? 1 : (dist >= 6 ? 2 : 3);
                int topY = dist >= 11 ? 3 : (dist >= 8 ? 4 : (dist >= 4 ? 5 : 6));
                for (int dz = -halfW; dz <= halfW; dz++) {
                    boolean side = Math.abs(dz) == halfW;
                    set(x, 2, centerZ + dz, StationPalette.TECH_TRIM);
                    for (int y = 3; y <= topY; y++) {
                        if (dist >= 11 && y == 3 && Math.abs(dz) <= 1) {
                            set(x, y, centerZ + dz, dz == 0 ? StationPalette.SEA_LANTERN : StationPalette.LIGHT_STRIP);
                        } else if (y == 3 && side) {
                            set(x, y, centerZ + dz, StationPalette.LIGHT_STRIP);
                        } else if (y == 4 && dist >= 4 && dist <= 9) {
                            set(x, y, centerZ + dz, StationPalette.TINTED_GLASS);
                        } else if (y == topY && dist >= 3) {
                            set(x, y, centerZ + dz, dist % 2 == 0
                                    ? StationPalette.quartzStairs(inDir) : StationPalette.QUARTZ_SLAB_BOTTOM);
                        } else {
                            set(x, y, centerZ + dz, side ? StationPalette.TECH_PANEL : StationPalette.TECH_TRIM);
                        }
                    }
                }
            } else {
                // 7 格宽豪华客厢 (dz ∈ [-3, +3])
                boolean isDoor = (ax == 3 || ax == 4 || ax == 22 || ax == 23);
                for (int dz = -3; dz <= 3; dz++) {
                    int adz = Math.abs(dz);
                    boolean outerWall = (adz == 3);
                    boolean edgeFloor = (adz == 2);

                    set(x, 2, centerZ + dz, outerWall ? StationPalette.TECH_TRIM
                            : (dz == 0 ? StationPalette.PURE_WHITE : StationPalette.DIORITE));

                    if (outerWall) {
                        if (isDoor && dz == -3) {
                            // 面向北侧月台的登车大门
                            set(x, 3, centerZ + dz, StationPalette.AIR);
                            set(x, 4, centerZ + dz, StationPalette.AIR);
                            set(x, 5, centerZ + dz, StationPalette.LIGHT_STRIP);
                        } else {
                            boolean isWindow = (ax % 3 != 0);
                            set(x, 3, centerZ + dz, (ax % 4 == 0) ? StationPalette.LIGHT_STRIP : StationPalette.TECH_PANEL);
                            set(x, 4, centerZ + dz, isWindow ? StationPalette.DOME_GLASS : StationPalette.TECH_TRIM);
                            set(x, 5, centerZ + dz, StationPalette.HULL_WHITE);
                        }
                        set(x, 6, centerZ + dz, StationPalette.QUARTZ_SLAB_BOTTOM);
                    } else if (edgeFloor) {
                        // 车厢内部沙发展位与靠窗空间
                        if (!isDoor && ax % 4 == 1) {
                            set(x, 3, centerZ + dz, StationPalette.whiteCouch(dz < 0 ? Direction.SOUTH : Direction.NORTH));
                        } else {
                            set(x, 3, centerZ + dz, StationPalette.AIR);
                        }
                        set(x, 4, centerZ + dz, StationPalette.AIR);
                        set(x, 5, centerZ + dz, StationPalette.AIR);
                        set(x, 6, centerZ + dz, StationPalette.TECH_PANEL);
                    } else {
                        // 中央走道 + 发光车顶灯带
                        set(x, 3, centerZ + dz, StationPalette.AIR);
                        set(x, 4, centerZ + dz, StationPalette.AIR);
                        set(x, 5, centerZ + dz, (dz == 0 && ax % 3 == 0) ? StationPalette.LIGHT_15 : StationPalette.AIR);
                        set(x, 6, centerZ + dz, (dz == 0) ? StationPalette.PEARLESCENT : StationPalette.PURE_WHITE);
                        set(x, 7, centerZ + dz, StationPalette.QUARTZ_SLAB_BOTTOM);
                    }
                }
            }
        }
    }

    private void buildCinemaHall() {
        int cx = 0;
        int cz = -52;
        buildPressurizedModule(cx, cz, 20, 13, 6, 12, false);

        // 1. 北墙 IMAX 黑色防反光回放银幕 (X ∈ [-11, +11], Y ∈ [1, 11], Z = -63)，留出 21×9 供 ReplayBoardService 绘制回放！
        fillBox(-12, 1, cz - 12, 12, 12, cz - 12, StationPalette.TECH_TRIM);
        fillBox(-10, 2, cz - 11, 10, 10, cz - 11, StationPalette.BLACK_MATTE);
        // 银幕四周边框发光框线
        for (int x = -11; x <= 11; x++) {
            set(x, 1, cz - 11, StationPalette.LIGHT_STRIP);
            set(x, 11, cz - 11, StationPalette.LIGHT_STRIP);
        }
        for (int y = 2; y <= 10; y++) {
            set(-11, y, cz - 11, StationPalette.LIGHT_STRIP);
            set(11, y, cz - 11, StationPalette.LIGHT_STRIP);
        }

        // 2. 修复后的 4 排整齐阶梯影院座椅（全部面向 NORTH 正对回放巨幕！）
        // 清理座椅区避免旧块干扰
        fillBox(-13, 1, cz - 5, 13, 8, cz + 7, StationPalette.AIR);
        for (int row = 0; row < 4; row++) {
            int tierZ = cz - 3 + row * 3; // -55, -52, -49, -46
            int tierTopY = row + 1;       // 1, 2, 3, 4
            for (int zOff = 0; zOff < 3; zOff++) {
                int z = tierZ + zOff;
                for (int x = -12; x <= 12; x++) {
                    int ax = Math.abs(x);
                    // 实心垫高台阶底座（直到 ry = 0）
                    for (int y = 1; y <= tierTopY; y++) {
                        set(x, y, z, (y == tierTopY && ax <= 2) ? StationPalette.PURE_WHITE : StationPalette.TECH_PANEL);
                    }
                    if (ax == 2) {
                        // 中央走廊两侧发光引导线
                        set(x, tierTopY, z, StationPalette.LIGHT_STRIP);
                    } else if (ax <= 1) {
                        // 中央整齐步梯（面向 NORTH 向上爬升，即 SOUTH 上去？从南门走入向北下坡，故台阶朝 SOUTH 使高处在南）
                        if (zOff == 2 && row < 3) {
                            set(x, tierTopY + 1, z, StationPalette.quartzStairs(Direction.SOUTH));
                        }
                    } else {
                        // 影院座位放置于每排中格 (zOff == 1)，楼梯朝向 SOUTH 即靠背在南、玩家面朝 NORTH 看巨幕！
                        if (zOff == 1) {
                            if (ax == 3 || ax == 12) {
                                set(x, tierTopY + 1, z, StationPalette.QUARTZ_SLAB_BOTTOM); // 排端扶手
                            } else {
                                set(x, tierTopY + 1, z, StationPalette.quartzStairs(Direction.SOUTH));
                            }
                        }
                    }
                }
            }
        }

        // 3. 银幕前控制台（右键播放 SRE 游戏回放）与南前厅接地传送阵
        addHoloScreen(0, 1, cz - 8, Direction.SOUTH,
                "✦ 星穹战局回放巨幕 · REPLAY IMAX ✦",
                "右键屏幕或下方终端 · 播放本局游戏完整回放",
                List.of("支持 /sre:replay_screen show station_cinema", "对局结束后亦会自动在本巨幕滚屏播放"),
                6.4f, 2.2f, 2.0f, HoloScreenBlockEntity.STYLE_CYAN_HUD, 0, "replay_show");

        addTerminal(5, 1, cz - 8, Direction.SOUTH, "游戏回放控制台", "右键在巨幕播放战局回放", "replay_show", 0x66E5FF);
        placeGroundedWarpPad(-6, 0, cz + 9, StationZone.CENTRAL_HALL, 1.8f, WarpPadBlockEntity.COLOR_CYAN);
    }

    private void buildArchives() {
        int cx = -64;
        int cz = -38;
        buildPressurizedModule(cx, cz, 14, 11, 4, 10, true);

        fillDisc(cx, 0, cz, 5, StationPalette.TECH_TRIM);
        fillRing(cx, 0, cz, 4, 5, StationPalette.LIGHT_STRIP);

        for (int dx = -10; dx <= 10; dx++) {
            if (Math.abs(dx) > 3) {
                for (int y = 1; y <= 6; y++) {
                    set(cx + dx, y, cz - 9, (y == 4) ? StationPalette.LIGHT_STRIP
                            : (dx % 3 == 0 ? StationPalette.TECH_TRIM : StationPalette.CHISELED_BOOKSHELF));
                }
            }
        }
        for (int sx : new int[]{-7, 7}) {
            for (int sz : new int[]{-3, 3}) {
                set(cx + sx, 1, cz + sz, StationPalette.BAR_TABLE);
                set(cx + sx, 2, cz + sz, StationPalette.END_ROD);
                set(cx + sx - 1, 1, cz + sz, StationPalette.BAR_STOOL);
                set(cx + sx + 1, 1, cz + sz, StationPalette.BAR_STOOL);
            }
        }

        addArmillary(cx, 1, cz, 1.45f, 3.0f, HoloArmillaryBlockEntity.MODE_ARCHIVE_GLOBE, "星象数字档案球");
        addHoloScreen(cx, 1, cz - 7, Direction.SOUTH,
                "星穹档案库 · ARCHIVES",
                "全服职业轮换池 & 数据图鉴",
                List.of("右键屏幕查阅职业轮换列表", "左侧终端可检索个人生涯统计"),
                5.0f, 2.5f, 2.2f, HoloScreenBlockEntity.STYLE_CYAN_HUD, 0, "roster");
        addTerminal(cx - 4, 1, cz - 6, Direction.SOUTH, "生涯档案终端", "查看玩家统计面板", "stats", 0x66E5FF);
        placeGroundedWarpPad(cx + 5, 0, cz + 6, StationZone.CENTRAL_HALL, 1.7f, WarpPadBlockEntity.COLOR_CYAN);
    }

    private void buildChessRoom() {
        int cx = 64;
        int cz = -38;
        buildPressurizedModule(cx, cz, 14, 11, 4, 10, true);

        fillDisc(cx, 0, cz, 5, StationPalette.TECH_TRIM);
        fillRing(cx, 0, cz, 4, 5, StationPalette.GOLD_TRIM);

        for (int sx : new int[]{-7, 7}) {
            for (int sz : new int[]{-4, 4}) {
                set(cx + sx, 1, cz + sz, StationPalette.BAR_TABLE);
                set(cx + sx, 2, cz + sz, StationPalette.END_ROD);
                set(cx + sx - 1, 1, cz + sz, StationPalette.BAR_STOOL);
                set(cx + sx + 1, 1, cz + sz, StationPalette.BAR_STOOL);
                set(cx + sx, 1, cz + sz - 1, StationPalette.BAR_STOOL);
                set(cx + sx, 1, cz + sz + 1, StationPalette.BAR_STOOL);
            }
        }

        addArmillary(cx, 1, cz, 1.45f, 3.2f, HoloArmillaryBlockEntity.MODE_CHANDELIER_HALO, "星芒光环吊灯");
        addHoloScreen(cx, 1, cz - 7, Direction.SOUTH,
                "星穹棋牌室 · LOUNGE & CHESS",
                "全景星空对弈与战术休整舱",
                List.of("现代光环对弈桌全天开放", "右键确认当前娱乐室状态"),
                5.0f, 2.5f, 2.2f, HoloScreenBlockEntity.STYLE_SILVER_SIGN, 0, "chess_hint");
        addTerminal(cx + 4, 1, cz - 6, Direction.SOUTH, "棋牌引导终端", "对弈规则与状态提示", "chess_hint", 0xFFE38C);
        placeGroundedWarpPad(cx - 5, 0, cz + 6, StationZone.CENTRAL_HALL, 1.7f, WarpPadBlockEntity.COLOR_CYAN);
    }

    private void buildTutorialZone() {
        int cx = -64;
        int cz = 0;
        buildPressurizedModule(cx, cz, 14, 11, 4, 10, true);

        fillDisc(cx, 0, cz, 5, StationPalette.DIORITE);
        fillRing(cx, 0, cz, 4, 5, StationPalette.LIGHT_STRIP);

        addHoloScreen(cx, 1, cz - 8, Direction.SOUTH,
                "教程区 · TRAINING & GUIDE",
                "新手快速上手 & 全站空间导览",
                List.of("1. 右键任意终端呼出对应功能", "2. 站在量子法阵潜行即可跨区跃迁", "3. 右键中央启程水晶开启对局"),
                9.2f, 4.2f, 3.2f, HoloScreenBlockEntity.STYLE_CYAN_HUD, 0, "tutorial_info");

        for (int x = -4; x <= 4; x++) {
            set(cx + x, 1, cz - 5, Math.abs(x) % 2 == 0 ? StationPalette.TECH_TRIM : StationPalette.TECH_PANEL);
            if (Math.abs(x) <= 2) {
                set(cx + x, 2, cz - 5, StationPalette.DOME_GLASS);
            }
        }
        buildBioPod(cx - 10, 1, cz - 4, true);

        addTerminal(cx - 3, 1, cz + 2, Direction.EAST, "新手教学终端", "点击打开全站传送目录", "tutorial_info", 0x66E5FF);
        addTerminal(cx + 3, 1, cz + 2, Direction.WEST, "职业轮换表", "查看本服可用职业池", "roster", 0x9EEBFF);
        placeGroundedWarpPad(cx, 0, cz + 6, StationZone.CENTRAL_HALL, 1.7f, WarpPadBlockEntity.COLOR_CYAN);
    }

    private void buildQuestsZone() {
        int cx = 64;
        int cz = 0;
        buildPressurizedModule(cx, cz, 14, 11, 4, 10, true);

        fillDisc(cx, 0, cz, 5, StationPalette.DIORITE);
        fillRing(cx, 0, cz, 4, 5, StationPalette.VIOLET_GLASS);

        addHoloScreen(cx, 1, cz - 8, Direction.SOUTH,
                "任务区 · MISSION CONTROL",
                "星穹通行证 · 每日委托与悬赏",
                List.of("右键屏幕开启通行证/阵营卡面板", "中央星图仪实时同步任务脉冲"),
                9.2f, 4.2f, 3.2f, HoloScreenBlockEntity.STYLE_VIOLET_WARP, 2, "progression");

        addArmillary(cx, 1, cz, 1.3f, 2.8f, HoloArmillaryBlockEntity.MODE_MISSION_SPHERE, "任务星图核心");
        buildBioPod(cx + 10, 1, cz - 4, false);
        addTerminal(cx - 4, 1, cz + 3, Direction.EAST, "通行证与任务", "查看每日任务与阵营卡", "progression", 0x9B7BFF);
        addTerminal(cx + 4, 1, cz + 3, Direction.WEST, "生涯统计台", "查看战绩与积分", "stats", 0x66E5FF);
        placeGroundedWarpPad(cx, 0, cz + 6, StationZone.CENTRAL_HALL, 1.7f, WarpPadBlockEntity.COLOR_VIOLET);
    }

    private void buildLounge() {
        int cx = -64;
        int cz = 38;
        buildPressurizedModule(cx, cz, 14, 11, 4, 10, true);

        fillBox(cx - 6, 1, cz - 4, cx + 6, 1, cz + 4, StationPalette.LIGHT_GRAY_CARPET);
        fillBox(cx - 3, 1, cz - 2, cx + 3, 1, cz + 2, StationPalette.WHITE_CARPET);

        for (int sx : new int[]{-5, 5}) {
            set(cx + sx, 1, cz, StationPalette.COFFEE_TABLE);
            set(cx + sx, 2, cz, StationPalette.END_ROD);
            set(cx + sx, 1, cz - 2, StationPalette.whiteCouch(Direction.SOUTH));
            set(cx + sx, 1, cz + 2, StationPalette.whiteCouch(Direction.NORTH));
        }
        buildBioPod(cx - 10, 1, cz - 5, true);
        buildBioPod(cx - 10, 1, cz + 5, false);

        addHoloScreen(cx, 1, cz - 7, Direction.SOUTH,
                "星穹休息区 · ASTRAL LOUNGE",
                "全景太空观景与重力舒缓舱",
                List.of("右键屏幕开启重力舒缓恢复", "左侧玻璃生态舱全自动循环供氧"),
                5.2f, 2.5f, 2.2f, HoloScreenBlockEntity.STYLE_SILVER_SIGN, 0, "lounge_relax");
        addTerminal(cx, 1, cz + 6, Direction.NORTH, "舒缓场控制台", "开启恢复与缓降氛围场", "lounge_relax", 0xB8F5FF);
        placeGroundedWarpPad(cx + 8, 0, cz - 5, StationZone.CENTRAL_HALL, 1.6f, WarpPadBlockEntity.COLOR_SILVER);
    }

    private void buildShop() {
        int cx = -32;
        int cz = 38;
        buildPressurizedModule(cx, cz, 12, 10, 3, 9, true);

        fillBox(cx - 6, 0, cz - 5, cx + 6, 0, cz + 5, StationPalette.PURE_WHITE);
        fillRing(cx, 0, cz, 4, 5, StationPalette.LIGHT_STRIP);

        for (int x = -7; x <= 7; x++) {
            set(cx + x, 1, cz - 6, StationPalette.TECH_TRIM);
            set(cx + x, 2, cz - 6, StationPalette.DOME_GLASS);
            set(cx + x, 3, cz - 6, (x % 2 == 0) ? StationPalette.PEARLESCENT : StationPalette.TECH_PANEL);
            if (Math.abs(x) <= 5) {
                set(cx + x, 1, cz - 3, StationPalette.TECH_PANEL);
            }
        }

        addHoloScreen(cx, 1, cz - 5, Direction.SOUTH,
                "兑换商店 · STAR EXCHANGE",
                "外观皮肤 · 场外行囊 · 道具兑换",
                List.of("右键屏幕打开皮肤管理界面", "下方 3 台终端分别对应不同服务"),
                5.4f, 2.5f, 3.2f, HoloScreenBlockEntity.STYLE_CYAN_HUD, 0, "skins");

        addTerminal(cx - 4, 1, cz - 2, Direction.SOUTH, "皮肤兑换台", "打开列车外观管理", "skins", 0x66E5FF);
        addTerminal(cx, 1, cz - 2, Direction.SOUTH, "星穹行囊台", "打开场外背包与阵营卡", "backpack", 0xFFE38C);
        addTerminal(cx + 4, 1, cz - 2, Direction.SOUTH, "战绩兑换台", "查看个人统计数据", "stats", 0x99F0FF);
    }

    private void buildDining() {
        int cx = 32;
        int cz = 38;
        buildPressurizedModule(cx, cz, 12, 10, 3, 9, true);

        fillBox(cx - 6, 0, cz - 5, cx + 6, 0, cz + 5, StationPalette.PURE_WHITE);
        fillRing(cx, 0, cz, 4, 5, StationPalette.LIGHT_STRIP);

        for (int x = -6; x <= 6; x++) {
            set(cx + x, 1, cz - 6, StationPalette.TECH_TRIM);
            set(cx + x, 2, cz - 6, StationPalette.QUARTZ_SLAB_BOTTOM);
            set(cx + x, 3, cz - 7, (x % 2 == 0) ? StationPalette.PEARLESCENT : StationPalette.DOME_GLASS);
            if (Math.abs(x) % 2 == 0 && Math.abs(x) <= 5) {
                set(cx + x, 1, cz - 4, StationPalette.BAR_STOOL);
            }
        }
        for (int tx : new int[]{-5, 5}) {
            set(cx + tx, 1, cz + 4, StationPalette.BAR_TABLE);
            set(cx + tx, 2, cz + 4, StationPalette.END_ROD);
            set(cx + tx - 1, 1, cz + 4, StationPalette.BAR_STOOL);
            set(cx + tx + 1, 1, cz + 4, StationPalette.BAR_STOOL);
        }

        addHoloScreen(cx, 1, cz - 7, Direction.SOUTH,
                "星穹餐饮区 · GALAXY BISTRO",
                "能量特调饮品 & 航行补给站",
                List.of("右键屏幕获取「液态星云拿铁」", "回复饱食度并获得短时移速加成"),
                5.4f, 2.5f, 3.4f, HoloScreenBlockEntity.STYLE_SILVER_SIGN, 0, "dining_serve");
        addTerminal(cx - 2, 1, cz - 5, Direction.SOUTH, "自动调饮机", "点击领取星穹能量特调", "dining_serve", 0xFFE38C);
        addTerminal(cx + 2, 1, cz - 5, Direction.SOUTH, "星际菜单终端", "查看全站服务分布", "directory", 0x66E5FF);
    }

    /**
     * 东南角替换为「游戏管理室 / GAME MANAGEMENT」（原传送舱位置）。
     */
    private void buildGameManagementRoom() {
        int cx = 64;
        int cz = 38;
        buildPressurizedModule(cx, cz, 14, 11, 4, 10, true);

        fillDisc(cx, 0, cz, 6, StationPalette.TECH_PANEL);
        fillRing(cx, 0, cz, 5, 6, StationPalette.LIGHT_STRIP);

        // 主控操作台底座弧形条带
        for (int x = -8; x <= 8; x++) {
            set(cx + x, 1, cz - 6, Math.abs(x) % 2 == 0 ? StationPalette.TECH_TRIM : StationPalette.TECH_PANEL);
        }

        // 游戏管理总览全息屏
        addHoloScreen(cx, 1, cz - 7, Direction.SOUTH,
                "✦ 游戏管理室 · GAME CONTROL ✦",
                "管理员集中调控中枢 & 参战开关",
                List.of("前排终端：地图投票 · 职业池管理 · 自动开局", "后排终端：强制停局 · 局数重置 · 参战切换"),
                8.2f, 3.2f, 3.3f, HoloScreenBlockEntity.STYLE_CYAN_HUD, 0, "gm_votemap");

        // 6 台高集成度游戏管理控制终端
        addTerminal(cx - 6, 1, cz - 4, Direction.SOUTH, "开启地图投票", "执行 /tmm:votemap (OP)", "gm_votemap", 0x66E5FF);
        addTerminal(cx - 2, 1, cz - 4, Direction.SOUTH, "职业轮换管理", "打开管理员职业池配置 (OP)", "gm_roster_admin", 0x8F75FF);
        addTerminal(cx + 2, 1, cz - 4, Direction.SOUTH, "自动开局开关", "切换 15s 自动倒计时 (OP)", "gm_autostart", 0x66FFB8);
        addTerminal(cx + 6, 1, cz - 4, Direction.SOUTH, "终止当前对局", "执行 /tmm:stop (OP)", "gm_stop", 0xFF7B7B);

        addTerminal(cx - 4, 1, cz + 4, Direction.NORTH, "重置下局参数", "执行 /tmm:round reset (OP)", "gm_round_reset", 0xFFE38C);
        addTerminal(cx + 4, 1, cz + 4, Direction.NORTH, "参战状态切换", "所有玩家可切换参与/观战", "gm_participate", 0x66E5FF);

        // 严密接地返回中央大厅的传送阵
        placeGroundedWarpPad(cx, 0, cz + 5, StationZone.CENTRAL_HALL, 1.8f, WarpPadBlockEntity.COLOR_CYAN);
    }

    private void buildOrbitalSpaceBackground() {
        for (int deg = -8; deg <= 188; deg++) {
            double rad = Math.toRadians(deg);
            int rx = (int) Math.round(Math.cos(rad) * 94);
            int rz = 64 - (int) Math.round(Math.sin(rad) * 128);
            if (rz > 64) {
                continue;
            }
            for (int dx = -1; dx <= 1; dx++) {
                set(rx + dx, -1, rz, StationPalette.TECH_TRIM);
                set(rx + dx, 0, rz, dx == 0 ? StationPalette.LIGHT_STRIP : StationPalette.TECH_PANEL);
            }
            set(rx, 1, rz, StationPalette.RAIL);
            if (deg % 14 == 0) {
                set(rx, 2, rz, StationPalette.END_ROD);
            }
        }

        for (int deg = 12; deg <= 168; deg++) {
            double rad = Math.toRadians(deg);
            int rx = (int) Math.round(Math.cos(rad) * 48);
            int ry = 8 + (int) Math.round(Math.sin(rad) * 30);
            int rz = -74;
            fillBox(rx - 1, ry - 1, rz - 1, rx + 1, ry + 1, rz + 1,
                    deg % 9 == 0 ? StationPalette.LIGHT_STRIP : StationPalette.TECH_PANEL);
        }

        int mx = -86, my = 22, mz = -64, mr = 10;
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

        int sx = 88, sy = 22, sz = -64, sr = 5;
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
    }
}
