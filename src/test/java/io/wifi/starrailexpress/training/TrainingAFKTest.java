package io.wifi.starrailexpress.training;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TrainingAFKTest {
    @Test
    void isTrainingWorldHandlesNull() {
        assertFalse(TrainingRules.isTrainingWorld(null));
    }

    @Test
    void isTrainingServerHandlesNull() {
        assertFalse(TrainingRules.isTrainingServer(null));
    }
}
