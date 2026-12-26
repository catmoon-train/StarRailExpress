package io.wifi.starrailexpress.client.gui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ChatOpacitySliderTest {
    @Test void migrateOnlyTheFirstZero() {
        assertEquals(1.0, ChatOpacitySlider.initialValue(0, false));
        assertEquals(0, ChatOpacitySlider.initialValue(0, true));
        assertEquals(0.2, ChatOpacitySlider.initialValue(0.2, false));
        assertEquals(0.8, ChatOpacitySlider.initialValue(0.8, true));
    }

    @Test void dragNeverHidesButSecondClickDoes() {
        double min = ChatOpacitySlider.leftClick(1);
        assertEquals(50, ChatOpacitySlider.percent(min));
        assertEquals(0, ChatOpacitySlider.leftClick(min));
        assertEquals(min, ChatOpacitySlider.leftClick(0));
        assertEquals(0, ChatOpacitySlider.percent(0));
        for (int i = 0; i <= 50; i++) {
            double value = ChatOpacitySlider.stored(i / 50.0);
            assertEquals(i + 50, ChatOpacitySlider.percent(value));
            assertEquals((i + 50) / 100.0, value * 0.9 + 0.1, 1e-9);
        }
    }
}
