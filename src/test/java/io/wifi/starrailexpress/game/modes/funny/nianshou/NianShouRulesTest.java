package io.wifi.starrailexpress.game.modes.funny.nianshou;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

import static io.wifi.starrailexpress.game.modes.funny.nianshou.NianShouRules.*;
import static org.junit.jupiter.api.Assertions.*;

class NianShouRulesTest {
    private static final UUID BEAST = new UUID(0, 1), A = new UUID(0, 2), B = new UUID(0, 3), OUT = new UUID(0, 100);
    private final NianShouRules rules = new NianShouRules(List.of(BEAST, A, B));

    private static NianShouRules match(int count) {
        return new NianShouRules(IntStream.rangeClosed(1, count).mapToObj(i -> new UUID(0, i)).toList());
    }

    @Test
    void drawIsWithoutReplacementAndHealthOnlyUsesStartingCounts() {
        assertThrows(IllegalArgumentException.class, () -> new NianShouRules(List.of(A)));
        assertThrows(IllegalArgumentException.class, () -> new NianShouRules(List.of(A, A)));
        assertEquals(120, match(2).maxBeastHealth);
        for (int[] sample : new int[][]{{2,1},{5,1},{6,1},{7,1},{11,1},{12,2},{17,2},{18,3},{23,3},{24,4},{42,7}}) {
            var game = match(sample[0]);
            assertEquals(sample[1], game.beasts.size());
            assertEquals(sample[1], game.beasts.stream().distinct().count());
            if (sample[0] % 6 == 0) assertEquals(360, game.maxBeastHealth);
        }
        assertEquals(369, match(43).maxBeastHealth);
        var game = new NianShouRules(List.of(B, A, BEAST));
        assertTrue(game.isBeast(B));
        assertFalse(game.isBeast(BEAST));
        game.retire(A);
        assertEquals(180, game.maxBeastHealth);
        assertFalse(game.active(OUT));
    }

    @Test
    void rejectedInputsDoNotActivateSkillsAndUpgradingCannotShortenCurrentCooldown() {
        assertEquals(-1, rules.use(A, Skill.SHOT, -1, 20));
        assertEquals(-1, rules.use(OUT, Skill.SHOT, 0, 20));
        assertEquals(-1, rules.use(BEAST, Skill.FIRECRACKER, 0, 40));
        assertEquals(-1, rules.use(A, Skill.CLAW, 0, 24));
        assertEquals(0, rules.use(A, Skill.SHOT, 0, 20));
        assertEquals(-1, rules.use(A, Skill.SHOT, 0, 20));
        assertEquals(-1, rules.use(A, Skill.FIRECRACKER, 0, 40));
        assertEquals(0, rules.use(B, Skill.SHOT, 0, 20));
        assertEquals(16, rules.use(A, Skill.SHOT, 4, 16));
        assertEquals(1, rules.use(A, Skill.SHOT, 19, 16));
        assertEquals(0, rules.use(A, Skill.SHOT, 20, 16));
        assertEquals(0, rules.use(A, Skill.SHOT, 36, 16));
        rules.retire(A);
        assertEquals(-1, rules.use(A, Skill.SHOT, 60, 16));
    }

    @Test
    void noSelfDamageFriendlyFireWrongWeaponOrSpectatorDamage() {
        assertFalse(rules.allowHit(A, B, Skill.SHOT, 0));
        assertFalse(rules.allowHit(A, BEAST, Skill.ROAR, 0));
        assertFalse(rules.allowHit(BEAST, BEAST, Skill.CLAW, 0));
        assertFalse(rules.allowHit(BEAST, A, Skill.SHOT, 0));
        assertFalse(rules.allowHit(OUT, BEAST, Skill.SHOT, 0));
        assertFalse(rules.allowHit(A, BEAST, Skill.FIRECRACKER, 0));
        assertFalse(rules.allowHit(A, BEAST, Skill.SHOT, -1));
        assertFalse(match(12).allowHit(BEAST, A, Skill.ROAR, 0));
        assertTrue(rules.allowHit(BEAST, A, Skill.ROAR, 0));
        assertTrue(rules.allowHit(A, BEAST, Skill.SHOT, 0));
    }

    @Test
    void simultaneousChargesHaveIndependentHitListsAndCrowdControl() {
        var two = match(12);
        for (UUID id : List.of(BEAST, A)) {
            assertEquals(0, two.use(id, Skill.CHARGE, 0, Skill.CHARGE.cooldown));
            assertEquals(Phase.CHARGE, two.phase(id, 19));
            assertFalse(two.allowHit(id, B, Skill.CHARGE, 19));
            assertEquals(-1, two.use(id, Skill.CLAW, 19, Skill.CLAW.cooldown));
            assertEquals(Phase.DASH, two.phase(id, 20));
            assertTrue(two.allowHit(id, B, Skill.CHARGE, 20));
            assertFalse(two.allowHit(id, B, Skill.CHARGE, 21));
        }
        assertTrue(two.startle(BEAST, 21));
        assertEquals(Phase.STUN, two.phase(BEAST, 22));
        assertEquals(Phase.DASH, two.phase(A, 27));
        assertEquals(Phase.IDLE, two.phase(A, 28));
        assertEquals(0, two.use(A, Skill.CHARGE, 160, Skill.CHARGE.cooldown));
        assertTrue(two.allowHit(A, B, Skill.CHARGE, 180));
        two.onZero(B).run();
        assertFalse(two.allowHit(B, BEAST, Skill.SHOT, 181));
        assertFalse(two.allowHit(A, B, Skill.CLAW, 190));
    }

