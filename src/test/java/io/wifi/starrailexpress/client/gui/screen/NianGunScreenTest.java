package io.wifi.starrailexpress.client.gui.screen;

import com.mojang.blaze3d.platform.InputConstants;
import io.wifi.starrailexpress.client.gui.screen.NianGunScreen.Box;
import io.wifi.starrailexpress.client.gui.screen.NianGunScreen.Layout;
import io.wifi.starrailexpress.game.modes.funny.nianshou.NianGunDamage;
import io.wifi.starrailexpress.game.modes.funny.nianshou.NianGunState;
import net.minecraft.client.gui.components.Button;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class NianGunScreenTest {
    private static final Layout SMALL = Layout.compute(320, 240);

    @Test
    void threeCardsAndControlsStayInsideThePanelOnSmallAndLargeScreens() {
        for (int[] size : new int[][]{{240, 160}, {320, 240}, {427, 240}, {640, 360}, {819, 480},
                {820, 479}, {820, 480}, {854, 480}, {1280, 720}, {2560, 1080}}) {
            var layout = Layout.compute(size[0], size[1]);
            inside(layout.panel(), new Box(0, 0, size[0], size[1]));
            inside(layout.strip(), layout.panel());
            inside(layout.done(), layout.panel());
            for (int module = 0; module < 3; module++) {
                Box card = layout.card(module);
                inside(card, layout.panel());
                assertTrue(card.y() > layout.strip().bottom());
                assertTrue(card.bottom() < layout.done().y());
                assertTrue(card.w() >= 60 * layout.unit() && card.h() >= 76 * layout.unit());
                if (module > 0) assertTrue(layout.card(module - 1).right() < card.x());
            }
        }
    }

    @Test
    void noPauseNoOptimisticSpendingAndOneSubmissionUntilAcknowledged() {
        var submitted = new ArrayList<Integer>();
        var screen = open(new NianGunScreen(1, 0, 2, 2, submitted::add));
        assertFalse(screen.isPauseScreen());
        assertTrue(button(screen, 0).active);
        assertTrue(button(screen, 1).active);
        assertFalse(button(screen, 2).active);
        button(screen, 2).onPress();
        assertTrue(submitted.isEmpty());
        assertFalse(screen.mouseClicked(SMALL.card(0).cx(), SMALL.card(0).cy(), InputConstants.MOUSE_BUTTON_RIGHT));
        button(screen, 0).onPress();
        button(screen, 1).onPress();
        assertEquals(List.of(0), submitted);
        assertFalse(button(screen, 0).active);
        assertFalse(button(screen, 1).active);
        screen.acknowledge(new NianGunState(2, 0, 2, 0), true);
        assertFalse(button(screen, 0).active);
        assertFalse(button(screen, 1).active);
        screen.update(new NianGunState(2, 0, 2, 1));
        assertTrue(button(screen, 1).active);
        button(screen, 1).onPress();
        assertEquals(List.of(0, 1), submitted);
    }

    @Test
    void chamberPreviewUsesTheOpeningSnapshotThroughBothConfirmedUpgrades() {
        var defaults = open(new NianGunScreen(0, 0, 0, 3, module -> {}));
        assertTrue(button(defaults, 0).getMessage().getString().contains("4  →  5"));

        var screen = open(new NianGunScreen(new UUID(1, 2), new NianGunState(0, 0, 0, 3),
                new NianGunDamage(17, 9, 9999), (module, revision) -> {}));
        assertTrue(button(screen, 0).getMessage().getString().contains("17  →  9"));
        assertTrue(button(screen, 1).getMessage().getString().contains("1.0  →  0.9"));
        assertTrue(button(screen, 2).getMessage().getString().contains("24  →  32"));
        button(screen, 0).onPress();
        assertTrue(button(screen, 0).getMessage().getString().contains("17  →  9"));
        screen.acknowledge(new NianGunState(1, 0, 0, 2), true);
        assertTrue(button(screen, 0).getMessage().getString().contains("9  →  9999"));
        button(screen, 0).onPress();
        screen.acknowledge(new NianGunState(2, 0, 0, 0), true);
        String max = button(screen, 0).getMessage().getString();
        assertTrue(max.contains("9999"));
        assertFalse(max.contains("→"));
    }

    @Test
    void pickupWhilePendingDoesNotUnlockUntilServerRejectsTheOldRevision() {
        var versions = new ArrayList<Integer>();
        var screen = open(new NianGunScreen(new UUID(1, 2), new NianGunState(1, 0, 0, 1),
                (module, revision) -> versions.add(revision)));
        assertFalse(button(screen, 0).active);
        button(screen, 1).onPress();
        var pickedUp = new NianGunState(1, 0, 0, 2);
        screen.update(pickedUp);
        button(screen, 0).onPress();
        assertEquals(List.of(3), versions);
        screen.acknowledge(pickedUp, false);
        assertTrue(button(screen, 0).active);
        button(screen, 0).onPress();
        assertEquals(List.of(3, 4), versions);
    }

    @Test
    void doneAndEscapeNeverCommitAndClosedScreensIgnoreMoreClicks() {
        var submitted = new ArrayList<Integer>();
        var screen = open(new NianGunScreen(0, 0, 0, 1, submitted::add));
        button(screen, 3).onPress();
        button(screen, 0).onPress();
        screen = open(new NianGunScreen(0, 0, 0, 1, submitted::add));
        assertTrue(screen.keyPressed(InputConstants.KEY_ESCAPE, 0, 0));
        button(screen, 1).onPress();
        assertTrue(submitted.isEmpty());
    }

    private static void inside(Box box, Box parent) {
        assertTrue(box.w() > 0 && box.h() > 0 && box.x() >= parent.x() && box.y() >= parent.y()
                && box.right() <= parent.right() && box.bottom() <= parent.bottom(), () -> box + " in " + parent);
    }

    private static NianGunScreen open(NianGunScreen screen) {
        screen.width = 320;
        screen.height = 240;
        screen.init();
        return screen;
    }

    private static Button button(NianGunScreen screen, int index) {
        Box box = index == 3 ? SMALL.done() : SMALL.card(index);
        var button = assertInstanceOf(Button.class, screen.children().get(index));
        if (button.active) assertTrue(button.isMouseOver(box.cx(), box.cy()));
        return button;
    }
}
