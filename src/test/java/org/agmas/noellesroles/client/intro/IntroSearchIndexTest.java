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

package org.agmas.noellesroles.client.intro;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** U 键介绍页搜索索引：命中规则与旧实现一致，并且名称 / 拼音只解析一次。 */
class IntroSearchIndexTest {

    private static List<IntroSearchIndex.Entry> sample() {
        List<IntroSearchIndex.Entry> entries = new ArrayList<>();
        entries.add(new IntroSearchIndex.Entry("role:gravedigger", "ROLE",
                () -> "守墓人", () -> "noellesroles:gravedigger"));
        entries.add(new IntroSearchIndex.Entry("item:knife", "ITEM",
                () -> "Killer Knife", () -> "starrailexpress:killer_knife"));
        entries.add(new IntroSearchIndex.Entry("term:faction", "TERM",
                () -> "阵营", () -> "term_intro:faction"));
        return entries;
    }

    @Test
    void matchesNameIdAndPinyinLikeBefore() {
        List<IntroSearchIndex.Entry> entries = sample();

        // 中文原文
        assertEquals(List.of("role:gravedigger"), collect(entries, "守墓"));
        // 英文名称大小写不敏感（旧实现也支持，因为名称与查询词都转了小写）
        assertEquals(List.of("item:knife"), collect(entries, "KILLER"));
        // 标识符（旧实现里查询词没转小写，这里修正后大写也能命中）
        assertEquals(List.of("item:knife"), collect(entries, "STARRAILEXPRESS:killer"));
        // 名称全拼
        assertEquals(List.of("role:gravedigger"), collect(entries, "shoumu"));
        // 专有名词同样能按原文与拼音命中
        assertEquals(List.of("term:faction"), collect(entries, "zhenying"));

        // 没有命中的查询词必须真的一条都不给
        assertEquals(List.of(), collect(entries, "zzzz-not-exist"));
    }

    @Test
    void emptyQueryKeepsEverythingInOrder() {
        assertEquals(List.of("role:gravedigger", "item:knife", "term:faction"), collect(sample(), ""));
        assertEquals(List.of("role:gravedigger", "item:knife", "term:faction"), collect(sample(), null));
    }

    @Test
    void nameAndPinyinAreResolvedOnlyOnce() {
        AtomicInteger nameCalls = new AtomicInteger();
        AtomicInteger idCalls = new AtomicInteger();
        IntroSearchIndex.Entry entry = new IntroSearchIndex.Entry("x", null,
                () -> {
                    nameCalls.incrementAndGet();
                    return "守墓人";
                },
                () -> {
                    idCalls.incrementAndGet();
                    return "noellesroles:gravedigger";
                });

        assertTrue(entry.matches("shoumu"));
        assertTrue(entry.matches("守"));
        assertTrue(entry.matches("gravedigger"));
        assertFalse(entry.matches("nomatch"));

        assertEquals(1, nameCalls.get(), "名称只在首次匹配时解析一次");
        assertEquals(1, idCalls.get(), "标识符只在首次匹配时解析一次");
    }

    private static List<Object> collect(List<IntroSearchIndex.Entry> entries, String query) {
        List<Object> out = new ArrayList<>();
        IntroSearchIndex.collectMatches(entries, query, out);
        return out;
    }
}
