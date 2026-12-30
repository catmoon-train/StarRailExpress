package io.wifi.starrailexpress.client.gui.screen;

import com.mojang.blaze3d.platform.InputConstants;
import io.wifi.starrailexpress.client.gui.screen.NianSkinScreen.Box;
import io.wifi.starrailexpress.client.gui.screen.NianSkinScreen.Layout;
import net.minecraft.client.gui.components.Button;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class NianSkinScreenTest {
    private static final Layout SMALL = Layout.compute(320, 240);

    @Test
    void cardsKeepTheWholeFourByThreeImageClearOfLabelsAndActions() {
        for (int[] size : new int[][]{{320, 240}, {427, 240}, {640, 360}, {854, 480},
                {899, 600}, {900, 599}, {900, 600}, {1280, 720}, {2560, 1080}}) {
            Layout layout = Layout.compute(size[0], size[1]);
            inside(layout.panel(), new Box(0, 0, size[0], size[1]));
            assertTrue(layout.classic().right() < layout.backvoice().x());
            assertTrue(layout.cancel().right() < layout.apply().x());
            assertEquals(layout.classic().w(), layout.backvoice().w());
            assertEquals(layout.classic().h(), layout.backvoice().h());
            for (Box card : List.of(layout.classic(), layout.backvoice())) {
                inside(card, layout.panel());
                Box image = layout.preview(card);
                inside(image, card);
                assertEquals(3 * image.w(), 4 * image.h());
                assertTrue(image.w() >= 128 && image.w() <= 640);
                assertTrue(image.y() - card.y() >= 18 * layout.unit());
                assertTrue(card.bottom() - image.bottom() >= 28 * layout.unit());
                for (Box action : List.of(layout.cancel(), layout.apply())) {
                    inside(action, layout.panel());
                    assertTrue(action.y() > card.bottom());
                }
            }
        }
    }

    @Test
    void onlyConfirmationSubmitsThePickedCardOnce() {
        var submitted = new ArrayList<Boolean>();
        var screen = open(false, submitted);
        assertFalse(screen.isPauseScreen());
        assertFalse(screen.mouseClicked(160, SMALL.classic().cy(), InputConstants.MOUSE_BUTTON_LEFT));
        assertFalse(screen.mouseClicked(SMALL.backvoice().cx(), SMALL.backvoice().cy(), InputConstants.MOUSE_BUTTON_RIGHT));
        press(screen, SMALL.backvoice());
        press(screen, SMALL.backvoice());
        assertTrue(submitted.isEmpty());
        press(screen, SMALL.apply());
        screen.keyPressed(InputConstants.KEY_RETURN, 0, 0);
        assertEquals(List.of(true), submitted);
    }

    @Test
    void arrowsSelectAndBothEnterKeysConfirm() {
        var submitted = new ArrayList<Boolean>();
        var screen = open(true, submitted);
        assertTrue(screen.keyPressed(InputConstants.KEY_RETURN, 0, 0));
        assertEquals(List.of(true), submitted);
        screen = open(true, submitted);
        assertTrue(screen.keyPressed(InputConstants.KEY_LEFT, 0, 0));
        assertEquals(1, submitted.size());
        assertTrue(screen.keyPressed(InputConstants.KEY_NUMPADENTER, 0, 0));
        screen = open(false, submitted);
        assertTrue(screen.keyPressed(InputConstants.KEY_RIGHT, 0, 0));
        assertTrue(screen.keyPressed(InputConstants.KEY_RETURN, 0, 0));
        assertEquals(List.of(true, false, true), submitted);
    }

    @Test
    void cancelAndEscapeDiscardTheCandidate() {
        var submitted = new ArrayList<Boolean>();
        var screen = open(true, submitted);
        press(screen, SMALL.classic());
        press(screen, SMALL.cancel());
        screen.keyPressed(InputConstants.KEY_RETURN, 0, 0);
        screen = open(false, submitted);
        screen.keyPressed(InputConstants.KEY_RIGHT, 0, 0);
        assertTrue(screen.keyPressed(InputConstants.KEY_ESCAPE, 0, 0));
        screen.keyPressed(InputConstants.KEY_RETURN, 0, 0);
        assertTrue(submitted.isEmpty());
    }

    private static void inside(Box box, Box parent) {
        assertTrue(box.w() > 0 && box.h() > 0 && box.x() >= parent.x() && box.y() >= parent.y()
                && box.right() <= parent.right() && box.bottom() <= parent.bottom(), () -> box + " in " + parent);
    }

    private static NianSkinScreen open(boolean current, List<Boolean> submitted) {
        var screen = new NianSkinScreen(current, submitted::add);
        screen.width = 320;
        screen.height = 240;
        screen.init();
        return screen;
    }

    // 用原版控件命中区与按下动作，不在单测中初始化音频系统。
    private static void press(NianSkinScreen screen, Box box) {
        var hits = screen.children().stream().filter(widget -> widget.isMouseOver(box.cx(), box.cy())).toList();
        assertEquals(1, hits.size());
        assertInstanceOf(Button.class, hits.getFirst()).onPress();
    }
}
