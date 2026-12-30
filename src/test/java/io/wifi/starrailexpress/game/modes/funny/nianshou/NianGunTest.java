package io.wifi.starrailexpress.game.modes.funny.nianshou;

import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.UUID;

import static io.wifi.starrailexpress.game.modes.funny.nianshou.NianGunState.*;
import static org.junit.jupiter.api.Assertions.*;

class NianGunTest {
    @Test
    void startsEmptyAndCapsFourRoundPickupsWithoutLosingMaterials() {
        var gun = new NianGun();
        assertEquals(0, gun.ammo());
        assertFalse(gun.fire());
        assertSame(INITIAL, gun.state());
        for (int i = 1; i <= 3; i++) {
            assertTrue(gun.collect());
            assertEquals(4 * i, gun.ammo());
            assertEquals(i, gun.state().materials());
        }
        assertTrue(gun.canCollect());
        assertTrue(gun.collect());
        assertEquals(12, gun.ammo());
        assertEquals(4, gun.state().materials());
        assertTrue(gun.fire());
        assertEquals(11, gun.ammo());
        assertTrue(gun.collect());
        assertEquals(12, gun.ammo());
        var before = gun.state();
        assertEquals(5, before.materials());
        for (int remaining = 11; remaining >= 0; remaining--) {
            assertTrue(gun.fire());
            assertEquals(remaining, gun.ammo());
        }
        assertFalse(gun.fire());
        assertEquals(0, gun.ammo());
        assertSame(before, gun.state());
        assertTrue(gun.upgrade(CHAMBER, before.revision()));
        assertEquals(0, gun.ammo());
        assertEquals(4, gun.state().materials());
    }

    @Test
    void afterNinePickupsReloadsNeverReissueMaterialsOrReviveAnOldRequest() {
        var gun = new NianGun();
        for (int i = 0; i < 9; i++) assertTrue(gun.collect());
        assertFalse(gun.canCollect());
        assertFalse(gun.collect());
        assertEquals(12, gun.ammo());
        assertTrue(gun.fire());
        assertTrue(gun.canCollect());
        assertTrue(gun.collect());
        assertEquals(12, gun.ammo());
        assertEquals(9, gun.state().materials());
        assertTrue(gun.upgrade(FUSE, 9));
        var upgraded = gun.state();
        assertEquals(8, upgraded.materials());
        assertEquals(10, upgraded.revision());
        assertEquals(12, gun.ammo());
        for (int i = 0; i < 12; i++) assertTrue(gun.fire());
        for (int i = 1; i <= 3; i++) {
            assertTrue(gun.canCollect());
            assertTrue(gun.collect());
            assertEquals(4 * i, gun.ammo());
            assertFalse(gun.upgrade(CHAMBER, 9));
            assertSame(upgraded, gun.state());
        }
        assertFalse(gun.collect());
        assertTrue(gun.upgrade(CHAMBER, 10));
        assertEquals(12, gun.ammo());
        assertEquals(7, gun.state().materials());
    }

    @Test
    void huntersAndRoundsHaveIndependentGunsAndCannotSpendFuturePickups() {
        var first = new NianGun();
        var second = new NianGun();
        assertEquals(4, first.damage());
        assertEquals(20, first.cooldown());
        assertEquals(24, first.range());
        assertFalse(first.upgrade(FUSE, 0));
        assertTrue(first.collect());
        assertTrue(first.upgrade(FUSE, 1));
        assertEquals(new NianGunState(0, 1, 0, 0), first.state());
        assertEquals(18, first.cooldown());
        assertTrue(first.collect());
        assertFalse(first.upgrade(FUSE, 3));
        assertTrue(first.collect());
        assertTrue(first.upgrade(FUSE, 4));
        assertEquals(16, first.cooldown());
        assertEquals(3, first.state().collected());
        assertEquals(0, first.state().materials());
        assertEquals(12, first.ammo());
        assertEquals(0, second.ammo());
        assertEquals(INITIAL, second.state());
        assertEquals(20, second.cooldown());
        assertEquals(INITIAL, new NianGun().state());
    }

    @Test
    void chamberUsesIndependentRoundDamageAtEachLevel() {
        assertEquals(new NianGunDamage(4, 5, 6), NianGunDamage.DEFAULT);
        var custom = new NianGun(new NianGunDamage(17, 9, 41));
        var original = new NianGun();
        int[] expected = {17, 9, 41};
        for (int level = 0; level <= MAX_LEVEL; level++) {
            if (level > 0) {
                for (var gun : new NianGun[]{custom, original}) {
                    for (int i = 0; i < level; i++) assertTrue(gun.collect());
                    assertTrue(gun.upgrade(CHAMBER, gun.state().revision()));
                }
            }
            assertEquals(expected[level], custom.damage());
            assertEquals(4 + level, original.damage());
            assertEquals(original.damage(), stat(CHAMBER, level));
            assertEquals(original.cooldown(), custom.cooldown());
            assertEquals(original.range(), custom.range());
        }
    }

