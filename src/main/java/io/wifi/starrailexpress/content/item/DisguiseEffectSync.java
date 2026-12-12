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

package io.wifi.starrailexpress.content.item;

import io.wifi.starrailexpress.network.traffic.HiddenEffectBroadcaster;
import org.agmas.noellesroles.init.ModEffects;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class DisguiseEffectSync {

    private DisguiseEffectSync() {
    }

    /** 兼容 SREClientEvents 准星隐藏等现有读取点，由 HiddenEffectBroadcaster 统一维护。 */
    public static final Map<UUID, Boolean> HAD_DISGUISE = new ConcurrentHashMap<>();

    public static void init() {
        HiddenEffectBroadcaster.register(
                ModEffects.DISGUISE,
                HiddenEffectBroadcaster.Category.GENERAL,
                HAD_DISGUISE);
    }
}
