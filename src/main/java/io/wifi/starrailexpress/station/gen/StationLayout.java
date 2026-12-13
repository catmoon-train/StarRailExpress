package io.wifi.starrailexpress.station.gen;
import io.wifi.utils.SreI18n;

import io.wifi.starrailexpress.index.TMMBlocks;
import io.wifi.starrailexpress.station.StationBlocks;
import io.wifi.starrailexpress.station.block.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import org.agmas.noellesroles.content.block.DevilRouletteTable;
import org.agmas.noellesroles.content.block.LotteryMachineBlock;
import org.agmas.noellesroles.content.block.VendingMachinesBlock;
import org.agmas.noellesroles.content.block.scene.TrainTimetableBlock;
import org.agmas.noellesroles.content.block.scene.TreadmillMachineBlock;
import org.agmas.noellesroles.content.block.scene.WeightliftingBenchBlock;
import org.agmas.noellesroles.init.ModBlocks;
import org.agmas.noellesroles.init.ModSceneBlocks;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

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
                set(x, -1, z, StationPalette.ANTHRACITE);

                if (aw == halfW) {
                    set(x, 0, z, StationPalette.TECH_TRIM);
                    set(x, 1, z, StationPalette.ANTHRACITE);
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
                        floor = mainTube ? StationPalette.ANTHRACITE_TILES : StationPalette.TECH_TRIM;
                    } else if (aw == 0) {
                        floor = mainTube ? (Math.abs(p) % 4 == 0 ? StationPalette.GOLD_TRIM : StationPalette.SLATE_BLUE)
                                : StationPalette.SLATE_BLUE;
                    } else {
                        floor = (aw % 2 == 0) ? StationPalette.HULL_WHITE : StationPalette.TECH_PANEL;
                    }
                    set(x, 0, z, floor);

                    int localH = (aw == halfW - 1) ? roofH : roofH + 1;
                    for (int y = 1; y < localH; y++) {
                        set(x, y, z, (aw == 0 && y == localH - 1 && Math.abs(p) % 5 == 0)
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

    private void buildPressurizedModule(int cx, int cz, int halfW, int halfD, int chamfer, int wallH, boolean panoramicSide) {
        buildThemedModule(cx, cz, halfW, halfD, chamfer, wallH, panoramicSide,
                StationPalette.HULL_WHITE, StationPalette.SLATE_BLUE, StationPalette.LIGHT_STRIP);
    }

    private void buildThemedModule(int cx, int cz, int halfW, int halfD, int chamfer, int wallH, boolean panoramicSide,
                                   BlockState floorBase, BlockState floorAccent, BlockState trimAccent) {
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
                set(cx + dx, -1, cz + dz, StationPalette.ANTHRACITE);

                if (onWall) {
                    boolean cornerFrame = (ax >= halfW - 1 && az >= halfD - chamfer)
                            || (az >= halfD - 1 && ax >= halfW - chamfer);
                    set(cx + dx, 0, cz + dz, StationPalette.TECH_TRIM);
                    for (int y = 1; y <= wallH; y++) {
                        if (cornerFrame) {
                            set(cx + dx, y, cz + dz, (y == 4 || y == wallH - 1) ? trimAccent : StationPalette.TECH_TRIM);
                        } else if (y == 1) {
                            set(cx + dx, y, cz + dz, StationPalette.ANTHRACITE);
                        } else if (y == wallH) {
                            set(cx + dx, y, cz + dz, StationPalette.TECH_TRIM);
                        } else if (panoramicSide && y >= 2 && y <= wallH - 2 && (Math.abs(dx + dz) % 4 != 0)) {
                            set(cx + dx, y, cz + dz, StationPalette.DOME_GLASS);
                        } else {
                            set(cx + dx, y, cz + dz, (y == wallH - 1) ? trimAccent : StationPalette.TECH_PANEL);
                        }
                    }
                    set(cx + dx, wallH + 1, cz + dz, StationPalette.TECH_PANEL);
                } else {
                    boolean outerBand = (ax == halfW - 1 || az == halfD - 1 || ax + az == halfW + halfD - chamfer - 1);
                    boolean rimStrip = (ax == halfW - 2 || az == halfD - 2 || ax + az == halfW + halfD - chamfer - 3);
                    if (outerBand) {
                        set(cx + dx, 0, cz + dz, StationPalette.ANTHRACITE_TILES);
                    } else if (rimStrip) {
                        set(cx + dx, 0, cz + dz, trimAccent);
                    } else if (((dx + dz) & 3) == 0) {
                        set(cx + dx, 0, cz + dz, floorAccent);
                    } else {
                        set(cx + dx, 0, cz + dz, floorBase);
                    }

                    boolean tier2 = (ax <= halfW - 3 && az <= halfD - 3 && ax + az <= halfW + halfD - chamfer - 5);
                    boolean innerSkylight = (ax <= halfW - 5 && az <= halfD - 5 && ax + az <= halfW + halfD - chamfer - 8);
                    int ceilingY = innerSkylight ? wallH + 3 : (tier2 ? wallH + 2 : wallH + 1);

                    for (int y = 1; y < ceilingY; y++) {
                        if (y == ceilingY - 1 && Math.abs(dx) % 5 == 0 && Math.abs(dz) % 5 == 0) {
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
                        set(cx + dx, ceilingY, cz + dz, cove ? trimAccent : StationPalette.TECH_PANEL);
                    } else {
                        set(cx + dx, ceilingY, cz + dz, StationPalette.TECH_TRIM);
                    }
                }
            }
        }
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
                set(x, 0, z, edge ? StationPalette.WARM_BRASS : StationPalette.HULL_WHITE);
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
                    set(rx, ry + 3, rz, StationPalette.VERDANT_LIGHT);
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
        addHoloScreen(rx, ry, rz, facing, title, subtitle, lines, width, height, offsetY, style, channel, action, "");
    }

    private void addHoloScreen(int rx, int ry, int rz, Direction facing,
                               String title, String subtitle, List<String> lines,
                               float width, float height, float offsetY,
                               int style, int channel, String action, String infoSource) {
        set(rx, ry, rz, StationBlocks.HOLO_SCREEN.defaultBlockState()
                .setValue(HoloScreenBlock.FACING, facing));
        entitySetups.add(new EntitySetup(rx, ry, rz, (origin, pos, entity) -> {
            if (entity instanceof HoloScreenBlockEntity be) {
                be.configure(title, subtitle, lines, width, height, offsetY, style, channel, action, infoSource);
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

    private void placeGroundedWarpPad(int rx, int floorY, int rz, StationZone destination, float radius, int colorMode) {
        prepareWarpBase(rx, floorY, rz);
        set(rx, floorY + 1, rz, StationBlocks.WARP_PAD.defaultBlockState());
        entitySetups.add(new EntitySetup(rx, floorY + 1, rz, (origin, pos, entity) -> {
            if (entity instanceof WarpPadBlockEntity be) {
                be.configureSingle(destination.displayName, destination.resolveTarget(origin),
                        destination.yaw, radius, colorMode);
            }
        }));
    }

    private void placeMultiZoneWarpPad(int rx, int floorY, int rz, int initialZoneIndex, float radius, int colorMode) {
        prepareWarpBase(rx, floorY, rz);
        set(rx, floorY + 1, rz, StationBlocks.WARP_PAD.defaultBlockState());
        entitySetups.add(new EntitySetup(rx, floorY + 1, rz, (origin, pos, entity) -> {
            if (entity instanceof WarpPadBlockEntity be) {
                be.configureMultiZone(origin, initialZoneIndex, radius, colorMode);
            }
        }));
    }

    private void prepareWarpBase(int rx, int floorY, int rz) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                boolean corner = Math.abs(dx) == 1 && Math.abs(dz) == 1;
                boolean center = (dx == 0 && dz == 0);
                set(rx + dx, floorY, rz + dz, center ? StationPalette.LIGHT_STRIP
                        : (corner ? StationPalette.TECH_TRIM : StationPalette.ANTHRACITE));
                set(rx + dx, floorY + 1, rz + dz, StationPalette.AIR);
                set(rx + dx, floorY + 2, rz + dz, StationPalette.AIR);
            }
        }
    }

    private void addStartCrystal(int rx, int floorY, int rz, String command, String label, String sublabel) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                boolean corner = Math.abs(dx) == 1 && Math.abs(dz) == 1;
                boolean center = (dx == 0 && dz == 0);
                set(rx + dx, floorY, rz + dz, center ? StationPalette.GOLD_TRIM
                        : (corner ? StationPalette.TECH_TRIM : StationPalette.WARM_BRASS));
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

    // 多方块必须显式写入所有部件，因为分片放置使用 setBlock 不会触发 setPlacedBy
    private void placeDevilRouletteSet(int cx, int floorY, int cz, Direction facing) {
        for (DevilRouletteTable.TablePart part : DevilRouletteTable.TablePart.values()) {
            int dx = switch (part) {
                case NORTH_WEST, WEST, SOUTH_WEST -> -1;
                case NORTH, CENTER, SOUTH -> 0;
                case NORTH_EAST, EAST, SOUTH_EAST -> 1;
            };
            int dz = switch (part) {
                case NORTH_WEST, NORTH, NORTH_EAST -> -1;
                case WEST, CENTER, EAST -> 0;
                case SOUTH_WEST, SOUTH, SOUTH_EAST -> 1;
            };
            set(cx + dx, floorY, cz + dz, StationPalette.ANTHRACITE_TILES);
            set(cx + dx, floorY + 1, cz + dz, ModBlocks.DEVIL_ROULETTE_TABLE.defaultBlockState()
                    .setValue(DevilRouletteTable.FACING, facing)
                    .setValue(DevilRouletteTable.PART, part));
        }
        int sx = facing.getStepX() * 2;
        int sz = facing.getStepZ() * 2;
        set(cx + sx, floorY + 1, cz + sz, StationPalette.redLeatherCouch(facing.getOpposite()));
        set(cx - sx, floorY + 1, cz - sz, StationPalette.brownLeatherCouch(facing));
    }

    private void placeLotteryMachine(int rx, int floorY, int rz, Direction facing) {
        BlockState base = ModBlocks.LOTTERY_MACHINE_BLOCK.defaultBlockState()
                .setValue(LotteryMachineBlock.FACING, facing);
        set(rx, floorY + 1, rz, base.setValue(LotteryMachineBlock.HALF, DoubleBlockHalf.LOWER));
        set(rx, floorY + 2, rz, base.setValue(LotteryMachineBlock.HALF, DoubleBlockHalf.UPPER));
    }

    private void placeVendingMachine(int rx, int floorY, int rz, Direction facing) {
        BlockState base = ModBlocks.VENDING_MACHINES_BLOCK.defaultBlockState()
                .setValue(VendingMachinesBlock.FACING, facing);
        set(rx, floorY + 1, rz, base.setValue(VendingMachinesBlock.HALF, DoubleBlockHalf.LOWER));
        set(rx, floorY + 2, rz, base.setValue(VendingMachinesBlock.HALF, DoubleBlockHalf.UPPER));
    }

    private void placeTrainTimetable(int anchorX, int anchorY, int anchorZ, Direction facing) {
        for (int part = 0; part < 6; part++) {
            BlockPos off = TrainTimetableBlock.partOffset(facing, part);
            set(anchorX + off.getX(), anchorY + off.getY(), anchorZ + off.getZ(),
                    ModSceneBlocks.TRAIN_TIMETABLE.defaultBlockState()
                            .setValue(TrainTimetableBlock.FACING, facing)
                            .setValue(TrainTimetableBlock.PART, part));
        }
    }

    private void placeTreadmill(int footX, int floorY, int footZ, Direction facing) {
        BlockState base = ModSceneBlocks.TREADMILL.defaultBlockState().setValue(TreadmillMachineBlock.FACING, facing);
        set(footX, floorY + 1, footZ, base.setValue(TreadmillMachineBlock.PART, BedPart.FOOT));
        set(footX + facing.getStepX(), floorY + 1, footZ + facing.getStepZ(),
                base.setValue(TreadmillMachineBlock.PART, BedPart.HEAD));
    }

    private void placeWeightliftingBench(int footX, int floorY, int footZ, Direction facing) {
        BlockState base = ModSceneBlocks.WEIGHTLIFTING_BENCH.defaultBlockState()
                .setValue(WeightliftingBenchBlock.FACING, facing);
        set(footX, floorY + 1, footZ, base.setValue(WeightliftingBenchBlock.PART, BedPart.FOOT));
        set(footX + facing.getStepX(), floorY + 1, footZ + facing.getStepZ(),
                base.setValue(WeightliftingBenchBlock.PART, BedPart.HEAD));
    }

    // ==================== 主构建流程 ====================

    private void generateAll() {
        buildOrthogonalTubeNetwork();

        buildCentralDomeHall();
        buildMainEntranceAtrium();
        buildTrainHangarAndTrain();
        buildCinemaHall();

        buildArchives();
        buildChessRoom();
        buildTutorialZone();
        buildQuestsZone();
        buildLounge();
        buildShop();
        buildDining();
        buildGameManagementRoom();

        carveAllAirlocks();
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

        for (int y = -3; y <= -1; y++) {
            fillDisc(cx, y, cz, R, y == -3 ? StationPalette.TECH_TRIM : StationPalette.ANTHRACITE);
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
                    tile = StationPalette.ANTHRACITE_TILES;
                } else if (ad == 20 || ad == 13) {
                    tile = StationPalette.SLATE_BLUE;
                } else if (ad == 10) {
                    tile = StationPalette.WARM_BRASS;
                } else if (spoke && ad >= 9) {
                    tile = StationPalette.LIGHT_STRIP;
                } else if (((dx / 2 + dz / 2) & 1) == 0) {
                    tile = StationPalette.TECH_PANEL;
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

        fillDisc(cx, 1, cz, 8, StationPalette.SLATE_BLUE);
        fillRing(cx, 1, cz, 7, 8, StationPalette.ANTHRACITE_TILES);
        fillRing(cx, 1, cz, 9, 9, StationPalette.WHITE_HULL_SLAB_BOTTOM);
        fillDisc(cx, 2, cz, 4, StationPalette.TECH_PANEL);
        fillRing(cx, 2, cz, 3, 4, StationPalette.GOLD_TRIM);
        fillDisc(cx, 3, cz, 2, StationPalette.TECH_TRIM);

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
                        set(dx, y, dz, StationPalette.ANTHRACITE);
                    } else {
                        set(dx, y, dz, StationPalette.DOME_GLASS);
                    }
                }
            }
        }
        for (int i = 0; i < 8; i++) {
            double ang = Math.toRadians(22.5 + i * 45.0);
            int sx = (int) Math.round(Math.cos(ang) * (R + 1));
            int sz = (int) Math.round(Math.sin(ang) * (R + 1));
            buildSpire(sx, sz, 1, 16);
        }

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
        for (int gx = -18; gx <= 18; gx += 6) {
            for (int gz = -18; gz <= 18; gz += 6) {
                if (gx * gx + gz * gz <= 21 * 21) {
                    set(gx, 6, gz, StationPalette.LIGHT_15);
                }
            }
        }

        addArmillary(0, 4, 0, 3.8f, 9.2f, HoloArmillaryBlockEntity.MODE_CENTRAL_ARMILLARY,
                SreI18n.tr("sre.auto.e8e567b9ad93"));

        addStartCrystal(0, 1, 12, "sre:station startvote",
                SreI18n.tr("sre.auto.c5236cbbd4f5"),
                SreI18n.tr("sre.auto.61f2eaaa0731"));

        buildBioPod(-19, 1, -19, true);
        buildBioPod(19, 1, -19, false);
        buildBioPod(-19, 1, 19, false);
        buildBioPod(19, 1, 19, true);

        placeGroundedWarpPad(-13, 0, -13, StationZone.ARCHIVES, 1.9f, WarpPadBlockEntity.COLOR_CYAN);
        placeGroundedWarpPad(13, 0, -13, StationZone.CHESS_ROOM, 1.9f, WarpPadBlockEntity.COLOR_GOLD);
        placeGroundedWarpPad(-13, 0, 13, StationZone.SHOP, 1.9f, WarpPadBlockEntity.COLOR_SILVER);
        placeGroundedWarpPad(13, 0, 13, StationZone.GAME_MANAGEMENT, 1.9f, WarpPadBlockEntity.COLOR_VIOLET);

        // 全站 12 区自由选址主跃迁阵
        placeMultiZoneWarpPad(-10, 0, 18, StationZone.CINEMA.ordinal(), 1.9f, WarpPadBlockEntity.COLOR_CYAN);
        placeMultiZoneWarpPad(10, 0, 18, StationZone.TRAIN_PLATFORM.ordinal(), 1.9f, WarpPadBlockEntity.COLOR_GOLD);

        // 实时战局总览大屏
        addHoloScreen(0, 1, -15, Direction.SOUTH,
                SreI18n.tr("sre.auto.179b03d528b6"),
                SreI18n.tr("sre.auto.6f9d709f73a9"),
                List.of("正在同步服务器在线与模式状态..."),
                7.2f, 3.2f, 2.8f, HoloScreenBlockEntity.STYLE_CYAN_HUD, 0, "directory", "hub_overview");

        addTerminal(-4, 1, 14, Direction.SOUTH, SreI18n.tr("sre.auto.76d4b14ccb5c"), SreI18n.tr("sre.auto.caee4aa3a945"), "mode_vote", 0xFFD984);
        addTerminal(4, 1, 14, Direction.SOUTH, SreI18n.tr("sre.auto.8b72965cc987"), SreI18n.tr("sre.auto.9852cdc684da"), "gm_participate", 0x7CEBFF);
        addTerminal(-7, 1, 16, Direction.SOUTH, SreI18n.tr("sre.auto.bcebea397efc"), SreI18n.tr("sre.auto.ff1a8916a98f"), "directory", 0x66E5FF);
        addTerminal(7, 1, 16, Direction.SOUTH, SreI18n.tr("sre.auto.5862598a0de4"), SreI18n.tr("sre.auto.92e8dd202cfd"), "match_records", 0x9EEBFF);
    }

    private void buildMainEntranceAtrium() {
        int cz = 38;
        buildThemedModule(0, cz, 13, 9, 3, 10, true,
                StationPalette.HULL_WHITE, StationPalette.SLATE_BLUE, StationPalette.LIGHT_STRIP);

        fillBox(-4, 0, 30, 4, 0, 46, StationPalette.TECH_PANEL);
        fillBox(-5, 0, 30, -5, 0, 46, StationPalette.WARM_BRASS);
        fillBox(5, 0, 30, 5, 0, 46, StationPalette.WARM_BRASS);
        for (int side : new int[]{-7, 7}) {
            buildSpire(side, cz - 2, 1, 13);
        }

        addHoloScreen(0, 1, cz - 5, Direction.SOUTH,
                SreI18n.tr("sre.auto.7caa4142c848"),
                SreI18n.tr("sre.auto.6f9d709f73a9"),
                List.of("欢迎登临星穹空间站 · 前方直达启程水晶"),
                8.8f, 3.4f, 4.6f, HoloScreenBlockEntity.STYLE_AMBER_GOLD, 0, "directory", "hub_overview");

        addTerminal(-5, 1, cz + 3, Direction.SOUTH, SreI18n.tr("sre.auto.42f67cf2dca8"), SreI18n.tr("sre.auto.6c9ae6148ce0"), "directory", 0x66E5FF);
        addTerminal(5, 1, cz + 3, Direction.SOUTH, SreI18n.tr("sre.auto.49d2eff6e823"), SreI18n.tr("sre.auto.eabd9f652623"), "newspaper_guide", 0xFFE38C);
        addTerminal(-8, 1, cz + 2, Direction.SOUTH, SreI18n.tr("sre.auto.f21fc2b627ac"), SreI18n.tr("sre.auto.62b3888491c0"), "gm_participate", 0x78F0C4);
        addTerminal(8, 1, cz + 2, Direction.SOUTH, SreI18n.tr("sre.auto.42e8b2a25a7e"), SreI18n.tr("sre.auto.931e6ad446ef"), "match_records", 0xA3F4FF);
    }

    private void buildTrainHangarAndTrain() {
        for (int x = -94; x <= 94; x++) {
            for (int z = 53; z <= 70; z++) {
                set(x, -3, z, StationPalette.TECH_TRIM);
                set(x, -2, z, StationPalette.ANDESITE);
                set(x, -1, z, StationPalette.ANTHRACITE);
                if (z >= 59) {
                    set(x, 0, z, (z == 64) ? StationPalette.DEEPSLATE : StationPalette.ANDESITE);
                } else {
                    BlockState top = (z == 58) ? StationPalette.WARM_BRASS
                            : (z == 53 ? StationPalette.TECH_TRIM : StationPalette.TECH_PANEL);
                    set(x, 0, z, top);
                }
            }
            set(x, 1, 64, StationPalette.RAIL);
        }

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
        buildSpire(-58, 53, 1, 14);
        buildSpire(58, 53, 1, 14);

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

        buildLuxuryStarTrain(-48, 48, 64);

        // 月台实时列车与地图池总览大屏（避开 (0,1,56) 传送落点）
        addHoloScreen(0, 1, 54, Direction.SOUTH,
                SreI18n.tr("sre.auto.612aa1dfacef"),
                SreI18n.tr("sre.auto.234b8d685641"),
                List.of("正在读取可用候选地图与当前模式..."),
                6.8f, 3.0f, 3.0f, HoloScreenBlockEntity.STYLE_CYAN_HUD, 0, "train_info", "map_catalog");

        // 3x2 列车时刻表与自动售货机
        placeTrainTimetable(-10, 3, 54, Direction.SOUTH);
        placeVendingMachine(14, 0, 54, Direction.SOUTH);

        addTerminal(-15, 1, 56, Direction.SOUTH, SreI18n.tr("sre.auto.fd60cd8abfe3"), SreI18n.tr("sre.auto.2c5728020dba"), "map_intro", 0x66E5FF);
        addTerminal(-6, 1, 56, Direction.SOUTH, SreI18n.tr("sre.auto.2ff6b9f64982"), SreI18n.tr("sre.auto.e6b120d8a1b6"), "map_rotation", 0x8CE8FF);
        addTerminal(6, 1, 56, Direction.SOUTH, SreI18n.tr("sre.auto.ec4818032c5b"), SreI18n.tr("sre.auto.43aa2fa16d38"), "train_info", 0xFFE38C);
        placeGroundedWarpPad(10, 0, 56, StationZone.CENTRAL_HALL, 1.8f, WarpPadBlockEntity.COLOR_CYAN);
    }

    private void buildLuxuryStarTrain(int startX, int endX, int centerZ) {
        for (int x = startX; x <= endX; x++) {
            int ax = Math.abs(x);
            boolean isNose = ax >= 36;
            boolean isCoupler = (ax == 16 || ax == 17 || ax == 35);
            Direction outDir = x >= 0 ? Direction.EAST : Direction.WEST;
            Direction inDir = outDir.getOpposite();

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
                set(x, 2, centerZ, StationPalette.ANTHRACITE);
                continue;
            }

            if (isNose) {
                int dist = ax - 36;
                int halfW = dist >= 10 ? 1 : (dist >= 6 ? 2 : 3);
                int topY = dist >= 11 ? 3 : (dist >= 8 ? 4 : (dist >= 4 ? 5 : 6));
                for (int dz = -halfW; dz <= halfW; dz++) {
                    boolean side = Math.abs(dz) == halfW;
                    set(x, 2, centerZ + dz, StationPalette.TECH_TRIM);
                    for (int y = 3; y <= topY; y++) {
                        if (dist >= 11 && y == 3 && Math.abs(dz) <= 1) {
                            set(x, y, centerZ + dz, dz == 0 ? StationPalette.OCHRE_LIGHT : StationPalette.LIGHT_STRIP);
                        } else if (y == 3 && side) {
                            set(x, y, centerZ + dz, StationPalette.WARM_BRASS);
                        } else if (y == 4 && dist >= 4 && dist <= 9) {
                            set(x, y, centerZ + dz, StationPalette.TINTED_GLASS);
                        } else if (y == topY && dist >= 3) {
                            set(x, y, centerZ + dz, dist % 2 == 0
                                    ? StationPalette.anthraciteStairs(inDir) : StationPalette.ANTHRACITE_SLAB_BOTTOM);
                        } else {
                            set(x, y, centerZ + dz, side ? StationPalette.TECH_PANEL : StationPalette.TECH_TRIM);
                        }
                    }
                }
            } else {
                boolean isDoor = (ax == 3 || ax == 4 || ax == 22 || ax == 23);
                for (int dz = -3; dz <= 3; dz++) {
                    int adz = Math.abs(dz);
                    boolean outerWall = (adz == 3);
                    boolean edgeFloor = (adz == 2);

                    set(x, 2, centerZ + dz, outerWall ? StationPalette.TECH_TRIM
                            : (dz == 0 ? StationPalette.BLUE_CARPET : StationPalette.EBONY_HERRINGBONE));

                    if (outerWall) {
                        if (isDoor && dz == -3) {
                            set(x, 3, centerZ + dz, StationPalette.AIR);
                            set(x, 4, centerZ + dz, StationPalette.AIR);
                            set(x, 5, centerZ + dz, StationPalette.LIGHT_STRIP);
                        } else {
                            boolean isWindow = (ax % 3 != 0);
                            set(x, 3, centerZ + dz, (ax % 4 == 0) ? StationPalette.WARM_BRASS : StationPalette.ANTHRACITE);
                            set(x, 4, centerZ + dz, isWindow ? StationPalette.DOME_GLASS : StationPalette.TECH_TRIM);
                            set(x, 5, centerZ + dz, StationPalette.HULL_WHITE);
                        }
                        set(x, 6, centerZ + dz, StationPalette.ANTHRACITE_SLAB_BOTTOM);
                    } else if (edgeFloor) {
                        if (!isDoor && ax % 4 == 1) {
                            BlockState seat = (x >= 0)
                                    ? StationPalette.blueCouch(dz < 0 ? Direction.SOUTH : Direction.NORTH)
                                    : StationPalette.beigeLeatherCouch(dz < 0 ? Direction.SOUTH : Direction.NORTH);
                            set(x, 3, centerZ + dz, seat);
                        } else if (!isDoor && ax % 4 == 2) {
                            set(x, 3, centerZ + dz, StationPalette.COFFEE_TABLE);
                        } else {
                            set(x, 3, centerZ + dz, StationPalette.AIR);
                        }
                        set(x, 4, centerZ + dz, StationPalette.AIR);
                        set(x, 5, centerZ + dz, StationPalette.AIR);
                        set(x, 6, centerZ + dz, StationPalette.TECH_PANEL);
                    } else {
                        set(x, 3, centerZ + dz, StationPalette.AIR);
                        set(x, 4, centerZ + dz, StationPalette.AIR);
                        set(x, 5, centerZ + dz, (dz == 0 && ax % 3 == 0) ? StationPalette.LIGHT_15 : StationPalette.AIR);
                        set(x, 6, centerZ + dz, (dz == 0) ? StationPalette.OCHRE_LIGHT : StationPalette.TECH_PANEL);
                        set(x, 7, centerZ + dz, StationPalette.WHITE_HULL_SLAB_BOTTOM);
                    }
                }
            }
        }
        // 列车内互动终端
        addTerminal(0, 3, centerZ + 1, Direction.NORTH, SreI18n.tr("sre.auto.ce66e601ab9a"), SreI18n.tr("sre.auto.3d62cfb5ea68"), "newspaper_lore", 0xFFE38C);
        addTerminal(-19, 3, centerZ + 1, Direction.NORTH, SreI18n.tr("sre.auto.98351edddb87"), SreI18n.tr("sre.auto.5f7413570d04"), "map_intro", 0x66E5FF);
    }

    private void buildCinemaHall() {
        int cx = 0;
        int cz = -52;
        buildThemedModule(cx, cz, 20, 13, 6, 12, false,
                StationPalette.ANTHRACITE_TILES, StationPalette.SLATE_BLUE, StationPalette.WARM_BRASS);

        fillBox(-12, 1, cz - 12, 12, 12, cz - 12, StationPalette.TECH_TRIM);
        fillBox(-10, 2, cz - 11, 10, 10, cz - 11, StationPalette.BLACK_MATTE);
        for (int x = -11; x <= 11; x++) {
            set(x, 1, cz - 11, StationPalette.WARM_BRASS);
            set(x, 11, cz - 11, StationPalette.LIGHT_STRIP);
        }
        for (int y = 2; y <= 10; y++) {
            set(-11, y, cz - 11, StationPalette.LIGHT_STRIP);
            set(11, y, cz - 11, StationPalette.LIGHT_STRIP);
        }

        fillBox(-13, 1, cz - 5, 13, 8, cz + 7, StationPalette.AIR);
        for (int row = 0; row < 4; row++) {
            int tierZ = cz - 3 + row * 3;
            int tierTopY = row + 1;
            for (int zOff = 0; zOff < 3; zOff++) {
                int z = tierZ + zOff;
                for (int x = -12; x <= 12; x++) {
                    int ax = Math.abs(x);
                    for (int y = 1; y <= tierTopY; y++) {
                        set(x, y, z, (y == tierTopY && ax <= 1) ? StationPalette.ANTHRACITE : StationPalette.TECH_TRIM);
                    }
                    if (ax == 2) {
                        set(x, tierTopY, z, (zOff == 1) ? StationPalette.OCHRE_LIGHT : StationPalette.WARM_BRASS);
                    } else if (ax <= 1) {
                        if (zOff == 2 && row < 3) {
                            set(x, tierTopY + 1, z, StationPalette.anthraciteStairs(Direction.SOUTH));
                        } else {
                            set(x, tierTopY + 1, z, StationPalette.RED_CARPET);
                        }
                    } else {
                        if (zOff == 1) {
                            if (ax == 3 || ax == 12) {
                                set(x, tierTopY + 1, z, StationPalette.ANTHRACITE_SLAB_BOTTOM);
                            } else {
                                set(x, tierTopY + 1, z, StationPalette.redLeatherCouch(Direction.SOUTH));
                            }
                        }
                    }
                }
            }
        }

        addHoloScreen(0, 1, cz - 8, Direction.SOUTH,
                SreI18n.tr("sre.auto.60eb28662416"),
                SreI18n.tr("sre.auto.6c988575345e"),
                List.of("右键屏幕重播本局回放 · 对局结束亦会自动播放"),
                6.8f, 2.6f, 2.0f, HoloScreenBlockEntity.STYLE_AMBER_GOLD, 0, "replay_show", "last_match");

        addTerminal(6, 1, cz - 8, Direction.SOUTH, SreI18n.tr("sre.auto.1cc152d62309"), SreI18n.tr("sre.auto.0b57105482b7"), "replay_show", 0x66E5FF);
        addTerminal(9, 1, cz - 8, Direction.SOUTH, SreI18n.tr("sre.auto.bece1cac21a6"), SreI18n.tr("sre.auto.b4f685ec6264"), "replay_clear", 0xFF9F7A);
        addTerminal(-6, 1, cz - 8, Direction.SOUTH, SreI18n.tr("sre.auto.fd1fb7963653"), SreI18n.tr("sre.auto.b6254ee761ab"), "match_records", 0xFFE38C);
        placeGroundedWarpPad(-8, 0, cz + 9, StationZone.CENTRAL_HALL, 1.8f, WarpPadBlockEntity.COLOR_CYAN);
    }

    private void buildArchives() {
        int cx = -64;
        int cz = -38;
        buildThemedModule(cx, cz, 14, 11, 4, 10, true,
                StationPalette.SLATE_BLUE, StationPalette.EBONY_HERRINGBONE, StationPalette.LIGHT_STRIP);

        fillDisc(cx, 0, cz, 5, StationPalette.ANTHRACITE_TILES);
        fillRing(cx, 0, cz, 4, 5, StationPalette.WARM_BRASS);

        for (int dx = -10; dx <= 10; dx++) {
            if (Math.abs(dx) > 3) {
                for (int y = 1; y <= 6; y++) {
                    set(cx + dx, y, cz - 9, (y == 4) ? StationPalette.LIGHT_STRIP
                            : (dx % 3 == 0 ? StationPalette.EBONY_BOOKSHELF : StationPalette.CHISELED_BOOKSHELF));
                }
            }
        }
        for (int sx : new int[]{-8, 8}) {
            set(cx + sx, 1, cz, StationPalette.COFFEE_TABLE);
            set(cx + sx, 2, cz, StationPalette.END_ROD);
            set(cx + sx, 1, cz - 2, StationPalette.greenCouch(Direction.SOUTH));
            set(cx + sx, 1, cz + 2, StationPalette.greenCouch(Direction.NORTH));
        }

        addArmillary(cx, 1, cz, 1.45f, 3.3f, HoloArmillaryBlockEntity.MODE_ARCHIVE_GLOBE, SreI18n.tr("sre.auto.2d8d6ccb17ba"));
        addHoloScreen(cx, 1, cz - 7, Direction.SOUTH,
                SreI18n.tr("sre.auto.1bec5a1827bb"),
                SreI18n.tr("sre.auto.f715cbf2cba2"),
                List.of("正在读取全服职业与修饰符统计..."),
                6.2f, 2.8f, 2.5f, HoloScreenBlockEntity.STYLE_CYAN_HUD, 0, "roster", "roster_summary");

        addTerminal(cx - 5, 1, cz - 6, Direction.SOUTH, SreI18n.tr("sre.auto.dade4185d185"), SreI18n.tr("sre.auto.c36d11116f70"), "role_intro", 0x66E5FF);
        addTerminal(cx + 5, 1, cz - 6, Direction.SOUTH, SreI18n.tr("sre.auto.d014b0716d8a"), SreI18n.tr("sre.auto.50cf527ecc32"), "match_records", 0xFFE38C);
        addTerminal(cx - 5, 1, cz + 6, Direction.NORTH, SreI18n.tr("sre.auto.69bde32ea28d"), SreI18n.tr("sre.auto.2c0655e6f4ca"), "stats", 0x7CEBFF);
        addTerminal(cx + 5, 1, cz + 6, Direction.NORTH, SreI18n.tr("sre.auto.db59f8a7dcd5"), SreI18n.tr("sre.auto.f63c32281cb2"), "roster", 0xA8F2FF);
        placeGroundedWarpPad(cx + 9, 0, cz + 6, StationZone.CENTRAL_HALL, 1.7f, WarpPadBlockEntity.COLOR_CYAN);
    }

    private void buildChessRoom() {
        int cx = 64;
        int cz = -38;
        buildThemedModule(cx, cz, 14, 11, 4, 10, true,
                StationPalette.EBONY_HERRINGBONE, StationPalette.ANTHRACITE_TILES, StationPalette.WARM_BRASS);

        fillDisc(cx, 0, cz, 4, StationPalette.ANTHRACITE_TILES);
        fillRing(cx, 0, cz, 3, 4, StationPalette.GOLD_TRIM);

        // 东西对称 2 套完整可交互「恶魔轮盘赌桌」+ 南北对战座椅
        placeDevilRouletteSet(cx - 7, 0, cz, Direction.SOUTH);
        placeDevilRouletteSet(cx + 7, 0, cz, Direction.SOUTH);
        // 抽奖机
        placeLotteryMachine(cx - 8, 0, cz - 7, Direction.SOUTH);

        addArmillary(cx, 1, cz, 1.35f, 3.5f, HoloArmillaryBlockEntity.MODE_CHANDELIER_HALO, SreI18n.tr("sre.auto.6ab2ef0425df"));
        addHoloScreen(cx, 1, cz - 7, Direction.SOUTH,
                SreI18n.tr("sre.auto.cbb566e2507e"),
                SreI18n.tr("sre.auto.d4655b1d4a55"),
                List.of("坐上两侧座椅后右键赌桌中心即可开始对局", SreI18n.tr("sre.auto.934774dba075")),
                5.8f, 2.6f, 2.3f, HoloScreenBlockEntity.STYLE_AMBER_GOLD, 0, "roulette_guide");

        addTerminal(cx + 5, 1, cz - 6, Direction.SOUTH, SreI18n.tr("sre.auto.6ce5a8c4713b"), SreI18n.tr("sre.auto.aa4f2a475c21"), "roulette_guide", 0xFFE38C);
        addTerminal(cx - 4, 1, cz - 6, Direction.SOUTH, SreI18n.tr("sre.auto.dafa8fe446e5"), SreI18n.tr("sre.auto.7a63483bac04"), "role_guess", 0xFFB088);
        placeGroundedWarpPad(cx - 6, 0, cz + 7, StationZone.CENTRAL_HALL, 1.7f, WarpPadBlockEntity.COLOR_GOLD);
    }

    private void buildTutorialZone() {
        int cx = -64;
        int cz = 0;
        buildThemedModule(cx, cz, 14, 11, 4, 10, true,
                StationPalette.TECH_PANEL, StationPalette.SLATE_BLUE, StationPalette.LIGHT_STRIP);

        fillDisc(cx, 0, cz, 4, StationPalette.SLATE_BLUE);
        fillRing(cx, 0, cz, 3, 4, StationPalette.LIGHT_STRIP);

        addHoloScreen(cx, 1, cz - 8, Direction.SOUTH,
                SreI18n.tr("sre.auto.a275108c2715"),
                SreI18n.tr("sre.auto.570cab8c4e1f"),
                List.of("1. 右键「全职业百科」可预览各角色机制与 Ponder 演示",
                        SreI18n.tr("sre.auto.2126174bbc77"),
                        SreI18n.tr("sre.auto.5668916de1ff")),
                9.2f, 4.0f, 3.2f, HoloScreenBlockEntity.STYLE_TEAL_MINT, 0, "role_intro");

        // 真实 3D 跑步机与举重小游戏卧推架
        placeTreadmill(cx - 8, 0, cz - 2, Direction.NORTH);
        placeWeightliftingBench(cx + 8, 0, cz - 2, Direction.NORTH);
        buildBioPod(cx - 10, 1, cz + 5, true);

        addTerminal(cx - 4, 1, cz - 3, Direction.SOUTH, SreI18n.tr("sre.auto.dade4185d185"), SreI18n.tr("sre.auto.d02093317c34"), "role_intro", 0x66E5FF);
        addTerminal(cx + 4, 1, cz - 3, Direction.SOUTH, SreI18n.tr("sre.auto.02fdc482bfd6"), SreI18n.tr("sre.auto.1530ddffdb79"), "newspaper_guide", 0xFFE38C);
        addTerminal(cx - 5, 1, cz + 2, Direction.EAST, SreI18n.tr("sre.auto.d47fad986e4a"), SreI18n.tr("sre.auto.6fd71d859a18"), "command_manual", 0x7FF5D4);
        addTerminal(cx + 5, 1, cz + 2, Direction.WEST, SreI18n.tr("sre.auto.db59f8a7dcd5"), SreI18n.tr("sre.auto.f63c32281cb2"), "roster", 0x9EEBFF);
        placeGroundedWarpPad(cx, 0, cz + 8, StationZone.CENTRAL_HALL, 1.7f, WarpPadBlockEntity.COLOR_CYAN);
    }

    private void buildQuestsZone() {
        int cx = 64;
        int cz = 0;
        buildThemedModule(cx, cz, 14, 11, 4, 10, true,
                StationPalette.SLATE_BLUE, StationPalette.ANTHRACITE_TILES, StationPalette.VIOLET_GLASS);

        fillDisc(cx, 0, cz, 5, StationPalette.ANTHRACITE_TILES);
        fillRing(cx, 0, cz, 4, 5, StationPalette.VIOLET_GLASS);

        addHoloScreen(cx, 1, cz - 8, Direction.SOUTH,
                SreI18n.tr("sre.auto.c436fe355337"),
                SreI18n.tr("sre.auto.7415d6908d83"),
                List.of("右键屏幕打开图形化通行证与任务领取界面", SreI18n.tr("sre.auto.2e670840a0c3")),
                9.0f, 3.8f, 3.2f, HoloScreenBlockEntity.STYLE_VIOLET_WARP, 2, "progression");

        addArmillary(cx, 1, cz, 1.3f, 2.9f, HoloArmillaryBlockEntity.MODE_MISSION_SPHERE, SreI18n.tr("sre.auto.d7b114c6c7da"));
        buildBioPod(cx + 10, 1, cz - 4, false);
        addTerminal(cx - 4, 1, cz + 3, Direction.EAST, SreI18n.tr("sre.auto.cf6d56481e7a"), SreI18n.tr("sre.auto.f3f45de6bc7f"), "progression", 0x9B7BFF);
        addTerminal(cx + 4, 1, cz + 3, Direction.WEST, SreI18n.tr("sre.auto.1406c4b68c59"), SreI18n.tr("sre.auto.2634c6aa70db"), "quest_summary", 0xFFD984);
        addTerminal(cx - 5, 1, cz - 4, Direction.SOUTH, SreI18n.tr("sre.auto.17ccf4bcc1ed"), SreI18n.tr("sre.auto.44ab46af6902"), "stats", 0x66E5FF);
        placeGroundedWarpPad(cx, 0, cz + 8, StationZone.CENTRAL_HALL, 1.7f, WarpPadBlockEntity.COLOR_VIOLET);
    }

    private void buildLounge() {
        int cx = -64;
        int cz = 38;
        buildThemedModule(cx, cz, 14, 11, 4, 10, true,
                StationPalette.WARM_KHAKI, StationPalette.HULL_WHITE, StationPalette.OCHRE_LIGHT);

        fillBox(cx - 6, 1, cz - 4, cx + 6, 1, cz + 4, StationPalette.CYAN_CARPET);
        fillBox(cx - 2, 1, cz - 4, cx + 2, 1, cz + 4, StationPalette.LIGHT_GRAY_CARPET);

        for (int sx : new int[]{-6, 6}) {
            set(cx + sx, 1, cz, StationPalette.COFFEE_TABLE);
            set(cx + sx, 2, cz, StationPalette.END_ROD);
            set(cx + sx, 1, cz - 2, StationPalette.beigeLeatherCouch(Direction.SOUTH));
            set(cx + sx, 1, cz + 2, StationPalette.blueCouch(Direction.NORTH));
        }
        buildBioPod(cx - 10, 1, cz - 5, true);
        buildBioPod(cx - 10, 1, cz + 5, false);

        addHoloScreen(cx, 1, cz - 7, Direction.SOUTH,
                SreI18n.tr("sre.auto.b51688b2107d"),
                SreI18n.tr("sre.auto.a83e540b4b0d"),
                List.of("右键屏幕或终端一键切换「零重力轻盈漂浮」", SreI18n.tr("sre.auto.44788e81856f")),
                6.0f, 2.6f, 2.3f, HoloScreenBlockEntity.STYLE_SILVER_SIGN, 0, "lounge_relax");

        addTerminal(cx - 4, 1, cz + 6, Direction.NORTH, SreI18n.tr("sre.auto.51830aac1d35"), SreI18n.tr("sre.auto.76b83eeb9af5"), "lounge_relax", 0xB8F5FF);
        addTerminal(cx, 1, cz + 6, Direction.NORTH, SreI18n.tr("sre.auto.852d3eeed344"), SreI18n.tr("sre.auto.73262dc68fd7"), "newspaper_lore", 0xFFE38C);
        addTerminal(cx + 4, 1, cz + 6, Direction.NORTH, SreI18n.tr("sre.auto.2cb96fdc6e19"), SreI18n.tr("sre.auto.7735ef50f4d4"), "client_settings", 0x9EEBFF);
        placeGroundedWarpPad(cx + 8, 0, cz - 5, StationZone.CENTRAL_HALL, 1.6f, WarpPadBlockEntity.COLOR_SILVER);
    }

    private void buildShop() {
        int cx = -32;
        int cz = 38;
        buildThemedModule(cx, cz, 12, 10, 3, 9, true,
                StationPalette.HULL_WHITE, StationPalette.WARM_BRASS, StationPalette.WARM_BRASS);

        fillBox(cx - 6, 0, cz - 5, cx + 6, 0, cz + 5, StationPalette.TECH_PANEL);
        fillRing(cx, 0, cz, 4, 5, StationPalette.WARM_BRASS);

        for (int x = -6; x <= 6; x++) {
            set(cx + x, 1, cz - 6, StationPalette.TECH_TRIM);
            set(cx + x, 2, cz - 6, StationPalette.DOME_GLASS);
            set(cx + x, 3, cz - 6, (x % 2 == 0) ? StationPalette.OCHRE_LIGHT : StationPalette.ANTHRACITE);
            if (Math.abs(x) <= 4) {
                set(cx + x, 1, cz - 3, StationPalette.ANTHRACITE);
            }
        }
        placeLotteryMachine(cx - 7, 0, cz - 5, Direction.SOUTH);
        placeVendingMachine(cx + 7, 0, cz - 5, Direction.SOUTH);

        addHoloScreen(cx, 1, cz - 5, Direction.SOUTH,
                SreI18n.tr("sre.auto.5a7bb629fde2"),
                SreI18n.tr("sre.auto.6dd1bc46b281"),
                List.of("两侧实装「星穹抽奖机」与「自动售货机」", SreI18n.tr("sre.auto.2373ffd664dc")),
                5.8f, 2.6f, 3.2f, HoloScreenBlockEntity.STYLE_AMBER_GOLD, 0, "skins");

        addTerminal(cx - 4, 1, cz - 2, Direction.SOUTH, SreI18n.tr("sre.auto.f8dbf94e772b"), SreI18n.tr("sre.auto.9bb63e1d2a2c"), "skins", 0x66E5FF);
        addTerminal(cx, 1, cz - 2, Direction.SOUTH, SreI18n.tr("sre.auto.eb205cbf8b00"), SreI18n.tr("sre.auto.444f3a09c4c0"), "backpack", 0xFFE38C);
        addTerminal(cx + 4, 1, cz - 2, Direction.SOUTH, SreI18n.tr("sre.auto.313940cf02dc"), SreI18n.tr("sre.auto.731195309bb3"), "wallet_info", 0x99F0FF);
    }

    private void buildDining() {
        int cx = 32;
        int cz = 38;
        buildThemedModule(cx, cz, 12, 10, 3, 9, true,
                StationPalette.WARM_KHAKI, StationPalette.EBONY_HERRINGBONE, StationPalette.OCHRE_LIGHT);

        fillBox(cx - 6, 0, cz - 5, cx + 6, 0, cz + 5, StationPalette.EBONY_HERRINGBONE);
        fillRing(cx, 0, cz, 4, 5, StationPalette.WARM_BRASS);

        for (int x = -6; x <= 6; x++) {
            set(cx + x, 1, cz - 6, StationPalette.EBONY_PLANKS);
            set(cx + x, 2, cz - 6, StationPalette.WHITE_HULL_SLAB_BOTTOM);
            set(cx + x, 3, cz - 7, (x % 2 == 0) ? StationPalette.OCHRE_LIGHT : StationPalette.DOME_GLASS);
            if (Math.abs(x) % 2 == 0 && Math.abs(x) <= 4) {
                set(cx + x, 1, cz - 4, StationPalette.BAR_STOOL);
            }
        }
        set(cx - 4, 2, cz - 6, TMMBlocks.FOOD_PLATTER.defaultBlockState());
        set(cx + 4, 2, cz - 6, TMMBlocks.DRINK_TRAY.defaultBlockState());
        placeVendingMachine(cx + 7, 0, cz - 5, Direction.SOUTH);

        for (int tx : new int[]{-6, 6}) {
            set(cx + tx, 1, cz + 4, StationPalette.BAR_TABLE);
            set(cx + tx, 2, cz + 4, StationPalette.END_ROD);
            set(cx + tx - 1, 1, cz + 4, StationPalette.BAR_STOOL);
            set(cx + tx + 1, 1, cz + 4, StationPalette.BAR_STOOL);
        }

        addHoloScreen(cx, 1, cz - 7, Direction.SOUTH,
                SreI18n.tr("sre.auto.daf89d9100b3"),
                SreI18n.tr("sre.auto.fa1da56de236"),
                List.of("右键领取特调饮品增益并附赠「星穹冰椰特饮🥥」", SreI18n.tr("sre.auto.dc8da110359c")),
                5.6f, 2.5f, 3.4f, HoloScreenBlockEntity.STYLE_AMBER_GOLD, 0, "dining_serve");

        addTerminal(cx - 2, 1, cz - 5, Direction.SOUTH, SreI18n.tr("sre.auto.aa8ae4dfe863"), SreI18n.tr("sre.auto.8100e444d77f"), "dining_serve", 0xFFE38C);
        addTerminal(cx + 2, 1, cz - 5, Direction.SOUTH, SreI18n.tr("sre.auto.852d3eeed344"), SreI18n.tr("sre.auto.6ac8387b633d"), "newspaper_lore", 0x66E5FF);
    }

    private void buildGameManagementRoom() {
        int cx = 64;
        int cz = 38;
        buildThemedModule(cx, cz, 14, 11, 4, 10, true,
                StationPalette.ANTHRACITE_TILES, StationPalette.SLATE_BLUE, StationPalette.LIGHT_STRIP);

        fillDisc(cx, 0, cz, 6, StationPalette.ANTHRACITE);
        fillRing(cx, 0, cz, 5, 6, StationPalette.LIGHT_STRIP);

        for (int x = -8; x <= 8; x++) {
            set(cx + x, 1, cz - 6, Math.abs(x) % 2 == 0 ? StationPalette.TECH_TRIM : StationPalette.ANTHRACITE);
        }

        addHoloScreen(cx, 1, cz - 7, Direction.SOUTH,
                SreI18n.tr("sre.auto.8ef8264b846e"),
                SreI18n.tr("sre.auto.22fa2b79b857"),
                List.of("正在同步投票、自动开局与轮换池状态..."),
                8.8f, 3.5f, 3.3f, HoloScreenBlockEntity.STYLE_CYAN_HUD, 0, "gm_panel", "game_control");

        // 前排控场终端：双段投票 / 直接地图投票 / 职业池投票 / 轮换随机刷新(78职/30修) / 轮换编辑
        addTerminal(cx - 7, 1, cz - 4, Direction.SOUTH, SreI18n.tr("sre.auto.7a8cbccb85a7"), SreI18n.tr("sre.auto.49454d3cb3c4"), "gm_mode_vote", 0xFFD984);
        addTerminal(cx - 4, 1, cz - 4, Direction.SOUTH, SreI18n.tr("sre.auto.2a50ff122fe8"), SreI18n.tr("sre.auto.ff7451df7e0e"), "gm_votemap", 0x66E5FF);
        addTerminal(cx - 1, 1, cz - 4, Direction.SOUTH, SreI18n.tr("sre.auto.9762e4518742"), SreI18n.tr("sre.auto.7089731c35bf"), "gm_pool_vote", 0xA88BFF);
        addTerminal(cx + 2, 1, cz - 4, Direction.SOUTH, SreI18n.tr("sre.auto.c84bef89889d"), SreI18n.tr("sre.auto.5a1e55090cab"), "gm_roster_random", 0x66FFB8);
        addTerminal(cx + 5, 1, cz - 4, Direction.SOUTH, SreI18n.tr("sre.auto.ee458974645f"), SreI18n.tr("sre.auto.f590685465b0"), "gm_roster_admin", 0x8F75FF);
        addTerminal(cx + 8, 1, cz - 4, Direction.SOUTH, SreI18n.tr("sre.auto.b5dfa172b06e"), SreI18n.tr("sre.auto.d30f7d492a9a"), "gm_roster_toggle", 0x7FE3FF);

        // 后排控场终端：图形管理面板 / 自动开局 / 投票暂停开关 / 终止对局 / 参战切换
        addTerminal(cx - 7, 1, cz + 4, Direction.NORTH, SreI18n.tr("sre.auto.c712eefe4288"), SreI18n.tr("sre.auto.dcececba6822"), "gm_panel", 0x66E5FF);
        addTerminal(cx - 4, 1, cz + 4, Direction.NORTH, SreI18n.tr("sre.auto.1afce32f1b8f"), SreI18n.tr("sre.auto.fe5efd17ce82"), "gm_autostart", 0x66FFB8);
        addTerminal(cx - 1, 1, cz + 4, Direction.NORTH, SreI18n.tr("sre.auto.b557f04cce35"), SreI18n.tr("sre.auto.8bdc6996cf97"), "gm_vote_pause_toggle", 0xFFE38C);
        addTerminal(cx + 3, 1, cz + 4, Direction.NORTH, SreI18n.tr("sre.auto.9ba9afc3ebbe"), SreI18n.tr("sre.auto.279f1f49e8d1"), "gm_stop", 0xFF7B7B);
        addTerminal(cx + 6, 1, cz + 4, Direction.NORTH, SreI18n.tr("sre.auto.8b72965cc987"), SreI18n.tr("sre.auto.6d8df59cdd4a"), "gm_participate", 0x99F0FF);

        placeGroundedWarpPad(cx, 0, cz + 7, StationZone.CENTRAL_HALL, 1.8f, WarpPadBlockEntity.COLOR_CYAN);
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
                set(rx + dx, 0, rz, dx == 0 ? StationPalette.LIGHT_STRIP : StationPalette.ANTHRACITE);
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
                    deg % 9 == 0 ? StationPalette.WARM_BRASS : StationPalette.TECH_TRIM);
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
            set(rx, ry, rz, a % 30 == 0 ? StationPalette.OCHRE_LIGHT : StationPalette.WHITE_PANE);
        }
    }
}
