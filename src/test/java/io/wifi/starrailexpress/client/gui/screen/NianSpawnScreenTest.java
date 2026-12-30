package io.wifi.starrailexpress.client.gui.screen;

import com.mojang.blaze3d.platform.InputConstants;
import io.wifi.starrailexpress.client.gui.screen.NianSpawnScreen.Box;
import io.wifi.starrailexpress.client.gui.screen.NianSpawnScreen.Layout;
import io.wifi.starrailexpress.client.gui.screen.NianSpawnScreen.Point;
import io.wifi.starrailexpress.client.gui.screen.NianSpawnScreen.Terrain;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class NianSpawnScreenTest {
    private static final Layout SMALL = Layout.compute(320, 240);
    private static final Terrain MAP = new Terrain(-80, -6, 80, 6, (g, x, y, w, h) -> {});
    private final List<Integer> picks = new ArrayList<>();

    private NianSpawnScreen open(List<Point> sites, Terrain map) {
        var screen = new NianSpawnScreen(sites, 0, 360, Component.literal("M"), map, picks::add);
        screen.width = 320;
        screen.height = 240;
        screen.init();
        return screen;
    }

    private static Button at(NianSpawnScreen screen, Box box) {
        var found = screen.children().stream().filter(w -> w.isMouseOver(box.cx(), box.cy())).toList();
        assertEquals(1, found.size());
        return assertInstanceOf(Button.class, found.getFirst());
    }

    private static void inside(Box box, Box parent) {
        assertTrue(box.w() > 0 && box.h() > 0 && box.x() >= parent.x() && box.y() >= parent.y()
                && box.right() <= parent.right() && box.bottom() <= parent.bottom(), () -> box + " in " + parent);
    }

    @Test void mapListNavigationAndActionStaySeparateAtAllScales() {
        for (int[] size : new int[][]{{320, 240}, {427, 240}, {640, 360}, {854, 480},
                {899, 600}, {900, 599}, {900, 600}, {1280, 720}, {2560, 1080}}) {
            Layout layout = Layout.compute(size[0], size[1]);
            inside(layout.panel(), new Box(0, 0, size[0], size[1]));
            inside(layout.map(), layout.panel());
            inside(layout.view(), layout.map());
            inside(layout.list(), layout.panel());
            inside(layout.close(), layout.panel());
            assertTrue(layout.map().right() < layout.list().x());
            assertTrue(layout.list().bottom() < layout.close().y());
            assertTrue(layout.rows() >= 6);
            for (int row = 0; row < layout.rows(); row++) {
                inside(layout.row(row), layout.list());
                assertTrue(layout.row(row).bottom() < layout.prev().y());
            }
            inside(layout.prev(), layout.list());
            inside(layout.next(), layout.list());
        }
    }

    @Test void terrainAndListUseTheSameServerIdAndNeverSubmitAReservedPin() {
        var points = List.of(new Point(37, 0, 64.5, 0, false), new Point(87, 30, 65, 0, false));
        var screen = open(points, MAP);
        assertFalse(screen.isPauseScreen());
        Box view = SMALL.view();
        assertFalse(screen.mouseClicked(view.cx(), view.cy(), InputConstants.MOUSE_BUTTON_RIGHT));
        assertTrue(screen.mouseClicked(view.cx(), view.cy(), InputConstants.MOUSE_BUTTON_LEFT));
        at(screen, SMALL.row(0)).onPress();
        at(screen, SMALL.row(1)).onPress();
        assertEquals(List.of(37, 37, 87), picks);
        screen.update(List.of(new Point(37, 0, 64.5, 0, true), points.getLast()), 87, 120, MAP);
        screen.mouseClicked(view.cx(), view.cy(), InputConstants.MOUSE_BUTTON_LEFT);
        assertEquals(List.of(37, 37, 87), picks);
        screen.update(List.of(), 0, 0, null);
        assertFalse(screen.mouseClicked(view.cx(), view.cy(), InputConstants.MOUSE_BUTTON_LEFT));
        assertEquals(List.of(37, 37, 87), picks);
    }

    @Test void missingTerrainAndCrowdedPinsStillAllowPagingAndChangingUntilClose() {
        var points = IntStream.rangeClosed(1, 12).mapToObj(i -> new Point(i, 2, i, 2, false)).toList();
        var screen = open(List.of(), null);
        screen.update(points, 0, 200, null);
        at(screen, SMALL.row(0)).onPress();
        assertTrue(screen.mouseScrolled(SMALL.list().cx(), SMALL.list().cy(), 0, -1));
        at(screen, SMALL.row(0)).onPress();
        screen.update(points, 0, 160, MAP);
        at(screen, SMALL.row(1)).onPress();
        assertTrue(screen.keyPressed(InputConstants.KEY_LEFT, 0, 0));
        at(screen, SMALL.row(1)).onPress();
        at(screen, SMALL.close()).onPress();
        at(screen, SMALL.row(0)).onPress();
        assertEquals(List.of(1, SMALL.rows() + 1, SMALL.rows() + 2, 2), picks);
    }

    @Test void escapeDoesNotReserveAPosition() {
        var screen = open(List.of(new Point(1, 0, 1, 0, false)), MAP);
        assertTrue(screen.keyPressed(InputConstants.KEY_ESCAPE, 0, 0));
        assertFalse(screen.mouseClicked(SMALL.view().cx(), SMALL.view().cy(), InputConstants.MOUSE_BUTTON_LEFT));
        assertTrue(picks.isEmpty());
    }
}
