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

package org.agmas.noellesroles.voice;

import io.wifi.starrailexpress.network.traffic.HiddenEffectBroadcaster;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import org.agmas.noellesroles.init.ModEffects;

public final class VoiceEffectSync {

    private VoiceEffectSync() {
    }

    @SuppressWarnings("unchecked")
    private static final Holder<MobEffect>[] SYNCED_EFFECTS = new Holder[] {
            ModEffects.HEAVY_METAL_VOICE, ModEffects.VOICE_ECHO,
            ModEffects.VOICE_BEEP, ModEffects.VOICE_ROBOT,
            ModEffects.VOICE_HELMET, ModEffects.VOICE_UNDERWATER,
            ModEffects.VOICE_REVERB, ModEffects.VOICE_SYNTH,
            ModEffects.VOICE_DISTORTION, ModEffects.VOICE_CHORUS,
            ModEffects.VOICE_TREMOLO, ModEffects.VOICE_STUTTER,
            ModEffects.VOICE_REVERSE, ModEffects.VOICE_HELIUM
    };

    public static void init() {
        for (Holder<MobEffect> effect : SYNCED_EFFECTS) {
            HiddenEffectBroadcaster.register(effect, HiddenEffectBroadcaster.Category.VOICE);
        }
    }
}
