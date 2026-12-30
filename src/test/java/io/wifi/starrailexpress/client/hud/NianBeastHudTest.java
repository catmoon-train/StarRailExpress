package io.wifi.starrailexpress.client.hud;

import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import io.wifi.starrailexpress.client.hud.NianSkillBar.Gun;
import io.wifi.starrailexpress.client.hud.NianSkillBar.Icon;
import io.wifi.starrailexpress.client.hud.NianSkillBar.Slot;
import io.wifi.starrailexpress.game.modes.funny.nianshou.NianGunState;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.function.IntPredicate;

import static io.wifi.starrailexpress.client.hud.NianBeastHud.actionRemaining;
import static io.wifi.starrailexpress.client.hud.NianBeastHud.nextBeastSlot;
import static io.wifi.starrailexpress.client.hud.NianBeastHud.preferredSlot;
import static io.wifi.starrailexpress.client.hud.NianSkillBar.seconds;
import static org.junit.jupiter.api.Assertions.*;

class NianBeastHudTest {
    @Test
    void actionUsesRoundTicksWithAnExclusiveEndAndNoStalePose() {
        assertEquals(20, actionRemaining("charge", 300, 299));
        assertEquals(20, actionRemaining("charge", 300, 300));
        assertEquals(1, actionRemaining("charge", 300, 319));
        assertEquals(0, actionRemaining("charge", 300, 320));
        assertEquals(8, actionRemaining("dash", 320, 320));
        assertEquals(1, actionRemaining("dash", 320, 327));
        assertEquals(0, actionRemaining("dash", 320, 328));
        assertEquals(40, actionRemaining("stun", 321, 321));
        assertEquals(1, actionRemaining("stun", 321, 360));
        assertEquals(0, actionRemaining("stun", 321, 361));
        assertEquals(0, actionRemaining("stun", 321, Long.MAX_VALUE));
        for (String action : new String[]{"idle", "claw", "roar", ""}) {
            assertEquals(0, actionRemaining(action, 300, 300));
        }
    }

    @Test
    void selectedSplitStackWinsButBackpackAndOffhandNeverBecomeBindings() {
        assertEquals(-1, preferredSlot(-1, -1, 0, 9));
        assertEquals(-1, preferredSlot(-1, 9, 0, 9));
        assertEquals(-1, preferredSlot(-1, 40, 0, 9));
        assertEquals(0, preferredSlot(-1, 0, 8, 9));
        assertEquals(0, preferredSlot(0, 4, 8, 9));
        assertEquals(8, preferredSlot(0, 8, 8, 9));
        assertEquals(2, preferredSlot(2, 8, 2, 9));
        assertEquals(8, preferredSlot(8, 40, 8, 9));
    }

    @Test
    void hotbarHooksExistAndAreClientOnlyEvenForTheSharedInventoryClass() throws IOException {
        try (var stream = getClass().getResourceAsStream("/starrailexpress.mixins.json")) {
            assertNotNull(stream);
            var config = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
            for (String part : new String[]{"Hud", "Keys", "Scroll"}) {
                var entry = new JsonPrimitive("client.ui.NianBeastHotbarMixins$" + part);
                assertTrue(config.getAsJsonArray("client").contains(entry), part);
                assertFalse(config.getAsJsonArray("mixins").contains(entry), part);
                String name = config.get("package").getAsString() + "." + entry.getAsString();
                assertNotNull(getClass().getResource("/" + name.replace('.', '/') + ".class"), name);
            }
        }
    }

    @Test
    void initialSelectionWaitsForKitAndNeverOverridesAValidChoice() {
        IntPredicate skills = slot -> slot == 0 || slot == 1 || slot == 2;
        assertEquals(8, nextBeastSlot(8, 0, 9, slot -> false));
        assertEquals(0, nextBeastSlot(8, 0, 9, skills));
        assertEquals(2, nextBeastSlot(2, 0, 9, skills));
        assertEquals(4, nextBeastSlot(2, 0, 9, slot -> slot == 4));
    }

    @Test
    void scrollSkipsGapsWrapsAndUsesOnlyTheSignOfTheVanillaDelta() {
        IntPredicate skills = slot -> slot == 0 || slot == 2 || slot == 7;
        assertEquals(2, nextBeastSlot(0, -.25, 9, skills));
        assertEquals(7, nextBeastSlot(2, -3, 9, skills));
        assertEquals(0, nextBeastSlot(7, -1, 9, skills));
        assertEquals(7, nextBeastSlot(0, 1, 9, skills));
        assertEquals(2, nextBeastSlot(7, 3, 9, skills));
        assertEquals(0, nextBeastSlot(2, .125, 9, skills));
        for (int direction : new int[]{-1, 1}) {
            assertEquals(5, nextBeastSlot(5, direction, 9, slot -> false));
            assertEquals(5, nextBeastSlot(5, direction, 9, slot -> slot == 5));
            assertEquals(5, nextBeastSlot(8, direction, 9, slot -> slot == 5));
        }
    }

