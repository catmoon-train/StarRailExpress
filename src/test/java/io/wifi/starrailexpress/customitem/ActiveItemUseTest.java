package io.wifi.starrailexpress.customitem;

import com.google.gson.Gson;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class ActiveItemUseTest {
    private static final Gson GSON = new Gson();

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static CustomItemData parse(String json) {
        CustomItemData data = GSON.fromJson(json, CustomItemData.class);
        data.sanitize();
        return data;
    }

    @Test
    void legacyAndNullFieldsDoNotCaptureRightClick() {
        var data = parse("""
                {"id":"Old", "useEffects":null, "openGui":null, "targetEffects":[null]}
                """);
        assertTrue(data.basicDoesNothing());
        assertTrue(data.weaponDoesNothing());
        assertEquals(1, data.costItemCount);
        assertEquals(1, data.returnItemCount);
        assertFalse(ActiveItemUse.hasTargetGate(data));
        assertEquals("", data.activeUseError());
        data.requireBlackout = true;
        data.targetFunction = "train:target";
        assertTrue(data.basicDoesNothing());
        data.openGui = "train:menu";
        assertFalse(data.basicDoesNothing());
        assertFalse(data.weaponDoesNothing());
    }

    @Test
    void savePayloadAndEditCopyPreserveTopLevelFields() {
        var data = parse("""
                {"id":"ticket", "openGui":" train:menu ", "requireGameRunning":true,
                 "useMessage":"<player>，欢迎乘车", "costItem":"customitem:paper", "costItemCount":2,
                 "requireTargetTag":" VIP ", "forbidTargetTag":"used", "removeTargetTag":"VIP", "addTargetTag":" used ",
                 "returnItem":" customitem:receipt ", "returnItemCount":3,
                 "targetFunction":"train:lamp/lit", "useEffects":[{"effectId":"minecraft:speed"}]}
                """);
        var config = new CustomItemConfig();
        config.addItem(data);
        var saved = GSON.fromJson(config.toJson(), CustomItemConfig.class).findItem("ticket");
        assertEquals("train:menu", saved.openGui);
        assertEquals("train:lamp/lit", saved.targetFunction);
        assertEquals("<player>，欢迎乘车", saved.useMessage);
        assertTrue(saved.requireGameRunning);
        assertEquals("customitem:paper", saved.costItem);
        assertEquals(2, saved.costItemCount);
        var copy = saved.copy();
        assertEquals("VIP", copy.requireTargetTag);
        assertEquals("used", copy.forbidTargetTag);
        assertEquals("VIP", copy.removeTargetTag);
        assertEquals("used", copy.addTargetTag);
        assertEquals("customitem:receipt", copy.returnItem);
        assertEquals(3, copy.returnItemCount);
        copy.useEffects.getFirst().amplifier = 3;
        assertEquals(0, saved.useEffects.getFirst().amplifier);
        assertEquals(10, copy.useEffects.getFirst().durationSeconds);
        assertEquals("", ActiveItemUse.registrationError(copy));
    }

    @Test
    void malformedRestrictionsAndFunctionsFailClosed() {
        for (String invalid : List.of("menu", ":menu", "train:", "/function train:a", "train:a say x", "A:b", "a:" + "x".repeat(127))) {
            var data = new CustomItemData();
            data.useFunction = invalid;
            data.sanitize();
            assertFalse(data.activeUseError().isEmpty(), invalid);
            data.useFunction = "";
            data.openGui = invalid;
            assertFalse(data.activeUseError().isEmpty(), invalid);
        }
        var missing = parse("""
                {"id":"a", "requireEffect":"missing:no_such_effect"}
                """);
        assertFalse(ActiveItemUse.registrationError(missing).isEmpty());
        assertFalse(parse("{\"costItem\":\"bad\"}").activeUseError().isEmpty());
        assertFalse(parse("{\"requireTag\":\"vip\",\"forbidTag\":\"vip\"}").activeUseError().isEmpty());
        assertFalse(parse("{\"useEffects\":[{}]}").activeUseError().isEmpty());
    }

    @Test
    void targetGateIntersectsTagsWithoutCapturingOrdinaryUse() {
        var data = parse("""
                {"requireTargetTag":null,"forbidTargetTag":null,"addTargetTag":"used","removeTargetTag":"VIP"}
                """);
        assertFalse(ActiveItemUse.hasTargetGate(data));
        assertTrue(ActiveItemUse.matchesTargetTags(data, Set.of()));
        data.forbidTargetTag = "used";
        assertTrue(ActiveItemUse.hasTargetGate(data));
        assertFalse(ActiveItemUse.matchesTargetTags(data, Set.of("used")));
        data.requireTargetTag = "VIP";
        assertFalse(ActiveItemUse.matchesTargetTags(data, Set.of("vip")));
        assertFalse(ActiveItemUse.matchesTargetTags(data, Set.of("VIP", "used")));
        assertTrue(ActiveItemUse.matchesTargetTags(data, Set.of("VIP")));
        assertTrue(data.basicDoesNothing());
        assertTrue(data.weaponDoesNothing());
        data.forbidTargetTag = "";
        assertTrue(ActiveItemUse.hasTargetGate(data));
        assertFalse(ActiveItemUse.matchesTargetTags(data, Set.of()));
    }

    @Test
    void invalidTargetTagsAndReturnsFailClosed() {
        for (String field : List.of("requireTargetTag", "forbidTargetTag", "addTargetTag", "removeTargetTag")) {
            assertFalse(parse("{\"" + field + "\":\"bad tag\"}").activeUseError().isEmpty(), field);
        }
        assertFalse(parse("{\"requireTargetTag\":\"x\",\"forbidTargetTag\":\" x \"}").activeUseError().isEmpty());
        for (String id : List.of("glass_bottle", "customitem:", "minecraft:air", "missing:no_such_item")) {
            assertFalse(ActiveItemUse.registrationError(parse("{\"returnItem\":\"" + id + "\"}")).isEmpty(), id);
        }
    }

    @Test
    void returnOnlyEnablesUseAndClampsQuantity() {
        var data = parse("{\"returnItem\":null,\"returnItemCount\":0}");
        assertTrue(data.basicDoesNothing());
        assertEquals(1, data.returnItemCount);
        data.returnItem = " minecraft:glass_bottle ";
        data.returnItemCount = 65;
        data.sanitize();
        assertEquals(64, data.returnItemCount);
        assertEquals("", ActiveItemUse.registrationError(data));
        assertFalse(data.basicDoesNothing());
        assertFalse(data.weaponDoesNothing());
    }

    @Test
    void effectAndFeeBoundsRemainStableAcrossReloads() {
        var data = parse("""
                {"costLevels":500, "costItemCount":0, "costFood":-1, "requireNearbyPlayer":999,
                 "healHealth":99, "targetEffects":[{"effectId":"minecraft:speed","durationSeconds":2147483647,"amplifier":-1}]}
                """);
        data.sanitize();
        assertEquals(100, data.costLevels);
        assertEquals(1, data.costItemCount);
        assertEquals(0, data.costFood);
        assertEquals(64, data.requireNearbyPlayer);
        assertEquals(40, data.healHealth);
        var effect = data.targetEffects.getFirst();
        assertEquals(600, effect.durationSeconds);
        assertEquals(0, effect.amplifier);
        assertEquals("", data.activeUseError());
        for (int i = 0; i < 16; i++) data.targetEffects.add(effect);
        assertFalse(data.activeUseError().isEmpty());
    }
}
