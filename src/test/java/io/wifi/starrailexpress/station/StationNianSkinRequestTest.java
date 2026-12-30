package io.wifi.starrailexpress.station;

import io.wifi.starrailexpress.station.StationClient.NianSkinRequest;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class StationNianSkinRequestTest {
    private static final String ROUND = "898f68a0-3f53-4c0e-afc3-96d625347756";
    private static final String PREFIX = "nian_skin:" + ROUND + ":";

    @Test
    void eachChoiceUsesTheParsedRoundAndOnlyTheRequestedVariant() {
        var classic = NianSkinRequest.parse(PREFIX + "classic");
        var backvoice = NianSkinRequest.parse(PREFIX + "backvoice");
        assertFalse(classic.currentBackvoice());
        assertTrue(backvoice.currentBackvoice());
        assertEquals("sre:nianskin select " + ROUND + " backvoice", classic.command(true));
        assertEquals("sre:nianskin select " + ROUND + " classic", backvoice.command(false));
    }

    @Test
    void onlyAnExactScreenIdWithFullUuidAndKnownSkinIsAccepted() {
        for (String id : List.of("nian_skin", "nian_skin:1-2-3-4-5:classic", "nian_skin::classic",
                "nian_skin:" + ROUND.replace('-', '_') + ":classic", "nian_skin:" + ROUND + " extra:classic",
                "x" + PREFIX + "classic", PREFIX, PREFIX + "Classic", PREFIX + "other", PREFIX + "classic:",
                PREFIX + "backvoice:classic", PREFIX + "classic extra", PREFIX + "backvoice\n")) {
            assertNull(NianSkinRequest.parse(id), id);
        }
    }
}
