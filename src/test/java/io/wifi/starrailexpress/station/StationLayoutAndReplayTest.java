package io.wifi.starrailexpress.station;

import io.wifi.starrailexpress.api.replay.board.ReplayBoardSavedData;
import io.wifi.starrailexpress.api.replay.board.ReplayBoardService;
import io.wifi.starrailexpress.station.gen.StationLayout;
import io.wifi.starrailexpress.station.gen.StationZone;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

class StationLayoutAndReplayTest {

    private static final Path JAVA = Path.of("src/main/java");

    @Test
    void replayScreenCenterPosMatchesOrientation() {
        var southEntry = new ReplayBoardSavedData.ReplayScreenEntry(
                "station_cinema", Level.OVERWORLD, new BlockPos(-10, 2, -62), 21, 9, Direction.SOUTH, null);
        assertEquals(new BlockPos(0, 6, -62), ReplayBoardService.screenCenterPos(southEntry));

        var eastEntry = new ReplayBoardSavedData.ReplayScreenEntry(
                "side_screen", Level.OVERWORLD, new BlockPos(10, 4, 20), 10, 6, Direction.EAST, null);
        assertEquals(new BlockPos(10, 7, 25), ReplayBoardService.screenCenterPos(eastEntry));
    }

    @Test
    void replayBoardServicePreventsUnloadedStackingAndSaving() throws Exception {
        String src = Files.readString(JAVA.resolve(
                "io/wifi/starrailexpress/api/replay/board/ReplayBoardService.java"));
        assertTrue(src.contains("public boolean shouldBeSaved()"), "ReplayTextDisplay 必须禁止持久化保存");
        assertTrue(src.contains("return false;"), "ReplayTextDisplay.shouldBeSaved 必须返回 false");
        assertTrue(src.contains("isScreenEntityTicking("), "生成前必须校验实体区块已加载且可 tick");
        assertTrue(src.contains("onEntityLoad("), "必须存在旧存档残留实体加载清理钩子");
    }

    @Test
    void allStationZonesAreWithinBlueprintBounds() {
        assertEquals(12, StationZone.values().length);
        for (StationZone zone : StationZone.values()) {
            assertFalse(zone.id.isBlank());
            assertFalse(zone.displayName.isBlank());
            assertTrue(zone.dx >= StationLayout.MIN_X && zone.dx <= StationLayout.MAX_X, zone.id + " X 越界");
            assertTrue(zone.dy >= StationLayout.MIN_Y && zone.dy <= StationLayout.MAX_Y, zone.id + " Y 越界");
            assertTrue(zone.dz >= StationLayout.MIN_Z && zone.dz <= StationLayout.MAX_Z, zone.id + " Z 越界");
            assertSame(zone, StationZone.byId(zone.id));
        }
    }

    @Test
    void serverStationClassesDoNotImportClientPackages() throws Exception {
        for (String rel : new String[]{
                "io/wifi/starrailexpress/station/StationCommand.java",
                "io/wifi/starrailexpress/station/StationEvents.java",
                "io/wifi/starrailexpress/station/StationModeVoteService.java",
                "io/wifi/starrailexpress/station/StationInfoService.java",
                "io/wifi/starrailexpress/station/block/StationActions.java",
                "io/wifi/starrailexpress/station/block/HoloScreenBlockEntity.java",
                "io/wifi/starrailexpress/station/gen/StationLayout.java"
        }) {
            String src = Files.readString(JAVA.resolve(rel));
            assertFalse(src.contains("net.minecraft.client."), rel + " 不得直接引用客户端类");
        }
    }

    @Test
    void allLayoutActionsAndInfoSourcesAreHandled() throws Exception {
        String layoutSrc = Files.readString(JAVA.resolve("io/wifi/starrailexpress/station/gen/StationLayout.java"));
        String actionsSrc = Files.readString(JAVA.resolve("io/wifi/starrailexpress/station/block/StationActions.java"));
        String infoSrc = Files.readString(JAVA.resolve("io/wifi/starrailexpress/station/StationInfoService.java"));

        Set<String> supportedActions = new HashSet<>();
        supportedActions.add("none");
        supportedActions.add("cinema_cycle");
        Matcher caseMatcher = Pattern.compile("case\\s+([^\\n>-]+)->").matcher(actionsSrc);
        Pattern literalPattern = Pattern.compile("\"([a-z0-9_]+)\"");
        while (caseMatcher.find()) {
            Matcher lit = literalPattern.matcher(caseMatcher.group(1));
            while (lit.find()) {
                supportedActions.add(lit.group(1));
            }
        }

        Set<String> supportedInfoSources = new HashSet<>();
        Matcher infoCaseMatcher = Pattern.compile("case\\s+\"([a-z0-9_]+)\"\\s*->\\s*compute[A-Za-z]+\\(").matcher(infoSrc);
        while (infoCaseMatcher.find()) {
            supportedInfoSources.add(infoCaseMatcher.group(1));
        }

        Matcher terminalMatcher = Pattern.compile("addTerminal\\([^\\n;]+,\\s*\"([a-z0-9_]+)\",\\s*0x[0-9A-Fa-f]+\\s*\\)").matcher(layoutSrc);
        int terminalCount = 0;
        while (terminalMatcher.find()) {
            terminalCount++;
            String action = terminalMatcher.group(1);
            assertTrue(supportedActions.contains(action), "未处理的终端 action: " + action);
        }
        assertTrue(terminalCount >= 40, "全站终端数量过少: " + terminalCount);

        Matcher screenMatcher = Pattern.compile("HoloScreenBlockEntity\\.STYLE_[A-Z_]+,\\s*\\d+,\\s*\"([a-z0-9_]+)\"(?:,\\s*\"([a-z0-9_]*)\")?\\s*\\)").matcher(layoutSrc);
        int screenCount = 0;
        while (screenMatcher.find()) {
            screenCount++;
            String action = screenMatcher.group(1);
            String infoSource = screenMatcher.group(2);
            assertTrue(supportedActions.contains(action), "未处理的全息屏幕 action: " + action);
            if (infoSource != null && !infoSource.isEmpty()) {
                assertTrue(supportedInfoSources.contains(infoSource), "未处理的全息屏幕 infoSource: " + infoSource);
            }
        }
        assertTrue(screenCount >= 12, "全站全息大屏数量过少: " + screenCount);
    }
}
