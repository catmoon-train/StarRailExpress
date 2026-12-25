package org.agmas.noellesroles.game.modes.biohazard;

import org.agmas.noellesroles.game.modes.biohazard.roguelike.BiohazardCardId;
import org.agmas.noellesroles.game.modes.biohazard.roguelike.BiohazardDraftService;
import org.agmas.noellesroles.vehicle.MechWeapon;
import org.agmas.noellesroles.vehicle.VehicleModel;
import org.agmas.noellesroles.vehicle.VehicleSpec;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.agmas.noellesroles.vehicle.VehicleSpec.Setting.*;
import static org.junit.jupiter.api.Assertions.*;

public class BiohazardVehiclesTest {
    @Test
    void presetsApplyRebalancedStatsAndDisableFuel() {
        for (BiohazardVehicles.Preset preset : BiohazardVehicles.Preset.values()) {
            assertSame(preset, BiohazardVehicles.Preset.byId(preset.id));
            assertSame(preset, BiohazardVehicles.Preset.byId(preset.name()));
            VehicleSpec spec = preset.spec();
            assertEquals(preset.model, spec.model());
            assertEquals(0, spec.get(FUEL), preset.id);
            assertEquals(1, spec.get(AUTO_START), preset.id);
            assertEquals(1, spec.get(INFINITE_AMMO), preset.id);
            assertEquals(1, spec.get(PARTS), preset.id);
        }

        VehicleSpec tank = BiohazardVehicles.Preset.TANK.spec();
        assertEquals(VehicleModel.TANK, tank.model());
        assertEquals(1200, tank.get(HEALTH));
        assertEquals(48, tank.get(SPEED));
        assertEquals(260, tank.get(SHELL_CENTER));
        assertEquals(95, tank.get(SHELL_EDGE));

        VehicleSpec bastion = BiohazardVehicles.Preset.BASTION.spec();
        assertEquals(950, bastion.get(HEALTH));
        assertEquals(MechWeapon.CANNON, bastion.weapon(0));
        assertEquals(22, bastion.weaponDamage(0));
        assertEquals(MechWeapon.ROCKET, bastion.weapon(1));
        assertEquals(135, bastion.weaponDamage(1));

        VehicleSpec aether = BiohazardVehicles.Preset.AETHER.spec();
        assertEquals(720, aether.get(HEALTH));
        assertEquals(MechWeapon.PULSE, aether.weapon(0));
        assertEquals(42, aether.weaponDamage(0));
        assertEquals(MechWeapon.SABER, aether.weapon(1));
        assertEquals(175, aether.weaponDamage(1));

        VehicleSpec gunship = BiohazardVehicles.Preset.GUNSHIP.spec();
        assertEquals(680, gunship.get(HEALTH));
        assertEquals(240, gunship.get(SHELL_CENTER));
        assertEquals(85, gunship.get(SHELL_EDGE));

        assertEquals(420, BiohazardVehicles.Preset.JEEP.spec().get(HEALTH));
        assertEquals(140, BiohazardVehicles.Preset.JEEP.spec().get(IMPACT));
        assertEquals(460, BiohazardVehicles.Preset.HELICOPTER.spec().get(HEALTH));
        assertNull(BiohazardVehicles.Preset.byId("nonexistent"));
    }

    @Test
    void armorHeroShieldsScaleAcrossTiers() {
        assertEquals(8, BiohazardRules.armorHeroShields(12));
        assertEquals(11, BiohazardRules.armorHeroShields(24));
        assertEquals(14, BiohazardRules.armorHeroShields(32));
        assertTrue(BiohazardRules.armorHeroShields(12) > BiohazardRules.commandoHeroShields(12));
    }

    @Test
    void newOrdnanceAndVehicleCardsAreHumanOnlyAndUnsignedByteSafe() {
        Set<BiohazardCardId> newCards = Set.of(
                BiohazardCardId.H_RPG_ORDNANCE,
                BiohazardCardId.H_VEHICLE_LICENSE,
                BiohazardCardId.H_TACTICAL_AIRLIFT,
                BiohazardCardId.H_HEAVY_ARMOR_DROP
        );
        for (BiohazardCardId card : newCards) {
            assertEquals(BioFaction.HUMAN, card.faction);
            assertTrue(card.ordinal() < 256);
            assertSame(card, BiohazardCardId.byOrdinal(Byte.toUnsignedInt((byte) card.ordinal())));
        }
        Random rng = new Random(12345L);
        for (int i = 0; i < 300; i++) {
            List<BiohazardCardId> offer = BiohazardDraftService.drawOffer(
                    BioFaction.INFECTED, List.of(), BiohazardCardId.Rarity.COMMON, rng);
            for (BiohazardCardId card : offer) {
                assertFalse(newCards.contains(card), "Infected must never be offered " + card);
            }
        }
    }
}
