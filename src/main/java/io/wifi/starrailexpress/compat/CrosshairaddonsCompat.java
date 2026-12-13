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

    /**
     * <b>左键近战</b>命中：准星命中标记 + 近战命中演出（重击音效、红色血雾粒子、顿帧与镜头冲击）。
     *
     * <p>左键攻击玩家的完整反馈由服务端确认命中后下发（见 {@code MeleeHitFeedback}），
     * 这里只用于<b>即时</b>的近战命中表现。
     */
    public static void onAttack(Entity target) {
        if (!target.level().isClientSide()) return;
        if (CLIENT_HITMARKER_HOOK != null) {
            CLIENT_HITMARKER_HOOK.run();
        }
        if (CLIENT_ATTACK_HOOK != null) {
            CLIENT_ATTACK_HOOK.accept(target);
        }
    }

    /**
     * <b>非近战</b>命中（例如刀的<b>右键</b>刺杀）：只给准星命中标记，
     * <b>不</b>触发 {@link #onAttack} 的近战命中演出。
     *
     * <p>右键刺杀自带音效（{@code item.knife.stab}）与专属特效，若在这里复用近战命中回调，
     * 就会把左键近战的「重击音效 + 红色血雾粒子 + 顿帧与镜头冲击」一起串到右键上；
     * 而且近战演出有节流窗口，右键占用后还会吞掉紧随其后的左键命中反馈。
     */
    public static void onHit(Entity target) {
        if (target == null || !target.level().isClientSide()) return;
        if (CLIENT_HITMARKER_HOOK != null) {
            CLIENT_HITMARKER_HOOK.run();
        }
    }

    public static void arrowHit() {
        if (CLIENT_HITMARKER_HOOK != null) {
            CLIENT_HITMARKER_HOOK.run();
        }
    }
}