    @Test
    void damageChecksEachTierWithoutRequiringAnIncrease() {
        assertEquals(9999, NianGunDamage.MAX);
        assertDoesNotThrow(() -> new NianGunDamage(9999, 1, 1));
        for (int invalid : new int[]{0, 10000}) {
            assertThrows(IllegalArgumentException.class, () -> new NianGunDamage(invalid, 2, 3));
            assertThrows(IllegalArgumentException.class, () -> new NianGunDamage(1, invalid, 3));
            assertThrows(IllegalArgumentException.class, () -> new NianGunDamage(1, 2, invalid));
        }
    }

    @Test
    void staleDuplicateInvalidAndCappedRequestsLeaveTheSnapshotUntouched() {
        var gun = new NianGun();
        for (int i = 0; i < 5; i++) assertTrue(gun.collect());
        var initial = gun.state();
        for (int module : new int[]{Integer.MIN_VALUE, -1, 3, 99, Integer.MAX_VALUE}) {
            assertFalse(gun.upgrade(module, initial.revision()));
        }
        assertFalse(gun.upgrade(CHAMBER, 4));
        assertFalse(gun.upgrade(BARREL, 6));
        assertSame(initial, gun.state());
        assertTrue(gun.upgrade(BARREL, 5));
        assertFalse(gun.upgrade(BARREL, 5));
        assertFalse(gun.upgrade(CHAMBER, 5));
        assertTrue(gun.upgrade(BARREL, 6));
        var capped = gun.state();
        assertFalse(gun.upgrade(BARREL, 7));
        assertSame(capped, gun.state());
        assertEquals(2, capped.materials());
        assertEquals(40, gun.range());
        assertTrue(gun.upgrade(CHAMBER, 7));
        assertEquals(5, gun.damage());
    }

    @Test
    void allTwentySevenBuildsHaveUniqueModelsAndUseExactlyNineMaterialsAtMax() {
        var models = new HashSet<Integer>();
        int[] price = {0, 1, 3};
        for (int chamber = 0; chamber <= 2; chamber++) {
            for (int fuse = 0; fuse <= 2; fuse++) {
                for (int barrel = 0; barrel <= 2; barrel++) {
                    var gun = new NianGun();
                    for (int i = 0; i < 9; i++) assertTrue(gun.collect());
                    assertFalse(gun.canCollect());
                    int[] target = {chamber, fuse, barrel};
                    int revision = 9;
                    for (int part : new int[]{BARREL, CHAMBER, FUSE}) {
                        for (int level = 0; level < target[part]; level++) {
                            assertEquals(level + 1, gun.state().cost(part));
                            assertTrue(gun.upgrade(part, revision++));
                            assertFalse(gun.collect());
                        }
                    }
                    var state = gun.state();
                    assertEquals(9 - price[chamber] - price[fuse] - price[barrel], state.materials());
                    assertEquals(9, state.collected());
                    assertEquals(revision, state.revision());
                    assertEquals(4 + chamber, gun.damage());
                    assertEquals(20 - 2 * fuse, gun.cooldown());
                    assertEquals(24 + 8 * barrel, gun.range());
                    assertEquals(chamber + 3 * fuse + 9 * barrel, state.modelData());
                    assertTrue(models.add(state.modelData()));
                    assertEquals(state, fromModel(state.modelData(), state.materials()));
                    assertEquals(state.modelData() != 26, state.canUpgrade());
                }
            }
        }
        assertEquals(27, models.size());
    }

    @Test
    void spendingBetweenPickupsNeverRaisesTheLifetimeCap() {
        var gun = new NianGun();
        for (int part : new int[]{FUSE, CHAMBER, BARREL}) {
            for (int level = 1; level <= 2; level++) {
                for (int i = 0; i < level; i++) assertTrue(gun.collect());
                assertTrue(gun.upgrade(part, gun.state().revision()));
            }
        }
        assertEquals(new NianGunState(2, 2, 2, 0), gun.state());
        assertEquals(15, gun.state().revision());
        assertFalse(gun.collect());
        assertFalse(gun.canCollect());
        assertFalse(gun.state().canUpgrade());
        assertTrue(gun.fire());
        assertTrue(gun.canCollect());
        assertTrue(gun.collect());
        assertEquals(12, gun.ammo());
        assertEquals(new NianGunState(2, 2, 2, 0), gun.state());
        assertFalse(gun.canCollect());
    }

