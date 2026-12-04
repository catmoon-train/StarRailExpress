/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package org.agmas.noellesroles.game.fake_steve;

/** Pure balance rules shared by the server director and tests. */
public final class FakeSteveRules {
    public static final int SAFE_SANITY = 70;
    public static final int CORPSE_RISK = 25;
    public static final int FACE_TO_FACE_TICKS = 5 * 20;
    public static final int ASSIMILATION_TICKS = 3 * 20;
    public static final long HUNT_ROOM_RECALL_INTERVAL_TICKS = 90L * 20L;
    /** 真正死亡后等待 35 秒，再检查是否仍死亡并结算复活。 */
    public static final long DEATH_REVIVE_DELAY_TICKS = 35L * 20L;
    /** 等待结束时仍处于死亡状态，则有 10% 概率复活并被夺舍。 */
    public static final int DEATH_REVIVE_CHANCE_PERCENT = 10;
    /** 伪人时刻（进入最终狩猎、全体伪人永久疯魔后）持续 2 分钟；到点所有仍存活的伪人会因到达不了那个地方而死亡。 */
    public static final long MOMENT_DURATION_TICKS = 2L * 60L * 20L;
    public static final long MANUAL_CONTROL_TICKS = 10L * 20L;
    public static final long MANUAL_CONTROL_COOLDOWN_TICKS = 80L * 20L;

    private FakeSteveRules() {
    }

    public static int apparitionRisk(int sanity, int nearbyBodies) {
        int clampedSanity = Math.max(0, Math.min(100, sanity));
        int bodies = Math.max(0, nearbyBodies);
        return Math.max(0, SAFE_SANITY - clampedSanity) + CORPSE_RISK * bodies;
    }

    public static boolean hasWon(int livingFakeSteves, int livingPlayers) {
        return livingPlayers > 0 && livingFakeSteves >= 0
                && livingFakeSteves * 100 > livingPlayers * 60;
    }

    /** The 60% threshold starts the endgame hunt; it is no longer an instant win. */
    public static boolean shouldStartHunt(int livingFakeSteves, int livingPlayers) {
        return hasWon(livingFakeSteves, livingPlayers);
    }

    /** The faction wins the hunt only after no living human remains. */
    public static boolean shouldDeclareHuntVictory(int livingHumans) {
        return livingHumans == 0;
    }

    public static boolean shouldRecallHuntPlayers(long currentTick, long nextRecallTick) {
        return currentTick >= nextRecallTick;
    }

    public static boolean canAssimilate(int nearbyLivingFakes, int otherLivingHumans,
            int uninterruptedTicks) {
        return nearbyLivingFakes >= 2 && otherLivingHumans == 0
                && uninterruptedTicks >= ASSIMILATION_TICKS;
    }

    public static boolean hasFaceToFaceCommunication(int uninterruptedTicks) {
        return uninterruptedTicks >= FACE_TO_FACE_TICKS;
    }

    /** 掷骰：随机数落在 [0,10) 时才复活并被夺舍（10%）。 */
    public static boolean shouldReviveAfterDeath(int rollPercent) {
        return rollPercent >= 0 && rollPercent < DEATH_REVIVE_CHANCE_PERCENT;
    }
}
