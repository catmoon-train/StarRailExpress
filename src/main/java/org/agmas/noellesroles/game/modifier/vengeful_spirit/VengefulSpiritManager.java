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

package org.agmas.noellesroles.game.modifier.vengeful_spirit;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.event.OnPlayerDeathWithKiller;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.noellesroles.role.TraitorAndModifiers;
import org.agmas.noellesroles.voice.NoellesrolesVoiceChatPlugin;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 怨灵（隐藏修饰符）逻辑管理器：
 * <ul>
 *     <li>死亡后以灵魂方式附身到击杀者身上（绑定视角跟随）</li>
 *     <li>附身期间语音与聊天只能被被附身者听到/看到</li>
 *     <li>附身目标死亡后自身回归死亡频道</li>
 *     <li>自身复活后脱离目标并移除怨灵修饰符</li>
 * </ul>
 */
public final class VengefulSpiritManager {
    private static final AtomicBoolean REGISTERED = new AtomicBoolean(false);
    /** spiritUuid -> killerTargetUuid */
    private static final ConcurrentHashMap<UUID, UUID> POSSESSING_TARGET = new ConcurrentHashMap<>();

    private VengefulSpiritManager() {
    }

    public static @Nullable UUID getPossessedTarget(UUID spiritUuid) {
        return spiritUuid != null ? POSSESSING_TARGET.get(spiritUuid) : null;
    }

    public static boolean isPossessing(UUID spiritUuid) {
        return spiritUuid != null && POSSESSING_TARGET.containsKey(spiritUuid);
    }

    public static boolean isPossessingTarget(UUID spiritUuid, UUID targetUuid) {
        if (spiritUuid == null || targetUuid == null) {
            return false;
        }
        return targetUuid.equals(POSSESSING_TARGET.get(spiritUuid));
    }

    public static void clearAll() {
        POSSESSING_TARGET.keySet().forEach(NoellesrolesVoiceChatPlugin::resetSpiritVoiceGroup);
        POSSESSING_TARGET.clear();
    }

    public static void removePlayer(UUID uuid) {
        if (uuid == null) {
            return;
        }
        if (POSSESSING_TARGET.containsKey(uuid)) {
            NoellesrolesVoiceChatPlugin.resetSpiritVoiceGroup(uuid);
        }
        POSSESSING_TARGET.entrySet().removeIf(entry -> {
            if (!uuid.equals(entry.getValue())) {
                return false;
            }
            NoellesrolesVoiceChatPlugin.resetSpiritVoiceGroup(entry.getKey());
            return true;
        });
        POSSESSING_TARGET.remove(uuid);
    }