    @Test
    void firecrackersInterruptWindupOrDashAndCannotExtendStun() {
        for (int interrupt : new int[]{FUSE, WINDUP + 2}) {
            var game = match(2);
            assertEquals(0, game.use(BEAST, Skill.CHARGE, 0, Skill.CHARGE.cooldown));
            assertTrue(game.startle(BEAST, interrupt));
            assertEquals(Phase.STUN, game.phase(BEAST, interrupt + 39));
            assertFalse(game.startle(BEAST, interrupt + 39));
            assertFalse(game.allowHit(BEAST, A, Skill.CHARGE, interrupt + 1));
            assertEquals(-1, game.use(BEAST, Skill.ROAR, interrupt + 39, Skill.ROAR.cooldown));
            assertEquals(Phase.IDLE, game.phase(BEAST, interrupt + 40));
            assertEquals(0, game.use(BEAST, Skill.ROAR, interrupt + 40, Skill.ROAR.cooldown));
            assertFalse(game.startle(BEAST, interrupt + 119));
            assertTrue(game.startle(BEAST, interrupt + 120));
        }
    }

    @Test
    void attackGeometryRespectsFacingVisibleModelAndClippedRayEndpoint() {
        Vec3 forward = new Vec3(0, 0, 1);
        assertTrue(inClaw(forward, forward.scale(3.5)));
        assertFalse(inClaw(forward, forward.scale(3.51)));
        assertFalse(inClaw(forward, forward.scale(-1)));
        Vec3 feet = new Vec3(0, 0, 8);
        Vec3 start = new Vec3(.6, 1.74, 0);
        Vec3 end = start.add(forward.scale(24));
        Vec3 near = shotHit(start, end, feet).orElseThrow();
        assertEquals(7.375, near.z, 1e-6);
        assertTrue(shotHit(start, near, feet.add(0, 0, 6)).isEmpty());
        assertTrue(shotHit(start, start.add(0, 0, 7), feet).isEmpty());
        assertTrue(shotHit(start, end, feet.add(-.1, 0, 0)).isEmpty());
        assertTrue(shotHit(start.add(0, .02, 0), end.add(0, .02, 0), feet).isEmpty());
        assertEquals(start, shotHit(start, end, Vec3.ZERO).orElseThrow());
    }

    @Test
    void lastHuntersUseOnlyTheOriginalHunterRosterAndRoundUp() {
        // 45 名参赛者中 7 只年兽、38 名讨伐者，剩 9 人不亮，剩 8 人才亮。
        var game = match(45);
        assertFalse(game.lastHunters());
        for (int i = 8; i <= 36; i++) game.onZero(new UUID(0, i)).run();
        game.retire(BEAST);
        game.onZero(A).run();
        assertFalse(game.lastHunters());
        game.retire(new UUID(0, 37));
        assertTrue(game.lastHunters());
        for (int i = 38; i <= 45; i++) game.onZero(new UUID(0, i)).run();
        assertFalse(game.lastHunters());
        assertTrue(match(2).lastHunters());
        for (int size : new int[]{6, 7, 11, 12, 38}) {
            var round = match(size);
            int limit = Math.ceilDiv(size - round.beasts.size(), 5);
            for (int i = round.beasts.size() + 1; i < size - limit; i++) round.retire(new UUID(0, i));
            assertFalse(round.lastHunters());
            round.onZero(new UUID(0, size - limit)).run();
            assertTrue(round.lastHunters());
        }
    }

    @Test
    void onlyBeastsPulseForFourSecondsEveryTwentyAndEndgameNeverBlinks() {
        assertFalse(revealBeasts(-1, true));
        for (int tick = 0; tick <= 1200; tick++) {
            boolean pulse = tick >= 400 && tick < 480 || tick >= 800 && tick < 880 || tick == 1200;
            assertEquals(pulse, revealBeasts(tick, false));
            assertTrue(revealBeasts(tick, true));
        }
        assertTrue(NianSight.visible(16 * 16, false));
        assertFalse(NianSight.visible(256.01, false));
        assertTrue(NianSight.visible(300 * 300, true));
    }

    @Test
    void lastBeastMustFallAndZeroHealthWinsOverTimeout() {
        var two = match(12);
        two.onZero(B).run();
        two.onZero(BEAST).run();
        assertEquals(Outcome.PLAYING, two.outcome(false));
        assertEquals(Outcome.SURVIVED, two.outcome(true));
        assertTrue(two.won(BEAST, Outcome.SURVIVED));
        assertTrue(two.won(A, Outcome.SURVIVED));
        assertFalse(two.won(B, Outcome.SURVIVED));
        two.onZero(A).run();
        assertEquals(Outcome.DEFEATED, two.outcome(true));
        assertTrue(two.won(B, Outcome.DEFEATED));
        assertFalse(two.won(OUT, Outcome.DEFEATED));
        assertFalse(two.won(BEAST, Outcome.DEFEATED));
    }

    @Test
    void timeoutTeamWipeAndDisconnectUseDistinctOutcomes() {
        assertEquals(Outcome.SURVIVED, rules.outcome(true));
        rules.retire(A);
        rules.retire(A);
        assertEquals(Outcome.PLAYING, rules.outcome(false));
        assertFalse(rules.won(A, Outcome.DEFEATED));
        rules.retire(B);
        assertEquals(Outcome.ELIMINATED, rules.outcome(false));
        assertTrue(rules.won(BEAST, Outcome.ELIMINATED));
        rules.retire(BEAST);
        assertEquals(Outcome.EMPTY, rules.outcome(true));
        assertFalse(rules.won(BEAST, Outcome.EMPTY));
        var next = match(12);
        next.retire(BEAST);
        assertEquals(Outcome.PLAYING, next.outcome(false));
        next.retire(A);
        assertEquals(Outcome.DEFEATED, next.outcome(false));
    }
}
