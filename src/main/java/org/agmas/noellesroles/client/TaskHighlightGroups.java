package org.agmas.noellesroles.client;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;

import java.awt.Color;
import java.util.ArrayDeque;
import java.util.Map;

final class TaskHighlightGroups {
    private static final Direction[] DIRECTIONS = Direction.values();

    record Highlight(int type, Color color, AABB bounds) {
    }

    @FunctionalInterface
    interface GroupConsumer {
        void accept(BlockPos origin, Color color, AABB bounds);
    }

    /** 合并可见的面相邻任务点；不同颜色的任务状态仍各自绘制。消耗传入的候选表。 */
    static void merge(Map<BlockPos, Highlight> visible, GroupConsumer consumer) {
        var pending = new ArrayDeque<BlockPos>();
        while (!visible.isEmpty()) {
            var first = visible.entrySet().iterator();
            var entry = first.next();
            BlockPos origin = entry.getKey();
            Highlight highlight = entry.getValue();
            first.remove();
            AABB bounds = highlight.bounds();
            pending.add(origin);
            while (!pending.isEmpty()) {
                BlockPos pos = pending.remove();
                for (Direction direction : DIRECTIONS) {
                    BlockPos neighbor = pos.relative(direction);
                    Highlight next = visible.get(neighbor);
                    if (next == null || next.type() != highlight.type() || !next.color().equals(highlight.color())) {
                        continue;
                    }
                    visible.remove(neighbor);
                    pending.add(neighbor);
                    bounds = bounds.minmax(next.bounds().move(neighbor.getX() - origin.getX(),
                            neighbor.getY() - origin.getY(), neighbor.getZ() - origin.getZ()));
                }
            }
            consumer.accept(origin, highlight.color(), bounds);
        }
    }
}
