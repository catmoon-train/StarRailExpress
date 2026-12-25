package org.agmas.noellesroles.client.motion.ui;

import org.agmas.noellesroles.client.motion.Ease;
import org.agmas.noellesroles.client.motion.FloatTrack;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** 只验证公共采样和输入坐标，不依赖游戏窗口或渲染线程。 */
class UiMotionTest {
    @Test
    void clickDragAndReleaseUseTheRenderedPivotAndScale() {
        var frame = UiTransform.around(100, 50).translate(8, -3).scale(2, .5f).rotate(90);
        // (110, 54) 相对支点缩放到 (20, 2)，顺时针转为 (-2, 20)，再叠加位移。
        var down = frame.local(106, 67);
        assertTrue(down.inside(109, 53, 2, 2));
        assertFalse(frame.local(110, 54).inside(109, 53, 2, 2));
        var drag = frame.delta(-2, 6);
        assertEquals(3, drag.x(), 1e-5);
        assertEquals(4, drag.y(), 1e-5);
        var up = frame.local(104, 73);
        assertEquals(down.x() + drag.x(), up.x(), 1e-5);
        assertEquals(down.y() + drag.y(), up.y(), 1e-5);
        assertFalse(frame.scale(0).local(108, 47).inside(0, 0, 200, 100));
        assertFalse(frame.fade(0).local(106, 67).inside(0, 0, 200, 100));
    }

    @Test
    void interruptedOpenRetracesTheCurveAndReducedMotionSnaps() {
        var visibility = new UiTransition(1, .5f, Ease.OUT_CUBIC);
        assertEquals(0, visibility.sample(2, true, false));
        assertEquals(.875f, visibility.sample(2.5f, true, false));
        assertEquals(.875f, visibility.sample(2.5f, false, false));
        assertEquals(Ease.OUT_CUBIC.apply(.25f), visibility.sample(2.625f, true, false));
        assertEquals(1, visibility.sample(3.375f, true, false));
        assertEquals(0, visibility.sample(3.5f, false, true));
        assertEquals(0, visibility.sample(4, false, false));
        assertEquals(1, visibility.sample(4, true, true));
    }

    @Test
    void heldControlStaysPressedOutsideUntilReleaseAndHitDoesNotLatch() {
        var control = new UiFeedback();
        control.sample(0, true, true, false);
        control.hit();
        assertEquals(1, control.sample(1, false, true, false).hit());
        var held = control.sample(2, false, true, false);
        assertEquals(0, held.hover());
        assertEquals(0, held.hit());
        assertEquals(1, held.press());
        control.hit();
        assertEquals(0, control.sample(2, false, false, true).emphasis());
    }

    @Test
    void timelineCanSeekAndLoopWithoutStaleOrPrematureWrites() {
        float[] values = new float[3];
        var rise = new FloatTrack(0).to(1, 1, Ease.LINEAR);
        var fall = new FloatTrack(1).to(1, 0, Ease.LINEAR);
        var group = UiTimeline.parallel(
                UiTimeline.sequence(UiTimeline.track(rise, v -> values[0] = v), UiTimeline.track(fall, v -> values[0] = v)),
                UiTimeline.stagger(.5f, UiTimeline.track(rise, v -> values[1] = v), UiTimeline.track(rise, v -> values[2] = v)));
        assertEquals(2, group.duration());
        group.sample(1.25f);
        assertArrayEquals(new float[]{.75f, 1, .75f}, values);
        group.loop(2.25f);
        assertArrayEquals(new float[]{.25f, .25f, 0}, values);
    }
}
