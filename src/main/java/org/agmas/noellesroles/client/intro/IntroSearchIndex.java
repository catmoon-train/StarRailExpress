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

import io.wifi.starrailexpress.client.util.PinYinUtils;

import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

/**
 * U 键介绍页的搜索索引。
 *
 * <p>界面每输入一个字符都要重新过滤列表。旧实现会在每次按键时对每个条目重复
 * {@code Component#getString()}、{@code toLowerCase()} 与逐字转拼音（中文名称每条都要重算一遍），
 * 条目一多，每次按键都要在渲染线程上花掉十几毫秒，表现为「一搜索就卡一下」。
 *
 * <p>这里每条条目只保留解析名称 / ID 的供应商，第一次参与文本匹配时才解析并缓存
 * 小写的名称、ID 与名称全拼（{@link PinYinUtils#toSearchablePinyin(String)}），
 * 之后每次按键只做 {@code String#contains}；界面没打开过搜索框就不会有任何额外开销。
 */
public final class IntroSearchIndex {

    private IntroSearchIndex() {
    }

    /**
     * 一条可搜索条目：{@code item} 原样交还给界面，{@code tag} 由界面自定义用途
     * （介绍页用它记录条目种类，便于分派类别 / 模式筛选）。
     */
    public static final class Entry {
        private final Object item;
        private final Object tag;
        private final Supplier<String> name;
        private final Supplier<String> id;
        private boolean prepared;
        private String nameLower = "";
        private String idLower = "";
        private String pinyinLower = "";

        /**
         * @param item 界面使用的条目本体
         * @param tag  界面自定义的标记（可为 {@code null}）
         * @param name 显示名供应商（可为 {@code null}）
         * @param id   标识符供应商（可为 {@code null}）
         */
        public Entry(Object item, Object tag, Supplier<String> name, Supplier<String> id) {
            this.item = item;
            this.tag = tag;
            this.name = name;
            this.id = id;
        }

        public Object item() {
            return item;
        }

        public Object tag() {
            return tag;
        }

        /** 首次匹配时才解析名称 / ID / 拼音并缓存，之后每次按键直接复用。 */
        private void prepare() {
            if (prepared) {
                return;
            }
            prepared = true;
            String rawName = name == null ? null : name.get();
            nameLower = rawName == null ? "" : rawName.toLowerCase(Locale.ROOT);
            String rawId = id == null ? null : id.get();
            idLower = rawId == null ? "" : rawId.toLowerCase(Locale.ROOT);
            // 与旧的 PinYinUtils.contains 判定保持一致：名称全拼（小写）包含查询词即命中
            pinyinLower = nameLower.isEmpty() ? ""
                    : PinYinUtils.toSearchablePinyin(nameLower).toLowerCase(Locale.ROOT);
        }

        /**
         * 查询词必须已经小写。
         * 命中规则与旧实现一致：显示名、标识符、显示名全拼任一包含查询词即算命中。
         */
        public boolean matches(String queryLower) {
            if (queryLower == null || queryLower.isEmpty()) {
                return true;
            }
            prepare();
            return nameLower.contains(queryLower)
                    || (!idLower.isEmpty() && idLower.contains(queryLower))
                    || (!pinyinLower.isEmpty() && pinyinLower.contains(queryLower));
        }
    }

    /**
     * 按查询词过滤 {@code source}，命中的条目本体按原顺序写入 {@code out}。
     * 查询词为空时全部命中（与旧实现「无搜索词就不过滤」一致）。
     */
    public static void collectMatches(List<Entry> source, String query, List<Object> out) {
        String q = query == null ? "" : query.toLowerCase(Locale.ROOT);
        boolean empty = q.isEmpty();
        for (Entry entry : source) {
            if (empty || entry.matches(q)) {
                out.add(entry.item());
            }
        }
    }
}