    public static void registerEvents() {
        if (!REGISTERED.compareAndSet(false, true)) {
            return;
        }

        OnPlayerDeathWithKiller.EVENT.register((victim, killer, deathReason) -> {
            if (victim == null || victim.level().isClientSide()) {
                return;
            }
            UUID victimUuid = victim.getUUID();

            // 若死去的是某个怨灵正在附身的目标，让所有附身者回归死亡频道
            List<UUID> detachedSpirits = new ArrayList<>();
            for (Map.Entry<UUID, UUID> entry : POSSESSING_TARGET.entrySet()) {
                if (victimUuid.equals(entry.getValue())) {
                    detachedSpirits.add(entry.getKey());
                }
            }
            if (!detachedSpirits.isEmpty() && victim.getServer() != null) {
                for (UUID spiritUuid : detachedSpirits) {
                    POSSESSING_TARGET.remove(spiritUuid);
                    NoellesrolesVoiceChatPlugin.resetSpiritVoiceGroup(spiritUuid);
                    ServerPlayer spirit = victim.getServer().getPlayerList().getPlayer(spiritUuid);
                    if (spirit != null) {
                        spirit.setCamera(spirit);
                        spirit.displayClientMessage(
                                Component.translatable("message.noellesroles.vengeful_spirit.target_died")
                                        .withStyle(ChatFormatting.GRAY),
                                false);
                    }
                }
            }

            // 怨灵被其他玩家击杀时，以灵魂方式附身到击杀者身上
            if (victim instanceof ServerPlayer sp
                    && killer instanceof ServerPlayer kp
                    && !victimUuid.equals(kp.getUUID())) {
                SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(sp.level());
                if (!gameWorld.isRunning()) {
                    return;
                }
                WorldModifierComponent modifiers = WorldModifierComponent.KEY.get(sp.level());
                if (modifiers != null && modifiers.isModifier(victimUuid, TraitorAndModifiers.VENGEFUL_SPIRIT)) {
                    POSSESSING_TARGET.put(victimUuid, kp.getUUID());
                    NoellesrolesVoiceChatPlugin.resetSpiritVoiceGroup(victimUuid);
                    sp.setCamera(kp);
                    sp.displayClientMessage(
                            Component.translatable("message.noellesroles.vengeful_spirit.possess_start",
                                    kp.getDisplayName())
                                    .withStyle(ChatFormatting.LIGHT_PURPLE),
                            false);
                }
            }
        });

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (POSSESSING_TARGET.isEmpty()) {
                return;
            }
            for (Map.Entry<UUID, UUID> entry : POSSESSING_TARGET.entrySet()) {
                UUID spiritUuid = entry.getKey();
                UUID targetUuid = entry.getValue();
                ServerPlayer spirit = server.getPlayerList().getPlayer(spiritUuid);
                if (spirit == null) {
                    continue;
                }
                SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(spirit.level());
                if (gameWorld == null || gameWorld.getGameStatus() == SREGameWorldComponent.GameStatus.INACTIVE) {
                    POSSESSING_TARGET.remove(spiritUuid);
                    NoellesrolesVoiceChatPlugin.resetSpiritVoiceGroup(spiritUuid);
                    spirit.setCamera(spirit);
                    continue;
                }
                if (!gameWorld.isRunning()) {
                    continue;
                }

                // 自身复活后脱离目标并移除怨灵修饰符
                if (GameUtils.isPlayerAliveAndSurvival(spirit)) {
                    POSSESSING_TARGET.remove(spiritUuid);
                    NoellesrolesVoiceChatPlugin.resetSpiritVoiceGroup(spiritUuid);
                    spirit.setCamera(spirit);
                    WorldModifierComponent modifiers = WorldModifierComponent.KEY.get(spirit.level());
                    if (modifiers != null) {
                        modifiers.removeModifier(spiritUuid, TraitorAndModifiers.VENGEFUL_SPIRIT);
                    }
                    spirit.displayClientMessage(
                            Component.translatable("message.noellesroles.vengeful_spirit.revived")
                                    .withStyle(ChatFormatting.YELLOW),
                            false);
                    continue;
                }

                // 附身目标离线或死亡后回归死亡频道
                ServerPlayer target = server.getPlayerList().getPlayer(targetUuid);
                if (target == null || !GameUtils.isPlayerAliveAndSurvival(target)) {
                    POSSESSING_TARGET.remove(spiritUuid);
                    NoellesrolesVoiceChatPlugin.resetSpiritVoiceGroup(spiritUuid);
                    spirit.setCamera(spirit);
                    spirit.displayClientMessage(
                            Component.translatable("message.noellesroles.vengeful_spirit.target_died")
                                    .withStyle(ChatFormatting.GRAY),
                            false);
                    continue;
                }

                // 保持视角附身在目标身上
                if (spirit.getCamera() != target) {
                    spirit.setCamera(target);
                }
            }
        });

        ServerMessageEvents.ALLOW_CHAT_MESSAGE.register((message, sender, bound) -> {
            UUID targetUuid = POSSESSING_TARGET.get(sender.getUUID());
            if (targetUuid == null) {
                return true;
            }
            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(sender.level());
            if (gameWorld == null || !gameWorld.isRunning() || GameUtils.isPlayerAliveAndSurvival(sender)) {
                return true;
            }
            ServerPlayer target = sender.server.getPlayerList().getPlayer(targetUuid);
            Component formatted = Component.translatable(
                    "message.noellesroles.vengeful_spirit.chat_format",
                    sender.getDisplayName(),
                    message.signedContent())
                    .withStyle(ChatFormatting.LIGHT_PURPLE);
            sender.sendSystemMessage(formatted);
            if (target != null) {
                target.sendSystemMessage(formatted);
            }
            return false;
        });
    }
}
