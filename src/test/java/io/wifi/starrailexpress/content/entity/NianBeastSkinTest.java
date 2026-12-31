package io.wifi.starrailexpress.content.entity;

import io.wifi.starrailexpress.content.entity.NianBeastEntity.Skin;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class NianBeastSkinTest {
    @Test
    void firstDisguiseAlreadyHasThePresetAndDoesNotShareTagsAcrossBeasts() {
        assertNull(Skin.CLASSIC.initialTag());
        var first = Skin.BACKVOICE.initialTag();
        assertEquals(Skin.BACKVOICE, Skin.read(first));
        first.putBoolean("Glowing", true);
        first.putString("NianAction", "roar");
        var second = Skin.BACKVOICE.initialTag();
        assertFalse(second.contains("Glowing"));
        assertFalse(second.contains("NianAction"));
        assertEquals(Skin.BACKVOICE, Skin.read(Skin.nextAction(second, "charge", 1)));
    }

    @Test
    void reskinCopiesTheLivePoseWithoutRestartingOrMutatingIt() {
        var charge = Skin.nextAction(null, "charge", 100);
        var dash = Skin.nextAction(charge, "dash", 120);
        dash.putString("OtherTag", "preserved");
        var changed = Skin.BACKVOICE.withSkin(dash);
        assertNotSame(dash, changed);
        assertEquals("classic", dash.getString("NianSkin"));
        assertEquals("backvoice", changed.getString("NianSkin"));
        assertEquals("dash", changed.getString("NianAction"));
        assertEquals(120, changed.getLong("NianStart"));
        assertEquals("charge", changed.getString("NianFrom"));
        assertEquals(20, changed.getInt("NianFromTick"));
        assertEquals(dash, Skin.CLASSIC.withSkin(changed));
    }

    @Test
    void newActionsKeepTheSkinButOnlyTheImmediateTransition() {
        var state = Skin.BACKVOICE.withSkin(null);
        long now = 100;
        for (String action : List.of("claw", "claw_left", "roar", "charge", "dash", "stun", "idle")) {
            state = Skin.nextAction(state, action, now);
            assertEquals(Skin.BACKVOICE, Skin.read(state));
            assertEquals(action, state.getString("NianAction"));
            assertEquals(now, state.getLong("NianStart"));
            now += 5;
        }
        assertEquals("stun", state.getString("NianFrom"));
        assertEquals(5, state.getInt("NianFromTick"));
        var next = Skin.nextAction(state, "charge", now);
        assertFalse(next.contains("NianFrom"));
        assertFalse(next.contains("NianFromTick"));
        assertEquals(Skin.CLASSIC, Skin.read(Skin.nextAction(Skin.CLASSIC.withSkin(next), "dash", now + 20)));
        assertEquals(Skin.CLASSIC, Skin.read(Skin.nextAction(null, "claw", 1)));
    }

    @Test
    void revealStaysOnTheDisguiseAcrossActionsAndSkinsWithoutMutatingTheOldPose() {
        var charge = Skin.nextAction(null, "charge", 100);
        var shown = Skin.withReveal(charge, true);
        assertFalse(charge.contains("Glowing"));
        assertEquals(100, shown.getLong("NianStart"));
        var dash = Skin.nextAction(Skin.BACKVOICE.withSkin(shown), "dash", 120);
        var hidden = Skin.withReveal(dash, false);
        assertTrue(dash.getBoolean("Glowing"));
        assertFalse(hidden.contains("Glowing"));
        assertEquals(Skin.BACKVOICE, Skin.read(hidden));
        assertEquals("dash", hidden.getString("NianAction"));
        assertEquals(120, hidden.getLong("NianStart"));
        assertFalse(Skin.nextAction(hidden, "idle", 125).contains("Glowing"));
    }

    @Test
    void missingUnknownAndWrongTypeSkinTagsFallBackToClassic() {
        assertEquals(Skin.CLASSIC, Skin.read(null));
        var old = new CompoundTag();
        assertEquals(Skin.CLASSIC, Skin.read(old));
        old.putInt("NianSkin", 1);
        assertEquals(Skin.CLASSIC, Skin.read(old));
        for (String id : List.of("", "BACKVOICE", "backvoice ", "unknown")) {
            old.putString("NianSkin", id);
            assertEquals(Skin.CLASSIC, Skin.read(old));
            assertEquals("classic", Skin.nextAction(old, "roar", 123).getString("NianSkin"));
        }
    }
}
