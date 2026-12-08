package io.wifi.starrailexpress.progression;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ProgressionDataManagerMergeTest {

    private static ProgressionState.PassQuest quest(
            String id,
            ProgressionState.QuestCategory category,
            int progress,
            int target,
            boolean rewarded) {
        ProgressionState.PassQuest q = new ProgressionState.PassQuest();
        q.id = id;
        q.title = id;
        q.category = category;
        q.progress = progress;
        q.target = target;
        q.rewarded = rewarded;
        return q;
    }

    @Test
    void fromJsonReconcilesCompactProgressAndRewardedWhenLongAndShortKeysCoexist() {
        String json = """
                {
                  "level": 1,
                  "experience": 40,
                  "totalExperience": 40,
                  "claimedCoinRewards": 10,
                  "claimedLootRewards": 0,
                  "lv": 2,
                  "xp": 20,
                  "txp": 120,
                  "ccr": 90,
                  "clr": 1,
                  "activeQuests": [
                    { "id": "daily_play", "category": "DAILY", "progress": 1, "target": 1, "rewarded": false },
                    { "id": "weekly_play", "category": "WEEKLY", "progress": 2, "target": 3, "rewarded": false }
                  ],
                  "ct": [0, 1, 1, 1, 1, 3, 3, 1]
                }
                """;

        ProgressionState parsed = ProgressionDataManager.fromJson(json);

        assertEquals(2, parsed.level);
        assertEquals(20, parsed.experience);
        assertEquals(120, parsed.totalExperience);
        assertEquals(90, parsed.claimedCoinRewards);
        assertEquals(1, parsed.claimedLootRewards);
        assertEquals(2, parsed.activeQuests.size());
        assertTrue(parsed.activeQuests.get(0).rewarded);
        assertEquals(3, parsed.activeQuests.get(1).progress);
        assertTrue(parsed.activeQuests.get(1).rewarded);
    }

    @Test
    void mergeStatesPreservesLocalCompletedProgressAndRemoteRewardedFlags() {
        long dayWindow = 20_000L * 24L * 60L * 60L * 1000L + 10_000L;

        ProgressionState remote = ProgressionState.createDefault();
        remote.level = 2;
        remote.experience = 20;
        remote.totalExperience = 120;
        remote.claimedCoinRewards = 80;
        remote.claimedLootRewards = 1;
        remote.lastQuestRefreshTime = dayWindow;
        remote.lastWeeklyRefreshTime = dayWindow;
        remote.activeQuests.add(quest("daily_win", ProgressionState.QuestCategory.DAILY, 1, 1, true));
        remote.activeQuests.add(quest("daily_kill", ProgressionState.QuestCategory.DAILY, 0, 3, false));

        ProgressionState local = ProgressionState.createDefault();
        local.level = 2;
        local.experience = 65;
        local.totalExperience = 165;
        local.claimedCoinRewards = 60;
        local.claimedLootRewards = 0;
        local.lastQuestRefreshTime = dayWindow + 5_000L;
        local.lastWeeklyRefreshTime = dayWindow + 5_000L;
        local.activeQuests.add(quest("daily_win", ProgressionState.QuestCategory.DAILY, 1, 1, false));
        local.activeQuests.add(quest("daily_kill", ProgressionState.QuestCategory.DAILY, 3, 3, true));
        local.mapPlayCounts.put("areas_qiyucun", 4);

        ProgressionState merged = ProgressionDataManager.mergeStates(remote, local);

        assertEquals(2, merged.level);
        assertEquals(65, merged.experience);
        assertEquals(165, merged.totalExperience);
        assertEquals(80, merged.claimedCoinRewards);
        assertEquals(1, merged.claimedLootRewards);
        // Remote rewarded=true on daily_win must NOT be lost even though local had rewarded=false
        assertTrue(merged.activeQuests.get(0).rewarded);
        // Local completion + rewarded=true on daily_kill must survive revision-conflict reload
        assertEquals(3, merged.activeQuests.get(1).progress);
        assertTrue(merged.activeQuests.get(1).rewarded);
        assertEquals(4, merged.mapPlayCounts.get("areas_qiyucun"));
    }

    @Test
    void mergeStatesDoesNotOverwriteNewDayDailyQuestsWithStaleLocalWindow() {
        long yesterday = 19_999L * 24L * 60L * 60L * 1000L + 10_000L;
        long today = 20_000L * 24L * 60L * 60L * 1000L + 10_000L;

        ProgressionState remote = ProgressionState.createDefault();
        remote.lastQuestRefreshTime = today;
        remote.activeQuests.add(quest("daily_play", ProgressionState.QuestCategory.DAILY, 0, 1, false));

        ProgressionState local = ProgressionState.createDefault();
        local.lastQuestRefreshTime = yesterday;
        local.activeQuests.add(quest("daily_play", ProgressionState.QuestCategory.DAILY, 1, 1, true));
        local.mapPlayCounts.put("areas_old", 9);

        ProgressionState merged = ProgressionDataManager.mergeStates(remote, local);

        assertEquals(0, merged.activeQuests.get(0).progress);
        assertFalse(merged.activeQuests.get(0).rewarded);
        assertNull(merged.mapPlayCounts.get("areas_old"));
    }
}