    @Test
    void badModelIdsBalancesAndLevelsCannotInventAnUpgrade() {
        assertNull(fromModel(-1, 0));
        assertNull(fromModel(27, 0));
        assertNull(fromModel(0, -1));
        assertNull(fromModel(26, 1));
        assertNull(fromModel(0, Integer.MAX_VALUE));
        assertThrows(IllegalArgumentException.class, () -> new NianGunState(3, 0, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> new NianGunState(0, -1, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> new NianGunState(1, 2, 1, 5));
    }

    @Test
    void onlyValidBoundStacksCanDescribeAnEmptyGun() {
        UUID owner = new UUID(0, 1), round = new UUID(0, 2), other = new UUID(0, 3);
        var tag = new CompoundTag();
        tag.putUUID("Owner", owner);
        tag.putUUID("sre:nianshou", round);
        tag.putInt("NianFireworks", 0);
        assertNull(NianShouKit.readGun(tag, 0, owner, null));
        tag.putString("NianAmmo", "0");
        assertNull(NianShouKit.readGun(tag, 0, owner, null));
        for (int ammo : new int[]{-1, 13, Integer.MAX_VALUE}) {
            tag.putInt("NianAmmo", ammo);
            assertNull(NianShouKit.readGun(tag, 0, owner, null));
        }
        tag.putInt("NianAmmo", 0);
        assertEquals(new NianShouKit.GunDisplay(round, INITIAL, 0), NianShouKit.readGun(tag, 0, owner, null));
        assertNull(NianShouKit.readGun(tag, 0, other, null));
        assertNull(NianShouKit.readGun(tag, 0, owner, other));
        assertNull(NianShouKit.readGun(tag, 27, owner, round));
        tag.putInt("NianAmmo", 12);
        tag.putInt("NianFireworks", 2);
        var state = new NianGunState(1, 0, 1, 2);
        assertEquals(new NianShouKit.GunDisplay(round, state, 12),
                NianShouKit.readGun(tag, state.modelData(), owner, round));
    }

    @Test
    void gunDataRestoresAllDisplayTiersFromTheGunOnUpgradeAndReload() {
        var damage = new NianGunDamage(17, 9, 41);
        var gun = new NianGun(damage);
        var tag = new CompoundTag();
        NianShouKit.writeGunData(tag, INITIAL, 0, damage);
        assertEquals(damage, NianShouKit.readGunDamage(tag));

        tag.putIntArray("NianDamage", new int[]{99, 99, 99});
        assertTrue(gun.collect());
        assertTrue(gun.upgrade(CHAMBER, gun.state().revision()));
        assertEquals(9, gun.damage());
        NianShouKit.writeGunData(tag, gun.state(), gun.ammo(), gun.damageLevels());
        assertEquals(damage, NianShouKit.readGunDamage(tag));

        assertTrue(gun.fire());
        assertTrue(gun.collect());
        NianShouKit.writeGunData(tag, gun.state(), gun.ammo(), gun.damageLevels());
        assertEquals(7, tag.getInt("NianAmmo"));
        assertEquals(damage, NianShouKit.readGunDamage(tag));
    }

    @Test
    void missingOrMalformedDisplayDamageFallsBackAsAWhole() {
        var tag = new CompoundTag();
        assertEquals(NianGunDamage.DEFAULT, NianShouKit.readGunDamage(tag));
        tag.putString("NianDamage", "17,9,41");
        assertEquals(NianGunDamage.DEFAULT, NianShouKit.readGunDamage(tag));
        for (int[] invalid : new int[][]{{17, 9}, {17, 9, 41, 1}, {0, 9, 41}, {17, 10000, 41}, {17, 9, -1}}) {
            tag.putIntArray("NianDamage", invalid);
            assertEquals(NianGunDamage.DEFAULT, NianShouKit.readGunDamage(tag));
        }
    }

    @Test
    void bashSendsOnlyTheRoundUuid() {
        var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            var request = new NianGun.Bash(new UUID(123, 456));
            NianGun.Bash.CODEC.encode(buf, request);
            assertEquals(16, buf.readableBytes());
            assertEquals(request, NianGun.Bash.CODEC.decode(buf));
            assertEquals(0, buf.readableBytes());
        } finally {
            buf.release();
        }
    }

    @Test
    void bindingRequiresTheRightHolderAndTheCurrentRound() {
        UUID owner = new UUID(0, 1), round = new UUID(0, 2), other = new UUID(0, 3);
        var tag = new CompoundTag();
        tag.putUUID("Owner", owner);
        assertFalse(NianShouKit.bound(tag, owner, round));
        tag.putUUID("sre:nianshou", round);
        assertTrue(NianShouKit.bound(tag, owner, round));
        assertFalse(NianShouKit.bound(tag, other, round));
        assertFalse(NianShouKit.bound(tag, owner, other));
        tag.putString("Owner", owner.toString());
        assertFalse(NianShouKit.bound(tag, owner, round));
    }
}
