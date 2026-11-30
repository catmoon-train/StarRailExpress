package org.agmas.noellesroles.game.minigame.roulette;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** 待领取补给跟随对局标记；离局、拆桌或重启后不再发放旧局道具。 */
public final class RouletteSupply extends SavedData {
    private final Map<UUID, ArrayDeque<RouletteItem>> pending = new HashMap<>();
    private final Map<UUID, UUID> pendingSession = new HashMap<>();
    private final Map<UUID, Long> heldUntil = new HashMap<>();
    public static RouletteSupply get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(RouletteSupply::new, RouletteSupply::load, null), "sre_roulette_supply");
    }
    public int pending(UUID player) { return pending.getOrDefault(player, new ArrayDeque<>()).size(); }
    public int reserve(ServerPlayer player, int requested, boolean initial, UUID session) {
        int adjusted = initial ? RouletteBalance.initialSupply(requested) : RouletteBalance.supply(requested);
        int amount = RouletteItems.grantCount(RouletteItems.count(player), pending(player.getUUID()), adjusted);
        if (amount == 0) {
            if (adjusted > 0) player.displayClientMessage(Component.translatable("roulette.hint.supply_full"), true);
            return 0;
        }
        ArrayDeque<RouletteItem> queue = pending.computeIfAbsent(player.getUUID(), ignored -> new ArrayDeque<>());
        for (int i = 0; i < amount; i++) queue.addLast(RouletteItem.values()[player.getRandom().nextInt(RouletteItem.values().length)]);
        pendingSession.put(player.getUUID(), session);
        heldUntil.put(player.getUUID(), player.serverLevel().getServer().overworld().getGameTime() + RoulettePhase.SUPPLY.duration());
        setDirty();
        return amount;
    }
    /** 单件原子入包：道具写入当前对局标记，失败时保留队首。 */
    public RouletteItem deliver(ServerPlayer player) {
        UUID id = player.getUUID();
        ArrayDeque<RouletteItem> queue = pending.get(id);
        if (queue == null || queue.isEmpty() || RouletteItems.count(player) >= RouletteItems.CAPACITY) return null;
        RouletteItem kind = queue.peekFirst();
        int slot = player.getInventory().getFreeSlot();
        if (slot < 0) return null;
        player.getInventory().setItem(slot, RouletteItems.stack(kind, pendingSession.get(id)));
        queue.removeFirst();
        if (queue.isEmpty()) discard(id);
        else setDirty();
        player.getInventory().setChanged();
        player.displayClientMessage(Component.translatable("roulette.result.received", Component.translatable(kind.titleKey())), true);
        return kind;
    }
    /** 对局结束时丢弃尚未领取的补给与对局标记。 */
    public void discard(UUID player) {
        if (pending.remove(player) == null && pendingSession.remove(player) == null && heldUntil.remove(player) == null) return;
        pendingSession.remove(player);
        heldUntil.remove(player);
        setDirty();
    }
    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.overworld().getGameTime() % 20 != 0) return;
            RouletteSupply data = get(server.overworld());
            for (UUID id : java.util.List.copyOf(data.pending.keySet())) {
                ServerPlayer player = server.getPlayerList().getPlayer(id);
                // 没有正在进行的轮盘赌对局时，旧局暂存一律作废。
                if (player == null || !org.agmas.noellesroles.content.block_entity.DevilRouletteTableEntity.inMatch(id)
                        || org.agmas.noellesroles.game.roles.neutral.roulette_devil.RouletteDevilSessions.inDuel(id)) {
                    data.discard(id);
                    continue;
                }
                if (player.isAlive() && !player.isSpectator()
                        && server.overworld().getGameTime() >= data.heldUntil.getOrDefault(id, 0L)) data.deliver(player);
            }
        });
    }
    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        pending.forEach((id, items) -> {
            CompoundTag row = new CompoundTag();
            row.putUUID("Player", id);
            UUID session = pendingSession.get(id);
            if (session != null) row.putUUID("Session", session);
            row.putIntArray("Items", items.stream().map(RouletteItem::ordinal).toList());
            row.putLong("HeldUntil", heldUntil.getOrDefault(id, 0L));
            list.add(row);
        });
        tag.put("Pending", list);
        return tag;
    }
    private static RouletteSupply load(CompoundTag tag, HolderLookup.Provider registries) {
        RouletteSupply result = new RouletteSupply();
        for (Tag entry : tag.getList("Pending", Tag.TAG_COMPOUND)) {
            CompoundTag row = (CompoundTag) entry;
            // 旧存档没有对局标记，直接丢弃，避免历史道具跨局复活。
            if (!row.hasUUID("Player") || !row.hasUUID("Session")) continue;
            ArrayDeque<RouletteItem> queue = new ArrayDeque<>();
            for (int ordinal : row.getIntArray("Items")) {
                RouletteItem kind = RouletteItem.byOrdinal(ordinal);
                if (kind != null && queue.size() < RouletteItems.CAPACITY) queue.add(kind);
            }
            if (!queue.isEmpty()) {
                UUID id = row.getUUID("Player");
                result.pending.put(id, queue);
                result.pendingSession.put(id, row.getUUID("Session"));
                result.heldUntil.put(id, row.getLong("HeldUntil"));
            }
        }
        return result;
    }
}
