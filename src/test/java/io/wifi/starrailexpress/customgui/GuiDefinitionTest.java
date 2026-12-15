package io.wifi.starrailexpress.customgui;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;

class GuiDefinitionTest {
    @Test void selectedPlayerAndOwnerAreCheckedSeparately() {
        var gui = GuiDefinition.parse(JsonParser.parseString("""
                {"requireSelection":true,"buttons":[{"slot":1,"requiredTag":"staff","forbidTargetTag":"done"},
                {"slot":2,"back":true}]}
                """));
        var action = gui.buttons.getFirst();
        assertFalse(action.visible(Set.of("staff"), null, true));
        assertFalse(action.visible(Set.of(), Set.of("staff"), true));
        assertFalse(action.visible(Set.of("staff"), Set.of("done"), true));
        assertTrue(action.visible(Set.of("staff"), Set.of(), true));
        assertFalse(gui.buttons.getLast().visible(Set.of(), null, false));
        assertTrue(gui.buttons.getLast().visible(Set.of(), null, true));
    }

    @Test void navigationConflictsAreRejectedAndCarryIsOptIn() {
        assertFalse(GuiDefinition.parse(JsonParser.parseString("{\"selector\":{}}")).selector.carryTarget);
        for (String json : new String[]{"{\"selector\":{\"carryTarget\":true}}",
                "{\"buttons\":[{\"slot\":1,\"cancel\":true,\"functionId\":\"demo:greet\"}]}",
                "{\"buttons\":[{\"slot\":1,\"back\":true,\"openGui\":\"demo:other\"}]}"}) {
            assertThrows(IllegalArgumentException.class, () -> GuiDefinition.parse(JsonParser.parseString(json)));
        }
    }
}
