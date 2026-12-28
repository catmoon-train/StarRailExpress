package io.wifi.starrailexpress.content.vote.client;

import io.wifi.starrailexpress.content.vote.client.SpringVoteLayout.Box;
import org.junit.jupiter.api.Test;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import javax.imageio.ImageIO;

import static org.junit.jupiter.api.Assertions.*;

class SpringVoteLayoutTest {
    private static final int[][] SIZES = {
            {320, 240}, {360, 312}, {374, 300}, {375, 300}, {427, 240}, {450, 400}, {499, 300}, {500, 300},
            {640, 360}, {854, 480}, {960, 540}, {1260, 540}, {1920, 1080}, {2560, 1080}
    };

    private static void inside(Box box, int w, int h) {
        assertTrue(box.w() > 0 && box.h() > 0 && box.x() >= 0 && box.y() >= 0 && box.right() <= w && box.bottom() <= h,
                () -> box + " in " + w + "x" + h);
    }

    @Test void themeIsSeparateFromBallots() {
        for (int[] size : SIZES) {
            int w = size[0], h = size[1];
            var pools = SpringVoteLayout.pools(w, size[1]);
            inside(pools.list(), w, size[1]);
            inside(pools.panel(), w, size[1]);
            assertTrue(pools.list().right() < pools.panel().x());
            assertTrue(pools.list().y() > 20);
            assertEquals(-1, SpringVoteLayout.modes(w, h, 11, 0).rowAt(w - 61, 14));
            assertEquals(-1, SpringVoteLayout.maps(w, h, 17, 0).rowAt(w - 61, 14));
        }
    }

    @Test void springCoupletsLeaveListAndScrollClear() {
        for (int h : new int[]{240, 300, 360, 400, 540, 720, 1080}) {
            for (int w : new int[]{320, 375, 450, 499, 500, 569, 570, 640, 854, 960, 1260, 1920, 2560}) {
                var decor = SpringVoteLayout.decorations(w, h);
                Box left = decor.left(), right = decor.right();
                inside(left, w, h);
                inside(right, w, h);
                assertEquals(w - left.right(), right.x());
                assertEquals(left.y(), right.y());
                assertTrue(right.y() >= 25);
                var modes = SpringVoteLayout.modes(w, h, 14, 0);
                var maps = SpringVoteLayout.maps(w, h, 15, 0);
                if (decor.couplets()) {
                    assertEquals(8 * left.w(), left.h());
                    assertTrue(left.right() < modes.list().x() && right.x() > modes.picture().right() + 4);
                    assertTrue(left.right() < maps.list().x() && right.x() > maps.panel().right());
                } else {
                    assertEquals(left.w(), left.h());
                    assertTrue(left.bottom() <= SpringVoteLayout.header(h));
                    assertTrue(right.bottom() < maps.panel().y());
                }
            }
        }
    }

    @Test void singleColumnFitsCommonVotesWithoutCroppingInk() {
        for (int[] size : SIZES) for (int total : new int[]{2, 4, 5, 8, 11, 12, 14, 30, 125}) {
            int w = size[0], h = size[1];
            var m = SpringVoteLayout.modes(w, h, total, 0);
            assertTrue(m.count() >= Math.min(14, total));
            if (w >= 960 && h >= 540) assertTrue(m.count() >= Math.min(30, total));
            assertTrue(m.stride() >= 12);
            assertTrue(m.list().cx() < w / 2 && m.track().right() < m.picture().x());
            assertEquals(2 * m.picture().h(), m.picture().w());
            assertEquals(m.picture().bottom(), m.caption().y());
            assertEquals(m.picture().w(), m.caption().w());
            for (Box b : new Box[]{m.list(), m.track(), m.picture(), m.caption()}) {
                inside(b, w, h);
                assertTrue(b.y() >= SpringVoteLayout.header(h));
            }
            assertEquals(-1, m.rowAt(m.picture().cx(), m.picture().cy()));
            assertEquals(-1, m.rowAt(m.track().cx(), m.track().cy()));
            assertEquals(-1, m.rowAt(m.list().cx(), m.list().bottom()));
            for (int i = 0; i < m.count(); i++) {
                Box row = m.row(i);
                assertEquals(m.list().x(), row.x());
                assertEquals(i, m.rowAt(row.x(), row.y()));
                assertEquals(i, m.rowAt(row.right() - .01, row.bottom() - .01));
            }
        }
    }

