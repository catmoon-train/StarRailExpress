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

package io.wifi.starrailexpress.plush;

import java.util.Locale;

/**
 * Fumo 玩偶在玩家身上的佩戴/展示位置。
 */
public enum PlushMountSlot {
    HAND("hand"),
    HEAD("head"),
    LEFT_SHOULDER("left_shoulder"),
    RIGHT_SHOULDER("right_shoulder");

    private final String id;

    PlushMountSlot(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }

    public String translationKey() {
        return "gui.sre.fumo_pose.slot." + id;
    }

    public boolean isBodyMounted() {
        return this != HAND;
    }

    public static PlushMountSlot fromId(String id) {
        if (id == null || id.isBlank()) {
            return HAND;
        }
        String normalized = id.trim().toLowerCase(Locale.ROOT);
        for (PlushMountSlot slot : values()) {
            if (slot.id.equals(normalized)) {
                return slot;
            }
        }
        return HAND;
    }

    public static PlushMountSlot fromOrdinal(int ordinal) {
        PlushMountSlot[] values = values();
        if (ordinal < 0 || ordinal >= values.length) {
            return HAND;
        }
        return values[ordinal];
    }
}
