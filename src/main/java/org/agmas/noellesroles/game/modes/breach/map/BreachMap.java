package org.agmas.noellesroles.game.modes.breach.map;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

import static org.agmas.noellesroles.game.modes.breach.map.MapZone.*;

/** 服务端主线程使用。光幕和圣障只回收本局记录的临时方块。 */
public final class BreachMap {
    private static final Block WARD = Blocks.PRISMARINE_BRICKS;

    public static Runnable placeWard(ServerLevel level, List<BlockPos> cells) {
        BreachData data = BreachData.get(level);
        if (data.active.isEmpty() || cells.isEmpty() || cells.size() > 21) return null;
        for (BlockPos pos : cells) {
            if (!data.active.getFirst().covers(pos) || !level.hasChunkAt(pos) || !level.isEmptyBlock(pos)
                    || !level.getEntities(null, new AABB(pos)).isEmpty()) return null;
        }
        List<BlockPos> placed = new ArrayList<>();
        for (BlockPos pos : cells) {
            if (!level.setBlock(pos, WARD.defaultBlockState(), FLAGS)) {
                removeWard(level, data, placed);
                return null;
            }
            placed.add(pos);
            data.wards.add(pos);
            data.setDirty();
        }
        return () -> removeWard(level, data, placed);
    }

    private static void removeWard(ServerLevel level, BreachData data, List<BlockPos> cells) {
        for (BlockPos pos : cells) {
            if (!data.wards.contains(pos)) continue;
            if (level.getBlockState(pos).is(WARD) && level.getBlockEntity(pos) == null
                    && !level.setBlock(pos, Blocks.AIR.defaultBlockState(), FLAGS)) continue;
            data.wards.remove(pos);
            data.setDirty();
        }
    }
    static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    private static final Block GLASS = Blocks.LIGHT_BLUE_STAINED_GLASS;
    private final ServerLevel world;
    private final List<MapZone> zones;
    private final MapZone[] regions = new MapZone[CURTAIN];
    private final List<Vec3> attackers, defenders;
    private final TerminalDeployment deployment;

    public static void register() {
        BreachCommands.register();
    }

    public static BreachMap load(ServerLevel level) {
        List<MapZone> active = BreachData.get(level).active;
        if (active.isEmpty()) return null;
        try {
            return new BreachMap(level, active);
        } catch (IllegalArgumentException invalid) {
            return null;
        }
    }

    BreachMap(ServerLevel level, List<MapZone> layout) {
        world = level;
        zones = List.copyOf(layout);
        validate(level, zones);
        BreachData data = BreachData.get(level);
        for (MapZone z : zones) {
            if (z.type() == CURTAIN) {
                for (BlockPos p : BlockPos.betweenClosed(z.min(), z.max())) {
                    if (!empty(level, p) && !(data.placed.contains(p) && level.getBlockState(p).is(GLASS)))
                        throw new IllegalArgumentException("光幕有障碍：" + p.toShortString());
                }
            } else if (z.type() != WALL) regions[z.type()] = z;
        }
        attackers = stands(regions[ATTACK]);
        defenders = stands(regions[DEFENSE]);
        stands(regions[A]);
        stands(regions[B]);
        deployment = TerminalDeployment.from(zones);
    }

    static boolean empty(ServerLevel level, BlockPos p) {
        return level.getBlockState(p).is(Blocks.AIR) && level.getBlockEntity(p) == null;
    }

    /** 区域以脚部为准。每列只取最低可站格，优先相隔两格的槽位，再补其余。 */
    private List<Vec3> stands(MapZone z) {
        List<Vec3> slots = new ArrayList<>(), extra = new ArrayList<>();
        for (int k = z.min().getZ(); k <= z.max().getZ(); k++) {
            for (int x = z.min().getX(); x <= z.max().getX(); x++) {
                for (int y = z.min().getY(); y <= z.max().getY(); y++) {
                    BlockPos feet = new BlockPos(x, y, k);
                    if (!regions[BOUNDS].covers(feet.above()) || !empty(world, feet) || !empty(world, feet.above())) continue;
                    BlockPos floor = feet.below();
                    var state = world.getBlockState(floor);
                    if (!state.isCollisionShapeFullBlock(world, floor) || !state.getFluidState().isEmpty()
                            || state.is(Blocks.MAGMA_BLOCK) || state.is(Blocks.CACTUS)) continue;
                    boolean spaced = ((x - z.min().getX()) % 2 == 0 && (k - z.min().getZ()) % 2 == 0);
                    (spaced ? slots : extra).add(Vec3.atBottomCenterOf(feet));
                    break;
                }
            }
        }
        // 两端均从购买区中心向外分配，避免按世界 Z 排序让南侧先贴门、北侧先贴后墙。
        if (z.type() == ATTACK || z.type() == DEFENSE) {
            double cx = (z.min().getX() + z.max().getX() + 1) / 2.0;
            double cz = (z.min().getZ() + z.max().getZ() + 1) / 2.0;
            slots.sort(java.util.Comparator.comparingDouble(p -> p.distanceToSqr(cx, p.y, cz)));
        }
        slots.addAll(extra);
        if (slots.isEmpty()) throw new IllegalArgumentException("没有安全落脚格：" + z);
        return slots;
    }

