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

package io.wifi.starrailexpress.content.anniversary;

import net.minecraft.util.RandomSource;

/**
 * 周年庆糖果的 11 种颜色类型。
 */
public enum AnniversaryCandyType {
    RED("red", 0xFF3B30),
    ORANGE("orange", 0xFF9500),
    YELLOW("yellow", 0xFFD60A),
    GREEN("green", 0x34C759),
    CYAN("cyan", 0x32D2E6),
    BLUE("blue", 0x2F7CFF),
    PURPLE("purple", 0xAF52DE),
    BROWN("brown", 0x8B5A2B),
    BLACK("black", 0x242428),
    WHITE("white", 0xF8F9FA),
    PINK("pink", 0xFF6BB5);

    private static final AnniversaryCandyType[] NON_BLACK;

    static {
        AnniversaryCandyType[] all = values();
        NON_BLACK = new AnniversaryCandyType[all.length - 1];
        int idx = 0;
        for (AnniversaryCandyType type : all) {
            if (type != BLACK) {
                NON_BLACK[idx++] = type;
            }
        }
    }

    private final String id;
    private final int rgb;

    AnniversaryCandyType(String id, int rgb) {
        this.id = id;
        this.rgb = rgb;
    }

    public String id() {
        return this.id;
    }

    public int rgb() {
        return this.rgb;
    }

    public String itemId() {
        return "anniversary_candy_" + this.id;
    }

    public String translationKey() {
        return "item.starrailexpress." + itemId();
    }

    public String descriptionKey() {
        return translationKey() + ".desc";
    }

    public static AnniversaryCandyType randomAny(RandomSource random) {
        AnniversaryCandyType[] all = values();
        return all[random.nextInt(all.length)];
    }

    public static AnniversaryCandyType randomNonBlack(RandomSource random) {
        return NON_BLACK[random.nextInt(NON_BLACK.length)];
    }
}
