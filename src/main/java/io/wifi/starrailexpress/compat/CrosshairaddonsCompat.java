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

package io.wifi.starrailexpress.compat;

import net.minecraft.world.entity.Entity;

import java.util.function.Consumer;

// no compat
public class CrosshairaddonsCompat {
    public static Consumer<Entity> CLIENT_ATTACK_HOOK;
    public static Runnable CLIENT_HITMARKER_HOOK;

    public static void onAttack(Entity target) {
        if (!target.level().isClientSide()) return;
        if (CLIENT_HITMARKER_HOOK != null) {
            CLIENT_HITMARKER_HOOK.run();
        }
        if (CLIENT_ATTACK_HOOK != null) {
            CLIENT_ATTACK_HOOK.accept(target);
        }
    }

    public static void arrowHit() {
        if (CLIENT_HITMARKER_HOOK != null) {
            CLIENT_HITMARKER_HOOK.run();
        }
    }
}
