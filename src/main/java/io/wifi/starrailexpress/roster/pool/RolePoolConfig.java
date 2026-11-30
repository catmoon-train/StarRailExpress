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

package io.wifi.starrailexpress.roster.pool;

import java.util.List;

import com.google.gson.annotations.SerializedName;

/**
 * 职业池 JSON 配置条目。
 *
 * <p>
 * 配置文件有两种写法：
 * <ul>
 *   <li>单池文件：本类本身就是一个池子的定义；</li>
 *   <li>多池文件：{@code {"pools": [ ... ]}}。</li>
 * </ul>
 *
 * <p>
 * 除 {@code id} 外所有字段都可省略。{@code roles} / {@code modifiers} 给出完整列表，
 * {@code addRoles} / {@code removeRoles} 等在现有列表上做增量修改；列表为空表示
 * 「全部职业 / 全部修饰符」，与 {@link RolePool} 的语义一致。{@code enabled=false} 用于删除已有池子。
 */
public final class RolePoolConfig {

    /** 多池文件的外层对象。 */
    public static final class File {
        @SerializedName("pools")
        public List<RolePoolConfig> pools = List.of();
    }

    @SerializedName("id")
    public String id = "";

    @SerializedName("name")
    public String name = null;

    @SerializedName("order")
    public Integer order = null;

    @SerializedName("enabled")
    public Boolean enabled = null;

    @SerializedName("roles")
    public List<String> roles = null;

    @SerializedName("addRoles")
    public List<String> addRoles = null;

    @SerializedName("removeRoles")
    public List<String> removeRoles = null;

    @SerializedName("modifiers")
    public List<String> modifiers = null;

    @SerializedName("addModifiers")
    public List<String> addModifiers = null;

    @SerializedName("removeModifiers")
    public List<String> removeModifiers = null;

    public RolePoolConfig() {
    }

    public boolean isEnabled() {
        return enabled == null || enabled;
    }

    public int orderOrDefault(int fallback) {
        return order == null ? fallback : order;
    }
}
