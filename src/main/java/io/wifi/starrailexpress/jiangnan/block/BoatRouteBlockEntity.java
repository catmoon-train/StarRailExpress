package io.wifi.starrailexpress.jiangnan.block;

import io.wifi.starrailexpress.jiangnan.JiangnanBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 航线方块的方块实体。
 *
 * <p>
 * 只有「起点」方块（{@link #isAnchor()}）会保存整条航线：{@link #path} 里存的是
 * <b>相对起点方块</b>的整数偏移，而不是世界坐标。这样整张地图从复制模板区粘贴到
 * 粘贴区、或者换一个地图包原点时，航线会跟着方块一起偏移，不需要重新绑定。
 * </p>
 *
 * <p>
 * 其它航线方块只是「标记点」，本身不存数据；它们的作用是让地图制作者按顺序右键
 * 铺出航线的形状，绑定工具会把每次点击换算成相对偏移写进起点方块。
 * </p>
 */
public class BoatRouteBlockEntity extends BlockEntity {
    /**
     * 航点的高度补偿：航线方块放在水面方块（可含水）时，方块上方就是水面，
     * 船的原点在方块 Y 坐标 +0.55 的位置刚好浮在水面上，与江南镇水面高度一致。
     */
    public static final double WAYPOINT_Y_OFFSET = 0.55D;

    private static final String TAG_ANCHOR = "Anchor";
    private static final String TAG_FINISHED = "Finished";
    private static final String TAG_PATH = "Path";

    /** 本方块是否是某条航线的起点（只有起点保存航线数据）。 */
    private boolean anchor;
    /** 航线是否已经用「蹲下右键终点」收尾（收尾后才会计入生成）。 */
    private boolean finished;
    /** 相对起点方块的航点偏移，第 0 项恒为 (0,0,0)。 */
    private final List<BlockPos> path = new ArrayList<>();

    public BoatRouteBlockEntity(BlockPos pos, BlockState state) {
        super(JiangnanBlocks.BOAT_ROUTE_BE, pos, state);
    }

    /** 本方块是否是航线起点。 */
    public boolean isAnchor() {
        return anchor;
    }

    /** 航线是否已经收尾。 */
    public boolean isFinished() {
        return finished;
    }

    /** 相对起点方块的航点偏移（只读）。 */
    public List<BlockPos> getPath() {
        return Collections.unmodifiableList(path);
    }

    /** 把本方块设为航线起点：清空旧航线，写入第 0 个航点 (0,0,0)。 */
    public void beginRoute() {
        anchor = true;
        finished = false;
        path.clear();
        path.add(BlockPos.ZERO);
        setChanged();
    }

    /** 清空航线（取消绑定）。 */
    public void clearRoute() {
        anchor = false;
        finished = false;
        path.clear();
        setChanged();
    }

    /**
     * 把世界坐标里的某个航线方块追加为一个航点。
     *
     * @param worldPos 被右键的航线方块的世界坐标
     * @return 是否真的追加成功（最后一项重复时会返回 {@code false}）
     */
    public boolean appendRoutePoint(BlockPos worldPos) {
        if (!anchor || worldPos == null) {
            return false;
        }
        BlockPos relative = worldPos.subtract(worldPosition);
        if (!path.isEmpty() && path.getLast().equals(relative)) {
            return false;
        }
        path.add(relative.immutable());
        setChanged();
        return true;
    }

    /** 结束绑定：标记航线已收尾。 */
    public void finishRoute() {
        finished = true;
        setChanged();
    }

    /** 航线是否可用于生成船（已收尾且至少两个航点）。 */
    public boolean isSailable() {
        return anchor && finished && path.size() >= 2;
    }

    /** 把相对航点换算成世界坐标的航点（已加入船体高度补偿）。 */
    public List<Vec3> worldWaypoints() {
        List<Vec3> points = new ArrayList<>(path.size());
        for (BlockPos offset : path) {
            points.add(new Vec3(
                    this.worldPosition.getX() + offset.getX() + 0.5D,
                    this.worldPosition.getY() + offset.getY() + WAYPOINT_Y_OFFSET,
                    this.worldPosition.getZ() + offset.getZ() + 0.5D));
        }
        return points;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putBoolean(TAG_ANCHOR, anchor);
        tag.putBoolean(TAG_FINISHED, finished);
        ListTag list = new ListTag();
        for (BlockPos offset : path) {
            CompoundTag entry = new CompoundTag();
            entry.putInt("x", offset.getX());
            entry.putInt("y", offset.getY());
            entry.putInt("z", offset.getZ());
            list.add(entry);
        }
        tag.put(TAG_PATH, list);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        anchor = tag.getBoolean(TAG_ANCHOR);
        finished = tag.getBoolean(TAG_FINISHED);
        path.clear();
        ListTag list = tag.getList(TAG_PATH, Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            path.add(new BlockPos(entry.getInt("x"), entry.getInt("y"), entry.getInt("z")));
        }
    }
}
