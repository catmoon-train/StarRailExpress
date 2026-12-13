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

package org.agmas.noellesroles.mixin.client.general;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.resources.sounds.TickableSoundInstance;
import net.minecraft.client.sounds.ChannelAccess;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.client.dream.TrueDreamChannelAccess;
import org.agmas.noellesroles.client.dream.TrueDreamClient;
import org.agmas.noellesroles.init.ModEffects;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Mixin(SoundEngine.class)
public abstract class PlayerIsolationSoundMixin {
    @Shadow @Final private Map<SoundInstance, ChannelAccess.ChannelHandle> instanceToChannel;
    @Shadow @Final private Map<SoundInstance, Integer> queuedSounds;
    @Shadow @Final private List<TickableSoundInstance> queuedTickableSounds;
    @Shadow private int tickCount;

    // 许可只在提交声音时有效，延迟播放和手动循环需要按实例保留来源。
    @Unique private final Set<SoundInstance> noellesroles$dreamSounds = Collections.newSetFromMap(new IdentityHashMap<>());
    @Unique private boolean noellesroles$audioIsolated;

    /** 声音被判定为“来自其他玩家”的最大距离（方块），平方值。 */
    private static final double NL$OTHER_PLAYER_RADIUS_SQR = 4.0D; // 2 格

    /** 自身声音的判定半径（方块），平方值。位于该半径内的声音视为本人发出，不屏蔽。 */
    private static final double NL$SELF_RADIUS_SQR = 2.25D; // 1.5 格

    @Unique
    private boolean noellesroles$isDreamSound(SoundInstance sound) {
        if (TrueDreamClient.isPlayingDreamSound()) {
            noellesroles$dreamSounds.add(sound);
            return true;
        }
        return noellesroles$dreamSounds.contains(sound);
    }

    @Unique
    private void noellesroles$syncIsolation(boolean isolated) {
        if (noellesroles$audioIsolated == isolated) return;
        noellesroles$audioIsolated = isolated;
        // 仅在切换时调度音频线程，已在播放和异步加载中的通道都保留原生命周期。
        instanceToChannel.forEach((sound, handle) -> {
            if (!isolated || !noellesroles$dreamSounds.contains(sound)) {
                handle.execute(channel -> ((TrueDreamChannelAccess) channel).noellesroles$setDreamMuted(isolated));
            }
        });
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void noellesroles$updateDreamAudio(boolean paused, CallbackInfo ci) {
        boolean isolated = TrueDreamClient.isAudioIsolated();
        noellesroles$syncIsolation(isolated);
        if (!noellesroles$dreamSounds.isEmpty()) {
            noellesroles$dreamSounds.removeIf(sound -> !instanceToChannel.containsKey(sound)
                    && !queuedSounds.containsKey(sound) && !queuedTickableSounds.contains(sound));
        }
        if (!isolated) return;

        // 丢弃入梦前排队的一次性声音，防止醒后补播。原版手动循环会自行重新入队，
        // 到期时推迟至下一次非暂停 tick，避免被 play 拒绝后永久中断。
        queuedTickableSounds.removeIf(sound -> !noellesroles$dreamSounds.contains(sound));
        queuedSounds.entrySet().removeIf(entry -> {
            SoundInstance sound = entry.getKey();
            if (noellesroles$dreamSounds.contains(sound)) return false;
            if (!sound.isLooping()) return true;
            if (!paused && entry.getValue() <= tickCount + 1) entry.setValue(tickCount + 2);
            return false;
        });
    }

    @Inject(method = "stopAll", at = @At("HEAD"))
    private void noellesroles$clearDreamSounds(CallbackInfo ci) {
        noellesroles$dreamSounds.clear();
    }

    @Inject(method = "playDelayed", at = @At("HEAD"), cancellable = true)
    private void noellesroles$blockDelayedSound(SoundInstance sound, int delay, CallbackInfo ci) {
        if (!noellesroles$isDreamSound(sound) && TrueDreamClient.isAudioIsolated()) ci.cancel();
    }

    @Inject(method = "queueTickingSound", at = @At("HEAD"), cancellable = true)
    private void noellesroles$blockQueuedSound(TickableSoundInstance sound, CallbackInfo ci) {
        if (!noellesroles$isDreamSound(sound) && TrueDreamClient.isAudioIsolated()) ci.cancel();
    }

    @Inject(method = "play", at = @At("HEAD"), cancellable = true)
    private void blockPlayerSound(SoundInstance sound, CallbackInfo ci) {
        boolean isolated = TrueDreamClient.isAudioIsolated();
        noellesroles$syncIsolation(isolated);
        if (noellesroles$isDreamSound(sound)) return;
        if (isolated) {
            ci.cancel();
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        LocalPlayer self = mc.player;
        if (self == null || mc.level == null) return;
        if (!self.hasEffect(ModEffects.PLAYER_ISOLATION)) return;

        double sx = sound.getX();
        double sy = sound.getY();
        double sz = sound.getZ();

        // 与自身（或梦境化身）的距离：本人发出的声音保留，避免隔离时听不到自己的脚步。
        Vec3 listenerPos = TrueDreamClient.getActiveListenerPos(self);
        double dxSelf = sx - listenerPos.x;
        double dySelf = sy - listenerPos.y;
        double dzSelf = sz - listenerPos.z;
        double selfDistSqr = dxSelf * dxSelf + dySelf * dySelf + dzSelf * dzSelf;
        boolean nearSelf = selfDistSqr <= NL$SELF_RADIUS_SQR;

        // 1) 玩家类声音（脚步、受伤、升级、吃喝等）只要不是本人发出的就屏蔽。
        if (sound.getSource() == SoundSource.PLAYERS && !nearSelf) {
            ci.cancel();
            return;
        }

        // 2) 任何在其他玩家附近发出的声音（破坏/放置方块、使用物品等）同样屏蔽，
        //    这样“听不见其他玩家”才是完整的。本人附近的声音不受影响。
        if (nearSelf) return;
        for (AbstractClientPlayer other : mc.level.players()) {
            if (other == self) continue;
            double dx = sx - other.getX();
            double dy = sy - other.getY();
            double dz = sz - other.getZ();
            if (dx * dx + dy * dy + dz * dz <= NL$OTHER_PLAYER_RADIUS_SQR) {
                ci.cancel();
                return;
            }
        }
    }
}
