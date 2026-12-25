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

package io.wifi.starrailexpress.api;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import org.agmas.harpymodloader.modifiers.SREModifier;
import org.agmas.noellesroles.utils.RoleUtils;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

public abstract class SREAbstractInfoClass {
    protected String addedVersion = "unknown";

    public String getAddedVersion() {
        return addedVersion;
    }

    /**
     * 加入此职业的模组版本
     */
    public SREAbstractInfoClass setAddedVersion(String versionName) {
        this.addedVersion = versionName;
        return this;
    }

    /**
     * 显示FLAG。用于RoleIntroduceScreen的filter
     */
    public HashSet<String> flags = new HashSet<>();

    /**
     * 获取显示FLAG
     */
    public HashSet<String> getFlags() {
        return this.flags;
    }

    public Component getDisplayName() {
        return RoleUtils.getRoleOrModifierName(this);
    }

    public Component getDisplayNameWithColor() {
        return RoleUtils.getRoleOrModifierNameWithColor(this);
    }

    public abstract Component getName();

    public abstract Component getDescription();

    public abstract boolean hasSimpleDescription();

    public abstract Component getSimpleDescription();

    public abstract ResourceLocation identifier();

    public abstract int color();

    public int getColor() {
        return color();
    }

    public ResourceLocation getIdentifier() {
        return identifier();
    }

    public HashSet<SREModifier> relatedModifiers = new HashSet<>();
    public HashSet<SRERole> relatedRoles = new HashSet<>();
    /** 关联物品：显示在 U 键介绍「关联内容」页的「关联物品」分组里。 */
    public HashSet<Item> relatedItems = new HashSet<>();

    /**
     * 获取与此相关的职业。用于职业介绍。
     * 
     * @return
     */
    public Set<SRERole> getRelatedRoles() {
        Set<SRERole> result = new HashSet<>();
        Set<ResourceLocation> seen = new HashSet<>();
        for (var i : relatedRoles) {
            if (seen.add(i.identifier())) {
                result.add(i);
            }
        }
        return result;
    }

    /**
     * 获取与此相关的修饰符。用于职业介绍。
     * 
     * @return
     */
    public Set<SREModifier> getRelatedModifiers() {
        Set<SREModifier> result = new HashSet<>();
        Set<ResourceLocation> seen = new HashSet<>();
        for (var r : relatedModifiers) {
            if (seen.add(r.identifier())) {
                result.add(r);
            }
        }
        return result;
    }

    /**
     * 获取与此相关的物品。用于职业介绍「关联内容」页的「关联物品」分组。
     *
     * @return
     */
    public Set<Item> getRelatedItems() {
        Set<Item> result = new HashSet<>();
        for (var i : relatedItems) {
            if (i != null) {
                result.add(i);
            }
        }
        return result;
    }

    /**
     * 职业/修饰符是否于此相关。用于职业介绍。
     * 
     * @return
     */
    public boolean isRelated(SREAbstractInfoClass... item) {
        for (var i : item) {
            if (i instanceof SRERole r) {
                if (!this.relatedRoles.contains(r))
                    return false;
            } else if (i instanceof SREModifier m) {
                if (!this.relatedModifiers.contains(m)) {
                    return false;
                }
            }
        }
        return true;
    }

    @Override
    public String toString() {
        return getName().getString();
    }

    public abstract boolean isFlagWithInner(Set<String> flags);

    /** True if any one of the given flags matches, including inner.* tags. */
    public boolean hasAnyFlagWithInner(Set<String> flags) {
        if (flags == null || flags.isEmpty())
            return false;
        for (String flag : flags) {
            if (isFlagWithInner(Collections.singleton(flag)))
                return true;
        }
        return false;
    }
}