    /** 在大厅中线前方选一个已验证可落脚的空位，而非直接放在首个出生槽。 */
    public Vec3 coreSpawn() {
        Vec3 nearGate = attackers.getFirst().add(0, 0, -4);
        return attackers.stream().min(java.util.Comparator.comparingDouble(p -> p.distanceToSqr(nearGate)))
                .orElseThrow();
    }

    public Vec3 spawn(boolean attack, int slot) {
        List<Vec3> slots = attack ? attackers : defenders;
        return slots.get(Math.floorMod(slot, slots.size()));
    }

    public boolean inBuy(boolean attack, Vec3 p) {
        return regions[attack ? ATTACK : DEFENSE].contains(p);
    }

    /** 匹配浮港悬城与保留部署区的旧版完整分区，含命令生成的平移版本。 */
    public boolean isBuiltinTerminal() {
        return deployment != null;
    }

    public boolean inDeployment(boolean attack, Vec3 p) {
        return deployment == null ? inBuy(attack, p) : deployment.contains(attack, p);
    }

    /** A大、A小、中路、B小、B大；返回世界坐标，矩形包括两端。 */
    public List<int[]> callouts() {
        return deployment == null ? List.of() : deployment.callouts();
    }

    public int[] heightRange() {
        return new int[]{regions[BOUNDS].min().getY(), regions[BOUNDS].max().getY()};
    }

    public boolean contains(Vec3 p) {
        return regions[BOUNDS].contains(p);
    }
    /** 只有水平投影落在边界内；地图点选再由逐层扫描决定实际高度。 */
    public boolean containsColumn(double x, double z) {
        var bounds = zones.getFirst();
        return bounds.type() == BOUNDS && x >= bounds.min().getX() && x < bounds.max().getX() + 1.0
                && z >= bounds.min().getZ() && z < bounds.max().getZ() + 1.0;
    }

    public int site(Vec3 p) {
        return regions[A].contains(p) ? 1 : regions[B].contains(p) ? 2 : 0;
    }

    public List<int[]> radar() {
        return zones.stream().map(MapZone::radar).toList();
    }

    public void curtains(ServerLevel level, boolean closed) {
        if (level != world) return;
        BreachData data = BreachData.get(level);
        if (!zones.equals(data.active)) return;
        if (!closed) {
            open(level, data);
            return;
        }
        for (MapZone z : zones) {
            if (z.type() != CURTAIN) continue;
            for (BlockPos p : BlockPos.betweenClosed(z.min(), z.max())) {
                if (!legal(level, p) || !empty(level, p) || !level.getEntities(null, new AABB(p)).isEmpty()) continue;
                BlockPos pos = p.immutable();
                if (level.setBlock(pos, GLASS.defaultBlockState(), FLAGS)) {
                    data.placed.add(pos);
                    data.setDirty();
                }
            }
        }
    }

    /** 即使出生区已被破坏，管理员仍可以撤回上次成功放置且材质未变的玻璃。 */
    static void open(ServerLevel level, BreachData data) {
        removeWard(level, data, List.copyOf(data.wards));
        var it = data.placed.iterator();
        while (it.hasNext()) {
            BlockPos p = it.next();
            if (level.isOutsideBuildHeight(p)) continue;
            if (level.getBlockState(p).is(GLASS) && level.getBlockEntity(p) == null
                    && !level.setBlock(p, Blocks.AIR.defaultBlockState(), FLAGS)) continue;
            it.remove();
            data.setDirty();
        }
    }
}