    @Test
    void countdownNeverReportsZeroWhileCooling() {
        assertEquals("", seconds(-1));
        assertEquals("", seconds(0));
        assertEquals("0.1s", seconds(1));
        assertEquals("0.1s", seconds(2));
        assertEquals("0.2s", seconds(3));
        assertEquals("1.0s", seconds(20));
        assertEquals("1.1s", seconds(21));
        assertEquals("12.0s", seconds(240));
        assertEquals("13s", seconds(241));
        assertEquals("30s", seconds(600));
    }

    @Test
    void gunCardUsesOnlyAvailableMaterialsAndShowsTheThreeLevelsInModelOrder() {
        assertNull(NianBeastHud.gunInfo(null, 0));
        var info = NianBeastHud.gunInfo(new NianGunState(1, 0, 2, 2), 8);
        assertEquals(8, info.ammo());
        assertTrue(info.canUpgrade());
        var materials = assertInstanceOf(TranslatableContents.class, info.materials().getContents());
        assertEquals("hud.sre.nianshou.gun.materials", materials.getKey());
        assertArrayEquals(new Object[]{2}, materials.getArgs());
        var levels = assertInstanceOf(TranslatableContents.class, info.modules().getContents());
        assertEquals("hud.sre.nianshou.gun.modules", levels.getKey());
        assertArrayEquals(new Object[]{1, 0, 2}, levels.getArgs());
        assertFalse(NianBeastHud.gunInfo(new NianGunState(1, 1, 1, 1), 12).canUpgrade());
        assertFalse(NianBeastHud.gunInfo(new NianGunState(2, 2, 2, 0), 0).canUpgrade());
    }

    @Test
    void emptyGunKeepsItsSlotCooldownAndUpgradeWhileOtherCountersStayIndependent() {
        var name = Component.literal("Gun");
        var key = Component.literal("1");
        var shot = new Slot(Icon.SHOT, name, key, true, -1, 24, 24);
        var crackers = new Slot(Icon.FIRECRACKER, name, key, false, 3, 0, 0);
        var state = new NianGunState(1, 0, 0, 1);
        var empty = NianBeastHud.gunInfo(state, 0);
        assertTrue(empty.canUpgrade());
        assertEquals("0/12", NianSkillBar.counter(shot, empty));
        assertEquals("1.2s", seconds(shot.cooldownTicks()));
        assertEquals("×3", NianSkillBar.counter(crackers, empty));
        assertEquals("4/12", NianSkillBar.counter(shot, NianBeastHud.gunInfo(state, 4)));
        assertEquals("12/12", NianSkillBar.counter(shot, NianBeastHud.gunInfo(state, 12)));
        var legacy = new Gun(empty.materials(), empty.modules(), empty.canUpgrade());
        assertEquals("", NianSkillBar.counter(shot, legacy));
        assertEquals("", NianSkillBar.counter(shot, null));
        assertThrows(IllegalArgumentException.class, () -> NianBeastHud.gunInfo(state, 13));
    }

    @Test
    void bothRowsFitOutsideCrosshairActionBarAndHotbarEvenOnSmallWindows() {
        assertTrue(NianSkillBar.layout(320, 240, 204).inline());
        assertFalse(NianSkillBar.layout(640, 360, 204).inline());
        assertEquals(179, NianSkillBar.rowWidth(2, false));
        assertEquals(204, NianSkillBar.rowWidth(3, false));
        int upgraded = NianSkillBar.rowWidth(2, true);
        assertTrue(upgraded > 179);
        assertTrue(NianSkillBar.layout(320, 240, upgraded).scale() >= .85f);
        for (int row : new int[]{179, 204, upgraded}) {
            for (int width : new int[]{240, 320, 427, 640, 960}) {
                for (int height : new int[]{160, 220, 239, 240, 270, 271, 360, 540}) {
                    var l = NianSkillBar.layout(width, height, row);
                    assertTrue(l.scale() > 0 && l.scale() <= 1);
                    assertTrue(l.x() >= 0 && l.x() + Math.round(l.width() * l.scale()) <= width);
                    assertTrue(l.y() >= 0 && l.y() + Math.round(l.height() * l.scale()) <= height - 83);
                    assertTrue(l.y() >= height / 2 + 10 || l.x() >= width / 2 + 10);
                }
            }
        }
    }
}
