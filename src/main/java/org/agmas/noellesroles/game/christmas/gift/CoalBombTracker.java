package org.agmas.noellesroles.game.christmas.gift;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import org.agmas.noellesroles.game.christmas.ChristmasConfig;
import org.agmas.noellesroles.game.christmas.ChristmasRuntime;

import java.util.*;

/** 煤炭倒计时仅保存在本局服务端；不会产生方块爆炸。 */
public final class CoalBombTracker {
    private final ServerLevel level;
    private final ChristmasConfig.TierConfig tier;
    private final Countdown countdown = new Countdown();
    private final Map<UUID, UUID> owners = new HashMap<>();

    public CoalBombTracker(ServerLevel level, ChristmasConfig.TierConfig tier) {
        this.level = level;
        this.tier = tier;
    }

    public boolean arm(ServerPlayer player) { return arm(player, null); }
    public boolean arm(ServerPlayer player, UUID owner) {
        if (!eligible(player) || !countdown.arm(player.getUUID(), tier.goblinCoalBombFuseTicks)) return false;
        if (owner != null) owners.put(player.getUUID(), owner);
        player.displayClientMessage(Component.translatable("message.noellesroles.christmas.bomb_armed", tier.goblinCoalBombFuseTicks / 20.0), true);
        return true;
    }
    public boolean disarm(ServerPlayer player) {
        if (!eligible(player) || !countdown.disarm(player.getUUID())) return false;
        owners.remove(player.getUUID()); return true;
    }
    public boolean has(ServerPlayer player) { return player.serverLevel() == level && countdown.remaining(player.getUUID()) > 0; }
    public int remaining(ServerPlayer player) { return player.serverLevel() == level ? countdown.remaining(player.getUUID()) : 0; }

    private boolean eligible(ServerPlayer player) {
        return player.serverLevel() == level && ChristmasRuntime.isEnabled(level) && ChristmasRuntime.eligible(player);
    }

    public void tick() {
        if (!ChristmasRuntime.isEnabled(level)) return;
        for (UUID id : countdown.ids()) {
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(id);
            if (player == null || !eligible(player)) { countdown.disarm(id); owners.remove(id); continue; }
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.SMOKE, player.getX(), player.getY()+1, player.getZ(), 2, .2,.2,.2,.01);
            int left = countdown.remaining(id);
            if (left % 20 == 0) player.displayClientMessage(Component.translatable("message.noellesroles.christmas.bomb_countdown", left / 20), true);
        }
        for (UUID id : countdown.tick()) {
            UUID owner = owners.remove(id);
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(id);
            if (player == null || !eligible(player) || org.agmas.noellesroles.game.christmas.ChristmasItems.consumeCharm(player)) continue;
            ServerPlayer goblin = owner == null ? null : level.getServer().getPlayerList().getPlayer(owner);
            io.wifi.starrailexpress.game.GameUtils.killPlayer(player, true, goblin, net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("noellesroles", "christmas_coal_bomb"));
            if (goblin != null && !io.wifi.starrailexpress.game.GameUtils.isPlayerAliveAndSurvival(player)) ChristmasRuntime.reward(goblin, 8);
        }
    }
    public void clear() { countdown.clear(); owners.clear(); }

    /** 无 Minecraft 实例依赖的倒计时规则，重复触发不延长剩余时间。 */
    public static final class Countdown {
        private final Map<UUID, Integer> timers = new HashMap<>();
        public boolean arm(UUID id, int ticks) { return ticks > 0 && timers.putIfAbsent(id, ticks) == null; }
        public boolean disarm(UUID id) { return timers.remove(id) != null; }
        public int remaining(UUID id) { return timers.getOrDefault(id, 0); }
        public Set<UUID> ids() { return Set.copyOf(timers.keySet()); }
        public List<UUID> tick() {
            List<UUID> expired = new ArrayList<>();
            timers.replaceAll((id, ticks) -> ticks - 1);
            timers.entrySet().removeIf(e -> {
                if (e.getValue() > 0) return false;
                expired.add(e.getKey());
                return true;
            });
            return expired;
        }
        public void clear() { timers.clear(); }
    }
}
