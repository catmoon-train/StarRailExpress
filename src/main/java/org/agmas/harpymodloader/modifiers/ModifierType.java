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

package org.agmas.harpymodloader.modifiers;

import net.minecraft.network.chat.Component;

/**
 * 修饰符类型：描述修饰符对拥有它的玩家的影响性质。
 *
 * <p>
 * 声明方式：{@link SREModifier#setModifierType(ModifierType)}，未声明时按 {@link #DEFAULT}（中性）处理。
 * 展示位置：U 键职业介绍页（{@link SREModifier} 条目）的「修饰符类型」栏，以及自定义修饰符工具的基础页。
 */
public enum ModifierType {
    /** 正面修饰符：对玩家有益。 */
    POSITIVE("positive", "正面修饰符"),
    /** 中性修饰符：对玩家不好不坏，或兼有益与有害（默认）。 */
    NEUTRAL("neutral", "中性修饰符"),
    /** 负面修饰符：对玩家有害。 */
    NEGATIVE("negative", "负面修饰符"),
    /** 转职修饰符：拥有该修饰符的玩家，其修饰符效果会导致职业发生转变。 */
    ROLE_CHANGE("role_change", "转职修饰符"),
    /** 标记修饰符：仅用于代码里作标记与判定。 */
    MARKER("marker", "标记修饰符");

    /** 未显式声明类型时的默认值：中性修饰符。 */
    public static final ModifierType DEFAULT = NEUTRAL;

    /** 翻译键前缀：{@code screen.roleintroduce.modifier_type.<key>}。 */
    private static final String TRANSLATION_KEY_PREFIX = "screen.roleintroduce.modifier_type.";

    /** 翻译键后缀 / 自定义修饰符配置里可写的类型名。 */
    private final String key;
    /** 无翻译时的中文回退文本。 */
    private final String fallbackName;

    ModifierType(String key, String fallbackName) {
        this.key = key;
        this.fallbackName = fallbackName;
    }

    /** 类型名（写进自定义修饰符配置 {@code modifierType} 字段时用它）。 */
    public String key() {
        return key;
    }

    /** 翻译键：{@code screen.roleintroduce.modifier_type.<key>}。 */
    public String translationKey() {
        return TRANSLATION_KEY_PREFIX + key;
    }

    /** 面向玩家的显示名（正面修饰符 / 中性修饰符 / 负面修饰符 / 转职修饰符 / 标记修饰符）。 */
    public Component getDisplayName() {
        return Component.translatableWithFallback(translationKey(), fallbackName);
    }

    /**
     * 下一个类型，按「正面 → 中性 → 负面 → 转职 → 标记 → 正面」循环。
     * 供自定义修饰符工具的切换按钮使用。
     */
    public ModifierType next() {
        ModifierType[] values = values();
        return values[(ordinal() + 1) % values.length];
    }

    /**
     * 解析配置里的类型名：枚举名（{@code ROLE_CHANGE}）或 key（{@code role_change}）均可，忽略大小写与首尾空白。
     * 留空 / 无法识别时回退到 {@link #DEFAULT}（中性）。
     */
    public static ModifierType parse(String name) {
        if (name == null || name.isBlank()) {
            return DEFAULT;
        }
        String trimmed = name.trim();
        for (ModifierType type : values()) {
            if (type.name().equalsIgnoreCase(trimmed) || type.key.equalsIgnoreCase(trimmed)) {
                return type;
            }
        }
        return DEFAULT;
    }
}