    @Test void longListScrollReachesEveryCandidateWithoutMovingPainting() {
        for (int[] size : SIZES) for (int total : new int[]{11, 14, 30, 101}) {
            int w = size[0], h = size[1];
            var m = SpringVoteLayout.modes(w, h, total, 0);
            int max = total - m.count();
            assertEquals(0, m.scrollTo(m.track().y()));
            assertEquals(max, m.scrollTo(m.track().bottom()));
            assertEquals(max, m.reveal(total - 1));
            for (int index = 0; index < total; index++) {
                var scrolled = SpringVoteLayout.modes(w, h, total, m.reveal(index));
                assertEquals(m.picture(), scrolled.picture());
                assertEquals(m.caption(), scrolled.caption());
                assertTrue(scrolled.first() <= index && index < scrolled.first() + scrolled.count());
                var row = scrolled.row(index - scrolled.first());
                assertEquals(index, scrolled.rowAt(row.cx(), row.cy()));
                assertEquals(0, scrolled.reveal(0));
                assertEquals(scrolled.first(), scrolled.reveal(index));
            }
        }
        var empty = SpringVoteLayout.modes(320, 240, 0, 40);
        assertEquals(0, empty.first());
        assertEquals(-1, empty.rowAt(empty.list().cx(), empty.list().cy()));
    }

    @Test void selectedOriginalIndexLocksThePaintingUntilRevote() {
        assertEquals(0, ModePainting.displayed(5, -1, 0, -1));
        assertEquals(1, ModePainting.displayed(5, -1, 0, 1));
        assertEquals(0, ModePainting.displayed(5, 0, 4, 3));
        assertEquals(1, ModePainting.displayed(5, 1, 4, 3));
        assertEquals(2, ModePainting.displayed(3, 4, 4, -1));
        assertEquals(-1, ModePainting.displayed(0, -1, 0, -1));
    }

    private InputStream springArt(String name) {
        String path = "/assets/starrailexpress/textures/gui/vote/spring/" + name + ".png";
        assertNotNull(getClass().getResource(path + ".mcmeta"), name);
        var stream = getClass().getResourceAsStream(path);
        assertNotNull(stream, name);
        return stream;
    }

    @Test void inscriptionMatchesOnlyTheFullDisplayedName() {
        for (String title : List.of("普通谋杀模式", "职业轮选模式", "生化狂潮", "阳光（黑暗）自选模式", "回声托运站",
                "回声托运站（开发中）", "第四房间")) {
            assertEquals(title, InkInscription.TITLES.get(InkInscription.index(title)));
        }
        for (String other : List.of("普通谋杀", "自定义 · 生化狂潮", "Murder", "模式 30", "普通謀殺模式", "回声托运站 ", "journey")) {
            assertEquals(-1, InkInscription.index(other));
        }
        assertEquals(InkInscription.TITLES.size(), InkInscription.TITLES.stream().distinct().count());
    }

    @Test void customInscriptionFitsNarrowPaperWithoutDroppingText() {
        int height = SpringVoteLayout.modes(320, 240, 26, 0).picture().h();
        assertEquals(6, InkInscription.rows("普通謀殺模式", height));
        assertEquals(6, InkInscription.rows("十二字中文自定义模式测试", height));
        assertEquals(7, InkInscription.rows("十三字中文自定义模式测试甲", height));
        assertEquals(12, InkInscription.rows("十二字中文自定义模式测试", 270));
        assertEquals(3, InkInscription.rows("𠀀模式", height));
        assertEquals(0, InkInscription.rows("自定义 · 模式 30（A）", height));
        assertEquals(-1, InkInscription.wordBreak("Express-Service"));
        String english = "Night Train: Express Service";
        int split = InkInscription.wordBreak(english);
        assertEquals("Night Train:", english.substring(0, split));
        assertEquals("Express Service", english.substring(split + 1));
    }

