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

package io.wifi.starrailexpress.customitem;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;

import java.util.Locale;

/**
 * U 键介绍页里的「自定义列车物品」条目。
 *
 * <p>所有自定义列车物品共用同一个注册物品（{@code starrailexpress:custom_item}），
 * 只有配置里的 id 不同，所以介绍页不能按注册物品去重，只能按 id 建条目：
 * 名称取该 id 的显示名（没配 displayName 时是通用的「自定义列车物品」），
 * 介绍内容取该 id 配置里设置的描述（物品 tooltip 文本），图标按 id 现场构建物品栈。
 *
 * <p>条目只保存 id，显示名 / 描述 / 图标都按当前客户端索引现查，
 * 配置或同步内容刷新后不用重建条目也能显示最新文本。
 */
public final class CustomItemIntroEntry {

    private final String id;

    public CustomItemIntroEntry(String id) {
        this.id = id == null ? "" : id.trim().toLowerCase(Locale.ROOT);
    }

    /** 配置里的自定义物品 id（已规范成小写）。 */
    public String id() {
        return id;
    }

    /** 该 id 对应的配置数据；未加载 / 不存在时返回 {@code null}。 */
    public CustomItemData data() {
        CustomItemLoader.ensureClientIndexLoaded();
        return CustomItemLoader.get(id);
    }

    /** 按当前配置构建 1 个该物品栈（缺配置时用占位栈）；拿不到自定义物品本体时为空栈。 */
    public ItemStack iconStack() {
        if (id.isEmpty()) {
            return ItemStack.EMPTY;
        }
        CustomItemData data = data();
        return data != null ? CustomItemLoader.buildStack(data, 1)
                : CustomItemLoader.buildPlaceholder(id, 1);
    }

    /** 显示名：配置里的 displayName，没配时回落到通用的「自定义列车物品」。 */
    public Component displayName() {
        ItemStack stack = iconStack();
        if (stack.isEmpty()) {
            return Component.translatable("item.starrailexpress.custom_item");
        }
        return stack.getHoverName();
    }

    /** 介绍内容：该自定义物品配置里设置的描述（每行一条 tooltip 文本；都没配时为空）。 */
    public MutableComponent description() {
        CustomItemData data = data();
        if (data == null || data.tooltip == null || data.tooltip.isEmpty()) {
            return Component.empty();
        }
        MutableComponent text = Component.empty();
        for (String line : data.tooltip) {
            if (line == null || line.isBlank()) {
                continue;
            }
            if (!text.getSiblings().isEmpty()) {
                text.append("\n");
            }
            text.append(Component.literal(line));
        }
        return text;
    }

    public boolean hasDescription() {
        return !description().getString().isBlank();
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof CustomItemIntroEntry other && id.equals(other.id);
    }

    @Override
    public int hashCode() {
        return id.hashCode();
    }

    @Override
    public String toString() {
        return CustomItemData.NAMESPACE + ":" + id;
    }
}
