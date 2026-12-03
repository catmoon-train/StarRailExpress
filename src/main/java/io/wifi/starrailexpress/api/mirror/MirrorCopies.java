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

package io.wifi.starrailexpress.api.mirror;

import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.Nullable;

/**
 * 镜子倒影副本的 networkId 登记表。
 *
 * <p>倒影副本只存在于客户端世界（由 {@code MirrorReflectionManager} 用负数 id 创建），
 * 服务端从未见过这些 id。只要客户端武器射线拾取到副本，就会把这个不存在的 id 发给服务端，
 * 服务端查不到实体后再解引用空实体就会崩溃。所以一切命中 / 瞄准判定都必须先用
 * {@link #isCopy(Entity)} 把副本排除掉。
 *
 * <p>这里刻意放在通用包里，且不引用任何客户端类型：{@code ProjectileUtilMixin} 这类通用 Mixin
 * 也要能用它，而专用服务端不能因为间接引用客户端类而抛 NoClassDefFoundError。
 */
public final class MirrorCopies {

    private static final IntSet IDS = new IntOpenHashSet();

    private MirrorCopies() {
    }

    public static void register(int id) {
        IDS.add(id);
    }

    public static void unregister(int id) {
        IDS.remove(id);
    }

    public static void clear() {
        IDS.clear();
    }

    public static boolean isCopyId(int id) {
        return IDS.contains(id);
    }

    public static boolean isCopy(@Nullable Entity entity) {
        return entity != null && IDS.contains(entity.getId());
    }
}
