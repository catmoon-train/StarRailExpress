package org.agmas.noellesroles.client;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.Test;

import java.awt.Color;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TaskHighlightGroupsTest {
    private static final AABB UNIT = new AABB(0, 0, 0, 1, 1, 1);
    private static final TaskHighlightGroups.Highlight GREEN = new TaskHighlightGroups.Highlight(1, Color.GREEN, UNIT);

    @Test
    void mergesTransitiveHorizontalAndVerticalNeighbors() {
        assertEquals(java.util.List.of(new AABB(0, 0, 0, 2, 2, 1)), merge(Map.of(
                BlockPos.ZERO, GREEN, new BlockPos(1, 0, 0), GREEN, new BlockPos(1, 1, 0), GREEN)));
    }

    @Test
    void keepsDiagonalNeighborsDifferentTypesAndDifferentStatesSeparate() {
        var boxes = merge(Map.of(BlockPos.ZERO, GREEN,
                new BlockPos(1, 1, 0), GREEN,
                new BlockPos(0, 0, 1), new TaskHighlightGroups.Highlight(2, Color.GREEN, UNIT),
                new BlockPos(-1, 0, 0), new TaskHighlightGroups.Highlight(1, Color.RED, UNIT)));
        assertEquals(4, boxes.size());
    }

    private static ArrayList<AABB> merge(Map<BlockPos, TaskHighlightGroups.Highlight> visible) {
        var result = new ArrayList<AABB>();
        TaskHighlightGroups.merge(new LinkedHashMap<>(visible), (origin, color, bounds) ->
                result.add(bounds.move(origin.getX(), origin.getY(), origin.getZ())));
        return result;
    }
}