    @Test void eachInscriptionHasInkAndTransparentMargins() throws IOException {
        try (var stream = springArt("ink_titles")) {
            var atlas = ImageIO.read(stream);
            int w = InkInscription.WIDTH, h = InkInscription.HEIGHT;
            assertEquals(w * InkInscription.COLS, atlas.getWidth());
            assertEquals(h * InkInscription.ROWS, atlas.getHeight());
            for (String title : InkInscription.TITLES) {
                int slot = InkInscription.index(title);
                int left = slot % InkInscription.COLS * w, top = slot / InkInscription.COLS * h;
                boolean ink = false;
                for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
                    int alpha = atlas.getRGB(left + x, top + y) >>> 24;
                    if (x == 0 || y == 0 || x == w - 1 || y == h - 1) assertEquals(0, alpha, title);
                    if (alpha > 128) ink = true;
                }
                assertTrue(ink, title);
            }
        }
    }

    @Test void horizontalNamesFitBothTypeSizesAndKeepTheFullTitle() throws IOException {
        try (var stream = springArt("ink_names")) {
            var names = ImageIO.read(stream);
            int w = InkInscription.LABEL_WIDTH, h = InkInscription.LABEL_HEIGHT;
            assertEquals(2 * w, names.getWidth());
            assertEquals(InkInscription.LABEL_ROWS * h, names.getHeight());
            for (String title : InkInscription.TITLES) {
                int slot = InkInscription.index(title);
                int left = slot % 2 * w, top = slot / 2 * h;
                for (int em : new int[]{InkInscription.LIST_EM, InkInscription.CAPTION_EM}) {
                    int count = title.codePointCount(0, title.length());
                    assertTrue(count * em <= w, title);
                    for (int c = 0; c < count; c++) {
                        if (Character.isSpaceChar(title.codePointAt(c))) continue;
                        int ink = 0;
                        for (int x = 0; x < em; x++) for (int y = 0; y < em; y++) {
                            if (names.getRGB(left + c * em + x, top + y) >>> 24 > 150) ink++;
                        }
                        assertTrue(ink > em, title + " 字位 " + c);
                    }
                    top += em;
                }
            }
        }
    }

    @Test void tallyArtRequiresAnExactLocalizedCount() {
        assertTrue(InkInscription.hasTallyGlyphs("0", "0 票"));
        assertTrue(InkInscription.hasTallyGlyphs("123", "123 票"));
        assertFalse(InkInscription.hasTallyGlyphs("1", "11 票"));
        assertFalse(InkInscription.hasTallyGlyphs("2", "2票"));
        assertFalse(InkInscription.hasTallyGlyphs("3", "3 votes"));
        assertFalse(InkInscription.hasTallyGlyphs("4", ""));
        assertFalse(InkInscription.hasTallyGlyphs("-1", "-1 票"));
    }

    @Test void bindingPiecesStayInTheirOwnAtlasRegions() throws IOException {
        try (var stream = springArt("ink_binding")) {
            var binding = ImageIO.read(stream);
            assertEquals(InkMount.WIDTH, binding.getWidth());
            assertEquals(InkMount.HEIGHT, binding.getHeight());
            boolean[] used = new boolean[InkMount.WIDTH * InkMount.HEIGHT];
            for (InkMount part : InkMount.values()) {
                inside(new Box(part.u, part.v, part.w, part.h), InkMount.WIDTH, InkMount.HEIGHT);
                int ink = 0;
                for (int y = part.v; y < part.v + part.h; y++) for (int x = part.u; x < part.u + part.w; x++) {
                    int index = y * InkMount.WIDTH + x;
                    assertFalse(used[index], part.name());
                    used[index] = true;
                    if (binding.getRGB(x, y) >>> 24 > 128) ink++;
                }
                assertTrue(ink > part.w, part.name());
            }
        }
    }

    @Test void captionPaperLeavesLightGroundForRules() throws IOException {
        try (var stream = springArt("ink_paper")) {
            var paper = ImageIO.read(stream);
            assertEquals(960, paper.getWidth());
            assertEquals(180, paper.getHeight());
            int darkest = 255;
            for (int y = 0; y < 180; y++) for (int x = 0; x < 960; x++) {
                int pixel = paper.getRGB(x, y);
                assertEquals(255, pixel >>> 24);
                darkest = Math.min(darkest, pixel >> 8 & 255);
            }
            assertTrue(darkest >= 165, "纸面山影不能压过说明文字");
        }
    }

    @Test void paintingsMapAliasesAndHaveMatchingResources() throws IOException {
        assertEquals("murder", ModePainting.forMode("mode:sre:murder"));
        assertEquals("biohazard", ModePainting.forMode("noellesroles:biohazard"));
        assertEquals("lovers", ModePainting.forMode("mode:wifi:lover"));
        assertEquals("role_rotation_single_select", ModePainting.forMode("mode:haiman:role_rotation_single_select"));
        assertEquals("dark_role_mode", ModePainting.forMode("mode:dark_role_pick"));
        assertEquals("journey", ModePainting.forMode("mode:thirdparty:unknown"));
        assertEquals("journey", ModePainting.forMode(null));
        for (String id : ModePainting.NAMES) {
            assertEquals(id, ModePainting.forMode("mode:test:" + id));
            try (var png = new DataInputStream(springArt("ink/" + id))) {
                png.skipNBytes(16);
                assertEquals(960, png.readInt(), id);
                assertEquals(480, png.readInt(), id);
            }
        }
    }

    @Test void missingArtUsesTheSameJourneyAsAnUnpairedMode() {
        var journey = SpringFestival.art("ink/journey");
        var lovers = SpringFestival.art("ink/lovers");
        String alias = ModePainting.forMode("mode:wifi:lover");
        assertEquals(lovers, SpringModeVote.resolvePainting(alias, lovers::equals));
        assertEquals(journey, SpringModeVote.resolvePainting(alias, location -> false));
        for (String id : List.of("mode:custom:next_spring", "mode:custom:season/one", "")) {
            assertEquals(journey, SpringModeVote.resolvePainting(ModePainting.forMode(id), location -> true));
        }
    }

    @Test void springPaintingsLeaveLightPaperBehindVerticalTitles() throws IOException {
        for (String id : ModePainting.NAMES) {
            try (var stream = springArt("ink/" + id)) {
                var picture = ImageIO.read(stream);
                int left = picture.getWidth() / 12 - InkInscription.WIDTH / 2;
                int darkest = 255;
                for (int y = 0; y < picture.getHeight(); y++) {
                    for (int x = left; x < left + InkInscription.WIDTH; x++) {
                        int pixel = picture.getRGB(x, y);
                        darkest = Math.min(darkest, pixel >> 8 & 255);
                    }
                }
                assertTrue(darkest >= 150, id + " 题签留白太暗：" + darkest);
            }
        }
    }

    @Test void springDestinationsAndTrainArePackaged() throws IOException {
        for (String id : List.of("door_hotel", "aurora_terminal", "skyharbor")) {
            try (var stream = springArt("maps/" + id)) {
                var picture = ImageIO.read(stream);
                assertEquals(picture.getWidth(), picture.getHeight());
                assertTrue(picture.getWidth() >= 640);
            }
        }
        for (String layer : List.of("express", "viaduct", "steam", "wheel", "connecting_rod", "crank_pin")) {
            try (var stream = springArt(layer)) {
                assertTrue(ImageIO.read(stream).getColorModel().hasAlpha(), layer);
            }
        }
    }

    @Test void mapWindowAndSubmitButtonKeepIndependentTargets() {
        for (int[] size : SIZES) for (int total : new int[]{1, 4, 7, 8, 21}) for (int focus = 0; focus < total; focus++) {
            int w = size[0], h = size[1];
            var m = SpringVoteLayout.maps(w, h, total, focus);
            assertTrue(m.first() <= focus && focus < m.first() + m.count());
            assertEquals(m.gate().w(), m.gate().h());
            assertTrue(m.inWindow(m.gate().cx(), m.gate().cy()));
            assertFalse(m.inWindow(m.gate().x(), m.gate().y()));
            assertTrue(m.gate().right() < m.caption().x());
            assertTrue(m.caption().bottom() <= m.detail().y());
            assertTrue(m.detail().h() >= 20 && m.detail().bottom() < m.submit().y());
            assertEquals(-1, m.rowAt(m.submit().cx(), m.submit().cy()));
            assertEquals(m.first() == 0 ? 0 : -m.slots(), m.turn(m.back().cx(), m.back().cy(), total));
            assertEquals(m.first() + m.count() == total ? 0 : m.slots(), m.turn(m.next().cx(), m.next().cy(), total));
            for (Box b : new Box[]{m.panel(), m.gate(), m.detail(), m.submit(), m.caption(), m.back(), m.next()}) inside(b, w, h);
            for (int i = 0; i < m.count(); i++) {
                var b = m.row(i);
                assertTrue(b.bottom() <= m.back().y() && b.right() < m.panel().x());
                assertEquals(m.first() + i, m.rowAt(b.cx(), b.cy()));
                assertEquals(-1, m.rowAt(b.cx(), b.bottom()));
            }
        }
    }
}
