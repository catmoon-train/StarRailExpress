package org.agmas.noellesroles.game.roles.killer.nature_spirit;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BambooStrikeTest {
    private final BambooStrike shot = new BambooStrike(new Vec3(-3, 1, 0), new Vec3(3, 1, 0));
    private final AABB player = new AABB(-0.3, 0, -0.3, 0.3, 1.8, 0.3);

    @Test
    void sweepsOnlyTheAdvancingTip() {
        assertEquals(shot.start(), shot.tip(10));
        assertEquals(shot.end(), shot.tip(16));
        assertEquals(shot.start(), shot.tip(30));
        assertEquals(0, shot.damage(player, 12));
        assertEquals(10, shot.damage(player, 13));
        assertEquals(0, shot.damage(player, 15));
        assertEquals(0, shot.damage(player, 26));
    }

    @Test
    void distinguishesGlancingHitsAndMisses() {
        assertEquals(8, shot.damage(player.move(0, 0, 0.37), 13));
        assertEquals(0, shot.damage(player.move(0, 0, 0.42), 13));
        assertEquals(0, shot.damage(player.move(0, 3, 0), 13));
    }

    @Test
    void sevenWavesPer240Ticks() {
        int waves = 0;
        for (int t = 0; t < 240; t++) {
            if (BambooStrike.waveAge(t) == 0) waves++;
        }
        assertEquals(7, waves);
        assertEquals(0, BambooStrike.waveAge(240));
    }

    @Test
    void diagonalAndVerticalShotsStayInsideBuffedRadius() {
        Vec3 offset = new Vec3(4.6, 0, -3.2);
        for (Vec3 dir : new Vec3[] { new Vec3(0, 1, 0), new Vec3(-1, -0.3, 1).normalize(), offset.normalize() }) {
            assertEquals(7.5, offset.add(dir.scale(BambooStrike.reach(offset, dir))).length(), 1e-6);
            assertEquals(7.5, offset.subtract(dir.scale(BambooStrike.reach(offset, dir.reverse()))).length(), 1e-6);
        }
    }
}
