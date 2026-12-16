package org.agmas.noellesroles.game.modes.breach;

import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.modes.breach.BreachNet.Agent;
import org.agmas.noellesroles.game.modes.breach.SkillStock.Skill;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BreachSkillTest {
    private static void check(boolean blocked, SmokeFields.Shape shape, Vec3 from, Vec3 to) {
        assertEquals(blocked, SmokeFields.intersects(shape, from, to));
        assertEquals(blocked, SmokeFields.intersects(shape, to, from));
    }

    @Test void domeUsesEllipsoidAndBoundedLineOfSight() {
        var dome = new SmokeFields.Shape(Vec3.ZERO, Vec3.ZERO, SmokeFields.DOME_RADIUS);
        check(true, dome, new Vec3(-8, 0, 4), new Vec3(8, 0, 4));
        check(true, dome, new Vec3(-8, 0, 0), Vec3.ZERO);
        check(true, dome, Vec3.ZERO, Vec3.ZERO);
        check(false, dome, new Vec3(-8, 0, 0), new Vec3(-5, 0, 0));
        check(false, dome, new Vec3(-8, 3.9, 0), new Vec3(8, 3.9, 0));
        check(false, dome, new Vec3(-8, 3, 3), new Vec3(8, 3, 3));
    }

    @Test void curtainHandlesParallelSightRoundedEndsAndElevation() {
        var wall = new SmokeFields.Shape(new Vec3(-7, 0, 0), new Vec3(7, 0, 0), SmokeFields.CURTAIN_RADIUS);
        check(true, wall, new Vec3(-9, 0, 1), new Vec3(9, 0, 1));
        check(true, wall, new Vec3(8, 0, -5), new Vec3(8, 0, 5));
        check(false, wall, new Vec3(8, 0, 1), new Vec3(9, 0, 1));
        check(true, wall, new Vec3(0, 3.29, -5), new Vec3(0, 3.29, 5));
        check(false, wall, new Vec3(0, 3.31, -5), new Vec3(0, 3.31, 5));
        check(true, wall, new Vec3(0, -5, 0), new Vec3(0, 5, 0));
        var diagonal = new SmokeFields.Shape(new Vec3(-4, 0, -4), new Vec3(4, 0, 4), SmokeFields.CURTAIN_RADIUS);
        check(true, diagonal, new Vec3(-3, 2, 3), new Vec3(3, -2, -3));
        check(false, diagonal, new Vec3(-3, 0, 3), new Vec3(-2, 0, 2));
    }

    @Test void noKitCanOverwriteAnotherActiveFieldAndRoundDropsPendingSkill() {
        var stock = new SkillStock();
        for (Agent agent : Agent.values()) {
            stock.beginRound(agent.skills, true);
            int count = 0;
            for (Skill skill : agent.skills) {
                if (skill.windup() == 0 && skill != Skill.TRAP && skill != Skill.PULL) continue;
                assertTrue(skill.radius() > 0);
                stock.fieldSkill = skill;
                count++;
            }
            assertTrue(count <= 1, agent.name());
            stock.beginRound(agent.skills, false);
            assertNull(stock.fieldSkill);
        }
    }
}
